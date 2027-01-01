package com.kalist.training.data.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.kalist.training.domain.NutritionGoals
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SettingsRepository @Inject constructor(
    private val dataStore: DataStore<Preferences>,
) {
    val settings: Flow<AppSettings> = dataStore.data.map { prefs ->
        AppSettings(
            themeMode = prefs[THEME_MODE].toEnum(ThemeMode.SYSTEM),
            accent = prefs[ACCENT].toEnum(Accent.ORANGE),
            weeklyGoal = prefs[WEEKLY_GOAL] ?: AppSettings.DEFAULT_WEEKLY_GOAL,
            defaultRestSeconds = prefs[DEFAULT_REST] ?: AppSettings.DEFAULT_REST_SECONDS,
            weightStep = prefs[WEIGHT_STEP] ?: AppSettings.DEFAULT_WEIGHT_STEP,
            barWeight = prefs[BAR_WEIGHT] ?: AppSettings.DEFAULT_BAR,
            plates = prefs[PLATES]?.split(';')?.mapNotNull { it.toDoubleOrNull() } ?: AppSettings.DEFAULT_PLATES,
            deloadUntil = prefs[DELOAD_UNTIL]?.let(LocalDate::ofEpochDay),
            deloadDismissedUntil = prefs[DELOAD_DISMISSED_UNTIL]?.let(LocalDate::ofEpochDay),
            nutritionGoals = NutritionGoals(
                kcal = prefs[GOAL_KCAL] ?: NutritionGoals.DEFAULT_KCAL,
                protein = prefs[GOAL_PROTEIN] ?: NutritionGoals.DEFAULT_PROTEIN,
                carbs = prefs[GOAL_CARBS] ?: NutritionGoals.DEFAULT_CARBS,
                fat = prefs[GOAL_FAT] ?: NutritionGoals.DEFAULT_FAT,
            ),
        )
    }

    suspend fun setThemeMode(mode: ThemeMode) = dataStore.edit { it[THEME_MODE] = mode.name }
    suspend fun setAccent(accent: Accent) = dataStore.edit { it[ACCENT] = accent.name }
    suspend fun setWeeklyGoal(goal: Int) = dataStore.edit { it[WEEKLY_GOAL] = goal.coerceIn(1, 14) }
    suspend fun setDefaultRestSeconds(seconds: Int) =
        dataStore.edit { it[DEFAULT_REST] = seconds.coerceIn(0, 600) }

    suspend fun setWeightStep(step: Double) = dataStore.edit { it[WEIGHT_STEP] = step.coerceIn(0.25, 10.0) }
    suspend fun setBarWeight(kg: Double) = dataStore.edit { it[BAR_WEIGHT] = kg.coerceIn(0.0, 50.0) }
    suspend fun setPlates(plates: List<Double>) = dataStore.edit { it[PLATES] = plates.sortedDescending().joinToString(";") }
    suspend fun startDeload(until: LocalDate) = dataStore.edit { it[DELOAD_UNTIL] = until.toEpochDay() }
    /** Ends the deload week today. */
    suspend fun endDeload(today: LocalDate) = dataStore.edit { it[DELOAD_UNTIL] = today.minusDays(1).toEpochDay() }
    suspend fun dismissDeload(until: LocalDate) = dataStore.edit { it[DELOAD_DISMISSED_UNTIL] = until.toEpochDay() }

    suspend fun setNutritionGoals(goals: NutritionGoals) = dataStore.edit {
        it[GOAL_KCAL] = goals.kcal.coerceIn(0, 10_000)
        it[GOAL_PROTEIN] = goals.protein.coerceIn(0, 1_000)
        it[GOAL_CARBS] = goals.carbs.coerceIn(0, 1_500)
        it[GOAL_FAT] = goals.fat.coerceIn(0, 1_000)
    }

    suspend fun clear() = dataStore.edit { it.clear() }

    private inline fun <reified E : Enum<E>> String?.toEnum(default: E): E =
        this?.let { name -> enumValues<E>().firstOrNull { it.name == name } } ?: default

    private companion object {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val ACCENT = stringPreferencesKey("accent")
        val WEEKLY_GOAL = intPreferencesKey("weekly_goal")
        val DEFAULT_REST = intPreferencesKey("default_rest_seconds")
        val WEIGHT_STEP = doublePreferencesKey("weight_step")
        val BAR_WEIGHT = doublePreferencesKey("bar_weight")
        val PLATES = stringPreferencesKey("plates")
        val DELOAD_UNTIL = longPreferencesKey("deload_until")
        val DELOAD_DISMISSED_UNTIL = longPreferencesKey("deload_dismissed_until")
        val GOAL_KCAL = intPreferencesKey("goal_kcal")
        val GOAL_PROTEIN = intPreferencesKey("goal_protein")
        val GOAL_CARBS = intPreferencesKey("goal_carbs")
        val GOAL_FAT = intPreferencesKey("goal_fat")
    }
}
