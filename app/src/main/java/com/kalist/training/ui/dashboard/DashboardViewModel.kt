package com.kalist.training.ui.dashboard

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kalist.training.data.db.Session
import com.kalist.training.data.db.SessionStatus
import com.kalist.training.data.db.Template
import com.kalist.training.data.db.TemplateLastUse
import com.kalist.training.data.db.TrainingKind
import com.kalist.training.data.repo.FoodRepository
import com.kalist.training.data.repo.SessionRepository
import com.kalist.training.data.repo.TemplateRepository
import com.kalist.training.data.settings.SettingsRepository
import com.kalist.training.domain.DayStreak
import com.kalist.training.domain.Macros
import com.kalist.training.domain.Motivation
import com.kalist.training.domain.MotivationContext
import com.kalist.training.domain.MotivationPicker
import com.kalist.training.domain.NextTemplate
import com.kalist.training.domain.Nutrition
import com.kalist.training.domain.NutritionGoals
import com.kalist.training.domain.Streaks
import com.kalist.training.domain.WeekStreak
import com.kalist.training.domain.WeeklyStats
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Clock
import java.time.LocalDate
import java.time.LocalTime
import java.time.temporal.ChronoUnit
import javax.inject.Inject

/** One day of the 7-day strip. */
data class DayStatus(val date: LocalDate, val trained: Boolean, val logged: Boolean, val onTarget: Boolean)

data class DashboardUi(
    val today: LocalDate,
    val hour: Int,
    val motivation: Motivation,
    val trainingWeeks: WeekStreak,
    val logging: DayStreak,
    val onTarget: DayStreak,
    val week: List<DayStatus>,
    val todayMacros: Macros,
    val goals: NutritionGoals,
    val sessionsThisWeek: Int,
    val weeklyGoal: Int,
    val inProgress: Session?,
    val plannedToday: Session?,
    val doneToday: Session?,
    val suggested: List<Template>,
)

@HiltViewModel
class DashboardViewModel @Inject constructor(
    private val sessions: SessionRepository,
    templates: TemplateRepository,
    foods: FoodRepository,
    settings: SettingsRepository,
    private val clock: Clock,
) : ViewModel() {
    private val _openActive = Channel<Long>(Channel.BUFFERED)
    val openActive = _openActive.receiveAsFlow()

    private val training = combine(
        sessions.observeCompleted(),
        sessions.observeInProgress(),
        sessions.observeBetween(LocalDate.now(clock), LocalDate.now(clock)),
        templates.observeAll(),
    ) { completed, running, todaySessions, allTemplates -> Training(completed, running, todaySessions, allTemplates) }

    val ui: StateFlow<DashboardUi?> = combine(training, foods.observeDailyTotals(), settings.settings) { t, days, s ->
        val today = LocalDate.now(clock)
        val hour = LocalTime.now(clock).hour
        val goals = s.nutritionGoals
        val dates = t.completed.map { it.date }
        val trainedDays = dates.toSet()
        val loggedDays = days.filter { it.entries > 0 }.map { it.date }.toSet()
        val onTargetDays = days.filter { Nutrition.isOnTarget(Nutrition.of(it), goals) }.map { it.date }.toSet()
        val todayMacros = days.firstOrNull { it.date == today }?.let(Nutrition::of) ?: Macros()
        val logging = Streaks.days(loggedDays, today)
        val onTarget = Streaks.days(onTargetDays, today)
        val trainingWeeks = Streaks.trainingWeeks(dates, today, s.weeklyGoal)
        val thisWeek = WeeklyStats.sessionsInWeek(dates, today)
        val last = dates.filter { !it.isAfter(today) }.maxOrNull()
        val lastUses = t.completed.filter { it.templateId != null }.groupBy { it.templateId!! }
            .map { (id, list) -> TemplateLastUse(id, list.maxOf { it.date }) }

        DashboardUi(
            today = today,
            hour = hour,
            motivation = MotivationPicker.pick(
                MotivationContext(
                    today = today,
                    hour = hour,
                    trainedToday = today in trainedDays,
                    sessionsThisWeek = thisWeek,
                    weeklyGoal = s.weeklyGoal,
                    daysSinceLastSession = last?.let { ChronoUnit.DAYS.between(it, today).toInt() },
                    logging = logging,
                    onTarget = onTarget,
                    trainingWeeks = trainingWeeks,
                    todayMacros = todayMacros,
                    goals = goals,
                    loggedToday = today in loggedDays,
                ),
            ),
            trainingWeeks = trainingWeeks,
            logging = logging,
            onTarget = onTarget,
            week = (6 downTo 0).map { today.minusDays(it.toLong()) }.map { d ->
                DayStatus(d, d in trainedDays, d in loggedDays, d in onTargetDays)
            },
            todayMacros = todayMacros,
            goals = goals,
            sessionsThisWeek = thisWeek,
            weeklyGoal = s.weeklyGoal,
            inProgress = t.running,
            plannedToday = t.today.firstOrNull { it.status == SessionStatus.PLANNED },
            doneToday = t.today.lastOrNull { it.status == SessionStatus.COMPLETED },
            suggested = listOfNotNull(
                NextTemplate.pick(t.templates, lastUses, TrainingKind.CALISTHENICS),
                NextTemplate.pick(t.templates, lastUses, TrainingKind.GYM),
            ),
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun start(template: Template) = viewModelScope.launch { _openActive.send(sessions.startFromTemplate(template.id)) }

    /** Planned and in-progress sessions are started/resumed by the session screen itself. */
    fun open(session: Session) = viewModelScope.launch { _openActive.send(session.id) }

    private data class Training(val completed: List<Session>, val running: Session?, val today: List<Session>, val templates: List<Template>)
}
