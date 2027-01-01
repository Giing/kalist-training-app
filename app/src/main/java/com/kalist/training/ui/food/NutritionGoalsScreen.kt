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
import androidx.compose.material3.AssistChip
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kalist.training.R
import com.kalist.training.ui.components.BackButton
import com.kalist.training.ui.components.NumberStepper
import kotlin.math.abs

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun NutritionGoalsScreen(onBack: () -> Unit, viewModel: NutritionGoalsViewModel = hiltViewModel()) {
    val state by viewModel.goals.collectAsStateWithLifecycle()
    Scaffold(
        topBar = { TopAppBar(navigationIcon = { BackButton(onBack) }, title = { Text(stringResource(R.string.goals_title)) }) },
    ) { padding ->
        val goals = state ?: return@Scaffold
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(stringResource(R.string.goals_intro), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            GoalRow(stringResource(R.string.food_kcal), null, goals.kcal, 0..10_000, 50, stringResource(R.string.food_unit_kcal)) { viewModel.set(goals.copy(kcal = it)) }
            GoalRow(stringResource(R.string.food_protein), MacroColors.protein, goals.protein, 0..1_000, 5, stringResource(R.string.food_unit_g)) { viewModel.set(goals.copy(protein = it)) }
            GoalRow(stringResource(R.string.food_carbs), MacroColors.carbs, goals.carbs, 0..1_500, 5, stringResource(R.string.food_unit_g)) { viewModel.set(goals.copy(carbs = it)) }
            GoalRow(stringResource(R.string.food_fat), MacroColors.fat, goals.fat, 0..1_000, 5, stringResource(R.string.food_unit_g)) { viewModel.set(goals.copy(fat = it)) }

            val diff = goals.macroKcal - goals.kcal
            Text(
                stringResource(R.string.goals_macro_kcal, goals.macroKcal),
                style = MaterialTheme.typography.bodyMedium,
                color = if (goals.kcal > 0 && abs(diff) > goals.kcal * 0.05) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Text(stringResource(R.string.goals_split_title), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
            Text(stringResource(R.string.goals_split_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MacroSplit.entries.forEach { split ->
                    AssistChip(
                        onClick = { viewModel.applySplit(split) },
                        label = { Text(stringResource(split.label(), split.protein, split.carbs, split.fat)) },
                    )
                }
            }
            Text(stringResource(R.string.goals_on_target_rule), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

private fun MacroSplit.label(): Int = when (this) {
    MacroSplit.BALANCED -> R.string.goals_split_balanced
    MacroSplit.HIGH_PROTEIN -> R.string.goals_split_high_protein
    MacroSplit.LOW_CARB -> R.string.goals_split_low_carb
}

@Composable
private fun GoalRow(label: String, color: Color?, value: Int, range: IntRange, step: Int, suffix: String, onChange: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
            if (color != null) Text("● ", color = color)
            Text(label, style = MaterialTheme.typography.bodyLarge)
        }
        NumberStepper(value = value, onValueChange = onChange, label = label, range = range, step = step, suffix = suffix, compact = true)
    }
}
