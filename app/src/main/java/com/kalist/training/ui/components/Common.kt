package com.kalist.training.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.Chair
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.HorizontalRule
import androidx.compose.material.icons.outlined.Gesture
import androidx.compose.material.icons.outlined.TableRestaurant
import androidx.compose.material.icons.outlined.Anchor
import androidx.compose.material.icons.outlined.Cable
import androidx.compose.material.icons.outlined.FitnessCenter
import androidx.compose.material.icons.outlined.PrecisionManufacturing
import androidx.compose.material.icons.outlined.TripOrigin
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.kalist.training.R
import com.kalist.training.data.db.Equipment
import com.kalist.training.data.db.LoadType
import com.kalist.training.data.db.MuscleGroup
import com.kalist.training.data.db.SessionStructure
import com.kalist.training.data.db.SetLog
import com.kalist.training.data.db.TargetType
import com.kalist.training.data.db.TrainingKind
import java.text.DecimalFormat

@Composable
fun BackButton(onClick: () -> Unit) {
    IconButton(onClick = onClick) {
        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.action_back))
    }
}

@Composable
fun ConfirmDialog(
    title: String,
    text: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(text) },
        confirmButton = { TextButton(onClick = { onConfirm(); onDismiss() }) { Text(confirmLabel) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}

@Composable
fun EmptyState(title: String, body: String, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
            Text(body, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
        }
    }
}

@Composable
fun equipmentLabel(equipment: Equipment): String = stringResource(
    when (equipment) {
        Equipment.NONE -> R.string.equipment_none
        Equipment.BAR -> R.string.equipment_bar
        Equipment.TABLE -> R.string.equipment_table
        Equipment.CHAIR_BENCH -> R.string.equipment_chair_bench
        Equipment.BAND -> R.string.equipment_band
        Equipment.RINGS -> R.string.equipment_rings
        Equipment.BARBELL -> R.string.equipment_barbell
        Equipment.DUMBBELL -> R.string.equipment_dumbbell
        Equipment.KETTLEBELL -> R.string.equipment_kettlebell
        Equipment.MACHINE -> R.string.equipment_machine
        Equipment.CABLE -> R.string.equipment_cable
    }
)

fun equipmentIcon(equipment: Equipment): ImageVector = when (equipment) {
    Equipment.NONE -> Icons.Outlined.Block
    Equipment.BAR -> Icons.Outlined.HorizontalRule
    Equipment.TABLE -> Icons.Outlined.TableRestaurant
    Equipment.CHAIR_BENCH -> Icons.Outlined.Chair
    Equipment.BAND -> Icons.Outlined.Gesture
    Equipment.RINGS -> Icons.Outlined.TripOrigin
    Equipment.BARBELL, Equipment.DUMBBELL -> Icons.Outlined.FitnessCenter
    Equipment.KETTLEBELL -> Icons.Outlined.Anchor
    Equipment.MACHINE -> Icons.Outlined.PrecisionManufacturing
    Equipment.CABLE -> Icons.Outlined.Cable
}

@Composable
fun muscleGroupLabel(group: MuscleGroup): String = stringResource(
    when (group) {
        MuscleGroup.CHEST -> R.string.muscle_chest
        MuscleGroup.BACK -> R.string.muscle_back
        MuscleGroup.SHOULDERS -> R.string.muscle_shoulders
        MuscleGroup.ARMS -> R.string.muscle_arms
        MuscleGroup.LEGS -> R.string.muscle_legs
        MuscleGroup.CORE -> R.string.muscle_core
        MuscleGroup.FULL_BODY -> R.string.muscle_full_body
        MuscleGroup.OTHER -> R.string.muscle_other
    }
)

@Composable
fun loadTypeLabel(type: LoadType): String =
    stringResource(if (type == LoadType.BODYWEIGHT) R.string.load_bodyweight else R.string.load_external)

@Composable
fun kindLabel(kind: TrainingKind): String =
    stringResource(if (kind == TrainingKind.GYM) R.string.kind_gym else R.string.kind_calisthenics)

