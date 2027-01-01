package com.kalist.training.domain

import com.kalist.training.data.db.DayNutrition
import com.kalist.training.data.db.Food
import com.kalist.training.data.db.FoodEntry
import kotlin.math.abs
import kotlin.math.roundToInt

/** Calories and macros (grams). */
data class Macros(val kcal: Double = 0.0, val protein: Double = 0.0, val carbs: Double = 0.0, val fat: Double = 0.0) {
    operator fun plus(o: Macros) = Macros(kcal + o.kcal, protein + o.protein, carbs + o.carbs, fat + o.fat)
    operator fun times(f: Double) = Macros(kcal * f, protein * f, carbs * f, fat * f)
}

/** Daily targets. */
data class NutritionGoals(
    val kcal: Int = DEFAULT_KCAL,
    val protein: Int = DEFAULT_PROTEIN,
    val carbs: Int = DEFAULT_CARBS,
    val fat: Int = DEFAULT_FAT,
) {
    /** Calories the macro targets add up to (4/4/9 kcal per gram). */
    val macroKcal: Int get() = protein * 4 + carbs * 4 + fat * 9

    companion object {
        const val DEFAULT_KCAL = 2200
        const val DEFAULT_PROTEIN = 140
        const val DEFAULT_CARBS = 250
        const val DEFAULT_FAT = 70
    }
}

object Nutrition {
    const val KJ_PER_KCAL = 4.184

    /** A day is "on target" when calories are within ±10 % of the goal and protein reaches 90 % of its goal. */
    const val KCAL_TOLERANCE = 0.10
    const val PROTEIN_MIN_RATIO = 0.90

    fun per100(food: Food) = Macros(food.kcal, food.protein, food.carbs, food.fat)

    fun forGrams(food: Food, grams: Double): Macros = per100(food) * (grams / 100.0)

    fun of(entry: FoodEntry) = Macros(entry.kcal, entry.protein, entry.carbs, entry.fat)

    fun total(entries: List<FoodEntry>): Macros = entries.fold(Macros()) { acc, e -> acc + of(e) }

    fun of(day: DayNutrition) = Macros(day.kcal, day.protein, day.carbs, day.fat)

    /** Calories estimated from macros, used to prefill a custom food when only macros are known. */
    fun kcalFromMacros(protein: Double, carbs: Double, fat: Double): Double = protein * 4 + carbs * 4 + fat * 9

    fun isOnTarget(day: Macros, goals: NutritionGoals): Boolean {
        if (goals.kcal <= 0) return false
        val kcalOk = abs(day.kcal - goals.kcal) <= goals.kcal * KCAL_TOLERANCE
        val proteinOk = goals.protein <= 0 || day.protein >= goals.protein * PROTEIN_MIN_RATIO
        return kcalOk && proteinOk
    }

    /** Protein, carbs and fat goals that split [kcal] by percentage (rounded to 5 g). */
    fun split(kcal: Int, proteinPct: Int, carbsPct: Int, fatPct: Int): NutritionGoals {
        fun round5(v: Double) = ((v / 5).roundToInt() * 5)
        return NutritionGoals(
            kcal = kcal,
            protein = round5(kcal * proteinPct / 100.0 / 4),
            carbs = round5(kcal * carbsPct / 100.0 / 4),
            fat = round5(kcal * fatPct / 100.0 / 9),
        )
    }
}
