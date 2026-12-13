package com.kalist.training.domain

import com.kalist.training.data.db.BestSet
import com.kalist.training.data.db.ExerciseSetRow
import com.kalist.training.data.db.LoadType
import com.kalist.training.data.db.TargetType
import kotlin.math.roundToInt

object Records {
    /** Estimated one-rep max (Epley). */
    fun e1rm(weight: Double, reps: Int): Double = if (reps <= 0) 0.0 else if (reps == 1) weight else weight * (1 + reps / 30.0)

    /**
     * How sets compare: external loads by estimated 1RM (8 × 60 kg beats 10 × 50 kg), everything else
     * by reps or seconds (extra weight on bodyweight exercises has its own record, see [maxWeight]).
     */
    fun score(loadType: LoadType, targetType: TargetType, value: Int, weight: Double?): Double =
        if (loadType == LoadType.EXTERNAL && targetType == TargetType.REPS && (weight ?: 0.0) > 0.0) e1rm(weight!!, value)
        else value.toDouble()

    /** Best set, the earliest one on ties (heavier first for equal reps). */
    fun best(rows: List<ExerciseSetRow>, loadType: LoadType, targetType: TargetType): BestSet? =
        rows.maxWithOrNull(
            compareBy<ExerciseSetRow>({ score(loadType, targetType, it.value, it.weight) }, { it.weight ?: 0.0 })
                .thenByDescending { it.date }
        )?.let { BestSet(it.value, it.date, it.weight?.takeIf { w -> w > 0 }) }

    fun maxWeight(rows: List<ExerciseSetRow>): Double? = rows.mapNotNull { it.weight }.filter { it > 0 }.maxOrNull()
}

object Plates {
    data class Result(val perSide: List<Double>, val remainderPerSide: Double)

    /** Plates per side for [total] on a bar of [bar] kg (greedy, unlimited pairs). Null when below the bar. */
    fun perSide(total: Double, bar: Double, plates: List<Double>): Result? {
        if (total < bar - 1e-9) return null
        var left = ((total - bar) / 2 * 1000).roundToInt()
        val out = mutableListOf<Double>()
        plates.filter { it > 0 }.sortedDescending().forEach { p ->
            val g = (p * 1000).roundToInt()
            while (left >= g) { out += p; left -= g }
        }
        return Result(out, left / 1000.0)
    }
}

object Weights {
    fun roundTo(value: Double, step: Double): Double =
        if (step <= 0) value else (value / step).roundToInt() * step
}
