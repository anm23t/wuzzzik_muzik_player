package org.muzzzlo.player.feature.player

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.muzzzlo.player.core.model.NonStopBans
import org.muzzzlo.player.core.model.PlayerController
import org.muzzzlo.player.core.model.SettingsRepository
import javax.inject.Inject

/**
 * Non-stop in the player (tasks 2.9.5, 2.9.6): the switch of the queue, the same setting as in the settings, so it
 * can be turned on where the end of the queue is seen; and the cross on a track non-stop added, which keeps the track
 * out of non-stop and moves on. The playback service adds the tracks.
 */
@HiltViewModel
class NonStopViewModel
    @Inject
    constructor(
        private val settings: SettingsRepository,
        private val player: PlayerController,
        private val bans: NonStopBans,
    ) : ViewModel() {
        val enabled: StateFlow<Boolean> =
            settings.settings.map { it.nonStop }.stateIn(viewModelScope, SharingStarted.Eagerly, false)

        /** The playing track was added by non-stop: the player shows the cross. */
        val isCurrentNonStop: StateFlow<Boolean> =
            player.state.map { it.isCurrentNonStop }.stateIn(viewModelScope, SharingStarted.Eagerly, false)

        fun onEnabledChanged(enabled: Boolean) {
            viewModelScope.launch { settings.setNonStop(enabled) }
        }

        /** The cross: non-stop does not suggest the playing track again, and the player moves on to the next one. */
        fun onDontSuggest() {
            val state = player.state.value
            val track = state.currentTrack ?: return
            if (!state.isCurrentNonStop) return
            viewModelScope.launch { bans.ban(track.id) }
            player.next()
        }
    }
