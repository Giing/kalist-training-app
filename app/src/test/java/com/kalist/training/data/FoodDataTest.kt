package com.kalist.training.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import com.kalist.training.FakeFoodLookup
import com.kalist.training.TestClock
import com.kalist.training.data.backup.BackupRepository
import com.kalist.training.data.backup.ImportMode
import com.kalist.training.data.db.Food
import com.kalist.training.data.db.FoodSource
import com.kalist.training.data.db.KalistDatabase
import com.kalist.training.data.db.Meal
import com.kalist.training.data.repo.BarcodeResult
import com.kalist.training.data.repo.FoodRepository
import com.kalist.training.domain.Macros
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Duration
import java.time.LocalDate

@RunWith(AndroidJUnit4::class)
class FoodDataTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val clock = TestClock()
    private val lookup = FakeFoodLookup()
    private lateinit var db: KalistDatabase
    private lateinit var foods: FoodRepository
    private val day = LocalDate.of(2026, 1, 5)

    @Before fun setUp() {
        db = Room.inMemoryDatabaseBuilder(context, KalistDatabase::class.java).allowMainThreadQueries().build()
        foods = FoodRepository(db, db.foodDao(), lookup, clock)
        lookup.products[FakeFoodLookup.SKYR.barcode] = FakeFoodLookup.SKYR
        lookup.products[FakeFoodLookup.NO_MACROS.barcode] = FakeFoodLookup.NO_MACROS
    }

    @After fun tearDown() = db.close()

    private fun rice() = Food(name = "Riz basmati cuit", kcal = 130.0, protein = 2.7, carbs = 28.0, fat = 0.3)

    @Test fun scannedProductIsImportedOnceThenFoundOffline() = runTest {
        val first = foods.lookupBarcode(FakeFoodLookup.SKYR.barcode) as BarcodeResult.Ready
        val food = foods.get(first.foodId)!!
        assertThat(food.name).isEqualTo("Skyr nature")
        assertThat(food.source).isEqualTo(FoodSource.OPEN_FOOD_FACTS)
        assertThat(food.servingGrams).isEqualTo(150.0)

        lookup.offline = true
        val again = foods.lookupBarcode(" ${FakeFoodLookup.SKYR.barcode} ") as BarcodeResult.Ready
        assertThat(again.foodId).isEqualTo(first.foodId)
        assertThat(lookup.barcodeCalls).hasSize(1)
        assertThat(db.foodDao().getAll()).hasSize(1)
    }

    @Test fun barcodeOutcomes() = runTest {
        assertThat(foods.lookupBarcode("12")).isEqualTo(BarcodeResult.Invalid)
        assertThat(foods.lookupBarcode("4000000000002")).isEqualTo(BarcodeResult.NotFound("4000000000002"))
        val incomplete = foods.lookupBarcode(FakeFoodLookup.NO_MACROS.barcode) as BarcodeResult.Incomplete
        assertThat(foods.get(incomplete.foodId)!!.name).isEqualTo("Mystery bar")
        lookup.offline = true
        assertThat(foods.lookupBarcode("4000000000019")).isEqualTo(BarcodeResult.Offline)
    }

    @Test fun upcAMatchesAFoodSavedWithItsEan13Code() = runTest {
        val id = foods.saveFood(rice().copy(barcode = "0012345678905"))
        assertThat(foods.lookupBarcode("012345678905")).isEqualTo(BarcodeResult.Ready(id))
    }

    @Test fun entriesKeepTheirNutritionWhenTheFoodChangesOrIsDeleted() = runTest {
        val id = foods.saveFood(rice())
        foods.addEntry(day, Meal.LUNCH, foods.get(id)!!, 200.0)
        val entry = foods.observeDay(day).first().single()
        assertThat(entry.kcal).isEqualTo(260.0)
        assertThat(entry.protein).isWithin(1e-9).of(5.4)

        foods.saveFood(foods.get(id)!!.copy(kcal = 999.0))
        assertThat(foods.observeDay(day).first().single().kcal).isEqualTo(260.0)

        foods.deleteFood(id)
        val kept = foods.observeDay(day).first().single()
        assertThat(kept.foodId).isNull()
        assertThat(kept.nameSnapshot).isEqualTo("Riz basmati cuit")
        assertThat(kept.kcal).isEqualTo(260.0)
    }

    @Test fun updatingAnEntryRecomputesFromTheFoodOrScales() = runTest {
        val id = foods.saveFood(rice())
        val entryId = foods.addEntry(day, Meal.LUNCH, foods.get(id)!!, 100.0)
        foods.updateEntry(entryId, 250.0, Meal.DINNER)
        foods.getEntry(entryId)!!.let {
            assertThat(it.kcal).isEqualTo(325.0)
            assertThat(it.meal).isEqualTo(Meal.DINNER)
        }
        foods.deleteFood(id)
        foods.updateEntry(entryId, 125.0, Meal.DINNER)
        assertThat(foods.getEntry(entryId)!!.kcal).isEqualTo(162.5)
    }

    @Test fun dailyTotalsAndQuickAdd() = runTest {
        val id = foods.saveFood(rice())
        foods.addEntry(day, Meal.LUNCH, foods.get(id)!!, 100.0)
        foods.quickAdd(day, Meal.SNACK, "Protein shake", Macros(kcal = 120.0, protein = 24.0))
        foods.addEntry(day.plusDays(1), Meal.LUNCH, foods.get(id)!!, 100.0)
        val totals = db.foodDao().observeDailyTotals().first()
        assertThat(totals.map { it.date }).containsExactly(day, day.plusDays(1)).inOrder()
        assertThat(totals[0].kcal).isEqualTo(250.0)
        assertThat(totals[0].protein).isWithin(1e-9).of(26.7)
        assertThat(totals[0].entries).isEqualTo(2)
    }

    @Test fun copyMealToAnotherDay() = runTest {
        val id = foods.saveFood(rice())
        foods.addEntry(day, Meal.BREAKFAST, foods.get(id)!!, 80.0)
        foods.quickAdd(day, Meal.BREAKFAST, "Coffee", Macros(kcal = 5.0))
        foods.addEntry(day, Meal.DINNER, foods.get(id)!!, 80.0)
        assertThat(foods.copyMeal(day, day.plusDays(1), Meal.BREAKFAST)).isEqualTo(2)
        assertThat(foods.observeDay(day.plusDays(1)).first().map { it.meal }.toSet()).containsExactly(Meal.BREAKFAST)
    }

    @Test fun recentListsUsedFoodsFavoritesAndCustomFoods() = runTest {
        val custom = foods.saveFood(rice())
        val imported = foods.importRemote(FakeFoodLookup.OATS)
        val skyr = foods.importRemote(FakeFoodLookup.SKYR)
        // Imported but never logged nor favorite: not in "recent".
        assertThat(foods.recent().first().map { it.id }).containsExactly(custom)
        foods.addEntry(day, Meal.BREAKFAST, foods.get(imported)!!, 50.0)
        clock.advance(Duration.ofMinutes(5))
        foods.setFavorite(skyr, true)
        assertThat(foods.recent().first().map { it.id }).containsExactly(skyr, imported, custom).inOrder()
        assertThat(foods.searchLocal("avoine").first().map { it.id }).containsExactly(imported)
        assertThat(foods.searchLocal("quaker").first().map { it.id }).containsExactly(imported)
    }

    @Test fun savingANewFoodWithAKnownBarcodeUpdatesIt() = runTest {
        val id = foods.importRemote(FakeFoodLookup.SKYR)
        val again = foods.saveFood(Food(name = "Skyr", barcode = FakeFoodLookup.SKYR.barcode, kcal = 60.0, protein = 10.0, carbs = 4.0, fat = 0.0))
        assertThat(again).isEqualTo(id)
        assertThat(foods.get(id)!!.kcal).isEqualTo(60.0)
        assertThat(foods.isBarcodeTaken(FakeFoodLookup.SKYR.barcode, exceptId = 0)).isTrue()
        assertThat(foods.isBarcodeTaken(FakeFoodLookup.SKYR.barcode, exceptId = id)).isFalse()
    }

    @Test fun backupRoundTripAndMergeKeepFoodsAndDiary() = runTest {
        val id = foods.saveFood(rice().copy(barcode = "12345670", favorite = true))
        foods.addEntry(day, Meal.LUNCH, foods.get(id)!!, 150.0)
        foods.quickAdd(day, Meal.SNACK, "Apple", Macros(kcal = 80.0, carbs = 20.0))
        val backup = BackupRepository(db, clock)
        val json = backup.exportJson()

        val target = Room.inMemoryDatabaseBuilder(context, KalistDatabase::class.java).allowMainThreadQueries().build()
        try {
            val restore = BackupRepository(target, clock)
            val result = restore.import(json, ImportMode.REPLACE)
            assertThat(result.foods).isEqualTo(1)
            assertThat(result.foodEntries).isEqualTo(2)
            val restored = target.foodDao().getAll().single()
            assertThat(restored.favorite).isTrue()
            assertThat(target.foodDao().getAllEntries().map { it.kcal }).containsExactly(195.0, 80.0)

            // Merging the same file again adds nothing.
            val merged = restore.import(json, ImportMode.MERGE)
            assertThat(merged.foods).isEqualTo(0)
            assertThat(merged.foodEntries).isEqualTo(0)
            assertThat(target.foodDao().getAllEntries()).hasSize(2)
        } finally {
            target.close()
        }
    }

    @Test fun version2BackupsWithoutFoodsStillImport() = runTest {
        val v2 = """{"format":"kalist-backup","version":2,"exportedAt":0,"exercises":[],"templates":[],"templateExercises":[],"sessions":[],"sessionExercises":[],"setLogs":[]}"""
        val result = BackupRepository(db, clock).import(v2, ImportMode.MERGE)
        assertThat(result.foods).isEqualTo(0)
    }
}
