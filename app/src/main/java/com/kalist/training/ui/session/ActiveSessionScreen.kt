package com.kalist.training.ui.session

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.outlined.TipsAndUpdates
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kalist.training.R
import com.kalist.training.data.db.LoadType
import com.kalist.training.data.db.SessionStructure
import com.kalist.training.data.db.TargetType
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.automirrored.outlined.TrendingDown
import androidx.compose.material3.InputChip
import com.kalist.training.ui.components.WeightStepper
import com.kalist.training.ui.components.formatKgNumber
import com.kalist.training.ui.components.formatLoad
import com.kalist.training.ui.components.formatSetValue
import com.kalist.training.ui.components.formatSetsWithWeights
import com.kalist.training.ui.components.NumberStepper
import com.kalist.training.ui.components.RpePicker
import com.kalist.training.ui.components.formatDuration
import com.kalist.training.ui.components.formatGoal
import com.kalist.training.ui.components.formatSets
import com.kalist.training.ui.components.formatValue
import com.kalist.training.ui.theme.BigNumber
import com.kalist.training.ui.theme.HugeNumber
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ActiveSessionScreen(
    onFinished: (Long) -> Unit,
    onLeave: () -> Unit,
    viewModel: ActiveSessionViewModel = hiltViewModel(),
) {
    val state by viewModel.ui.collectAsStateWithLifecycle()
    var leaveDialog by rememberSaveable { mutableStateOf(false) }
    var finishDialog by rememberSaveable { mutableStateOf(false) }

    // The screen stays on for the whole session.
    val view = LocalView.current
    DisposableEffect(view) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }

    LaunchedEffect(Unit) {
        viewModel.events.collect { event ->
            when (event) {
                ActiveSessionEvent.AskFinish -> finishDialog = true
                ActiveSessionEvent.Finished -> onFinished(viewModel.sessionId)
                ActiveSessionEvent.Abandoned -> onLeave()
            }
        }
    }

    BackHandler { leaveDialog = true }

    val ui = state
    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = { leaveDialog = true }) { Icon(Icons.Filled.Close, stringResource(R.string.session_leave)) }
                },
                title = {
                    Column {
                        Text(ui?.data?.session?.templateNameSnapshot.orEmpty(), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        ui?.step?.let {
                            Text(
                                progressLabel(ui, it.round, it.block),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                },
                actions = { TextButton(onClick = viewModel::requestFinish) { Text(stringResource(R.string.session_finish)) } },
            )
        },
    ) { padding ->
        if (ui == null) return@Scaffold
        Box(Modifier.fillMaxSize().padding(padding)) {
            when {
                ui.isAmrap && !ui.amrapStarted -> AmrapStartPanel(ui, onStart = viewModel::startAmrap)
                ui.timeUp -> TimeUpPanel(ui, viewModel)
                else -> SessionContent(ui, viewModel)
            }
            AnimatedVisibility(visible = ui.restRemaining != null, enter = fadeIn(), exit = fadeOut()) {
                RestOverlay(ui, onSkip = viewModel::skipRest, onAdd = { viewModel.addRest(15) })
            }
        }
    }

    if (leaveDialog) {
        AlertDialog(
            onDismissRequest = { leaveDialog = false },
            title = { Text(stringResource(R.string.session_leave_title)) },
            text = { Text(stringResource(R.string.session_leave_body)) },
            confirmButton = {
                TextButton(onClick = { leaveDialog = false; onLeave() }) { Text(stringResource(R.string.session_resume_later)) }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = { leaveDialog = false; viewModel.abandon() }) {
                        Text(stringResource(R.string.session_abandon), color = MaterialTheme.colorScheme.error)
                    }
                    TextButton(onClick = { leaveDialog = false }) { Text(stringResource(R.string.action_cancel)) }
                }
            },
        )
    }

    if (finishDialog && ui != null) {
        FinishDialog(
            remaining = ui.remainingSteps,
            amrapScore = if (ui.isAmrap) pluralStringResource(R.plurals.amrap_score, ui.amrapScore.rounds, ui.amrapScore.rounds, ui.amrapScore.extraReps) else null,
            onConfirm = { rpe, notes -> finishDialog = false; viewModel.finish(rpe, notes) },
            onDismiss = { finishDialog = false },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SessionContent(ui: ActiveSessionUi, viewModel: ActiveSessionViewModel) {
    val current = ui.current ?: return
    val step = ui.step ?: return
    val type = current.exercise.targetType
    val se = current.sessionExercise
    val ref = ui.reference

    Column(
        Modifier
            .fillMaxSize()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Exercise header
        Text(
            current.exercise.name,
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.semantics { heading() },
        )
        se.noteSnapshot?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }

        // Variant, prefilled with the one used last time
        key(se.id) {
            var variant by rememberSaveable { mutableStateOf(se.variant.orEmpty()) }
            OutlinedTextField(
                value = variant,
                onValueChange = { variant = it; viewModel.setVariant(se.id, it) },
                label = { Text(stringResource(R.string.session_variant)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
        }

        if (ui.isAmrap) AmrapClock(ui)
        if (ui.data.session.deload) {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)) {
                Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Icon(Icons.AutoMirrored.Outlined.TrendingDown, null, tint = MaterialTheme.colorScheme.onSecondaryContainer)
                    Text(stringResource(R.string.deload_session_hint), color = MaterialTheme.colorScheme.onSecondaryContainer)
                }
            }
        }

        // Previous / Goal / Best
        val loadType = current.exercise.loadType
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ReferenceCard(
                stringResource(R.string.session_previous),
                if (ui.isAmrap) formatSets(ref?.previousValues.orEmpty(), type)
                else formatSetsWithWeights(ref?.previousValues.orEmpty(), ref?.previousWeights.orEmpty(), type, loadType),
                ref?.previousVariant,
                Modifier.weight(1f),
            )
            ReferenceCard(
                stringResource(R.string.session_goal),
                if (ui.isAmrap) stringResource(R.string.template_per_round_value, se.targetMinSnapshot)
                else formatGoal(
                    se.targetSetsSnapshot, se.targetMinSnapshot, se.targetMaxSnapshot, type, current.exercise.perSide,
                    se.lastSetAmrapSnapshot, se.targetWeightSnapshot, loadType,
                ),
                null,
                Modifier.weight(1f),
            )
            val best = ref?.best
            ReferenceCard(
                stringResource(R.string.session_best),
                best?.let { formatSetValue(it.value, if (loadType == LoadType.EXTERNAL) it.weight else null, type, loadType) } ?: "—",
                listOfNotNull(
                    best?.date?.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.SHORT)),
                    ref?.maxWeight?.takeIf { loadType == LoadType.BODYWEIGHT }?.let { stringResource(R.string.session_max_extra, formatLoad(it, loadType)) },
                ).joinToString(" · ").ifBlank { null },
                Modifier.weight(1f),
            )
        }

        if (ui.suggestHarder) {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer)) {
                Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Icon(Icons.Outlined.TipsAndUpdates, null, tint = MaterialTheme.colorScheme.onTertiaryContainer)
                    Text(
                        stringResource(R.string.session_try_harder, current.exercise.harderVariant.orEmpty()),
                        color = MaterialTheme.colorScheme.onTertiaryContainer,
                    )
                }
            }
        }

        HorizontalDivider()

        // Current set input
        Text(
            (if (ui.isAmrap) stringResource(R.string.session_amrap_round, step.round)
            else stringResource(R.string.session_set_of, step.round, se.targetSetsSnapshot)) +
                if (current.exercise.perSide) " " + stringResource(R.string.per_side_suffix) else "",
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.align(Alignment.CenterHorizontally),
        )
        if (ui.isMaxRepsSet) {
            Surface(
                color = MaterialTheme.colorScheme.tertiaryContainer,
                shape = MaterialTheme.shapes.small,
                modifier = Modifier.align(Alignment.CenterHorizontally),
            ) {
                Text(
                    stringResource(R.string.session_max_reps_set),
                    Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                )
            }
        }
        if (type == TargetType.TIME) {
            TimeInput(ui, viewModel)
        } else {
            NumberStepper(
                value = ui.input,
                onValueChange = viewModel::setInput,
                label = stringResource(R.string.session_reps),
                range = 0..999,
                modifier = Modifier.align(Alignment.CenterHorizontally),
            )
        }
        WeightInput(ui, viewModel, Modifier.align(Alignment.CenterHorizontally))

        Button(
            onClick = viewModel::logCurrent,
            modifier = Modifier.fillMaxWidth().height(72.dp),
            enabled = ui.stopwatch == null,
        ) {
            Icon(Icons.Filled.Check, null, Modifier.size(32.dp))
            Spacer(Modifier.width(12.dp))
            Text(stringResource(if (ui.isAmrap) R.string.session_log_amrap else R.string.session_log_set), fontSize = 22.sp)
        }
        if (!ui.isAmrap) WarmupRow(ui, viewModel)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            OutlinedButton(onClick = viewModel::previousStep, enabled = ui.cursor > 0, modifier = Modifier.height(48.dp)) {
                Icon(Icons.AutoMirrored.Filled.Undo, null)
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.session_back_step))
            }
            if (!ui.isAmrap) OutlinedButton(onClick = viewModel::skipSet, modifier = Modifier.height(48.dp)) {
                Icon(Icons.Filled.SkipNext, null)
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.session_skip_set))
            }
            OutlinedButton(onClick = viewModel::skipExercise, modifier = Modifier.height(48.dp)) {
                Text(stringResource(R.string.session_skip_exercise))
            }
        }

        HorizontalDivider()
        Text(stringResource(R.string.session_all_exercises), style = MaterialTheme.typography.titleSmall)
        ui.exercises.forEachIndexed { index, e ->
            ExerciseProgressRow(ui, index, isCurrent = index == step.exerciseIndex, onClick = { viewModel.jumpTo(index) })
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun TimeInput(ui: ActiveSessionUi, viewModel: ActiveSessionViewModel) {
    val seconds = ui.stopwatchSeconds
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (seconds != null) {
            val text = if (seconds < 0) "${-seconds}" else formatDuration(seconds.toInt())
            Text(
                text,
                style = HugeNumber,
                color = if (seconds < 0) MaterialTheme.colorScheme.tertiary
                else if (seconds >= ui.input) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
            Text(stringResource(R.string.session_target_time, formatDuration(ui.input)), style = MaterialTheme.typography.bodyLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedButton(onClick = viewModel::cancelStopwatch, modifier = Modifier.height(56.dp)) { Text(stringResource(R.string.action_cancel)) }
                Button(onClick = viewModel::stopStopwatch, modifier = Modifier.height(56.dp)) {
                    Icon(Icons.Filled.Stop, null)
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.session_stop_timer))
                }
            }
        } else {
            NumberStepper(
                value = ui.input,
                onValueChange = viewModel::setInput,
                label = stringResource(R.string.session_seconds),
                range = 0..3600,
                step = 5,
                suffix = stringResource(R.string.unit_seconds_short),
                valueStyle = BigNumber,
            )
            Button(onClick = viewModel::startStopwatch, modifier = Modifier.height(56.dp)) {
                Icon(Icons.Filled.PlayArrow, null)
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.session_start_timer))
            }
        }
    }
}

