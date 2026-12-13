package com.kalist.training.ui.session

import android.content.Context
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.kalist.training.data.db.BestSet
import com.kalist.training.data.db.Equipment
import com.kalist.training.data.db.LoadType
import com.kalist.training.data.db.SessionExerciseWithLogs
import com.kalist.training.data.db.SessionStatus
import com.kalist.training.data.db.SessionStructure
import com.kalist.training.data.db.SessionWithExercises
import com.kalist.training.data.db.TargetType
import com.kalist.training.data.repo.SessionRepository
import com.kalist.training.data.settings.AppSettings
import com.kalist.training.data.settings.SettingsRepository
import com.kalist.training.domain.Amrap
import com.kalist.training.domain.AmrapScore
import com.kalist.training.domain.Plates
import com.kalist.training.domain.Prefill
import com.kalist.training.domain.Progression
import com.kalist.training.domain.SessionStep
import com.kalist.training.domain.SessionSteps
import com.kalist.training.domain.StepSpec
import com.kalist.training.ui.navigation.ActiveSessionRoute
import com.kalist.training.util.Haptics
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Clock
import java.time.Duration
import java.time.Instant
import javax.inject.Inject

/** Previous / Goal / Best for one exercise, computed once when the screen opens. */
data class ExerciseReference(
    val previousValues: List<Int>,
    val previousWeights: List<Double?>,
    val previousVariant: String?,
    val best: BestSet?,
    /** Heaviest load (or extra load) ever. */
    val maxWeight: Double?,
)

/** The timer used to log TIME exercises: a 3 s lead-in, then a stopwatch. */
data class Stopwatch(val startedAt: Instant, val leadInSeconds: Int = 3)

/** Screen-only state that is not in the database. */
data class LocalState(
    val input: Int? = null,
    val weight: Double? = null,
    val restEndsAt: Instant? = null,
    val stopwatch: Stopwatch? = null,
    /** Bodyweight exercises (session exercise ids) showing the extra-weight stepper. */
    val weightEnabled: Set<Long> = emptySet(),
    /** Reps done in the unfinished AMRAP round when time is up. */
    val partialReps: Int = 0,
)

