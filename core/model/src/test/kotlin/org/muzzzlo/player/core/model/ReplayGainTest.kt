package org.muzzzlo.player.core.model

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.Arguments
import org.junit.jupiter.params.provider.CsvSource
import org.junit.jupiter.params.provider.MethodSource

class ReplayGainTest {
    @ParameterizedTest(name = "{0}")
    @MethodSource("cases")
    fun `factor follows mode, tags and clip protection`(
        @Suppress("UNUSED_PARAMETER") name: String,
        settings: ReplayGainSettings,
        info: ReplayGainInfo,
        albumInOrder: Boolean,
        expectedDb: Float,
    ) {
        assertEquals(ReplayGain.dbToLinear(expectedDb), ReplayGain.factor(settings, info, albumInOrder), TOLERANCE)
    }

    @ParameterizedTest(name = "mode {0}: tags {1}/{2}, measured {3}/{4} -> {5} dB")
    @CsvSource(
        nullValues = ["null"],
        value = [
            "TRACK, -3, null, null, null, -3",
            "TRACK, null, null, -9, null, -9",
            "TRACK, -3, null, -9, null, -3",
            "TRACK, null, -5, -9, null, -5",
            "TRACK, null, null, null, null, -6",
            "ALBUM, null, null, -9, null, -9",
            "ALBUM, null, null, -9, -7, -7",
            "ALBUM, -3, null, -9, -7, -3",
        ],
    )
    fun `the gain comes from the tags, then the measurement, then the untagged gain`(
        mode: ReplayGainMode,
        tagTrack: Float?,
        tagAlbum: Float?,
        measuredTrack: Float?,
        measuredAlbum: Float?,
        expectedDb: Float,
    ) {
        val tags = ReplayGainInfo(trackGainDb = tagTrack, albumGainDb = tagAlbum)
        val measured =
            measuredTrack?.let { ReplayGainInfo(trackGainDb = it, albumGainDb = measuredAlbum) }

        val factor = ReplayGain.factor(ReplayGainSettings(mode = mode), tags.orMeasured(measured), true)

        assertEquals(ReplayGain.dbToLinear(expectedDb), factor, TOLERANCE)
    }

    @Test
    fun `a measured value does nothing with ReplayGain off`() {
        val info = ReplayGainInfo.NONE.orMeasured(ReplayGainInfo(trackGainDb = -9f))

        assertEquals(1f, ReplayGain.factor(ReplayGainSettings(mode = ReplayGainMode.OFF), info, false), TOLERANCE)
    }

    @Test
    fun `clip protection keeps the peak at full scale`() {
        val info = ReplayGainInfo(trackGainDb = 6f, trackPeak = 0.8f)
        assertEquals(1.25f, ReplayGain.factor(ReplayGainSettings(mode = ReplayGainMode.TRACK), info, false), TOLERANCE)
    }

    @Test
    fun `clip protection never raises the gain`() {
        val info = ReplayGainInfo(trackGainDb = -6f, trackPeak = 0.5f)
        val factor = ReplayGain.factor(ReplayGainSettings(mode = ReplayGainMode.TRACK), info, false)
        assertEquals(ReplayGain.dbToLinear(-6f), factor, TOLERANCE)
    }

    @Test
    fun `peak over full scale lowers the gain below one`() {
        val info = ReplayGainInfo(trackGainDb = 0f, trackPeak = 1.25f)
        assertEquals(0.8f, ReplayGain.factor(ReplayGainSettings(mode = ReplayGainMode.TRACK), info, false), TOLERANCE)
    }

    @Test
    fun `a track volume adds to the gain and applies also with ReplayGain off`() {
        val info = ReplayGainInfo(trackGainDb = -3f)
        val track = ReplayGainSettings(mode = ReplayGainMode.TRACK)
        assertEquals(ReplayGain.dbToLinear(3f), ReplayGain.factor(track, info, false, offsetDb = 6f), TOLERANCE)
        assertEquals(ReplayGain.dbToLinear(-9f), ReplayGain.factor(track, info, false, offsetDb = -6f), TOLERANCE)
        val off = ReplayGainSettings(mode = ReplayGainMode.OFF)
        assertEquals(ReplayGain.dbToLinear(4.5f), ReplayGain.factor(off, info, false, offsetDb = 4.5f), TOLERANCE)
    }

    @Test
    fun `clip protection stops a raise at the peak but never lowers the ReplayGain`() {
        val track = ReplayGainSettings(mode = ReplayGainMode.TRACK)
        // A quiet track with a peak of 0.5: at most twice as loud.
        val quiet = ReplayGainInfo(trackGainDb = 0f, trackPeak = 0.5f)
        assertEquals(2f, ReplayGain.factor(track, quiet, false, offsetDb = 12f), TOLERANCE)
        assertEquals(ReplayGain.dbToLinear(3f), ReplayGain.factor(track, quiet, false, offsetDb = 3f), TOLERANCE)
        // A peak at full scale: a raise stops at 0 dB, a cut still works.
        val loud = ReplayGainInfo(trackGainDb = -3f, trackPeak = 1f)
        assertEquals(1f, ReplayGain.factor(track, loud, false, offsetDb = 6f), TOLERANCE)
        assertEquals(ReplayGain.dbToLinear(-6f), ReplayGain.factor(track, loud, false, offsetDb = -3f), TOLERANCE)
        // Without clip protection the raise is whole.
        val free = track.copy(clipProtection = false)
        assertEquals(ReplayGain.dbToLinear(3f), ReplayGain.factor(free, loud, false, offsetDb = 6f), TOLERANCE)
    }

