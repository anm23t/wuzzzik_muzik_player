package org.muzzzlo.player.core.model

import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import org.junit.jupiter.params.provider.ValueSource
import kotlin.math.PI
import kotlin.math.pow
import kotlin.math.sin

class LoudnessMeterTest {
    /** A part of a test signal: a 1000 Hz sine at [dbfs] for [seconds]; null is silence. */
    private data class Part(
        val dbfs: Double?,
        val seconds: Double,
    )

    private fun signal(
        parts: List<Part>,
        sampleRate: Int,
        channels: Int,
    ): FloatArray {
        val frameCounts = parts.map { (it.seconds * sampleRate).toInt() }
        val samples = FloatArray(frameCounts.sum() * channels)
        var frame = 0
        parts.forEachIndexed { index, part ->
            val amplitude = part.dbfs?.let { 10.0.pow(it / 20.0) } ?: 0.0
            repeat(frameCounts[index]) {
                val value = (amplitude * sin(2 * PI * 1000.0 * frame / sampleRate)).toFloat()
                repeat(channels) { channel -> samples[frame * channels + channel] = value }
                frame++
            }
        }
        return samples
    }

    private fun measure(
        parts: List<Part>,
        sampleRate: Int = 48_000,
        channels: Int = 2,
        chunkFrames: Int = Int.MAX_VALUE,
    ): TrackLoudness? {
        val samples = signal(parts, sampleRate, channels)
        val frames = samples.size / channels
        val meter = LoudnessMeter(sampleRate, channels)
        var done = 0
        while (done < frames) {
            val size = minOf(chunkFrames, frames - done)
            meter.add(samples.copyOfRange(done * channels, (done + size) * channels), size)
            done += size
        }
        return meter.result()
    }

    private fun integrated(
        parts: List<Part>,
        sampleRate: Int = 48_000,
        channels: Int = 2,
    ): Double = checkNotNull(measure(parts, sampleRate, channels)).integratedLufs

    private val case1 = listOf(Part(-23.0, 20.0))
    private val case2 = listOf(Part(-33.0, 20.0))
    private val case3 = listOf(Part(-36.0, 10.0), Part(-23.0, 60.0), Part(-36.0, 10.0))

    @Test
    fun `tech 3341 case 1`() = assertEquals(-23.0, integrated(case1), TOLERANCE)

    @Test
    fun `tech 3341 case 2`() = assertEquals(-33.0, integrated(case2), TOLERANCE)

    @Test
    fun `tech 3341 case 3, the relative gate drops the quiet parts`() =
        assertEquals(-23.0, integrated(case3), TOLERANCE)

    @Test
    fun `tech 3341 case 4, the absolute gate drops the silent parts`() {
        val parts =
            listOf(Part(-72.0, 10.0), Part(-36.0, 10.0), Part(-23.0, 60.0), Part(-36.0, 10.0), Part(-72.0, 10.0))

        assertEquals(-23.0, integrated(parts), TOLERANCE)
    }

    @Test
    fun `tech 3341 case 5`() {
        val parts = listOf(Part(-26.0, 20.0), Part(-20.0, 20.1), Part(-26.0, 20.0))

        assertEquals(-23.0, integrated(parts), TOLERANCE)
    }

    @Test
    fun `mono is 3 dB less than stereo`() = assertEquals(-26.0, integrated(case1, channels = 1), TOLERANCE)

    @ParameterizedTest
    @ValueSource(ints = [44_100, 88_200, 96_000, 192_000])
    fun `any sample rate gives the same loudness`(sampleRate: Int) =
        assertEquals(-23.0, integrated(case1, sampleRate = sampleRate), TOLERANCE)

    @Test
    fun `silence has no loudness`() = assertNull(measure(listOf(Part(null, 10.0))))

    @Test
    fun `a signal shorter than a block has no loudness`() = assertNull(measure(listOf(Part(-23.0, 0.3))))