@Composable
fun structureLabel(structure: SessionStructure): String = stringResource(
    when (structure) {
        SessionStructure.CIRCUIT -> R.string.structure_circuit
        SessionStructure.SETS -> R.string.structure_sets
        SessionStructure.AMRAP -> R.string.structure_amrap
    }
)

/** 60 -> "60", 62.5 -> "62,5" (locale decimal separator). */
fun formatKgNumber(kg: Double): String = DecimalFormat("0.##").format(kg)

/** "60 kg", or "+10 kg" for extra load on a bodyweight exercise. */
@Composable
fun formatLoad(kg: Double, loadType: LoadType): String =
    (if (loadType == LoadType.BODYWEIGHT) "+" else "") + formatKgNumber(kg) + " " + stringResource(R.string.unit_kg)

/** "8 · 8 · 7 @ 60 kg" when every set used the same load, else "8×60 · 7×62,5 kg"; plain values without loads. */
@Composable
fun formatWorkSets(logs: List<SetLog>, type: TargetType, loadType: LoadType): String =
    formatSetsWithWeights(logs.map { it.value }, logs.map { it.weight }, type, loadType)

@Composable
fun formatSetsWithWeights(values: List<Int>, weights: List<Double?>, type: TargetType, loadType: LoadType): String {
    if (weights.none { (it ?: 0.0) > 0 }) return formatSets(values, type)
    val distinct = values.indices.map { weights.getOrNull(it) ?: 0.0 }.distinct()
    val unit = stringResource(R.string.unit_kg)
    val plus = if (loadType == LoadType.BODYWEIGHT) "+" else ""
    return if (distinct.size == 1) formatSets(values, type) + " @ " + formatLoad(distinct.single(), loadType)
    else values.indices.joinToString(" · ") { i ->
        weights.getOrNull(i)?.takeIf { it > 0 }?.let { "${values[i]}×$plus${formatKgNumber(it)}" } ?: "${values[i]}"
    } + " $unit"
}

/** "12", "45 s", "8 × 60 kg", "5 × +20 kg". */
@Composable
fun formatSetValue(value: Int, weight: Double?, type: TargetType, loadType: LoadType): String =
    formatValue(value, type) + (weight?.takeIf { it > 0 }?.let { " × " + formatLoad(it, loadType) } ?: "")

/** "3 × 6–12", "3 × 30–45 s", "3 × 8 / côté", "2 × 8–10 + AMRAP @ 60 kg". */
@Composable
fun formatGoal(
    sets: Int, min: Int, max: Int, type: TargetType, perSide: Boolean,
    lastSetAmrap: Boolean = false, weight: Double? = null, loadType: LoadType = LoadType.BODYWEIGHT,
): String {
    val range = if (min == max) "$min" else "$min–$max"
    val unit = if (type == TargetType.TIME) " " + stringResource(R.string.unit_seconds_short) else ""
    val side = if (perSide) " " + stringResource(R.string.per_side_suffix) else ""
    val base = when {
        lastSetAmrap && sets <= 1 -> stringResource(R.string.amrap_short)
        lastSetAmrap -> "${sets - 1} × $range$unit$side + " + stringResource(R.string.amrap_short)
        else -> "$sets × $range$unit$side"
    }
    return base + (weight?.takeIf { it > 0 }?.let { " @ " + formatLoad(it, loadType) } ?: "")
}

/** "8 · 7 · 6" or "30 · 30 s". */
@Composable
fun formatSets(values: List<Int>, type: TargetType): String {
    if (values.isEmpty()) return "—"
    val unit = if (type == TargetType.TIME) " " + stringResource(R.string.unit_seconds_short) else ""
    return values.joinToString(" · ") + unit
}

@Composable
fun formatValue(value: Int, type: TargetType): String =
    if (type == TargetType.TIME) formatDuration(value) else "$value"

/** 45 -> "45 s", 75 -> "1:15". */
fun formatDuration(seconds: Int): String =
    if (seconds < 60) "$seconds s" else "%d:%02d".format(seconds / 60, seconds % 60)

@Composable
fun targetTypeLabel(type: TargetType): String =
    stringResource(if (type == TargetType.REPS) R.string.target_reps else R.string.target_time)
