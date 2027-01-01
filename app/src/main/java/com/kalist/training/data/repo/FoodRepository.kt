package com.kalist.training.data.repo

import androidx.room.withTransaction
import com.kalist.training.data.db.DayNutrition
import com.kalist.training.data.db.Food
import com.kalist.training.data.db.FoodDao
import com.kalist.training.data.db.FoodEntry
import com.kalist.training.data.db.KalistDatabase
import com.kalist.training.data.db.Meal
import com.kalist.training.data.food.Barcodes
import com.kalist.training.data.food.FoodLookup
import com.kalist.training.data.food.LookupResult
import com.kalist.training.data.food.RemoteFood
import com.kalist.training.data.food.SearchResult
import com.kalist.training.domain.Macros
import com.kalist.training.domain.Nutrition
import kotlinx.coroutines.flow.Flow
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton

/** Result of scanning or typing a barcode. */
sealed interface BarcodeResult {
    /** Known locally or imported from Open Food Facts with complete nutrition facts. */
    data class Ready(val foodId: Long) : BarcodeResult
    /** Found on Open Food Facts (and saved) but calories or macros are missing: to be completed by hand. */
    data class Incomplete(val foodId: Long) : BarcodeResult
    data class NotFound(val barcode: String) : BarcodeResult
    data object Invalid : BarcodeResult
    data object Offline : BarcodeResult
    data object Failed : BarcodeResult
}

@Singleton
class FoodRepository @Inject constructor(
    private val db: KalistDatabase,
    private val dao: FoodDao,
    private val lookup: FoodLookup,
    private val clock: Clock,
) {
    fun observeDay(date: LocalDate): Flow<List<FoodEntry>> = dao.observeDay(date)
    fun observeDailyTotals(): Flow<List<DayNutrition>> = dao.observeDailyTotals()
    fun searchLocal(query: String): Flow<List<Food>> = dao.search(query.trim())
    fun recent(): Flow<List<Food>> = dao.recent()
    fun observe(id: Long): Flow<Food?> = dao.observe(id)
    suspend fun get(id: Long): Food? = dao.get(id)
    suspend fun getEntry(id: Long): FoodEntry? = dao.getEntry(id)
    suspend fun lastGrams(foodId: Long): Double? = dao.lastGrams(foodId)

    /** Inserts or updates. A new food whose barcode is already known updates that food instead. */
    suspend fun saveFood(food: Food): Long = db.withTransaction {
        val barcode = food.barcode?.let(Barcodes::normalize)
        val clean = food.copy(name = food.name.trim(), brand = food.brand?.trim()?.ifEmpty { null }, barcode = barcode)
        val existing = barcode?.let { dao.byBarcode(it) }?.takeIf { it.id != clean.id }
        when {
            existing != null && clean.id == 0L -> existing.id.also { dao.update(clean.copy(id = it, createdAt = existing.createdAt, favorite = existing.favorite)) }
            existing != null -> throw IllegalArgumentException("Barcode already used by ${existing.name}")
            clean.id == 0L -> dao.insert(clean.copy(createdAt = Instant.now(clock)))
            else -> clean.id.also { dao.update(clean) }
        }
    }

    suspend fun isBarcodeTaken(barcode: String, exceptId: Long): Boolean =
        Barcodes.normalize(barcode)?.let { dao.byBarcode(it) }?.let { it.id != exceptId } ?: false

    suspend fun setFavorite(id: Long, favorite: Boolean) {
        dao.get(id)?.let { dao.update(it.copy(favorite = favorite)) }
    }

    /** Diary entries keep their own copy of the nutrition facts, so deleting a food never changes past days. */
    suspend fun deleteFood(id: Long) = dao.delete(id)

    /** Saves a product from Open Food Facts locally (updating it if already saved). */
    suspend fun importRemote(remote: RemoteFood): Long = saveFood(remote.toFood())

    suspend fun lookupBarcode(raw: String): BarcodeResult {
        val code = Barcodes.normalize(raw) ?: return BarcodeResult.Invalid
        Barcodes.variants(code).firstNotNullOfOrNull { dao.byBarcode(it) }?.let { return BarcodeResult.Ready(it.id) }
        return when (val result = lookup.byBarcode(code)) {
            is LookupResult.Found -> {
                val id = importRemote(result.food)
                if (result.food.complete) BarcodeResult.Ready(id) else BarcodeResult.Incomplete(id)
            }
            LookupResult.NotFound -> BarcodeResult.NotFound(code)
            LookupResult.Offline -> BarcodeResult.Offline
            LookupResult.Failed -> BarcodeResult.Failed
        }
    }

    suspend fun searchRemote(query: String): SearchResult =
        if (query.isBlank()) SearchResult.Success(emptyList()) else lookup.search(query)

    suspend fun addEntry(date: LocalDate, meal: Meal, food: Food, grams: Double): Long {
        val m = Nutrition.forGrams(food, grams)
        return dao.insertEntry(
            FoodEntry(
                date = date, meal = meal, foodId = food.id, nameSnapshot = food.name, brandSnapshot = food.brand,
                grams = grams, kcal = m.kcal, protein = m.protein, carbs = m.carbs, fat = m.fat, createdAt = Instant.now(clock),
            ),
        )
    }

    /** Changes the quantity (recomputed from the food when it still exists, else scaled) and the meal. */
    suspend fun updateEntry(id: Long, grams: Double, meal: Meal) {
        val entry = dao.getEntry(id) ?: return
        val macros = entry.foodId?.let { dao.get(it) }?.let { Nutrition.forGrams(it, grams) }
            ?: if (entry.grams > 0) Nutrition.of(entry) * (grams / entry.grams) else Nutrition.of(entry)
        dao.updateEntry(
            entry.copy(
                grams = if (entry.grams > 0) grams else 0.0, meal = meal,
                kcal = macros.kcal, protein = macros.protein, carbs = macros.carbs, fat = macros.fat,
            ),
        )
    }

    /** Calories and macros typed directly, without a food. */
    suspend fun quickAdd(date: LocalDate, meal: Meal, name: String, macros: Macros): Long = dao.insertEntry(
        FoodEntry(
            date = date, meal = meal, foodId = null, nameSnapshot = name.trim(), grams = 0.0,
            kcal = macros.kcal, protein = macros.protein, carbs = macros.carbs, fat = macros.fat, createdAt = Instant.now(clock),
        ),
    )

    suspend fun deleteEntry(id: Long) = dao.deleteEntry(id)

    /** Copies every entry of [meal] on [from] to [to]. Returns how many entries were copied. */
    suspend fun copyMeal(from: LocalDate, to: LocalDate, meal: Meal): Int = db.withTransaction {
        val now = Instant.now(clock)
        val source = dao.entriesOf(from, meal)
        source.forEach { dao.insertEntry(it.copy(id = 0, date = to, createdAt = now)) }
        source.size
    }
}
