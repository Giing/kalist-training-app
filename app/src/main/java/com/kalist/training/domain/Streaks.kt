package com.kalist.training.domain

import java.time.LocalDate

/**
 * A run of consecutive days. [current] counts back from today; when today is not done yet the
 * streak is still alive from yesterday and [atRisk] is true. [best] is the longest run ever.
 */
data class DayStreak(val current: Int, val best: Int, val doneToday: Boolean) {
    val atRisk: Boolean get() = current > 0 && !doneToday
}

data class WeekStreak(val current: Int, val best: Int)

object Streaks {
    /** Streak milestones worth a message (days). */
    val MILESTONES = listOf(3, 7, 14, 21, 30, 50, 75, 100, 150, 200, 365)

    fun days(done: Set<LocalDate>, today: LocalDate): DayStreak {
        val doneToday = today in done
        var day = if (doneToday) today else today.minusDays(1)
        var current = 0
        while (day in done) {
            current++
            day = day.minusDays(1)
        }
        return DayStreak(current, maxOf(current, bestRun(done.filter { !it.isAfter(today) })), doneToday)
    }

    /** Longest run of consecutive days. */
    fun bestRun(days: Collection<LocalDate>): Int {
        var best = 0
        var run = 0
        var previous: LocalDate? = null
        days.toSortedSet().forEach { day ->
            run = if (previous != null && previous!!.plusDays(1) == day) run + 1 else 1
            best = maxOf(best, run)
            previous = day
        }
        return best
    }

    /** Weeks in a row reaching the weekly training goal (see [WeeklyStats.streakWeeks]) and the best such run. */
    fun trainingWeeks(completedDates: List<LocalDate>, today: LocalDate, weeklyGoal: Int): WeekStreak {
        val current = WeeklyStats.streakWeeks(completedDates, today, weeklyGoal)
        val goal = weeklyGoal.coerceAtLeast(1)
        val fullWeeks = completedDates.filter { !it.isAfter(today) }
            .groupingBy { WeeklyStats.weekStart(it) }.eachCount()
            .filterValues { it >= goal }.keys.sorted()
        var best = 0
        var run = 0
        var previous: LocalDate? = null
        fullWeeks.forEach { week ->
            run = if (previous != null && previous!!.plusWeeks(1) == week) run + 1 else 1
            best = maxOf(best, run)
            previous = week
        }
        return WeekStreak(current, maxOf(best, current))
    }

    /** The milestone reached today, if the streak just hit one. */
    fun milestoneToday(streak: DayStreak): Int? = streak.current.takeIf { streak.doneToday && it in MILESTONES }
}
