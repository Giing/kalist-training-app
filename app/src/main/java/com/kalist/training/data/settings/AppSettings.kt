package com.kalist.training.data.settings

import com.kalist.training.domain.NutritionGoals
import java.time.LocalDate

enum class ThemeMode { SYSTEM, LIGHT, DARK }

/** Accent presets. [DYNAMIC] uses Material You colors on Android 12+ and falls back to [ORANGE]. */
enum class Accent(val argb: Long) {
    ORANGE(0xFFE8572A),
    TEAL(0xFF1F7A8C),
    INDIGO(0xFF4F5BD5),
    GREEN(0xFF2E8B57),
    PINK(0xFFD6336C),
    DYNAMIC(0xFFE8572A),
}

data class AppSettings(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val accent: Accent = Accent.ORANGE,
    val weeklyGoal: Int = DEFAULT_WEEKLY_GOAL,
    val defaultRestSeconds: Int = DEFAULT_REST_SECONDS,
    /** Increment of the weight stepper, in kg. */
    val weightStep: Double = DEFAULT_WEIGHT_STEP,
    /** Plate calculator: bar weight and the plates available (kg, one pair of each size or more). */
    val barWeight: Double = DEFAULT_BAR,
    val plates: List<Double> = DEFAULT_PLATES,
    /** Last day of the current (or last) deload week. */
    val deloadUntil: LocalDate? = null,
    /** The deload suggestion stays hidden until this day. */
    val deloadDismissedUntil: LocalDate? = null,
    /** Daily calorie and macro targets of the food tracker. */
    val nutritionGoals: NutritionGoals = NutritionGoals(),
) {
    companion object {
        const val DEFAULT_WEEKLY_GOAL = 3
        const val DEFAULT_REST_SECONDS = 90
        const val DEFAULT_WEIGHT_STEP = 2.5
        const val DEFAULT_BAR = 20.0
        val WEIGHT_STEPS = listOf(1.0, 2.5, 5.0)
        val BAR_WEIGHTS = listOf(10.0, 15.0, 20.0)
        val ALL_PLATES = listOf(25.0, 20.0, 15.0, 10.0, 5.0, 2.5, 1.25, 0.5)
        val DEFAULT_PLATES = listOf(25.0, 20.0, 15.0, 10.0, 5.0, 2.5, 1.25)
    }
}
