package com.kalist.training.ui.navigation

import kotlinx.serialization.Serializable

@Serializable object CalendarRoute
@Serializable object TemplatesRoute
@Serializable object ExercisesRoute
@Serializable object SettingsRoute

/** [id] = 0 creates a new exercise. */
@Serializable data class ExerciseEditRoute(val id: Long = 0)

/** [id] = 0 creates a new template. */
@Serializable data class TemplateEditRoute(val id: Long = 0)

@Serializable data class ActiveSessionRoute(val sessionId: Long)

@Serializable data class SessionDetailRoute(val sessionId: Long, val justFinished: Boolean = false)

@Serializable data class ExerciseHistoryRoute(val exerciseId: Long)

@Serializable object VolumeRoute

@Serializable object HomeRoute
@Serializable object FoodRoute
@Serializable object NutritionGoalsRoute

/** [date] is an epoch day, [meal] a [com.kalist.training.data.db.Meal] name. */
@Serializable data class FoodAddRoute(val date: Long, val meal: String)
@Serializable data class FoodScanRoute(val date: Long, val meal: String)

/** Logs [foodId] on [date], or edits the diary entry [entryId] when not 0. */
@Serializable data class FoodEntryRoute(val foodId: Long = 0, val date: Long, val meal: String, val entryId: Long = 0)

/**
 * [id] = 0 creates a food (prefilled with [barcode]). When [date]/[meal] are set, the new food is
 * logged right after saving. [incomplete]: imported from Open Food Facts with missing values.
 */
@Serializable data class FoodEditRoute(
    val id: Long = 0,
    val barcode: String? = null,
    val date: Long = Long.MIN_VALUE,
    val meal: String? = null,
    val incomplete: Boolean = false,
)
