package org.muzzzlo.player.core.model

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource

/** The track volume slider and stored values (task 2.9.4). */
class TrackVolumeTest {
    @ParameterizedTest(name = "{0} -> {1}")
    @CsvSource(
        "0, 0",
        "2.4, 0",
        "2.5, 5",
        "-2.6, -5",
        "37, 35",
        "38, 40",
        "120, 120",
        "125, 120",
        "-500, -120",
    )
    fun `the slider snaps to half a decibel within the range`(
        raw: Float,
        expected: Int,
    ) {
        assertEquals(expected, TrackVolume.snap(raw))
    }

    @Test
    fun `a slider value that is not a number is 0`() = assertEquals(0, TrackVolume.snap(Float.NaN))

    @Test
    fun `stored values are brought into range and steps`() {
        assertEquals(35, TrackVolume.clamp(33))
        assertEquals(-120, TrackVolume.clamp(-1000))
        assertEquals(-3.5f, TrackVolume.toDb(-35))
    }
}
