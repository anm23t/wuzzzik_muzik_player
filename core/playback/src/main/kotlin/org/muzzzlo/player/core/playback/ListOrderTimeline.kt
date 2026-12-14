package org.muzzzlo.player.core.playback

import androidx.media3.common.Timeline
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.source.ForwardingTimeline

/**
 * A deck's timeline whose order is the list order, shuffle or not (task 2.5.3).
 *
 * The decks keep their own random shuffle order even with shuffle off, and new items are put into it at random
 * places. [CrossfadePlayer] reports shuffle on to controllers, so with the deck's timeline as it is, "Next" and
 * "Previous" (in the app, the notification, a headset) followed that hidden order and not the queue on screen, and
 * non-stop tracks came up before the queue ended. Here the flag is ignored: the queue as reordered by the app is the
 * only order there is.
 */
@UnstableApi
internal class ListOrderTimeline(
    timeline: Timeline,
) : ForwardingTimeline(timeline) {
    override fun getNextWindowIndex(
        windowIndex: Int,
        repeatMode: Int,
        shuffleModeEnabled: Boolean,
    ): Int = timeline.getNextWindowIndex(windowIndex, repeatMode, false)

    override fun getPreviousWindowIndex(
        windowIndex: Int,
        repeatMode: Int,
        shuffleModeEnabled: Boolean,
    ): Int = timeline.getPreviousWindowIndex(windowIndex, repeatMode, false)

    override fun getFirstWindowIndex(shuffleModeEnabled: Boolean): Int = timeline.getFirstWindowIndex(false)

    override fun getLastWindowIndex(shuffleModeEnabled: Boolean): Int = timeline.getLastWindowIndex(false)
}