data class ActiveSessionUi(
    val data: SessionWithExercises,
    val exercises: List<SessionExerciseWithLogs>,
    val steps: List<SessionStep>,
    val cursor: Int,
    val references: Map<Long, ExerciseReference>,
    val input: Int,
    val weight: Double,
    val restEndsAt: Instant?,
    val stopwatch: Stopwatch?,
    val now: Instant,
    val settings: AppSettings,
    val weightEnabled: Set<Long>,
    val partialReps: Int,
) {
    val structure: SessionStructure get() = data.session.structureSnapshot
    val isAmrap: Boolean get() = structure == SessionStructure.AMRAP
    val step: SessionStep? get() = steps.getOrNull(cursor)
    val current: SessionExerciseWithLogs? get() = step?.let { exercises.getOrNull(it.exerciseIndex) }
    val totalRounds: Int get() = exercises.maxOfOrNull { it.sessionExercise.targetSetsSnapshot } ?: 0
    val reference: ExerciseReference? get() = current?.let { references[it.exercise.id] }
    val blocks: List<List<Int>> get() = SessionSteps.blocks(specs(exercises))

    val restRemaining: Long?
        get() = restEndsAt?.let { remaining(it) }?.takeIf { it > 0 }

    /** Stopwatch: negative while in the lead-in. */
    val stopwatchSeconds: Long?
        get() = stopwatch?.let { Duration.between(it.startedAt, now).seconds - it.leadInSeconds }

    // ---- AMRAP ----
    val amrapEndsAt: Instant? get() = data.session.timerEndsAt
    val amrapStarted: Boolean get() = isAmrap && amrapEndsAt != null
    val amrapRemaining: Long? get() = amrapEndsAt?.let { remaining(it).coerceAtLeast(0) }
    val timeUp: Boolean get() = amrapStarted && amrapRemaining == 0L
    val amrapScore: AmrapScore get() = amrapScore(exercises)

    private fun remaining(end: Instant): Long {
        val d = Duration.between(now, end)
        return d.seconds + if (d.nano > 0) 1 else 0
    }

    // ---- Loads ----
    val showWeight: Boolean
        get() = current?.let { it.exercise.loadType == LoadType.EXTERNAL || it.sessionExercise.id in weightEnabled } ?: false

    /** Plates per side for barbell exercises. */
    val plates: Plates.Result?
        get() = current?.takeIf { it.exercise.equipment == Equipment.BARBELL && showWeight }
            ?.let { Plates.perSide(weight, settings.barWeight, settings.plates) }

    /** The last set of an exercise flagged "last set AMRAP": as many reps as possible. */
    val isMaxRepsSet: Boolean
        get() {
            val c = current ?: return false
            val s = step ?: return false
            return !isAmrap && c.sessionExercise.lastSetAmrapSnapshot && s.round == c.sessionExercise.targetSetsSnapshot
        }

    val suggestHarder: Boolean
        get() {
            val c = current ?: return false
            val ref = reference ?: return false
            if (isAmrap) return false
            val se = c.sessionExercise
            val sets = if (se.lastSetAmrapSnapshot) se.targetSetsSnapshot - 1 else se.targetSetsSnapshot
            return !c.exercise.harderVariant.isNullOrBlank() && sets > 0 &&
                Progression.shouldSuggestHarder(ref.previousValues, sets, se.targetMaxSnapshot)
        }

    fun loggedValue(exerciseIndex: Int, setIndex: Int): Int? = exercises.getOrNull(exerciseIndex)?.workLog(setIndex)?.value

    /** Steps still to do (not logged, exercise not skipped). AMRAP has no fixed end. */
    val remainingSteps: Int
        get() = if (isAmrap) 0 else steps.count { s ->
            val e = exercises[s.exerciseIndex]
            !e.sessionExercise.skipped && loggedValue(s.exerciseIndex, s.round) == null
        }

    /** Same screen state with fresh data: steps are recomputed (AMRAP rounds grow as they are logged). */
    fun withData(updated: SessionWithExercises): ActiveSessionUi {
        val list = updated.sortedExercises
        return copy(data = updated, exercises = list, steps = computeSteps(updated.session.structureSnapshot, list))
    }

    companion object {
        fun specs(list: List<SessionExerciseWithLogs>) =
            list.map { StepSpec(it.sessionExercise.targetSetsSnapshot, it.sessionExercise.supersetWithNextSnapshot) }

        fun computeSteps(structure: SessionStructure, list: List<SessionExerciseWithLogs>): List<SessionStep> {
            val rounds = Amrap.roundsToShow(list.filterNot { it.sessionExercise.skipped }.map { e -> e.sortedLogs.associate { it.setIndex to it.value } })
            return SessionSteps.steps(structure, specs(list), rounds)
        }

        fun amrapScore(list: List<SessionExerciseWithLogs>): AmrapScore {
            val counted = list.filterNot { it.sessionExercise.skipped }
            return Amrap.score(counted.map { e -> e.sortedLogs.associate { it.setIndex to it.value } }, counted.map { it.exercise.targetType == TargetType.REPS })
        }
    }
}

sealed interface ActiveSessionEvent {
    data object Finished : ActiveSessionEvent
    data object Abandoned : ActiveSessionEvent
    data object AskFinish : ActiveSessionEvent
}

