package com.kalist.training.ui.history

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.kalist.training.data.db.Exercise
import com.kalist.training.data.db.ExerciseSetRow
import com.kalist.training.data.db.LoadType
import com.kalist.training.data.repo.ExerciseRepository
import com.kalist.training.data.repo.SessionRepository
import com.kalist.training.ui.navigation.ExerciseHistoryRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.stateIn
import java.time.LocalDate
import javax.inject.Inject

/** One past session of the exercise. */
data class HistoryEntry(
    val sessionId: Long,
    val date: LocalDate,
    val variant: String?,
    val values: List<Int>,
    val weights: List<Double?> = emptyList(),
    /** Charted in kg (heaviest load) instead of reps/seconds. */
    val byWeight: Boolean = false,
) {
    val best: Int get() = values.max()
    val total: Int get() = values.sum()
    val maxWeight: Double get() = weights.maxOfOrNull { it ?: 0.0 } ?: 0.0
    val chartValue: Double get() = if (byWeight) maxWeight else best.toDouble()
}

data class HistoryUi(val exercise: Exercise, val entries: List<HistoryEntry>) {
    val byWeight: Boolean get() = entries.firstOrNull()?.byWeight == true
    val allTimeBest: HistoryEntry? get() = entries.maxWithOrNull(compareBy<HistoryEntry> { it.chartValue }.thenByDescending { it.date })
}

object History {
    /** External loads are charted by heaviest weight once any set has a weight. */
    fun group(rows: List<ExerciseSetRow>, loadType: LoadType = LoadType.BODYWEIGHT): List<HistoryEntry> {
        val byWeight = loadType == LoadType.EXTERNAL && rows.any { (it.weight ?: 0.0) > 0 }
        return rows.groupBy { it.sessionId }.map { (id, sets) ->
            val sorted = sets.sortedBy { it.setIndex }
            HistoryEntry(id, sets.first().date, sets.first().variant, sorted.map { it.value }, sorted.map { it.weight }, byWeight)
        }.sortedWith(compareBy({ it.date }, { it.sessionId }))
    }
}

@HiltViewModel
class ExerciseHistoryViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    exercises: ExerciseRepository,
    sessions: SessionRepository,
) : ViewModel() {
    private val exerciseId = savedStateHandle.toRoute<ExerciseHistoryRoute>().exerciseId

    val ui: StateFlow<HistoryUi?> = combine(exercises.observe(exerciseId).filterNotNull(), sessions.observeHistory(exerciseId)) { e, rows ->
        HistoryUi(e, History.group(rows, e.loadType))
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
}
