package com.kalist.training.domain

import com.kalist.training.data.db.LoadType
import com.kalist.training.data.db.MuscleGroup
import com.kalist.training.data.db.TargetType
import com.kalist.training.data.db.TrainingKind
import com.kalist.training.data.db.WorkSetRow

data class GroupVolume(val group: MuscleGroup, val sets: Int, val reps: Int, val tonnage: Double)

data class WeekVolume(
    val groups: List<GroupVolume>,
    val sessionsByKind: Map<TrainingKind, Int>,
    val setsByKind: Map<TrainingKind, Int>,
) {
    val totalSets: Int get() = groups.sumOf { it.sets }
    val totalTonnage: Double get() = groups.sumOf { it.tonnage }
}

object Volume {
    /** Work sets per muscle group; tonnage = reps × kg for external loads only. Groups by most sets. */
    fun of(rows: List<WorkSetRow>): WeekVolume {
        val groups = rows.groupBy { it.muscleGroup }.map { (group, sets) ->
            GroupVolume(
                group = group,
                sets = sets.size,
                reps = sets.filter { it.targetType == TargetType.REPS }.sumOf { it.value },
                tonnage = sets.filter { it.loadType == LoadType.EXTERNAL && it.targetType == TargetType.REPS }
                    .sumOf { it.value * (it.weight ?: 0.0) },
            )
        }.sortedWith(compareByDescending<GroupVolume> { it.sets }.thenBy { it.group.ordinal })
        return WeekVolume(
            groups = groups,
            sessionsByKind = rows.groupBy { it.kind }.mapValues { (_, s) -> s.map { it.sessionId }.distinct().size },
            setsByKind = rows.groupingBy { it.kind }.eachCount(),
        )
    }
}
