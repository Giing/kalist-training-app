package com.kalist.training.ui.volume

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kalist.training.R
import com.kalist.training.data.db.TrainingKind
import com.kalist.training.domain.GroupVolume
import com.kalist.training.ui.components.BackButton
import com.kalist.training.ui.components.formatKgNumber
import com.kalist.training.ui.components.kindLabel
import com.kalist.training.ui.components.muscleGroupLabel
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VolumeScreen(onBack: () -> Unit, viewModel: VolumeViewModel = hiltViewModel()) {
    val state by viewModel.ui.collectAsStateWithLifecycle()
    Scaffold(
        topBar = {
            TopAppBar(navigationIcon = { BackButton(onBack) }, title = { Text(stringResource(R.string.volume_title)) })
        },
    ) { padding ->
        val ui = state ?: return@Scaffold
        val v = ui.volume
        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = viewModel::previousWeek) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, stringResource(R.string.volume_previous_week)) }
                    val fmt = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)
                    Text(
                        if (ui.isCurrentWeek) stringResource(R.string.volume_this_week)
                        else stringResource(R.string.volume_week_of, ui.weekStart.format(fmt)),
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(onClick = viewModel::nextWeek, enabled = !ui.isCurrentWeek) {
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, stringResource(R.string.volume_next_week))
                    }
                }
            }
            item {
                Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)) {
                    Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        TrainingKind.entries.forEach { kind ->
                            val sessions = v.sessionsByKind[kind] ?: 0
                            Column(Modifier.weight(1f)) {
                                Text(kindLabel(kind), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(pluralStringResource(R.plurals.volume_sessions, sessions, sessions), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                val sets = v.setsByKind[kind] ?: 0
                                Text(pluralStringResource(R.plurals.volume_sets, sets, sets), style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                    if (v.totalTonnage > 0) {
                        Text(
                            stringResource(R.string.volume_tonnage, formatKgNumber(v.totalTonnage)),
                            Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
            }
            item { Text(stringResource(R.string.volume_by_group), style = MaterialTheme.typography.titleMedium) }
            if (v.groups.isEmpty()) {
                item { Text(stringResource(R.string.volume_empty), color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
            val maxSets = v.groups.maxOfOrNull { it.sets } ?: 1
            items(v.groups, key = { it.group.name }) { g ->
                GroupRow(g, maxSets, ui.previous.groups.firstOrNull { it.group == g.group }?.sets ?: 0)
            }
            item {
                Text(stringResource(R.string.volume_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun GroupRow(g: GroupVolume, maxSets: Int, previousSets: Int) {
    val name = muscleGroupLabel(g.group)
    val setsText = pluralStringResource(R.plurals.volume_sets, g.sets, g.sets)
    val delta = g.sets - previousSets
    val description = "$name, $setsText"
    Column(Modifier.fillMaxWidth().semantics(mergeDescendants = true) { contentDescription = description }, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(name, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
            Text(setsText, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Bold)
            if (delta != 0) Text(
                (if (delta > 0) " +" else " ") + delta,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Box(Modifier.fillMaxWidth().height(10.dp).background(MaterialTheme.colorScheme.surfaceContainerHighest, MaterialTheme.shapes.small)) {
            Box(
                Modifier.fillMaxHeight().fillMaxWidth(g.sets.toFloat() / maxSets.coerceAtLeast(1))
                    .background(MaterialTheme.colorScheme.primary, MaterialTheme.shapes.small)
            )
        }
        val details = buildList {
            if (g.reps > 0) add(stringResource(R.string.volume_reps, g.reps))
            if (g.tonnage > 0) add(stringResource(R.string.volume_tonnage, formatKgNumber(g.tonnage)))
        }
        if (details.isNotEmpty()) Text(details.joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
