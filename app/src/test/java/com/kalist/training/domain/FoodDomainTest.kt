package com.kalist.training.domain

import com.google.common.truth.Truth.assertThat
import com.kalist.training.data.db.Food
import com.kalist.training.data.food.Barcodes
import com.kalist.training.data.food.LookupResult
import com.kalist.training.data.food.OffParser
import com.kalist.training.ui.food.FoodForm
import org.junit.Test
import java.time.LocalDate

class FoodDomainTest {
    private val today = LocalDate.of(2026, 1, 7) // a Wednesday

    private fun days(vararg offsets: Int) = offsets.map { today.minusDays(it.toLong()) }.toSet()

    @Test fun dayStreakCountsBackFromTodayOrYesterday() {
        assertThat(Streaks.days(days(0, 1, 2), today)).isEqualTo(DayStreak(3, 3, doneToday = true))
        // Today not logged yet: the streak is alive from yesterday, and at risk.
        val alive = Streaks.days(days(1, 2), today)
        assertThat(alive.current).isEqualTo(2)
        assertThat(alive.atRisk).isTrue()
        // A missed day breaks it; the best run is remembered.
        val broken = Streaks.days(days(2, 3, 4, 5, 10), today)
        assertThat(broken.current).isEqualTo(0)
        assertThat(broken.best).isEqualTo(4)
        assertThat(broken.atRisk).isFalse()
        assertThat(Streaks.days(emptySet(), today)).isEqualTo(DayStreak(0, 0, false))
    }

    @Test fun milestoneOnlyOnTheDayItIsReached() {
        assertThat(Streaks.milestoneToday(Streaks.days(days(0, 1, 2, 3, 4, 5, 6), today))).isEqualTo(7)
        assertThat(Streaks.milestoneToday(Streaks.days(days(1, 2, 3, 4, 5, 6, 7), today))).isNull()
        assertThat(Streaks.milestoneToday(Streaks.days(days(0, 1, 2, 3), today))).isNull()
    }

    @Test fun trainingWeekStreakAndBest() {
        // Goal 2: weeks of Dec 8, 15 (run of 2), a gap, then Dec 29 and Jan 5 (current week, in progress).
        val dates = listOf("2025-12-08", "2025-12-10", "2025-12-15", "2025-12-17", "2025-12-29", "2025-12-31", "2026-01-05", "2026-01-06")
            .map(LocalDate::parse)
        val streak = Streaks.trainingWeeks(dates, today, 2)
        assertThat(streak.current).isEqualTo(2)
        assertThat(streak.best).isEqualTo(2)
        assertThat(Streaks.trainingWeeks(dates.dropLast(1), today, 2).current).isEqualTo(1)
    }

    @Test fun nutritionMath() {
        val oats = Food(name = "Oats", kcal = 372.0, protein = 13.5, carbs = 58.7, fat = 7.0)
        val m = Nutrition.forGrams(oats, 50.0)
        assertThat(m.kcal).isEqualTo(186.0)
        assertThat(m.protein).isEqualTo(6.75)
        assertThat(Nutrition.kcalFromMacros(10.0, 20.0, 5.0)).isEqualTo(165.0)
        val goals = NutritionGoals(kcal = 2000, protein = 150, carbs = 200, fat = 60)
        assertThat(Nutrition.isOnTarget(Macros(1850.0, 140.0), goals)).isTrue()
        assertThat(Nutrition.isOnTarget(Macros(1750.0, 140.0), goals)).isFalse() // -12.5 % kcal
        assertThat(Nutrition.isOnTarget(Macros(2000.0, 120.0), goals)).isFalse() // protein 80 %
        assertThat(Nutrition.split(2000, 30, 40, 30)).isEqualTo(NutritionGoals(2000, 150, 200, 65))
    }

    private fun context(
        hour: Int = 9,
        trainedToday: Boolean = false,
        thisWeek: Int = 0,
        goal: Int = 3,
        sinceLast: Int? = 1,
        logging: DayStreak = DayStreak(0, 0, false),
        onTarget: DayStreak = DayStreak(0, 0, false),
        weeks: WeekStreak = WeekStreak(0, 0),
        macros: Macros = Macros(),
        loggedToday: Boolean = false,
    ) = MotivationContext(today, hour, trainedToday, thisWeek, goal, sinceLast, logging, onTarget, weeks, macros, NutritionGoals(protein = 140), loggedToday)

    @Test fun motivationPriorities() {
        assertThat(MotivationPicker.pick(context(logging = DayStreak(7, 7, true), trainedToday = true))).isEqualTo(Motivation.LoggingMilestone(7))
        assertThat(MotivationPicker.pick(context(trainedToday = true, thisWeek = 3))).isEqualTo(Motivation.WeeklyGoalReached)
        assertThat(MotivationPicker.pick(context(trainedToday = true, thisWeek = 1))).isEqualTo(Motivation.TrainedToday(1, 3))
        assertThat(MotivationPicker.pick(context(hour = 20, logging = DayStreak(4, 9, false)))).isEqualTo(Motivation.StreakAtRisk(4))
        // In the morning the same streak is not nagged about.
        assertThat(MotivationPicker.pick(context(hour = 9, logging = DayStreak(4, 9, false)))).isEqualTo(Motivation.SessionsLeft(3, 5))
        assertThat(MotivationPicker.pick(context(hour = 16, loggedToday = true, macros = Macros(protein = 60.0)))).isEqualTo(Motivation.ProteinLeft(80))
        assertThat(MotivationPicker.pick(context(onTarget = DayStreak(3, 3, true)))).isEqualTo(Motivation.OnTargetStreak(3))
        assertThat(MotivationPicker.pick(context(sinceLast = 6))).isEqualTo(Motivation.ComeBack(6))
        assertThat(MotivationPicker.pick(context(thisWeek = 3, weeks = WeekStreak(4, 4)))).isEqualTo(Motivation.TrainingWeeks(4))
        assertThat(MotivationPicker.pick(context(sinceLast = null, thisWeek = 3))).isEqualTo(Motivation.FirstStep)
        assertThat(MotivationPicker.pick(context(thisWeek = 3))).isEqualTo(Motivation.MorningStart)
    }

