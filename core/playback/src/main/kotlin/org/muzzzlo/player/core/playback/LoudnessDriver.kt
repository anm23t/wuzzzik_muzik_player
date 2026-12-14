package org.muzzzlo.player.core.playback

import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import org.muzzzlo.player.core.model.LoudnessScheduler
import org.muzzzlo.player.core.model.ReplayGainMode
import org.muzzzlo.player.core.model.Track

/**
 * Asks for the loudness of a track that starts without a gain in its tags and without a measurement (task 2.10.3).
 * A track is asked for once in the life of the service. All calls come on the looper of the player.
 */
@UnstableApi
internal class LoudnessDriver(
    private val scheduler: LoudnessScheduler,
) : Player.Listener {
    var mode: ReplayGainMode = ReplayGainMode.OFF

    /** Ids of the tracks that have a measurement. */
    var measured: Set<Long> = emptySet()

    /** Ids of the tracks whose file gave no loudness: asking again would start a worker that does nothing. */
    var failed: Set<Long> = emptySet()

    private val asked = HashSet<Long>()

    override fun onMediaItemTransition(
        mediaItem: MediaItem?,
        reason: Int,
    ) {
        mediaItem?.toTrack()?.let(::onTrack)
    }

    fun onTrack(track: Track) {
        val settled = track.id in measured || track.id in failed
        val needed = mode != ReplayGainMode.OFF && !track.replayGain.hasGain && !settled
        if (needed && asked.add(track.id)) scheduler.measureTrack(track.id)
    }
}
