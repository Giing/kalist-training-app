package com.kalist.training.domain

import java.time.LocalDate

/** What the dashboard knows about today, to pick a message. */
data class MotivationContext(
    val today: LocalDate,
    val hour: Int,
    val trainedToday: Boolean,
    val sessionsThisWeek: Int,
    val weeklyGoal: Int,
    /** Days since the last completed session, null when there is none. */
    val daysSinceLastSession: Int?,
    val logging: DayStreak,
    val onTarget: DayStreak,
    val trainingWeeks: WeekStreak,
    val todayMacros: Macros,
    val goals: NutritionGoals,
    val loggedToday: Boolean,
)

/** A contextual message; the UI turns it into text. */
sealed interface Motivation {
    data class LoggingMilestone(val days: Int) : Motivation
    data class TrainedToday(val sessionsThisWeek: Int, val weeklyGoal: Int) : Motivation
    data object WeeklyGoalReached : Motivation
    data class StreakAtRisk(val days: Int) : Motivation
    data class ProteinLeft(val grams: Int) : Motivation
    data class OnTargetStreak(val days: Int) : Motivation
    data class SessionsLeft(val sessions: Int, val daysLeft: Int) : Motivation
    data class ComeBack(val days: Int) : Motivation
    data class TrainingWeeks(val weeks: Int) : Motivation
    data object FirstStep : Motivation
    data object MorningStart : Motivation
}

object MotivationPicker {
    /** Evening starts at this hour: time to finish the day's logging or protein. */
    const val EVENING_HOUR = 18

    /** Messages in priority order; the first that applies wins. */
    fun pick(c: MotivationContext): Motivation {
        Streaks.milestoneToday(c.logging)?.let { return Motivation.LoggingMilestone(it) }
        val reachedGoal = c.sessionsThisWeek >= c.weeklyGoal.coerceAtLeast(1)
        if (c.trainedToday && reachedGoal && c.sessionsThisWeek == c.weeklyGoal) return Motivation.WeeklyGoalReached
        if (c.trainedToday) return Motivation.TrainedToday(c.sessionsThisWeek, c.weeklyGoal)
        if (c.hour >= EVENING_HOUR && c.logging.atRisk && c.logging.current >= 2) return Motivation.StreakAtRisk(c.logging.current)
        val proteinLeft = c.goals.protein - c.todayMacros.protein
        if (c.hour >= 15 && c.loggedToday && c.goals.protein > 0 && proteinLeft >= 20) return Motivation.ProteinLeft(proteinLeft.toInt())
        if (c.onTarget.current >= 3) return Motivation.OnTargetStreak(c.onTarget.current)
        val days = c.daysSinceLastSession
        if (days != null && days >= 5) return Motivation.ComeBack(days)
        if (!reachedGoal) {
            val daysLeft = 7 - (c.today.dayOfWeek.value - 1)
            val left = c.weeklyGoal - c.sessionsThisWeek
            if (left in 1..daysLeft) return Motivation.SessionsLeft(left, daysLeft)
        }
        if (c.trainingWeeks.current >= 2) return Motivation.TrainingWeeks(c.trainingWeeks.current)
        if (days == null && !c.loggedToday && c.logging.best == 0) return Motivation.FirstStep
        return Motivation.MorningStart
    }

    /** Same quote all day, a different one each day. */
    fun quoteIndex(today: LocalDate, count: Int): Int =
        if (count <= 0) 0 else Math.floorMod(today.toEpochDay() * 7919L, count.toLong()).toInt()
}
