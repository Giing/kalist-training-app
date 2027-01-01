package com.kalist.training.ui.food

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kalist.training.R
import com.kalist.training.data.db.FoodSource
import com.kalist.training.ui.components.BackButton
import com.kalist.training.ui.components.ConfirmDialog

/** [onSaved] gets the food id, or null after a delete. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FoodEditScreen(
    onBack: () -> Unit,
    onSaved: (Long?) -> Unit,
    viewModel: FoodEditViewModel = hiltViewModel(),
) {
    val form by viewModel.form.collectAsStateWithLifecycle()
    val source by viewModel.source.collectAsStateWithLifecycle()
    val showErrors by viewModel.showErrors.collectAsStateWithLifecycle()
    val saveError by viewModel.saveError.collectAsStateWithLifecycle()
    var confirmDelete by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { viewModel.saved.collect(onSaved) }
    val errors = if (showErrors) form.errors else emptySet()

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = { BackButton(onBack) },
                title = { Text(stringResource(if (viewModel.isNew) R.string.food_new else R.string.food_edit)) },
                actions = {
                    if (!viewModel.isNew) IconButton(onClick = { confirmDelete = true }) {
                        Icon(Icons.Outlined.Delete, stringResource(R.string.action_delete))
                    }
                },
            )
        },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (viewModel.incomplete) {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer)) {
                    Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.Info, null)
                        Text(stringResource(R.string.food_incomplete_hint), Modifier.padding(start = 12.dp), style = MaterialTheme.typography.bodyMedium)
                    }
                }
            } else if (source == FoodSource.OPEN_FOOD_FACTS) {
                Text(stringResource(R.string.food_source_off), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }

            OutlinedTextField(
                value = form.name,
                onValueChange = { v -> viewModel.update { it.copy(name = v) } },
                label = { Text(stringResource(R.string.food_name)) },
                isError = "name" in errors,
                supportingText = if ("name" in errors) ({ Text(stringResource(R.string.food_error_name)) }) else null,
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = form.brand,
                onValueChange = { v -> viewModel.update { it.copy(brand = v) } },
                label = { Text(stringResource(R.string.food_brand)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = form.barcode,
                onValueChange = { v -> viewModel.update { it.copy(barcode = v.filter(Char::isDigit).take(14)) } },
                label = { Text(stringResource(R.string.food_barcode_optional)) },
                isError = "barcode" in errors || saveError != null,
                supportingText = when {
                    saveError == FoodSaveError.BARCODE_TAKEN -> ({ Text(stringResource(R.string.food_error_barcode_taken)) })
                    "barcode" in errors -> ({ Text(stringResource(R.string.food_error_barcode)) })
                    else -> null
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth(),
            )

            Text(stringResource(R.string.food_per_100_title), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
            NumberField(
                stringResource(R.string.food_kcal), form.kcal, { v -> viewModel.update { it.copy(kcal = v) } },
                Modifier.fillMaxWidth(), isError = "kcal" in errors, suffix = stringResource(R.string.food_unit_kcal),
            )
            if (form.kcal.isBlank() && form.kcalValue != null) {
                Text(
                    stringResource(R.string.food_kcal_estimated, formatKcal(form.kcalValue!!)),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val g = stringResource(R.string.food_unit_g)
                NumberField(stringResource(R.string.food_protein), form.protein, { v -> viewModel.update { it.copy(protein = v) } }, Modifier.weight(1f), "protein" in errors || "macros" in errors, g)
                NumberField(stringResource(R.string.food_carbs), form.carbs, { v -> viewModel.update { it.copy(carbs = v) } }, Modifier.weight(1f), "carbs" in errors || "macros" in errors, g)
                NumberField(stringResource(R.string.food_fat), form.fat, { v -> viewModel.update { it.copy(fat = v) } }, Modifier.weight(1f), "fat" in errors || "macros" in errors, g)
            }
            if ("macros" in errors) Text(stringResource(R.string.food_error_macros), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            if ("kcal" in errors) Text(stringResource(R.string.food_error_kcal), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val g = stringResource(R.string.food_unit_g)
                NumberField(stringResource(R.string.food_fiber), form.fiber, { v -> viewModel.update { it.copy(fiber = v) } }, Modifier.weight(1f), "fiber" in errors, g)
                NumberField(stringResource(R.string.food_sugars), form.sugars, { v -> viewModel.update { it.copy(sugars = v) } }, Modifier.weight(1f), "sugars" in errors, g)
                NumberField(stringResource(R.string.food_salt), form.salt, { v -> viewModel.update { it.copy(salt = v) } }, Modifier.weight(1f), "salt" in errors, g)
            }

            Text(stringResource(R.string.food_serving_title), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NumberField(
                    stringResource(R.string.food_serving_grams), form.servingGrams, { v -> viewModel.update { it.copy(servingGrams = v) } },
                    Modifier.weight(1f), "serving" in errors, stringResource(R.string.food_unit_g),
                )
                OutlinedTextField(
                    value = form.servingLabel,
                    onValueChange = { v -> viewModel.update { it.copy(servingLabel = v) } },
                    label = { Text(stringResource(R.string.food_serving_label)) },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
            }

            Button(onClick = viewModel::save, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
                Text(stringResource(if (viewModel.logDate != null) R.string.food_save_and_log else R.string.action_save))
            }
        }
    }

    if (confirmDelete) {
        ConfirmDialog(
            title = stringResource(R.string.food_delete_title),
            text = stringResource(R.string.food_delete_body),
            confirmLabel = stringResource(R.string.action_delete),
            onConfirm = viewModel::delete,
            onDismiss = { confirmDelete = false },
        )
    }
}
