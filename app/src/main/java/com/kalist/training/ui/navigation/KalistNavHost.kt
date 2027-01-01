package com.kalist.training.ui.navigation

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.toRoute
import com.kalist.training.ui.dashboard.DashboardScreen
import com.kalist.training.ui.food.FoodAddScreen
import com.kalist.training.ui.food.FoodDiaryScreen
import com.kalist.training.ui.food.FoodEditScreen
import com.kalist.training.ui.food.FoodEntryScreen
import com.kalist.training.ui.food.FoodNav
import com.kalist.training.ui.food.FoodScanScreen
import com.kalist.training.ui.food.NutritionGoalsScreen
import com.kalist.training.ui.calendar.CalendarScreen
import com.kalist.training.ui.exercises.ExerciseEditScreen
import com.kalist.training.ui.exercises.ExercisesScreen
import com.kalist.training.ui.session.ActiveSessionScreen
import com.kalist.training.ui.session.SessionDetailScreen
import com.kalist.training.ui.history.ExerciseHistoryScreen
import com.kalist.training.ui.settings.DataSection
import com.kalist.training.ui.settings.SettingsScreen
import com.kalist.training.ui.templates.TemplateEditScreen
import com.kalist.training.ui.templates.TemplatesScreen
import com.kalist.training.ui.volume.VolumeScreen

@Composable
fun KalistNavHost(navController: NavHostController, modifier: Modifier = Modifier) {
    val back: () -> Unit = { navController.popBackStack() }
    NavHost(navController = navController, startDestination = HomeRoute, modifier = modifier) {
        composable<HomeRoute> {
            DashboardScreen(
                onOpenActive = { navController.navigate(ActiveSessionRoute(it)) },
                onOpenSession = { navController.navigate(SessionDetailRoute(it)) },
                onOpenFood = {
                    navController.navigate(FoodRoute) {
                        popUpTo<HomeRoute> { saveState = true }
                        launchSingleTop = true
                        restoreState = true
                    }
                },
                onOpenSettings = { navController.navigate(SettingsRoute) },
            )
        }
        composable<FoodRoute> {
            FoodDiaryScreen(
                onAdd = { date, meal -> navController.navigate(FoodAddRoute(date.toEpochDay(), meal.name)) },
                onScan = { date, meal -> navController.navigate(FoodScanRoute(date.toEpochDay(), meal.name)) },
                onOpenEntry = { e -> navController.navigate(FoodEntryRoute(e.foodId ?: 0, e.date.toEpochDay(), e.meal.name, e.id)) },
                onOpenGoals = { navController.navigate(NutritionGoalsRoute) },
            )
        }
        composable<FoodAddRoute> { entry ->
            val route = entry.toRoute<FoodAddRoute>()
            FoodAddScreen(
                onBack = back,
                onNav = { navController.foodNav(it, route.date, route.meal) },
                onScan = { navController.navigate(FoodScanRoute(route.date, route.meal)) },
            )
        }
        composable<FoodScanRoute> { entry ->
            val route = entry.toRoute<FoodScanRoute>()
            FoodScanScreen(onBack = back, onNav = { navController.foodNav(it, route.date, route.meal) })
        }
        composable<FoodEntryRoute> {
            FoodEntryScreen(onDone = back, onEditFood = { navController.navigate(FoodEditRoute(id = it)) })
        }
        composable<FoodEditRoute> { entry ->
            val route = entry.toRoute<FoodEditRoute>()
            FoodEditScreen(
                onBack = back,
                onSaved = { id ->
                    when {
                        // Deleted: the food may be open underneath, go back to the diary.
                        id == null -> navController.popBackStack(FoodRoute, inclusive = false)
                        route.meal != null -> navController.navigate(FoodEntryRoute(id, route.date, route.meal)) {
                            popUpTo<FoodRoute>()
                        }
                        else -> back()
                    }
                },
            )
        }
        composable<NutritionGoalsRoute> { NutritionGoalsScreen(onBack = back) }
        composable<CalendarRoute> {
            CalendarScreen(
                onOpenActive = { navController.navigate(ActiveSessionRoute(it)) },
                onOpenSession = { navController.navigate(SessionDetailRoute(it)) },
                onOpenVolume = { navController.navigate(VolumeRoute) },
            )
        }
        composable<VolumeRoute> { VolumeScreen(onBack = back) }
        composable<TemplatesRoute> {
            TemplatesScreen(
                onOpen = { navController.navigate(TemplateEditRoute(it)) },
                onCreate = { navController.navigate(TemplateEditRoute()) },
            )
        }
        composable<TemplateEditRoute> { TemplateEditScreen(onDone = back) }
        composable<ExercisesRoute> {
            ExercisesScreen(
                onOpen = { navController.navigate(ExerciseEditRoute(it)) },
                onCreate = { navController.navigate(ExerciseEditRoute()) },
            )
        }
        composable<ExerciseEditRoute> {
            ExerciseEditScreen(onDone = back, onOpenHistory = { navController.navigate(ExerciseHistoryRoute(it)) })
        }
        composable<SettingsRoute> {
            SettingsScreen(onBack = back, onOpenGoals = { navController.navigate(NutritionGoalsRoute) }, dataSection = { DataSection() })
        }
        composable<ActiveSessionRoute> {
            ActiveSessionScreen(
                onFinished = { id ->
                    navController.navigate(SessionDetailRoute(id, justFinished = true)) {
                        popUpTo<ActiveSessionRoute> { inclusive = true }
                    }
                },
                onLeave = back,
            )
        }
        composable<SessionDetailRoute> { SessionDetailScreen(onBack = back) }
        composable<ExerciseHistoryRoute> {
            ExerciseHistoryScreen(onBack = back, onOpenSession = { navController.navigate(SessionDetailRoute(it)) })
        }
    }
}

/** After a food was picked, scanned or created from the "add" flow of [date] (epoch day) and [meal]. */
private fun NavHostController.foodNav(nav: FoodNav, date: Long, meal: String) {
    when (nav) {
        is FoodNav.LogFood -> navigate(FoodEntryRoute(nav.foodId, date, meal)) { popUpTo<FoodRoute>() }
        is FoodNav.EditFood -> navigate(FoodEditRoute(id = nav.foodId, date = date, meal = meal, incomplete = nav.incomplete))
        is FoodNav.CreateFood -> navigate(FoodEditRoute(barcode = nav.barcode, date = date, meal = meal))
        FoodNav.Done -> popBackStack(FoodRoute, inclusive = false)
    }
}
