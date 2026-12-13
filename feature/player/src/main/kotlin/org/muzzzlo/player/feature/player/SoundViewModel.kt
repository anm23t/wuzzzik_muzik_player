package org.muzzzlo.player.feature.player

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.muzzzlo.player.core.model.PlayerController
import org.muzzzlo.player.core.model.SettingsRepository
import org.muzzzlo.player.core.model.SoundPreset
import org.muzzzlo.player.core.model.SoundSettings
import org.muzzzlo.player.core.model.TrackVolume
import org.muzzzlo.player.core.model.TrackVolumeRepository
import javax.inject.Inject

/** What the sound dialog reports back; every change applies at once. */
internal class SoundActions(
    val onTrackVolume: (Float) -> Unit,
    val onResetTrackVolume: () -> Unit,
    val onTuning: (Float) -> Unit,
    val onSpeed: (Float) -> Unit,
    val onPreset: (SoundPreset) -> Unit,
    val onResetTuning: () -> Unit,
    val onResetSpeed: () -> Unit,
)

/**
 * The volume the user set for the current track (task 2.9.4), in tenths of a decibel ([TrackVolume]).
 */
data class TrackVolumeUi(
    val trackId: Long,
    val tenths: Int,
)

/**
 * The tuning and speed controls of the big player (task 2.7.2, decision 015): the "Sound" button and its dialog.
 * Every change is stored at once, the playback service plays it while the slider still moves. The rules are
 * [SoundSettings]; a slider move that ends on the same snapped value stores nothing. The dialog also holds the volume
 * of the current track (task 2.9.4), which the playback service applies while the slider moves.
 */
@HiltViewModel
class SoundViewModel
    @Inject
    constructor(
        private val settings: SettingsRepository,
        private val player: PlayerController,
        private val volumes: TrackVolumeRepository,
    ) : ViewModel() {
        private val sound = MutableStateFlow(SoundSettings())

        /** The last value the slider stored, shown before the database gives it back. */
        private val movedVolume = MutableStateFlow<TrackVolumeUi?>(null)

        /** The volume of the current track; null while nothing plays. */
        val trackVolume: StateFlow<TrackVolumeUi?> =
            combine(
                player.state.map { it.currentTrack?.id }.distinctUntilChanged(),
                volumes.observeOffsets(),
                movedVolume,
            ) { trackId, offsets, moved ->
                trackId?.let { id -> moved?.takeIf { it.trackId == id } ?: TrackVolumeUi(id, offsets[id] ?: 0) }
            }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

        /** The settings as shown: changes appear here before the store has written them. */
        val state: StateFlow<SoundSettings> = sound.asStateFlow()

        init {
            viewModelScope.launch { settings.settings.collect { sound.value = it.sound } }
        }

        /** The tuning slider moved to [rawHz]. */
        fun onTuningMoved(rawHz: Float) = change { it.withTuningSlider(rawHz) }

        /** The speed slider moved to [rawHundredths]; the preset is dropped. */
        fun onSpeedMoved(rawHundredths: Float) = change { it.withSpeedSlider(rawHundredths) }

        /** A preset chip was pressed: the chosen preset again turns it off. */
        fun onPresetPressed(preset: SoundPreset) =
            change { it.withPreset(if (it.preset == preset) SoundPreset.NONE else preset) }

        fun onResetTuning() = change(SoundSettings::resetTuning)

        fun onResetSpeed() = change(SoundSettings::resetSpeed)

        /** The track volume slider moved to [rawTenths]; stored at once, snapped to [TrackVolume.STEP_TENTHS]. */
        fun onTrackVolumeMoved(rawTenths: Float) = setTrackVolume(TrackVolume.snap(rawTenths))

        fun onResetTrackVolume() = setTrackVolume(0)

        private fun setTrackVolume(tenths: Int) {
            val current = trackVolume.value ?: return
            if (current.tenths == tenths) return
            movedVolume.value = TrackVolumeUi(current.trackId, tenths)
            viewModelScope.launch { volumes.setOffset(current.trackId, tenths) }
        }

        private fun change(rule: (SoundSettings) -> SoundSettings) {
            val next = rule(sound.value)
            if (next == sound.value) return
            sound.value = next
            viewModelScope.launch { settings.setSound(next) }
        }
    }
