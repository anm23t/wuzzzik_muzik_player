package org.muzzzlo.player.feature.player

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.muzzzlo.player.core.model.SettingsRepository
import javax.inject.Inject

/**
 * The non-stop switch of the queue (task 2.9.5): the same setting as in the settings, so it can be turned on where
 * the end of the queue is seen. The playback service adds the tracks.
 */
@HiltViewModel
class NonStopViewModel
    @Inject
    constructor(
        private val settings: SettingsRepository,
    ) : ViewModel() {
        val enabled: StateFlow<Boolean> =
            settings.settings.map { it.nonStop }.stateIn(viewModelScope, SharingStarted.Eagerly, false)

        fun onEnabledChanged(enabled: Boolean) {
            viewModelScope.launch { settings.setNonStop(enabled) }
        }
    }