    @ParameterizedTest
    @ValueSource(ints = [1, 7, 4096])
    fun `the cut into chunks does not matter`(chunkFrames: Int) {
        val whole = checkNotNull(measure(case3)).integratedLufs
        val chunked = checkNotNull(measure(case3, chunkFrames = chunkFrames)).integratedLufs

        assertEquals(whole, chunked, 1e-9)
    }

    @Test
    fun `peak is the largest sample`() {
        val result = checkNotNull(measure(listOf(Part(-6.0, 2.0))))

        assertEquals(0.501f, result.samplePeak, 0.001f)
    }

    @ParameterizedTest(name = "{0} LUFS -> {1} dB")
    @CsvSource("-23, 5.0", "-5, -13.0", "-60, 20.0", "20, -30.0")
    fun `gain brings the track to the reference and is clamped`(
        lufs: Double,
        gain: Float,
    ) {
        assertEquals(gain, TrackLoudness(lufs, 1f, LoudnessHistogram()).gainDb())
    }

    @Test
    fun `album loudness is the gated loudness of all blocks together`() {
        val first = checkNotNull(measure(case1)).histogram
        val second = checkNotNull(measure(case2)).histogram

        assertEquals(-25.6, checkNotNull(Loudness.integrated(first + second)), TOLERANCE)
    }

    @Test
    fun `codec gives back empty, one bin and full histograms`() {
        val one = LoudnessHistogram(IntArray(Loudness.HISTOGRAM_BINS).also { it[750] = 1 })
        val full = LoudnessHistogram(IntArray(Loudness.HISTOGRAM_BINS) { 1 + it * 1000 })
        val huge = LoudnessHistogram(IntArray(Loudness.HISTOGRAM_BINS).also { it[0] = Int.MAX_VALUE })

        for (histogram in listOf(LoudnessHistogram(), one, full, huge)) {
            assertEquals(histogram, LoudnessHistogram.decode(histogram.encode()))
        }
        assertArrayEquals(byteArrayOf(1), LoudnessHistogram().encode())
    }

    @ParameterizedTest(name = "[{0}]")
    @ValueSource(
        strings = [
            "", // no version byte
            "2", // another version
            "1 1", // index without a count
            "1 0 1", // index does not move
            "1 1 0", // empty bin written
            "1 240 6 1", // index 880, past the last bin
            "1 128", // varint cut off
            "1 1 128 128 128 128 128 1", // count does not fit an Int
        ],
    )
    fun `a broken blob decodes as null`(text: String) {
        val bytes = text.split(' ').filter { it.isNotEmpty() }.map { it.toInt().toByte() }.toByteArray()

        assertNull(LoudnessHistogram.decode(bytes))
    }

    @Test
    fun `filter coefficients at 48 kHz are those of BS 1770`() {
        val shelf = KWeighting.kShelf(48_000)
        val highPass = KWeighting.kHighPass(48_000)

        assertEquals(1.53512485958697, shelf.b0, 1e-8)
        assertEquals(-2.69169618940638, shelf.b1, 1e-8)
        assertEquals(1.19839281085285, shelf.b2, 1e-8)
        assertEquals(-1.69065929318241, shelf.a1, 1e-8)
        assertEquals(0.73248077421585, shelf.a2, 1e-8)
        assertEquals(-1.99004745483398, highPass.a1, 1e-8)
        assertEquals(0.99007225036621, highPass.a2, 1e-8)
    }

    @Test
    fun `the surround channels of 5 point 1 weigh more and LFE not at all`() {
        fun only(channel: Int): Double? {
            val mono = signal(case1, 48_000, 1)
            val samples = FloatArray(mono.size * 6)
            mono.forEachIndexed { frame, value -> samples[frame * 6 + channel] = value }
            val meter = LoudnessMeter(48_000, 6)
            meter.add(samples, mono.size)
            return meter.result()?.integratedLufs
        }
        val front = checkNotNull(only(0))

        assertNull(only(3))
        assertNotNull(only(4))
        assertEquals(front + 1.49, checkNotNull(only(4)), 0.05)
    }

    private companion object {
        const val TOLERANCE = 0.1
    }
}
