package com.kalist.training.ui.food

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kalist.training.R
import com.kalist.training.data.db.FoodSource
import com.kalist.training.data.db.Meal
import com.kalist.training.domain.Macros
import com.kalist.training.ui.components.BackButton
import com.kalist.training.ui.components.ConfirmDialog

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun FoodEntryScreen(
    onDone: () -> Unit,
    onEditFood: (Long) -> Unit,
    viewModel: FoodEntryViewModel = hiltViewModel(),
) {
    val state by viewModel.ui.collectAsStateWithLifecycle()
    var confirmDelete by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { viewModel.done.collect { onDone() } }

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = { BackButton(onDone) },
                title = { Text(stringResource(if (viewModel.isEdit) R.string.food_entry_edit else R.string.food_entry_add)) },
                actions = {
                    state?.food?.let { food ->
                        IconButton(onClick = viewModel::toggleFavorite) {
                            Icon(
                                if (food.favorite) Icons.Filled.Star else Icons.Outlined.StarOutline,
                                stringResource(if (food.favorite) R.string.food_unfavorite else R.string.food_favorite),
                                tint = if (food.favorite) MacroColors.carbs else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        IconButton(onClick = { onEditFood(food.id) }) { Icon(Icons.Outlined.Edit, stringResource(R.string.food_edit)) }
                    }
                    if (viewModel.isEdit) IconButton(onClick = { confirmDelete = true }) {
                        Icon(Icons.Outlined.Delete, stringResource(R.string.action_delete))
                    }
                },
            )
        },
    ) { padding ->
        val ui = state ?: return@Scaffold
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Column {
                Text(
                    ui.food?.name ?: ui.entry?.nameSnapshot.orEmpty(),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
                val brand = ui.food?.brand ?: ui.entry?.brandSnapshot
                if (brand != null) Text(brand, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                ui.food?.let { food ->
                    Text(
                        stringResource(R.string.food_per_100_full, formatKcal(food.kcal), macrosLine(Macros(food.kcal, food.protein, food.carbs, food.fat))),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (food.source == FoodSource.OPEN_FOOD_FACTS) {
                        Text(stringResource(R.string.food_source_off), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }

            if (!ui.isQuickAdd) QuantityInput(ui, viewModel)

            Text(stringResource(R.string.food_meal), style = MaterialTheme.typography.titleSmall)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Meal.entries.forEach { meal ->
                    FilterChip(selected = ui.meal == meal, onClick = { viewModel.setMeal(meal) }, label = { Text(mealLabel(meal)) })
                }
            }

            ResultCard(ui.macros)

            ui.food?.let { food ->
                val extras = listOfNotNull(
                    food.fiber?.let { stringResource(R.string.food_fiber) to it },
                    food.sugars?.let { stringResource(R.string.food_sugars) to it },
                    food.salt?.let { stringResource(R.string.food_salt) to it },
                )
                if (extras.isNotEmpty()) {
                    Text(
                        stringResource(R.string.food_per_100_label) + " · " + extras.joinToString(" · ") { (label, v) -> "$label ${formatGrams(v)} g" },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Button(onClick = viewModel::save, enabled = ui.canSave, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(if (viewModel.isEdit) R.string.action_save else R.string.food_add_to_diary))
            }
        }
    }

    if (confirmDelete) {
        ConfirmDialog(
            title = stringResource(R.string.food_entry_delete_title),
            text = stringResource(R.string.food_entry_delete_body),
            confirmLabel = stringResource(R.string.action_delete),
            onConfirm = viewModel::delete,
            onDismiss = { confirmDelete = false },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun QuantityInput(ui: FoodEntryUi, viewModel: FoodEntryViewModel) {
    val serving = ui.servingGrams
    if (serving != null) {
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            SegmentedButton(!ui.inServings, { viewModel.setUnitServings(false) }, SegmentedButtonDefaults.itemShape(0, 2)) {
                Text(stringResource(R.string.food_unit_grams))
            }
            SegmentedButton(ui.inServings, { viewModel.setUnitServings(true) }, SegmentedButtonDefaults.itemShape(1, 2)) {
                Text(stringResource(R.string.food_unit_servings))
            }
        }
    }
    val inServings = ui.inServings && serving != null
    val value = if (inServings) ui.grams / serving!! else ui.grams
    // Local text so typing "1." or an empty field is possible; resynced when the value changes elsewhere.
    var text by remember(inServings) { mutableStateOf(formatGrams(value)) }
    LaunchedEffect(value) {
        val parsed = text.replace(',', '.').toDoubleOrNull()
        if (parsed == null || Math.abs(parsed - value) > 0.001) text = formatGrams(value)
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        NumberField(
            label = stringResource(if (inServings) R.string.food_servings else R.string.food_quantity),
            value = text,
            onChange = { v ->
                text = v
                val parsed = v.replace(',', '.').toDoubleOrNull() ?: 0.0
                if (inServings) viewModel.setServings(parsed) else viewModel.setGrams(parsed)
            },
            suffix = if (inServings) null else stringResource(R.string.food_unit_g),
            modifier = Modifier.weight(1f),
        )
        if (inServings) {
            Text(gramsText(ui.grams), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
    if (inServings && ui.food?.servingLabel != null) {
        Text(stringResource(R.string.food_serving_is, ui.food.servingLabel), style = MaterialTheme.typography.bodySmall)
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        val presets = if (inServings) listOf(0.5, 1.0, 1.5, 2.0) else listOf(30.0, 50.0, 100.0, 150.0, 200.0, 250.0)
        presets.forEach { p ->
            SuggestionChip(
                onClick = { if (inServings) viewModel.setServings(p) else viewModel.setGrams(p) },
                label = { Text(if (inServings) "× ${formatGrams(p)}" else "${formatGrams(p)} g") },
            )
        }
    }
}

@Composable
private fun ResultCard(m: Macros) {
    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(kcalText(m.kcal), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
            }
            Column(horizontalAlignment = Alignment.End) {
                MacroValue(stringResource(R.string.food_protein), m.protein, MacroColors.protein)
                MacroValue(stringResource(R.string.food_carbs), m.carbs, MacroColors.carbs)
                MacroValue(stringResource(R.string.food_fat), m.fat, MacroColors.fat)
            }
        }
    }
}

@Composable
private fun MacroValue(label: String, grams: Double, color: androidx.compose.ui.graphics.Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("● ", color = color)
        Text("$label ", style = MaterialTheme.typography.bodyMedium)
        Text(gramsText(Math.round(grams * 10) / 10.0), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
    }
}