@HiltViewModel
class ActiveSessionViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val repository: SessionRepository,
    settingsRepository: SettingsRepository,
    private val clock: Clock,
    @ApplicationContext private val context: Context,
) : ViewModel() {
    val sessionId: Long = savedStateHandle.toRoute<ActiveSessionRoute>().sessionId

    private val references = MutableStateFlow<Map<Long, ExerciseReference>?>(null)
    private val cursor = MutableStateFlow<Int?>(null)
    private val local = MutableStateFlow(LocalState())
    private val now = MutableStateFlow(Instant.now(clock))
    private var tickerJob: Job? = null
    private var restAlarmFired = false
    private var targetAlarmFired = false
    private var timeUpFired = false
    /** Mirror of the AMRAP end, so the ticker does not depend on the UI being collected. */
    @Volatile private var amrapEndsAt: Instant? = null

    private val _events = Channel<ActiveSessionEvent>(Channel.BUFFERED)
    val events = _events.receiveAsFlow()

    private val sessionFlow = repository.observeWithExercises(sessionId)
    private val settings = settingsRepository.settings.stateIn(viewModelScope, SharingStarted.Eagerly, AppSettings())

    val ui: StateFlow<ActiveSessionUi?> = combine(
        combine(sessionFlow.filterNotNull(), references.filterNotNull(), cursor.filterNotNull()) { s, r, c -> Triple(s, r, c) },
        local, now, settings,
    ) { (data, refs, cur), loc, t, st ->
        val exercises = data.sortedExercises
        val steps = ActiveSessionUi.computeSteps(data.session.structureSnapshot, exercises)
        val base = ActiveSessionUi(
            data, exercises, steps, cur.coerceIn(0, maxOf(steps.lastIndex, 0)), refs, 0, 0.0,
            loc.restEndsAt, loc.stopwatch, t, st, loc.weightEnabled, loc.partialReps,
        )
        base.copy(input = loc.input ?: defaultInput(base), weight = loc.weight ?: defaultWeight(base))
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    init {
        viewModelScope.launch {
            val data = sessionFlow.filterNotNull().first()
            if (data.session.status == SessionStatus.PLANNED) repository.start(sessionId)
            val started = sessionFlow.filterNotNull().first { it.session.status != SessionStatus.PLANNED }
            val refs = started.exercises.associate { e ->
                val previous = repository.previous(e.exercise.id, sessionId)
                val records = repository.records(e.exercise.id, sessionId)
                e.exercise.id to ExerciseReference(
                    previousValues = previous?.sortedLogs?.map { it.value }.orEmpty(),
                    previousWeights = previous?.sortedLogs?.map { it.weight }.orEmpty(),
                    previousVariant = previous?.sessionExercise?.variant,
                    best = records.best,
                    maxWeight = records.maxWeight,
                )
            }
            // Extra load stays visible on bodyweight exercises that use it (target, last time or this session).
            val enabled = started.exercises.filter { e ->
                e.exercise.loadType == LoadType.BODYWEIGHT && (
                    (e.sessionExercise.targetWeightSnapshot ?: 0.0) > 0 ||
                        refs[e.exercise.id]?.previousWeights?.any { (it ?: 0.0) > 0 } == true ||
                        e.logs.any { (it.weight ?: 0.0) > 0 })
            }.map { it.sessionExercise.id }.toSet()
            references.value = refs
            // Resume exactly where the session stopped, including a running rest timer and AMRAP clock.
            val rest = started.session.restEndsAt?.takeIf { it.isAfter(Instant.now(clock)) }
            local.update { it.copy(restEndsAt = rest, weightEnabled = enabled) }
            restAlarmFired = rest == null
            amrapEndsAt = started.session.timerEndsAt
            timeUpFired = amrapEndsAt?.let { !it.isAfter(Instant.now(clock)) } ?: false
            cursor.value = started.session.cursorStep
            ensureTicker()
        }
    }

    private fun defaultInput(ui: ActiveSessionUi): Int {
        val step = ui.step ?: return 0
        val current = ui.current ?: return 0
        val logged = ui.loggedValue(step.exerciseIndex, step.round)
        // An AMRAP round always proposes the planned reps.
        if (ui.isAmrap) return logged ?: current.sessionExercise.targetMinSnapshot
        val ref = ui.references[current.exercise.id]
        return Prefill.value(
            logged = logged,
            previousValues = ref?.previousValues.orEmpty(),
            setIndex = step.round,
            targetMin = current.sessionExercise.targetMinSnapshot,
        )
    }

    private fun defaultWeight(ui: ActiveSessionUi): Double {
        val step = ui.step ?: return 0.0
        val current = ui.current ?: return 0.0
        val ref = ui.references[current.exercise.id]
        return Prefill.weight(
            logged = current.workLog(step.round)?.weight,
            previousWeights = ref?.previousWeights.orEmpty(),
            setIndex = step.round,
            target = current.sessionExercise.targetWeightSnapshot,
            deload = ui.data.session.deload,
            step = ui.settings.weightStep,
        ) ?: 0.0
    }

    fun setInput(value: Int) = local.update { it.copy(input = value.coerceIn(0, 9999)) }
    fun setWeight(value: Double) = local.update { it.copy(weight = value.coerceIn(0.0, 999.0)) }
    fun setPartialReps(value: Int) = local.update { it.copy(partialReps = value.coerceIn(0, 999)) }

    /** Shows or hides the extra-load stepper of a bodyweight exercise. */
    fun setExtraWeight(sessionExerciseId: Long, enabled: Boolean) = local.update {
        it.copy(
            weightEnabled = if (enabled) it.weightEnabled + sessionExerciseId else it.weightEnabled - sessionExerciseId,
            weight = if (enabled) it.weight else null,
        )
    }

    fun setVariant(sessionExerciseId: Long, variant: String) = viewModelScope.launch {
        repository.setVariant(sessionExerciseId, variant)
    }

    /** Guards against a double tap logging/advancing twice while a save is in flight. */
    private var busy = false

    /** Logs the current set (saved immediately) and moves on. */
    fun logCurrent() {
        if (busy) return
        busy = true
        viewModelScope.launch {
            try { logCurrentInternal() } finally { busy = false }
        }
    }

    private suspend fun logCurrentInternal() {
        val ui = ui.value ?: return
        val step = ui.step ?: return
        val current = ui.current ?: return
        if (ui.isAmrap && (!ui.amrapStarted || ui.timeUp)) return
        local.update { it.copy(stopwatch = null) }
        repository.logSet(current.sessionExercise.id, step.round, ui.input, if (ui.showWeight) ui.weight else null)
        val updated = repository.getWithExercises(sessionId) ?: return
        advanceFrom(ui.withData(updated), startRest = true)
    }

    /** Logs a warm-up set with the current values; the set to do stays the same. */
    fun logWarmup() = viewModelScope.launch {
        val ui = ui.value ?: return@launch
        val current = ui.current ?: return@launch
        val index = (current.warmupLogs.maxOfOrNull { it.setIndex } ?: 0) + 1
        repository.logSet(current.sessionExercise.id, index, ui.input, if (ui.showWeight) ui.weight else null, warmup = true)
    }

    fun removeWarmup(sessionExerciseId: Long, setIndex: Int) = viewModelScope.launch {
        repository.deleteSet(sessionExerciseId, setIndex, warmup = true)
    }

    /** Skips the current set without logging it. */
    fun skipSet() = viewModelScope.launch {
        val ui = ui.value ?: return@launch
        local.update { it.copy(stopwatch = null) }
        advanceFrom(ui, startRest = false)
    }

    /** Skips the current exercise for the rest of the session. */
    fun skipExercise() = viewModelScope.launch {
        val ui = ui.value ?: return@launch
        val current = ui.current ?: return@launch
        local.update { it.copy(stopwatch = null) }
        repository.setSkipped(current.sessionExercise.id, true)
        val updated = repository.getWithExercises(sessionId) ?: return@launch
        advanceFrom(ui.withData(updated), startRest = false)
    }

    fun unskip(sessionExerciseId: Long) = viewModelScope.launch { repository.setSkipped(sessionExerciseId, false) }

    /** Jumps to the first not-yet-logged set of an exercise (from the exercise list). */
    fun jumpTo(exerciseIndex: Int) = viewModelScope.launch {
        val ui = ui.value ?: return@launch
        val target = ui.steps.indices.firstOrNull { i ->
            val s = ui.steps[i]
            s.exerciseIndex == exerciseIndex && ui.loggedValue(s.exerciseIndex, s.round) == null
        } ?: ui.steps.indices.lastOrNull { ui.steps[it].exerciseIndex == exerciseIndex } ?: return@launch
        val e = ui.exercises[exerciseIndex]
        if (e.sessionExercise.skipped) repository.setSkipped(e.sessionExercise.id, false)
        moveCursor(target, rest = null)
    }

    fun previousStep() = viewModelScope.launch {
        val ui = ui.value ?: return@launch
        moveCursor((ui.cursor - 1).coerceAtLeast(0), rest = null)
    }

    private suspend fun advanceFrom(ui: ActiveSessionUi, startRest: Boolean) {
        val from = ui.cursor
        fun open(i: Int): Boolean {
            val s = ui.steps[i]
            return !ui.exercises[s.exerciseIndex].sessionExercise.skipped && ui.loggedValue(s.exerciseIndex, s.round) == null
        }
        val nextIndex = (from + 1 until ui.steps.size).firstOrNull(::open)
            // Wrap around to anything left unlogged earlier (e.g. skipped sets).
            ?: (0 until ui.steps.size).firstOrNull { it != from && open(it) }
        if (nextIndex == null) {
            moveCursor(from, rest = null)
            _events.send(ActiveSessionEvent.AskFinish)
            return
        }
        val boundary = from in ui.steps.indices && SessionSteps.isRestBoundary(ui.steps[from], ui.steps[nextIndex])
        val restSeconds = ui.data.session.restSecondsSnapshot
        val rest = if (startRest && !ui.isAmrap && boundary && restSeconds > 0) Instant.now(clock).plusSeconds(restSeconds.toLong()) else null
        moveCursor(nextIndex, rest)
    }

    private suspend fun moveCursor(index: Int, rest: Instant?) {
        cursor.value = index
        local.update { it.copy(input = null, weight = null, restEndsAt = rest) }
        restAlarmFired = rest == null
        repository.updateCursor(sessionId, index, rest)
        ensureTicker()
    }

    fun skipRest() = viewModelScope.launch {
        local.update { it.copy(restEndsAt = null) }
        restAlarmFired = true
        repository.updateCursor(sessionId, cursor.value ?: 0, null)
    }

    fun addRest(seconds: Long) = viewModelScope.launch {
        val end = (local.value.restEndsAt ?: Instant.now(clock)).plusSeconds(seconds)
        local.update { it.copy(restEndsAt = end) }
        restAlarmFired = false
        repository.updateCursor(sessionId, cursor.value ?: 0, end)
        ensureTicker()
    }

    /** Starts the AMRAP clock (persisted, so it keeps running if the app is killed). */
    fun startAmrap() = viewModelScope.launch {
        val ui = ui.value ?: return@launch
        val end = Instant.now(clock).plusSeconds(ui.data.session.amrapSecondsSnapshot.toLong().coerceAtLeast(60))
        amrapEndsAt = end
        timeUpFired = false
        repository.setTimer(sessionId, end)
        ensureTicker()
    }

    /** Time is up: saves the reps done in the unfinished round, then asks to finish. */
    fun saveAmrapAndFinish() = viewModelScope.launch {
        val ui = ui.value ?: return@launch
        val step = ui.step
        val current = ui.current
        if (step != null && current != null && ui.partialReps > 0 && ui.loggedValue(step.exerciseIndex, step.round) == null) {
            repository.logSet(current.sessionExercise.id, step.round, ui.partialReps, if (ui.showWeight) ui.weight else null)
        }
        _events.send(ActiveSessionEvent.AskFinish)
    }

    fun startStopwatch() {
        local.update { it.copy(stopwatch = Stopwatch(Instant.now(clock))) }
        targetAlarmFired = false
        ensureTicker()
    }

    /** Stops the stopwatch and puts the measured time in the input. */
    fun stopStopwatch() {
        val seconds = ui.value?.stopwatchSeconds ?: return
        local.update { it.copy(stopwatch = null, input = seconds.coerceAtLeast(0).toInt()) }
    }

    fun cancelStopwatch() = local.update { it.copy(stopwatch = null) }

    private fun amrapRunning(): Boolean = amrapEndsAt != null && !timeUpFired

    private fun ensureTicker() {
        if (tickerJob?.isActive == true) return
        // Off the main thread: it only updates StateFlows and fires haptics.
        tickerJob = viewModelScope.launch(Dispatchers.Default) {
            while (true) {
                val l = local.value
                val idle = l.restEndsAt == null && l.stopwatch == null && !amrapRunning()
                // Publish only when the displayed second changes: fewer recompositions, less battery.
                val t = Instant.now(clock)
                if (t.epochSecond != now.value.epochSecond || idle) now.value = t
                checkAlarms(t)
                if (idle) break
                delay(200)
            }
        }
    }

    private fun checkAlarms(t: Instant) {
        local.value.restEndsAt?.let { end ->
            if (!restAlarmFired && !t.isBefore(end)) {
                restAlarmFired = true
                Haptics.alarm(context)
                viewModelScope.launch(Dispatchers.Main) { skipRest() }
            }
        }
        amrapEndsAt?.let { end ->
            if (!timeUpFired && !t.isBefore(end)) {
                timeUpFired = true
                now.value = t
                local.update { it.copy(stopwatch = null) }
                Haptics.alarm(context)
            }
        }
        val ui = ui.value ?: return
        val sw = local.value.stopwatch?.let { Duration.between(it.startedAt, t).seconds - it.leadInSeconds } ?: return
        val current = ui.current ?: return
        if (current.exercise.targetType == TargetType.TIME && !targetAlarmFired && sw >= ui.input && ui.input > 0) {
            targetAlarmFired = true
            Haptics.alarm(context)
        } else if (sw in -3..-1) {
            // Lead-in ticks are fine to repeat-guard by second.
            if (lastTick != sw) { lastTick = sw; Haptics.tick(context) }
        }
    }
    private var lastTick: Long? = null

    fun finish(rpe: Int?, notes: String?) = viewModelScope.launch {
        repository.finish(sessionId, rpe, notes)
        _events.send(ActiveSessionEvent.Finished)
    }

    fun abandon() = viewModelScope.launch {
        repository.delete(sessionId)
        _events.send(ActiveSessionEvent.Abandoned)
    }

    fun requestFinish() = viewModelScope.launch { _events.send(ActiveSessionEvent.AskFinish) }
}
