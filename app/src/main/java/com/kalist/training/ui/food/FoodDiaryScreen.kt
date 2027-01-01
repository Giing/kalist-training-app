package com.kalist.training.ui.food

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.QrCodeScanner
import androidx.compose.material.icons.outlined.Today
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kalist.training.R
import com.kalist.training.data.db.FoodEntry
import com.kalist.training.data.db.Meal
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FoodDiaryScreen(
    onAdd: (LocalDate, Meal) -> Unit,
    onScan: (LocalDate, Meal) -> Unit,
    onOpenEntry: (FoodEntry) -> Unit,
    onOpenGoals: () -> Unit,
    viewModel: FoodDiaryViewModel = hiltViewModel(),
) {
    val state by viewModel.ui.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val context = LocalContext.current
    LaunchedEffect(Unit) {
        viewModel.copied.collect { n ->
            snackbar.showSnackbar(context.resources.getQuantityString(R.plurals.food_copied, n, n))
        }
    }
    val defaultMeal = remember { viewModel.defaultMeal }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.food_title)) },
                actions = {
                    IconButton(onClick = { state?.let { onScan(it.date, defaultMeal) } }) {
                        Icon(Icons.Outlined.QrCodeScanner, stringResource(R.string.food_scan))
                    }
                    IconButton(onClick = onOpenGoals) { Icon(Icons.Outlined.Flag, stringResource(R.string.goals_title)) }
                },
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { state?.let { onAdd(it.date, defaultMeal) } },
                icon = { Icon(Icons.Filled.Add, null) },
                text = { Text(stringResource(R.string.food_add)) },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        val ui = state ?: return@Scaffold
        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "date") {
                DateSwitcher(ui.date, ui.today, viewModel::previousDay, viewModel::nextDay, viewModel::goToToday)
            }
            item(key = "summary") { DaySummaryCard(ui.total, ui.goals) }
            Meal.entries.forEach { meal ->
                item(key = "meal-$meal") {
                    MealCard(
                        meal = meal,
                        entries = ui.entries[meal].orEmpty(),
                        total = ui.mealTotal(meal).kcal,
                        onAdd = { onAdd(ui.date, meal) },
                        onOpen = onOpenEntry,
                        onCopyPrevious = { viewModel.copyPreviousDay(meal) },
                    )
                }
            }
        }
    }
}

@Composable
private fun DateSwitcher(date: LocalDate, today: LocalDate, onPrev: () -> Unit, onNext: () -> Unit, onToday: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onPrev) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, stringResource(R.string.food_previous_day)) }
        val label = when (date) {
            today -> stringResource(R.string.food_today)
            today.minusDays(1) -> stringResource(R.string.food_yesterday)
            today.plusDays(1) -> stringResource(R.string.food_tomorrow)
            else -> date.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL)).replaceFirstChar { it.uppercase() }
        }
        Text(label, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
        if (date != today) IconButton(onClick = onToday) { Icon(Icons.Outlined.Today, stringResource(R.string.calendar_today)) }
        IconButton(onClick = onNext) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, stringResource(R.string.food_next_day)) }
    }
}

@Composable
private fun MealCard(
    meal: Meal,
    entries: List<FoodEntry>,
    total: Double,
    onAdd: () -> Unit,
    onOpen: (FoodEntry) -> Unit,
    onCopyPrevious: () -> Unit,
) {
    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
        Row(Modifier.padding(start = 16.dp, end = 4.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(mealLabel(meal), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                if (entries.isNotEmpty()) {
                    Text(kcalText(total), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            if (entries.isEmpty()) {
                IconButton(onClick = onCopyPrevious) {
                    Icon(Icons.Outlined.ContentCopy, stringResource(R.string.food_copy_previous, mealLabel(meal)))
                }
            }
            TextButton(onClick = onAdd) {
                Icon(Icons.Filled.Add, null)
                Text(stringResource(R.string.food_add_short))
            }
        }
        if (entries.isEmpty()) {
            Text(
                stringResource(R.string.food_meal_empty),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
            )
        } else {
            entries.forEachIndexed { i, entry ->
                if (i > 0) HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                ListItem(
                    headlineContent = { Text(entry.nameSnapshot) },
                    supportingContent = {
                        val parts = listOfNotNull(
                            entry.brandSnapshot,
                            entry.grams.takeIf { it > 0 }?.let { gramsText(it) } ?: stringResource(R.string.food_quick_add),
                            macrosLine(com.kalist.training.domain.Nutrition.of(entry)),
                        )
                        Text(parts.joinToString(" · "))
                    },
                    trailingContent = { Text(formatKcal(entry.kcal), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold) },
                    colors = ListItemDefaults.colors(containerColor = androidx.compose.ui.graphics.Color.Transparent),
                    modifier = Modifier.clickable { onOpen(entry) },
                )
            }
        }
    }
}
