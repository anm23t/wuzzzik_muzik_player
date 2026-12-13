package org.muzzzlo.player.feature.tageditor

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import org.muzzzlo.player.core.designsystem.component.RoundIconButton
import org.muzzzlo.player.core.designsystem.component.WaveformBar
import org.muzzzlo.player.core.designsystem.theme.MuzzzloDimens
import org.muzzzlo.player.core.model.Waveform
import org.muzzzlo.player.core.designsystem.R as DesignR

/**
 * The waveform of the track to drag the position along (task 2.9.9, no mockup, the waveform of the player) and under
 * it: 3 s back, play or pause, 3 s forward. Without the peaks the plain bar of [WaveformBar] is dragged.
 */
@Composable
internal fun SyncTransport(
    state: LyricsSyncState,
    viewModel: LyricsSyncViewModel,
) {
    val duration = state.playback.durationMs.takeIf { state.playingThisTrack && it > 0 }
    val peaks = state.peaks
    val levels = remember(peaks) { peaks?.let { p -> { count: Int -> Waveform.bars(p, count) } } }
    WaveformBar(
        progress = duration?.let { (state.playback.positionMs.toFloat() / it).coerceIn(0f, 1f) } ?: 0f,
        levels = levels,
        onSeek = duration?.let { length -> { share: Float -> viewModel.onSeek((share * length).toLong()) } },
    )
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(MuzzzloDimens.ContentGap, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RoundIconButton(
            icon = DesignR.drawable.ic_skip_back,
            contentDescription = stringResource(R.string.sync_rewind),
            onClick = { viewModel.onSkip(forward = false) },
            enabled = state.playingThisTrack,
        )
        val playing = state.playingThisTrack && state.playback.isPlaying
        RoundIconButton(
            icon = if (playing) DesignR.drawable.ic_pause else DesignR.drawable.ic_play,
            contentDescription = stringResource(if (playing) R.string.sync_pause else R.string.sync_play),
            onClick = viewModel::onPlayPause,
            accented = true,
            enabled = state.playingThisTrack,
        )
        RoundIconButton(
            icon = DesignR.drawable.ic_skip_forward,
            contentDescription = stringResource(R.string.sync_forward),
            onClick = { viewModel.onSkip(forward = true) },
            enabled = state.playingThisTrack,
        )
    }
}
