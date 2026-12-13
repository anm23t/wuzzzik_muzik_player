package org.muzzzlo.player.core.playback

import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import androidx.media3.common.util.UnstableApi
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import org.muzzzlo.player.core.model.NonStop
import org.muzzzlo.player.core.model.NonStopSource

/**
 * Carries out non-stop in the playback service (task 2.9.5), so it works with the screen off: when the queue is about
 * to end ([NonStop.needsMore]), it asks [source] for tracks and adds them at the end, marked ([isNonStop]). A queue
 * that already ended while the tracks were picked goes on with the first of them. All calls come on the looper of
 * [player]; [scope] runs on it too.
 */
@UnstableApi
internal class NonStopDriver(
    private val player: Player,
    private val source: NonStopSource,
    private val scope: CoroutineScope,
) : Player.Listener {
    private var picking: Job? = null

    /** The setting; turning it on near the end of the queue adds tracks at once. */
    var enabled: Boolean = false
        set(value) {
            field = value
            if (value) check() else picking?.cancel()
        }

    fun start() = player.addListener(this)

    fun stop() {
        picking?.cancel()
        player.removeListener(this)
    }

    override fun onMediaItemTransition(
        mediaItem: MediaItem?,
        reason: Int,
    ) = check()

    override fun onTimelineChanged(
        timeline: Timeline,
        reason: Int,
    ) = check()

    override fun onRepeatModeChanged(repeatMode: Int) = check()

    override fun onPlaybackStateChanged(playbackState: Int) {
        if (playbackState == Player.STATE_ENDED) check()
    }

    private fun check() {
        if (picking?.isActive == true) return
        val needed =
            NonStop.needsMore(
                enabled,
                player.repeatMode.toRepeatMode(),
                player.mediaItemCount,
                player.currentMediaItemIndex,
            )
        if (!needed) return
        val queue = (0 until player.mediaItemCount).mapNotNull { player.getMediaItemAt(it).toTrack() }
        picking =
            scope.launch {
                // A failure leaves the queue as it is; the next change of the queue tries again.
                val tracks = runCatching { source.pick(queue) }.getOrDefault(emptyList())
                if (tracks.isEmpty() || !enabled || player.repeatMode != Player.REPEAT_MODE_OFF) return@launch
                val first = player.mediaItemCount
                val ended = player.playbackState == Player.STATE_ENDED
                player.addMediaItems(tracks.map { it.toMediaItem(nonStop = true) })
                if (ended) {
                    player.seekTo(first, 0)
                    player.play()
                }
            }
    }
}
