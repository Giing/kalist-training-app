package com.kalist.training.ui.food

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.QrCodeScanner
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kalist.training.R
import com.kalist.training.data.db.Food
import com.kalist.training.data.food.RemoteFood
import com.kalist.training.domain.Macros
import com.kalist.training.ui.components.BackButton

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FoodAddScreen(
    onBack: () -> Unit,
    onNav: (FoodNav) -> Unit,
    onScan: () -> Unit,
    viewModel: FoodAddViewModel = hiltViewModel(),
) {
    val query by viewModel.query.collectAsStateWithLifecycle()
    val local by viewModel.local.collectAsStateWithLifecycle()
    val remote by viewModel.remote.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val context = LocalContext.current
    val focus = LocalFocusManager.current
    var quickAdd by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(Unit) { viewModel.nav.collect(onNav) }
    LaunchedEffect(Unit) { viewModel.messages.collect { snackbar.showSnackbar(context.getString(it.text())) } }

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = { BackButton(onBack) },
                title = { Text(stringResource(R.string.food_add_to, mealLabel(viewModel.meal))) },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item(key = "search") {
                OutlinedTextField(
                    value = query,
                    onValueChange = viewModel::setQuery,
                    label = { Text(stringResource(R.string.food_search_hint)) },
                    leadingIcon = { Icon(Icons.Filled.Search, null) },
                    trailingIcon = {
                        if (query.isNotEmpty()) IconButton(onClick = { viewModel.setQuery("") }) {
                            Icon(Icons.Filled.Close, stringResource(R.string.food_clear_search))
                        }
                    },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { focus.clearFocus(); viewModel.searchOnline() }),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            item(key = "actions") {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ActionButton(Icons.Outlined.QrCodeScanner, stringResource(R.string.food_scan_short), onScan, Modifier.weight(1f))
                    ActionButton(Icons.Outlined.EditNote, stringResource(R.string.food_create_short), { onNav(FoodNav.CreateFood(null)) }, Modifier.weight(1f))
                    ActionButton(Icons.Outlined.Bolt, stringResource(R.string.food_quick_short), { quickAdd = !quickAdd }, Modifier.weight(1f))
                }
            }
            if (quickAdd) item(key = "quick") {
                val fallback = stringResource(R.string.food_quick_add)
                QuickAddCard { name, macros -> viewModel.quickAdd(name, macros, fallback) }
            }

            item(key = "local-title") {
                SectionLabel(stringResource(if (query.isBlank()) R.string.food_recent else R.string.food_my_foods))
            }
            if (local.isEmpty()) item(key = "local-empty") {
                Text(
                    stringResource(if (query.isBlank()) R.string.food_recent_empty else R.string.food_no_local_match),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            items(local, key = { "local-${it.id}" }) { food -> LocalFoodRow(food) { onNav(FoodNav.LogFood(food.id)) } }

            item(key = "remote-title") { SectionLabel(stringResource(R.string.food_off_title)) }
            item(key = "remote-state") {
                when (val r = remote) {
                    RemoteState.Idle -> OutlinedButton(
                        onClick = { focus.clearFocus(); viewModel.searchOnline() },
                        enabled = query.isNotBlank(),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icon(Icons.Outlined.Public, null)
                        Spacer(Modifier.width(6.dp))
                        Text(
                            if (query.isBlank()) stringResource(R.string.food_off_type_first) else stringResource(R.string.food_off_search, query.trim()),
                            maxLines = 1,
                        )
                    }
                    RemoteState.Loading -> Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                    RemoteState.Offline -> Problem(stringResource(R.string.food_offline), onRetry = viewModel::searchOnline)
                    RemoteState.Failed -> Problem(stringResource(R.string.food_failed), onRetry = viewModel::searchOnline)
                    is RemoteState.Results -> if (r.foods.isEmpty()) {
                        Text(stringResource(R.string.food_off_none, r.query), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            (remote as? RemoteState.Results)?.let { r ->
                items(r.foods, key = { "remote-${it.barcode}" }) { food -> RemoteFoodRow(food) { viewModel.pickRemote(food) } }
            }
            item(key = "attribution") {
                Text(
                    stringResource(R.string.food_off_attribution),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
        }
    }
}

fun FoodMessage.text(): Int = when (this) {
    FoodMessage.OFFLINE -> R.string.food_offline
    FoodMessage.FAILED -> R.string.food_failed
    FoodMessage.NOT_FOUND -> R.string.food_barcode_not_found
    FoodMessage.INVALID_BARCODE -> R.string.food_barcode_invalid
    FoodMessage.QUICK_ADDED -> R.string.food_quick_added
}

/** Icon above its label, so labels fit on narrow phones in any language. */
@Composable
private fun ActionButton(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit, modifier: Modifier) {
    FilledTonalButton(
        onClick = onClick,
        modifier = modifier,
        shape = MaterialTheme.shapes.large,
        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 10.dp),
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(icon, null)
            Text(label, style = MaterialTheme.typography.labelLarge, maxLines = 1)
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(text, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 12.dp))
}

@Composable
private fun Problem(text: String, onRetry: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Outlined.CloudOff, null, tint = MaterialTheme.colorScheme.error)
        Text(text, Modifier.weight(1f).padding(horizontal = 8.dp), style = MaterialTheme.typography.bodyMedium)
        OutlinedButton(onClick = onRetry) { Text(stringResource(R.string.food_retry)) }
    }
}

@Composable
private fun LocalFoodRow(food: Food, onClick: () -> Unit) {
    ListItem(
        headlineContent = { Text(food.name, fontWeight = FontWeight.Medium) },
        supportingContent = {
            Text(listOfNotNull(food.brand, stringResource(R.string.food_per_100, formatKcal(food.kcal))).joinToString(" · "))
        },
        leadingContent = if (food.favorite) ({ Icon(Icons.Filled.Star, stringResource(R.string.food_favorite), tint = MacroColors.carbs) }) else null,
        trailingContent = { Text(macrosShort(food.protein, food.carbs, food.fat), style = MaterialTheme.typography.labelSmall) },
        modifier = Modifier.clickable(onClick = onClick),
    )
}

@Composable
private fun RemoteFoodRow(food: RemoteFood, onClick: () -> Unit) {
    ListItem(
        headlineContent = { Text(food.name, fontWeight = FontWeight.Medium) },
        supportingContent = {
            val kcal = food.kcal?.let { stringResource(R.string.food_per_100, formatKcal(it)) } ?: stringResource(R.string.food_incomplete_short)
            Text(listOfNotNull(food.brand, kcal).joinToString(" · "))
        },
        trailingContent = if (food.complete) ({ Text(macrosShort(food.protein!!, food.carbs!!, food.fat!!), style = MaterialTheme.typography.labelSmall) }) else null,
        modifier = Modifier.clickable(onClick = onClick),
    )
}

@Composable
private fun macrosShort(p: Double, c: Double, f: Double): String =
    stringResource(R.string.food_macros_short, formatGrams(p), formatGrams(c), formatGrams(f))

@Composable
private fun QuickAddCard(onAdd: (String, Macros) -> Unit) {
    var name by rememberSaveable { mutableStateOf("") }
    var kcal by rememberSaveable { mutableStateOf("") }
    var protein by rememberSaveable { mutableStateOf("") }
    var carbs by rememberSaveable { mutableStateOf("") }
    var fat by rememberSaveable { mutableStateOf("") }
    fun num(s: String) = s.replace(',', '.').toDoubleOrNull()
    val kcalValue = num(kcal)
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.food_quick_add), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(R.string.food_quick_add_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            OutlinedTextField(name, { name = it }, label = { Text(stringResource(R.string.food_quick_name)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
            NumberField(stringResource(R.string.food_kcal), kcal, { kcal = it }, Modifier.fillMaxWidth())
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NumberField(stringResource(R.string.food_protein_g), protein, { protein = it }, Modifier.weight(1f))
                NumberField(stringResource(R.string.food_carbs_g), carbs, { carbs = it }, Modifier.weight(1f))
                NumberField(stringResource(R.string.food_fat_g), fat, { fat = it }, Modifier.weight(1f))
            }
            Button(
                onClick = { onAdd(name, Macros(kcalValue ?: 0.0, num(protein) ?: 0.0, num(carbs) ?: 0.0, num(fat) ?: 0.0)) },
                enabled = kcalValue != null && kcalValue >= 0,
                modifier = Modifier.align(Alignment.End),
            ) { Text(stringResource(R.string.food_add)) }
        }
    }
}

@Composable
fun NumberField(label: String, value: String, onChange: (String) -> Unit, modifier: Modifier = Modifier, isError: Boolean = false, suffix: String? = null) {
    OutlinedTextField(
        value = value,
        onValueChange = { v -> onChange(v.filter { it.isDigit() || it == '.' || it == ',' }.take(8)) },
        label = { Text(label, maxLines = 1) },
        singleLine = true,
        isError = isError,
        suffix = suffix?.let { { Text(it) } },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Next),
        modifier = modifier,
    )
}
