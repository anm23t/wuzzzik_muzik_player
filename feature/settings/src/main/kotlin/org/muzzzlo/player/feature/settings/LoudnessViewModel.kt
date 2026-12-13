package org.muzzzlo.player.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.muzzzlo.player.core.model.LoudnessCounts
import org.muzzzlo.player.core.model.LoudnessRepository
import org.muzzzlo.player.core.model.LoudnessRun
import org.muzzzlo.player.core.model.LoudnessScheduler
import javax.inject.Inject

/** State of the row "Measure library loudness". */
data class LoudnessRowState(
    val run: LoudnessRun = LoudnessRun.Idle,
    val counts: LoudnessCounts = LoudnessCounts(),
    val confirmStop: Boolean = false,
) {
    /** A run is asked for and not finished, so the row stops it. */
    val isActive: Boolean get() = run is LoudnessRun.Running || run == LoudnessRun.WaitingForCharging
}

/** The measuring of the library in the settings (task 2.10.3). */
@HiltViewModel
class LoudnessViewModel
    @Inject
    constructor(
        private val scheduler: LoudnessScheduler,
        repository: LoudnessRepository,
    ) : ViewModel() {
        private val local = MutableStateFlow(LoudnessRowState())
        val state: StateFlow<LoudnessRowState> = local.asStateFlow()

        init {
            viewModelScope.launch {
                scheduler.observeLibraryRun().collect { run ->
                    // A run that ended on its own takes the question about stopping it with it.
                    local.update {
                        val next = it.copy(run = run)
                        next.copy(confirmStop = next.confirmStop && next.isActive)
                    }
                }
            }
            viewModelScope.launch {
                repository.observeCounts().collect { counts -> local.update { it.copy(counts = counts) } }
            }
        }

        fun onRowClicked() {
            if (local.value.isActive) local.update { it.copy(confirmStop = true) } else scheduler.startLibrary()
        }

        fun onStopConfirmed() {
            local.update { it.copy(confirmStop = false) }
            scheduler.cancelLibrary()
        }

        fun onStopDismissed() = local.update { it.copy(confirmStop = false) }
    }
