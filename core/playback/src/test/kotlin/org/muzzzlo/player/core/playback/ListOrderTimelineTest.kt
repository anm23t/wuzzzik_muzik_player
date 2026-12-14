package org.muzzzlo.player.core.playback

import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class ListOrderTimelineTest {
    /** A queue of [size] items whose own shuffle order is [shuffled], like the hidden order of a deck. */
    private class ShuffledTimeline(
        private val size: Int,
        private val shuffled: List<Int>,
    ) : Timeline() {
        override fun getWindowCount() = size

        override fun getPeriodCount() = size

        override fun getWindow(
            windowIndex: Int,
            window: Window,
            defaultPositionProjectionUs: Long,
        ): Window = throw UnsupportedOperationException()

        override fun getPeriod(
            periodIndex: Int,
            period: Period,
            setIds: Boolean,
        ): Period = throw UnsupportedOperationException()

        override fun getIndexOfPeriod(uid: Any) = C.INDEX_UNSET

        override fun getUidOfPeriod(periodIndex: Int): Any = periodIndex

        override fun getFirstWindowIndex(shuffleModeEnabled: Boolean) = if (shuffleModeEnabled) shuffled.first() else 0

        override fun getLastWindowIndex(shuffleModeEnabled: Boolean) =
            if (shuffleModeEnabled) shuffled.last() else size - 1

        override fun getNextWindowIndex(
            windowIndex: Int,
            repeatMode: Int,
            shuffleModeEnabled: Boolean,
        ): Int {
            if (!shuffleModeEnabled) return super.getNextWindowIndex(windowIndex, repeatMode, false)
            return shuffled.getOrNull(shuffled.indexOf(windowIndex) + 1) ?: C.INDEX_UNSET
        }

        override fun getPreviousWindowIndex(
            windowIndex: Int,
            repeatMode: Int,
            shuffleModeEnabled: Boolean,
        ): Int {
            if (!shuffleModeEnabled) return super.getPreviousWindowIndex(windowIndex, repeatMode, false)
            return shuffled.getOrNull(shuffled.indexOf(windowIndex) - 1) ?: C.INDEX_UNSET
        }
    }

    // Items 3 and 4 were added at the end (non-stop); the deck's hidden order put them among the others.
    private val deck = ShuffledTimeline(5, shuffled = listOf(2, 4, 0, 3, 1))
    private val timeline = ListOrderTimeline(deck)

    @Test
    fun `the hidden order of the deck would jump to an added item`() {
        assertEquals(4, deck.getNextWindowIndex(2, Player.REPEAT_MODE_OFF, true))
    }

    @Test
    fun `with shuffle on next and previous follow the list`() {
        val off = Player.REPEAT_MODE_OFF
        assertEquals(3, timeline.getNextWindowIndex(2, off, true))
        assertEquals(1, timeline.getPreviousWindowIndex(2, off, true))
        assertEquals(C.INDEX_UNSET, timeline.getNextWindowIndex(4, off, true))
        assertEquals(C.INDEX_UNSET, timeline.getPreviousWindowIndex(0, off, true))
    }

    @Test
    fun `with shuffle on the list starts at its first item and ends at its last`() {
        assertEquals(0, timeline.getFirstWindowIndex(true))
        assertEquals(4, timeline.getLastWindowIndex(true))
    }

    @Test
    fun `repeat all wraps around in list order`() {
        assertEquals(0, timeline.getNextWindowIndex(4, Player.REPEAT_MODE_ALL, true))
        assertEquals(4, timeline.getPreviousWindowIndex(0, Player.REPEAT_MODE_ALL, true))
    }

    @Test
    fun `repeat one stays on the item`() {
        assertEquals(2, timeline.getNextWindowIndex(2, Player.REPEAT_MODE_ONE, true))
    }
}
