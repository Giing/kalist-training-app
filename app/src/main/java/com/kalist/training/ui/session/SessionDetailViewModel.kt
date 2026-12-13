package com.kalist.training.ui.session

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.kalist.training.data.db.SessionExerciseWithLogs
import com.kalist.training.data.db.LoadType
import com.kalist.training.data.db.SessionStructure
import com.kalist.training.data.db.SessionWithExercises
import com.kalist.training.data.db.SetLog
import com.kalist.training.domain.AmrapScore
import com.kalist.training.domain.Records
import com.kalist.training.data.repo.SessionRepository
import com.kalist.training.ui.navigation.SessionDetailRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class ExerciseSummary(
    val entry: SessionExerciseWithLogs,
    val values: List<Int>,
    val total: Int,
    /** Best work set of this session. */
    val bestInSession: SetLog?,
    val bestScore: Double?,
    /** Best score before this session (excluding it), null when there was no history. */
    val previousBestScore: Double?,
    val maxWeight: Double?,
    val previousMaxWeight: Double?,
) {
    /** Better best set, or (bodyweight) heavier extra load than ever. */
    val isPersonalBest: Boolean
        get() = previousBestScore != null && (
            (bestScore != null && bestScore > previousBestScore + 1e-9) ||
                (entry.exercise.loadType == LoadType.BODYWEIGHT && (maxWeight ?: 0.0) > (previousMaxWeight ?: 0.0)))

    /** kg × reps of external loads. */
    val volumeKg: Double?
        get() = if (entry.exercise.loadType == LoadType.EXTERNAL) entry.sortedLogs.sumOf { it.value * (it.weight ?: 0.0) }.takeIf { it > 0 } else null
}

data class SessionSummary(val data: SessionWithExercises, val exercises: List<ExerciseSummary>) {
    val personalBests: Int get() = exercises.count { it.isPersonalBest }
    val amrapScore: AmrapScore? get() =
        if (data.session.structureSnapshot == SessionStructure.AMRAP) ActiveSessionUi.amrapScore(data.sortedExercises) else null
}

@HiltViewModel
class SessionDetailViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val repository: SessionRepository,
) : ViewModel() {
    private val route = savedStateHandle.toRoute<SessionDetailRoute>()
    val sessionId = route.sessionId
    val justFinished = route.justFinished

    private val _deleted = Channel<Unit>(Channel.BUFFERED)
    val deleted = _deleted.receiveAsFlow()

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    val summary: StateFlow<SessionSummary?> = repository.observeWithExercises(sessionId).mapLatest { data ->
        data ?: return@mapLatest null
        SessionSummary(
            data = data,
            exercises = data.sortedExercises.map { e ->
                val logs = e.sortedLogs
                val values = logs.map { it.value }
                val score = { l: SetLog -> Records.score(e.exercise.loadType, e.exercise.targetType, l.value, l.weight) }
                val best = logs.maxWithOrNull(compareBy<SetLog>(score).thenBy { it.weight ?: 0.0 })
                val previous = repository.records(e.exercise.id, excludeSessionId = sessionId)
                ExerciseSummary(
                    entry = e,
                    values = values,
                    total = values.sum(),
                    bestInSession = best,
                    bestScore = best?.let(score),
                    previousBestScore = previous.best?.let { Records.score(e.exercise.loadType, e.exercise.targetType, it.value, it.weight) },
                    maxWeight = logs.mapNotNull { it.weight }.filter { it > 0 }.maxOrNull(),
                    previousMaxWeight = previous.maxWeight,
                )
            },
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun setValue(sessionExerciseId: Long, setIndex: Int, value: Int, weight: Double? = null) = viewModelScope.launch {
        repository.logSet(sessionExerciseId, setIndex, value.coerceAtLeast(0), weight)
    }

    fun removeSet(sessionExerciseId: Long, setIndex: Int) = viewModelScope.launch {
        repository.deleteSet(sessionExerciseId, setIndex)
    }

    fun saveDetails(rpe: Int?, notes: String?) = viewModelScope.launch { repository.updateDetails(sessionId, rpe, notes) }

    fun setVariant(sessionExerciseId: Long, variant: String) = viewModelScope.launch { repository.setVariant(sessionExerciseId, variant) }

    fun delete() = viewModelScope.launch {
        repository.delete(sessionId)
        _deleted.send(Unit)
    }
}
