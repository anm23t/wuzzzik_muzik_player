package org.muzzzlo.player.core.playback

import kotlinx.coroutines.flow.emptyFlow
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import org.muzzzlo.player.core.model.LoudnessRun
import org.muzzzlo.player.core.model.LoudnessScheduler
import org.muzzzlo.player.core.model.ReplayGainInfo
import org.muzzzlo.player.core.model.ReplayGainMode
import org.muzzzlo.player.core.model.Track

class LoudnessDriverTest {
    private val asked = mutableListOf<Long>()
    private val driver =
        LoudnessDriver(
            object : LoudnessScheduler {
                override fun startLibrary() = Unit

                override fun cancelLibrary() = Unit

                override fun measureTrack(trackId: Long) {
                    asked += trackId
                }

                override fun observeLibraryRun() = emptyFlow<LoudnessRun>()
            },
        )

    private fun track(gain: Float? = null) =
        Track(
            id = 1,
            uri = "content://1",
            title = "Song",
            artists = emptyList(),
            albumId = null,
            albumTitle = null,
            durationMs = 1000,
            trackNumber = null,
            replayGain = ReplayGainInfo(trackGainDb = gain),
        )

    @ParameterizedTest(name = "mode {0}, gain {1}, measured {2} -> {3}")
    @CsvSource(
        nullValues = ["null"],
        value = [
            "TRACK, null, false, true",
            "AUTO, null, false, true",
            "TRACK, -3, false, false",
            "TRACK, null, true, false",
            "OFF, null, false, false",
        ],
    )
    fun `asks for a track without tags and measurement while ReplayGain is on`(
        mode: ReplayGainMode,
        gain: Float?,
        measured: Boolean,
        expected: Boolean,
    ) {
        driver.mode = mode
        driver.measured = if (measured) setOf(1) else emptySet()

        driver.onTrack(track(gain))

        assertEquals(if (expected) listOf(1L) else emptyList(), asked)
    }

    @Test
    fun `a repeated track is asked for once`() {
        driver.mode = ReplayGainMode.TRACK

        repeat(3) { driver.onTrack(track()) }

        assertEquals(listOf(1L), asked)
    }

    @Test
    fun `a track whose file gave no loudness is not asked for again`() {
        driver.mode = ReplayGainMode.TRACK
        driver.failed = setOf(1)

        driver.onTrack(track())

        assertEquals(emptyList<Long>(), asked)
    }
}