@Composable
private fun ReferenceCard(title: String, value: String, detail: String?, modifier: Modifier = Modifier) {
    Card(modifier, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)) {
        Column(Modifier.padding(10.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title.uppercase(), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
            Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            detail?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis) }
        }
    }
}

@Composable
private fun ExerciseProgressRow(ui: ActiveSessionUi, index: Int, isCurrent: Boolean, onClick: () -> Unit) {
    val e = ui.exercises[index]
    val sets = e.sessionExercise.targetSetsSnapshot
    val logged = if (ui.isAmrap) e.sortedLogs.map { it.value } else (1..sets).map { ui.loggedValue(index, it) }
    val done = !ui.isAmrap && logged.all { it != null }
    val supersetNext = ui.structure == SessionStructure.SETS && e.sessionExercise.supersetWithNextSnapshot && index < ui.exercises.lastIndex
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .background(if (isCurrent) MaterialTheme.colorScheme.primaryContainer else Color.Transparent, MaterialTheme.shapes.small)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            Modifier.size(28.dp).background(
                when {
                    done -> MaterialTheme.colorScheme.primary
                    e.sessionExercise.skipped -> MaterialTheme.colorScheme.outlineVariant
                    else -> MaterialTheme.colorScheme.surfaceContainerHighest
                },
                CircleShape,
            ),
            contentAlignment = Alignment.Center,
        ) {
            if (done) Icon(Icons.Filled.Check, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onPrimary)
            else Text("${index + 1}", style = MaterialTheme.typography.labelMedium)
        }
        Column(Modifier.weight(1f)) {
            Text(e.exercise.name, style = MaterialTheme.typography.bodyLarge, fontWeight = if (isCurrent) FontWeight.Bold else null)
            if (supersetNext) Text(stringResource(R.string.template_superset_short), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
            if (e.sessionExercise.skipped) Text(stringResource(R.string.session_skipped), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Text(
            if (ui.isAmrap) "×${logged.size}" else logged.joinToString(" · ") { it?.toString() ?: "–" },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun RestOverlay(ui: ActiveSessionUi, onSkip: () -> Unit, onAdd: () -> Unit) {
    val remaining = ui.restRemaining ?: 0
    val next = ui.current
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface.copy(alpha = 0.97f)) {
        Column(
            Modifier.fillMaxSize().padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        ) {
            Text(stringResource(R.string.session_rest), style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.primary)
            val label = stringResource(R.string.cd_rest_remaining, formatDuration(remaining.toInt()))
            Text(
                formatDuration(remaining.toInt()).removeSuffix(" s"),
                style = HugeNumber.copy(fontSize = 120.sp, lineHeight = 124.sp),
                textAlign = TextAlign.Center,
                modifier = Modifier.semantics { contentDescription = label },
            )
            ui.step?.let {
                Text(progressLabel(ui, it.round, it.block), style = MaterialTheme.typography.titleMedium)
            }
            next?.let { n ->
                Text(stringResource(R.string.session_next, n.exercise.name), style = MaterialTheme.typography.titleMedium)
                ui.step?.let { Text(stringResource(R.string.session_set_of, it.round, n.sessionExercise.targetSetsSnapshot), style = MaterialTheme.typography.bodyLarge) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                OutlinedButton(onClick = onAdd, modifier = Modifier.height(64.dp)) { Text(stringResource(R.string.session_add_15s), fontSize = 18.sp) }
                Button(onClick = onSkip, modifier = Modifier.height(64.dp)) { Text(stringResource(R.string.session_skip_rest), fontSize = 18.sp) }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FinishDialog(remaining: Int, amrapScore: String?, onConfirm: (Int?, String?) -> Unit, onDismiss: () -> Unit) {
    var rpe by rememberSaveable { mutableStateOf<Int?>(null) }
    var notes by rememberSaveable { mutableStateOf("") }
    var showNotes by rememberSaveable { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.session_finish_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                amrapScore?.let { Text(it, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold) }
                if (remaining > 0) {
                    Text(pluralStringResource(R.plurals.session_sets_remaining, remaining, remaining), color = MaterialTheme.colorScheme.tertiary)
                }
                Text(stringResource(R.string.session_rpe_question), style = MaterialTheme.typography.bodyMedium)
                RpePicker(rpe, { rpe = it })
                if (showNotes) {
                    OutlinedTextField(
                        value = notes,
                        onValueChange = { notes = it },
                        label = { Text(stringResource(R.string.session_notes)) },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth(),
                    )
                } else {
                    TextButton(onClick = { showNotes = true }) { Text(stringResource(R.string.session_add_note)) }
                }
            }
        },
        confirmButton = { Button(onClick = { onConfirm(rpe, notes) }) { Text(stringResource(R.string.session_finish)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.session_continue)) } },
    )
}

/** "Tour 2/3" (circuit), "Exercice 2/5 · superset" (sets), "Tour 4" (AMRAP). */
@Composable
private fun progressLabel(ui: ActiveSessionUi, round: Int, block: Int): String = when (ui.structure) {
    SessionStructure.CIRCUIT -> stringResource(R.string.session_round_of, round, ui.totalRounds)
    SessionStructure.AMRAP -> stringResource(R.string.session_amrap_round, round)
    SessionStructure.SETS -> {
        val blocks = ui.blocks
        stringResource(R.string.session_block_of, block + 1, blocks.size) +
            if ((blocks.getOrNull(block)?.size ?: 1) > 1) " · " + stringResource(R.string.template_superset_short) else ""
    }
}

@Composable
private fun WeightInput(ui: ActiveSessionUi, viewModel: ActiveSessionViewModel, modifier: Modifier = Modifier) {
    val current = ui.current ?: return
    val bodyweight = current.exercise.loadType == LoadType.BODYWEIGHT
    val seId = current.sessionExercise.id
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (ui.showWeight) {
            val label = stringResource(if (bodyweight) R.string.session_extra_weight else R.string.session_weight)
            Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            WeightStepper(ui.weight, viewModel::setWeight, label, ui.settings.weightStep, prefix = if (bodyweight) "+" else "")
            ui.plates?.let { PlatesText(it, ui.settings.barWeight) }
            if (current.exercise.equipment == com.kalist.training.data.db.Equipment.BARBELL && ui.plates == null && ui.weight > 0) {
                Text(stringResource(R.string.plates_below_bar, formatKgNumber(ui.settings.barWeight)), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            }
            if (bodyweight) TextButton(onClick = { viewModel.setExtraWeight(seId, false) }) { Text(stringResource(R.string.session_remove_extra_weight)) }
        } else if (bodyweight) {
            TextButton(onClick = { viewModel.setExtraWeight(seId, true) }) { Text(stringResource(R.string.session_add_extra_weight)) }
        }
    }
}

@Composable
private fun PlatesText(result: com.kalist.training.domain.Plates.Result, bar: Double) {
    val text = if (result.perSide.isEmpty()) stringResource(R.string.plates_bar_only, formatKgNumber(bar))
    else stringResource(R.string.plates_per_side, result.perSide.joinToString(" + ") { formatKgNumber(it) })
    val extra = if (result.remainderPerSide > 0.0001) " " + stringResource(R.string.plates_remainder, formatKgNumber(result.remainderPerSide)) else ""
    Text(text + extra, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WarmupRow(ui: ActiveSessionUi, viewModel: ActiveSessionViewModel) {
    val current = ui.current ?: return
    val type = current.exercise.targetType
    val loadType = current.exercise.loadType
    FlowRow(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        OutlinedButton(onClick = viewModel::logWarmup, modifier = Modifier.height(48.dp)) { Text(stringResource(R.string.session_log_warmup)) }
        current.warmupLogs.forEach { log ->
            val text = formatSetValue(log.value, log.weight, type, loadType)
            InputChip(
                selected = false,
                onClick = { viewModel.removeWarmup(current.sessionExercise.id, log.setIndex) },
                label = { Text(text) },
                trailingIcon = { Icon(Icons.Filled.Close, stringResource(R.string.cd_remove_warmup, text), Modifier.size(18.dp)) },
                modifier = Modifier.height(48.dp),
            )
        }
    }
}

@Composable
private fun AmrapClock(ui: ActiveSessionUi) {
    val remaining = ui.amrapRemaining ?: return
    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
        Row(Modifier.padding(16.dp).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.Timer, null, tint = MaterialTheme.colorScheme.onPrimaryContainer)
            val label = stringResource(R.string.cd_amrap_remaining, formatClock(remaining))
            Text(
                formatClock(remaining),
                style = BigNumber,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.padding(start = 12.dp).weight(1f).semantics { contentDescription = label },
            )
            Text(
                pluralStringResource(R.plurals.amrap_score, ui.amrapScore.rounds, ui.amrapScore.rounds, ui.amrapScore.extraReps),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
            )
        }
    }
}

private fun formatClock(seconds: Long): String = "%d:%02d".format(seconds / 60, seconds % 60)

@Composable
private fun AmrapStartPanel(ui: ActiveSessionUi, onStart: () -> Unit) {
    val seconds = ui.data.session.amrapSecondsSnapshot.toLong()
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(stringResource(R.string.amrap_title), style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.primary)
        Text(formatClock(seconds), style = HugeNumber)
        Text(stringResource(R.string.amrap_explain), style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ui.exercises.forEach { e ->
                    Row {
                        Text(e.exercise.name, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                        Text(
                            formatValue(e.sessionExercise.targetMinSnapshot, e.exercise.targetType) +
                                if (e.exercise.perSide) " " + stringResource(R.string.per_side_suffix) else "",
                            style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
        }
        Button(onClick = onStart, modifier = Modifier.fillMaxWidth().height(72.dp)) {
            Icon(Icons.Filled.PlayArrow, null, Modifier.size(32.dp))
            Spacer(Modifier.width(12.dp))
            Text(stringResource(R.string.amrap_start), fontSize = 22.sp)
        }
    }
}

@Composable
private fun TimeUpPanel(ui: ActiveSessionUi, viewModel: ActiveSessionViewModel) {
    val current = ui.current
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
    ) {
        Text(stringResource(R.string.amrap_time_up), style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
        Text(pluralStringResource(R.plurals.amrap_score, ui.amrapScore.rounds, ui.amrapScore.rounds, ui.amrapScore.extraReps), style = MaterialTheme.typography.titleLarge)
        if (current != null && current.exercise.targetType == TargetType.REPS) {
            Text(stringResource(R.string.amrap_partial_question, current.exercise.name), style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
            NumberStepper(ui.partialReps, viewModel::setPartialReps, stringResource(R.string.session_reps), range = 0..999)
        }
        Button(onClick = viewModel::saveAmrapAndFinish, modifier = Modifier.fillMaxWidth().height(64.dp)) {
            Text(stringResource(R.string.amrap_save_finish), fontSize = 18.sp)
        }
    }
}