    @Test
    fun `decibels to linear`() {
        assertEquals(1f, ReplayGain.dbToLinear(0f), TOLERANCE)
        assertEquals(10f, ReplayGain.dbToLinear(20f), TOLERANCE)
        assertEquals(0.5012f, ReplayGain.dbToLinear(-6f), TOLERANCE)
    }

    @ParameterizedTest
    @CsvSource(
        "0, 0",
        "0.2, 0",
        "0.3, 0.5",
        "-6.24, -6",
        "-6.26, -6.5",
        "15, 15",
        "15.5, 15",
        "-20, -15",
        "NaN, 0",
    )
    fun `preamp is stepped and clamped`(
        input: Float,
        expected: Float,
    ) {
        assertEquals(expected, ReplayGainSettings(preampDb = input).clamped().preampDb)
    }

    @ParameterizedTest
    @CsvSource("-6, -6", "0, 0", "3, 0", "-15, -15", "-16, -15", "-0.7, -0.5")
    fun `untagged gain is stepped and clamped to non-positive values`(
        input: Float,
        expected: Float,
    ) {
        assertEquals(expected, ReplayGainSettings(untaggedGainDb = input).clamped().untaggedGainDb)
    }

    @Test
    fun `defaults match ARCHITECTURE section 9`() {
        val settings = ReplayGainSettings()
        assertEquals(ReplayGainMode.AUTO, settings.mode)
        assertEquals(0f, settings.preampDb)
        assertEquals(-6f, settings.untaggedGainDb)
        assertEquals(true, settings.clipProtection)
    }

    companion object {
        private const val TOLERANCE = 1e-4f
        private val noClip = ReplayGainSettings(clipProtection = false)
        private val both = ReplayGainInfo(trackGainDb = -3f, trackPeak = 0.5f, albumGainDb = -5f, albumPeak = 0.6f)

        private fun case(
            name: String,
            settings: ReplayGainSettings,
            info: ReplayGainInfo,
            albumInOrder: Boolean,
            expectedDb: Float,
        ) = Arguments.of(name, settings, info, albumInOrder, expectedDb)

        @JvmStatic
        fun cases(): List<Arguments> =
            listOf(
                case("off ignores tags", noClip.copy(mode = ReplayGainMode.OFF), both, true, 0f),
                case(
                    "off ignores untagged gain",
                    noClip.copy(mode = ReplayGainMode.OFF),
                    ReplayGainInfo.NONE,
                    false,
                    0f,
                ),
                case("track", noClip.copy(mode = ReplayGainMode.TRACK), both, true, -3f),
                case("album", noClip.copy(mode = ReplayGainMode.ALBUM), both, false, -5f),
                case("auto, album in order", noClip, both, true, -5f),
                case("auto, shuffled or mixed", noClip, both, false, -3f),
                case(
                    "album mode, only track gain",
                    noClip.copy(mode = ReplayGainMode.ALBUM),
                    only(track = -2f),
                    true,
                    -2f,
                ),
                case(
                    "track mode, only album gain",
                    noClip.copy(mode = ReplayGainMode.TRACK),
                    only(album = -4f),
                    false,
                    -4f,
                ),
                case("no tags use the untagged gain", noClip, ReplayGainInfo.NONE, true, -6f),
                case("peak alone is no gain", noClip, ReplayGainInfo(trackPeak = 0.9f), false, -6f),
                case("preamp adds to the tag", noClip.copy(preampDb = 4.5f), both, false, 1.5f),
                case("preamp skips untagged files", noClip.copy(preampDb = 4.5f), ReplayGainInfo.NONE, false, -6f),
                case("lowest preamp", noClip.copy(mode = ReplayGainMode.TRACK, preampDb = -15f), both, false, -18f),
                case("highest preamp", noClip.copy(mode = ReplayGainMode.TRACK, preampDb = 15f), both, false, 12f),
                case("untagged gain 0", noClip.copy(untaggedGainDb = 0f), ReplayGainInfo.NONE, false, 0f),
                case("positive gain without peak", ReplayGainSettings(), only(track = 8f), false, 8f),
                case(
                    "zero peak is ignored",
                    ReplayGainSettings(),
                    ReplayGainInfo(trackGainDb = 8f, trackPeak = 0f),
                    false,
                    8f,
                ),
                case(
                    "clip uses album peak in album mode",
                    ReplayGainSettings(),
                    both.copy(albumGainDb = 10f),
                    true,
                    4.437f,
                ),
            )

        private fun only(
            track: Float? = null,
            album: Float? = null,
        ) = ReplayGainInfo(trackGainDb = track, albumGainDb = album)
    }
}
