package com.kalist.training.ui.volume

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kalist.training.data.repo.SessionRepository
import com.kalist.training.domain.Volume
import com.kalist.training.domain.WeekVolume
import com.kalist.training.domain.WeeklyStats
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import java.time.Clock
import java.time.LocalDate
import javax.inject.Inject

data class VolumeUi(val weekStart: LocalDate, val isCurrentWeek: Boolean, val volume: WeekVolume, val previous: WeekVolume)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class VolumeViewModel @Inject constructor(sessions: SessionRepository, private val clock: Clock) : ViewModel() {
    private val currentWeek get() = WeeklyStats.weekStart(LocalDate.now(clock))
    private val week = MutableStateFlow(currentWeek)

    /** The selected week and the one before it (for the comparison). */
    val ui: StateFlow<VolumeUi?> = week.flatMapLatest { start ->
        sessions.observeWorkSets(start.minusWeeks(1), start.plusDays(6)).map { rows ->
            VolumeUi(
                weekStart = start,
                isCurrentWeek = start == currentWeek,
                volume = Volume.of(rows.filter { !it.date.isBefore(start) }),
                previous = Volume.of(rows.filter { it.date.isBefore(start) }),
            )
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun previousWeek() { week.value = week.value.minusWeeks(1) }
    fun nextWeek() { if (week.value < currentWeek) week.value = week.value.plusWeeks(1) }
}