    @Test fun quoteOfTheDayIsStableAndInRange() {
        val a = MotivationPicker.quoteIndex(today, 20)
        assertThat(MotivationPicker.quoteIndex(today, 20)).isEqualTo(a)
        assertThat((0 until 60).map { MotivationPicker.quoteIndex(today.plusDays(it.toLong()), 20) }.toSet().size).isGreaterThan(10)
        assertThat(MotivationPicker.quoteIndex(LocalDate.of(1960, 1, 1), 20)).isIn(0 until 20)
    }

    @Test fun parsesAnOpenFoodFactsProduct() {
        val body = """
            {"code":"3017620422003","status":1,"status_verbose":"product found","product":{
              "code":"3017620422003","product_name":"Nutella","product_name_fr":"Nutella","brands":"Ferrero, Nutella",
              "serving_size":"15 g","serving_quantity":"15",
              "nutriments":{"energy-kcal_100g":539,"energy_100g":2252,"proteins_100g":6.3,"carbohydrates_100g":57.5,
                "fat_100g":30.9,"sugars_100g":56.3,"fiber_100g":"0","salt_100g":0.107}}}
        """.trimIndent()
        val food = (OffParser.parseProduct(body, "fr") as LookupResult.Found).food
        assertThat(food.name).isEqualTo("Nutella")
        assertThat(food.brand).isEqualTo("Ferrero")
        assertThat(food.kcal).isEqualTo(539.0)
        assertThat(food.carbs).isEqualTo(57.5)
        assertThat(food.fiber).isEqualTo(0.0)
        assertThat(food.salt).isEqualTo(0.11)
        assertThat(food.servingGrams).isEqualTo(15.0)
        assertThat(food.complete).isTrue()
    }

    @Test fun fallsBackToKilojoulesAndOtherNames() {
        val body = """{"status":1,"code":"123","product":{"product_name":"","product_name_en":"Oat drink",
            "nutriments":{"energy_100g":200,"proteins_100g":1,"carbohydrates_100g":6.5,"fat_100g":1.5}}}"""
        val food = (OffParser.parseProduct(body, "fr") as LookupResult.Found).food
        assertThat(food.name).isEqualTo("Oat drink")
        assertThat(food.barcode).isEqualTo("123")
        assertThat(food.kcal).isEqualTo(47.8)
        assertThat(food.servingGrams).isNull()
    }

    @Test fun missingProductsAndNamelessResults() {
        assertThat(OffParser.parseProduct("""{"code":"1","status":0,"status_verbose":"product not found"}""")).isEqualTo(LookupResult.NotFound)
        val search = """{"count":3,"products":[
            {"code":"1","product_name":"Skyr","nutriments":{"energy-kcal_100g":63,"proteins_100g":11,"carbohydrates_100g":4,"fat_100g":0.2}},
            {"code":"2","nutriments":{}},
            {"code":"3","product_name":"Skyr vanille","nutriments":{"energy-kcal_100g":80}}]}"""
        val results = OffParser.parseSearch(search, "en")
        assertThat(results.map { it.name }).containsExactly("Skyr", "Skyr vanille").inOrder()
        assertThat(results[1].complete).isFalse()
    }

    @Test fun barcodes() {
        assertThat(Barcodes.normalize(" 3017 6204 22003 ")).isEqualTo("3017620422003")
        assertThat(Barcodes.normalize("123")).isNull()
        assertThat(Barcodes.variants("012345678905")).containsExactly("012345678905", "0012345678905").inOrder()
    }

    @Test fun foodFormValidation() {
        val ok = FoodForm(name = "Pancakes", protein = "6", carbs = "30,5", fat = "4")
        assertThat(ok.errors).isEmpty()
        // Calories estimated from the macros when left empty.
        assertThat(ok.kcalValue).isEqualTo(6 * 4 + 30.5 * 4 + 4 * 9.0)
        assertThat(ok.toFood(null).carbs).isEqualTo(30.5)
        assertThat(FoodForm(name = "").errors).containsAtLeast("name", "kcal")
        assertThat(FoodForm(name = "X", protein = "60", carbs = "50", fat = "1").errors).contains("macros")
        assertThat(FoodForm(name = "X", kcal = "1200").errors).contains("kcal")
        assertThat(FoodForm(name = "X", kcal = "100", barcode = "12").errors).containsExactly("barcode")
        assertThat(FoodForm(name = "X", kcal = "100", servingGrams = "0").errors).containsExactly("serving")
    }
}
