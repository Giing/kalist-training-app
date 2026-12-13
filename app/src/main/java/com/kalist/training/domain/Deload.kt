package com.kalist.training.domain

import com.kalist.training.data.db.WorkSetRow
import java.time.LocalDate
import kotlin.math.roundToInt

/** Best performance of one exercise in one session. */
data class SessionPerf(val sessionId: Long, val date: LocalDate, val score: Double, val maxWeight: Double)

object Deload {
    const val WINDOW_WEEKS = 8L
    const val LOAD_FACTOR = 0.9
    const val MIN_WEEKS_BETWEEN = 4L

    /** Sets during a deload week: about 60 % of the planned sets, at least one. */
    fun reducedSets(sets: Int): Int = (sets * 0.6).roundToInt().coerceAtLeast(1)

    fun perfByExercise(rows: List<WorkSetRow>): Map<Long, List<SessionPerf>> =
        rows.filterNot { it.deload }.groupBy { it.exerciseId }.mapValues { (_, sets) ->
            sets.groupBy { it.sessionId }.map { (sessionId, s) ->
                SessionPerf(
                    sessionId, s.first().date,
                    s.maxOf { Records.score(it.loadType, it.targetType, it.value, it.weight) },
                    s.maxOf { it.weight ?: 0.0 },
                )
            }.sortedWith(compareBy({ it.date }, { it.sessionId }))
        }

    /** No better score nor heavier weight in the last 3 sessions than in the ones before. */
    fun isStalled(perfs: List<SessionPerf>): Boolean {
        if (perfs.size < 4) return false
        val before = perfs.dropLast(3)
        val recent = perfs.takeLast(3)
        return recent.maxOf { it.score } <= before.maxOf { it.score } && recent.maxOf { it.maxWeight } <= before.maxOf { it.maxWeight }
    }

    /**
     * Exercises that stalled, when a deload week should be suggested: at least two stalled exercises
     * making up half of those with enough history, not dismissed, and no deload in the last 4 weeks.
     */
    fun suggestion(rows: List<WorkSetRow>, today: LocalDate, deloadUntil: LocalDate?, dismissedUntil: LocalDate?): List<Long> {
        if (deloadUntil != null && !deloadUntil.plusWeeks(MIN_WEEKS_BETWEEN).isBefore(today)) return emptyList()
        if (dismissedUntil != null && !dismissedUntil.isBefore(today)) return emptyList()
        val from = today.minusWeeks(WINDOW_WEEKS)
        val eligible = perfByExercise(rows.filter { !it.date.isBefore(from) }).filterValues { it.size >= 4 }
        val stalled = eligible.filterValues { isStalled(it) }.keys.toList()
        return if (stalled.size >= 2 && stalled.size * 2 >= eligible.size) stalled else emptyList()
    }

    fun isActive(deloadUntil: LocalDate?, today: LocalDate): Boolean = deloadUntil != null && !today.isAfter(deloadUntil)
}
