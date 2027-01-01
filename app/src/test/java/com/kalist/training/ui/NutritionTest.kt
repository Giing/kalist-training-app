package com.kalist.training.ui

import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import com.kalist.training.FakeFoodLookup
import com.kalist.training.MainActivity
import com.kalist.training.TestClock
import com.kalist.training.data.db.Food
import com.kalist.training.data.db.Meal
import com.kalist.training.data.db.SessionStatus
import com.kalist.training.data.repo.FoodRepository
import com.kalist.training.data.repo.Seeder
import com.kalist.training.data.repo.SessionRepository
import com.kalist.training.data.repo.TemplateRepository
import com.kalist.training.domain.Macros
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.time.Instant
import java.time.LocalDate
import javax.inject.Inject

@HiltAndroidTest
@RunWith(AndroidJUnit4::class)
@Config(application = HiltTestApplication::class, qualifiers = "w400dp-h860dp-xhdpi")
class NutritionTest {
    @get:Rule(order = 0) val hilt = HiltAndroidRule(this)
    @get:Rule(order = 1) val compose = createEmptyComposeRule()

    @Inject lateinit var seeder: Seeder
    @Inject lateinit var sessions: SessionRepository
    @Inject lateinit var templates: TemplateRepository
    @Inject lateinit var foods: FoodRepository
    @Inject lateinit var lookup: FakeFoodLookup
    @Inject lateinit var clock: TestClock

    private val today = LocalDate.of(2026, 1, 7) // Wednesday

    @Before fun setUp() {
        hilt.inject()
        clock.setDate(today)
        lookup.products[FakeFoodLookup.SKYR.barcode] = FakeFoodLookup.SKYR
        lookup.searchResults = listOf(FakeFoodLookup.SKYR, FakeFoodLookup.OATS)
        runBlocking { seeder.seedIfNeeded() }
    }

    /** Four days of logging up to yesterday, two sessions this week; it is evening and nothing is logged today. */
    @Test fun dashboardShowsStreaksAndMotivation() {
        runBlocking {
            val rice = foods.saveFood(Food(name = "Rice", kcal = 130.0, protein = 2.7, carbs = 28.0, fat = 0.3))
            (1..4).forEach { d ->
                val date = today.minusDays(d.toLong())
                foods.addEntry(date, Meal.LUNCH, foods.get(rice)!!, 300.0)
                foods.quickAdd(date, Meal.DINNER, "Chicken and veg", Macros(1700.0, 130.0, 150.0, 60.0))
            }
            val a = templates.getAll().first()
            listOf(today.minusDays(2), today.minusDays(1)).forEach { date ->
                val id = sessions.startFromTemplate(a.id, date)
                sessions.finish(id, 7, null)
            }
            clock.now = Instant.parse("2026-01-07T20:00:00Z")
        }
        ActivityScenario.launch(MainActivity::class.java).use {
            compose.waitForText("Good evening")
            compose.waitForText("Your 4-day logging streak ends tonight unless you log something.")
            compose.waitForText("Log today to keep it")
            compose.waitForDescription("Food logged: 4 days")
            compose.waitForDescription("On target: 4 days")
            compose.screenshot("31-dashboard")
            compose.onAllNodes(hasScrollAction()).onFirst().performScrollToNode(hasText("Thought of the day"))
            compose.waitForText("Thought of the day")
            compose.screenshot("31b-dashboard-bottom")
        }
    }

    /** Search Open Food Facts, log a serving; scan an unknown barcode, create the food, log it; edit goals. */
    @Test fun searchScanCreateAndLog() = ActivityScenario.launch(MainActivity::class.java).use {
        compose.openTab("Food")
        compose.waitForText("Food diary")
        compose.waitForText("Breakfast")
        compose.screenshot("32-food-diary-empty")

        // 1. Search online and log one serving of skyr.
        compose.onNodeWithText("Add food", useUnmergedTree = true).performClick()
        compose.waitForText("Add to Breakfast")
        compose.onNode(hasText("Search a food or type a barcode") and hasSetTextAction()).performTextInput("skyr")
        compose.waitForText("Search “skyr” online")
        compose.onNodeWithText("Search “skyr” online", useUnmergedTree = true).performClick()
        compose.waitForText("Skyr nature")
        compose.screenshot("33-food-search")
        compose.onNodeWithText("Skyr nature").performClick()
        compose.waitForText("Add to diary")
        compose.waitForText("1 serving = 1 pot (150 g)")
        compose.waitForText("95 kcal")
        compose.screenshot("34-food-entry")
        compose.onNodeWithText("Add to diary").performScrollTo().performClick()
        compose.waitForText("Food diary")
        compose.waitForDb { runBlocking { foods.observeDay(today).first().size == 1 } }
        compose.waitForText("Skyr nature")

        // 2. Scan screen without camera permission: type an unknown barcode, then create the food.
        compose.onNode(hasContentDescription("Scan a barcode")).performClick()
        compose.waitForText("Type the barcode")
        compose.onNode(hasText("Barcode") and hasSetTextAction()).performTextInput("4000000000002")
        compose.screenshot("35-scan")
        compose.onNodeWithText("Look up").performClick()
        compose.waitForText("New food")
        compose.onNode(hasText("Name") and hasSetTextAction()).performTextInput("Homemade granola")
        compose.onNode(hasText("Protein") and hasSetTextAction()).performTextInput("10")
        compose.onNode(hasText("Carbs") and hasSetTextAction()).performTextInput("60")
        compose.onNode(hasText("Fat") and hasSetTextAction()).performTextInput("15")
        compose.waitForText("Left empty: 415 kcal estimated from the macros")
        compose.screenshot("36-food-editor")
        compose.onNodeWithText("Save and log").performScrollTo().performClick()
        compose.waitForText("Add to diary")
        compose.onNodeWithText("Add to diary").performScrollTo().performClick()
        compose.waitForText("Homemade granola")
        compose.waitForDb { runBlocking { foods.observeDay(today).first().size == 2 } }
        compose.screenshot("37-food-diary")

        val entries = runBlocking { foods.observeDay(today).first() }
        assertThat(entries.map { it.nameSnapshot }).containsExactly("Skyr nature", "Homemade granola")
        assertThat(entries.first { it.nameSnapshot == "Skyr nature" }.grams).isEqualTo(150.0)
        assertThat(entries.first { it.nameSnapshot == "Homemade granola" }.kcal).isEqualTo(415.0)
        assertThat(lookup.barcodeCalls).containsExactly("4000000000002")

        // 3. Goals.
        compose.onNode(hasContentDescription("Daily goals")).performClick()
        compose.waitForText("Split calories into macros")
        compose.onAllNodesWithText("High protein", substring = true).onFirst().performClick()
        compose.waitForText("195 g", substring = true) // 35 % of 2200 kcal / 4 = 192.5, rounded to 5 g
        compose.screenshot("38-goals")
    }

    /** From the dashboard, a suggested template starts a session. */
    @Test fun dashboardStartsTheSuggestedSession() = ActivityScenario.launch(MainActivity::class.java).use {
        compose.waitForText("Next in your rotation:")
        compose.onAllNodesWithText("Start").onFirst().performClick()
        compose.waitForText("Round 1 / 3")
        val running = runBlocking { sessions.observeInProgress().first() }
        assertThat(running?.status).isEqualTo(SessionStatus.IN_PROGRESS)
    }
}
