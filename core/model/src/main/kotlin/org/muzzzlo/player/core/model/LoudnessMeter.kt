package org.muzzzlo.player.core.model

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.tan

/** One second-order stage of the K-weighting, coefficients normalized by a0; its state is kept by the meter. */
internal class KWeighting(
    val b0: Double,
    val b1: Double,
    val b2: Double,
    val a1: Double,
    val a2: Double,
) {
    companion object {
        // The analog prototypes of the two stages, as in libebur128; BS.1770 gives the coefficients at 48 kHz only.
        private const val SHELF_HZ = 1681.974450955533
        private const val SHELF_GAIN_DB = 3.999843853973347
        private const val SHELF_Q = 0.7071752369554196
        private const val SHELF_BAND_EXPONENT = 0.4996667741545416
        private const val HIGH_PASS_HZ = 38.13547087602444
        private const val HIGH_PASS_Q = 0.5003270373238773
        private const val AMPLITUDE_DB_PER_DECADE = 20.0

        /** Stage 1 of the K-weighting, a high shelf, for any [sampleRate] (bilinear transform). */
        fun kShelf(sampleRate: Int): KWeighting {
            val k = tan(PI * SHELF_HZ / sampleRate)
            val vh = 10.0.pow(SHELF_GAIN_DB / AMPLITUDE_DB_PER_DECADE)
            val vb = vh.pow(SHELF_BAND_EXPONENT)
            val a0 = 1.0 + k / SHELF_Q + k * k
            return KWeighting(
                b0 = (vh + vb * k / SHELF_Q + k * k) / a0,
                b1 = 2.0 * (k * k - vh) / a0,
                b2 = (vh - vb * k / SHELF_Q + k * k) / a0,
                a1 = 2.0 * (k * k - 1.0) / a0,
                a2 = (1.0 - k / SHELF_Q + k * k) / a0,
            )
        }

        /** Stage 2 of the K-weighting, a high pass. */
        fun kHighPass(sampleRate: Int): KWeighting {
            val k = tan(PI * HIGH_PASS_HZ / sampleRate)
            val a0 = 1.0 + k / HIGH_PASS_Q + k * k
            return KWeighting(
                b0 = 1.0,
                b1 = -2.0,
                b2 = 1.0,
                a1 = 2.0 * (k * k - 1.0) / a0,
                a2 = (1.0 - k / HIGH_PASS_Q + k * k) / a0,
            )
        }
    }
}

/**
 * Measures the loudness of a track while it is decoded (BS.1770-4, task 2.10.1): K-weighting per channel, 400 ms
 * blocks every 100 ms, a histogram of the block loudness. Samples are interleaved, full scale is 1. One meter is for
 * one file; the result does not depend on how the samples are cut into chunks.
 */
class LoudnessMeter(
    sampleRate: Int,
    private val channelCount: Int,
) {
    init {
        require(sampleRate > 0) { "No sample rate" }
        require(channelCount > 0) { "No channels" }
    }

    private val shelf = KWeighting.kShelf(sampleRate)
    private val highPass = KWeighting.kHighPass(sampleRate)
    private val weights = DoubleArray(channelCount) { weightOf(it) }

    private val stepFrames = maxOf(1, (sampleRate * Loudness.STEP_MS / MS_PER_SECOND.toDouble()).roundToInt())

    /** Filter state: the two delays of both stages, [STATE_SIZE] values per channel. */
    private val state = DoubleArray(channelCount * STATE_SIZE)

    /** Sums of squares of the filtered samples of the current step, per channel. */
    private val stepSums = DoubleArray(channelCount)

    /** The last [STEPS_PER_BLOCK] steps, weighted and added over the channels. */
    private val steps = DoubleArray(STEPS_PER_BLOCK)
    private var stepCount = 0L
    private var framesInStep = 0
    private var peak = 0f
    private val histogram = IntArray(Loudness.HISTOGRAM_BINS)

    /** The next [frames] frames: `frames * channelCount` values of [samples]. */
    fun add(
        samples: FloatArray,
        frames: Int,
    ) {
        var index = 0
        repeat(frames) {
            for (channel in 0 until channelCount) {
                val sample = samples[index++]
                val magnitude = abs(sample)
                if (magnitude > peak) peak = magnitude
                val filtered = filter(channel, sample.toDouble())
                stepSums[channel] += filtered * filtered
            }
            if (++framesInStep == stepFrames) endStep()
        }
    }

    /** The loudness of everything given so far; null when nothing passed the gates (silence, under 400 ms). */
    fun result(): TrackLoudness? {
        val blocks = LoudnessHistogram(histogram)
        val integrated = Loudness.integrated(blocks) ?: return null
        return TrackLoudness(integrated, peak, blocks)
    }

    /** Both stages of the K-weighting. */
    private fun filter(
        channel: Int,
        x: Double,
    ): Double {
        val base = channel * STATE_SIZE
        return run(highPass, base + STAGE_STATE, run(shelf, base, x))
    }

    /** One stage, direct form II transposed; its two delays are at [at] and after it in [state]. */
    private fun run(
        stage: KWeighting,
        at: Int,
        x: Double,
    ): Double {
        val y = stage.b0 * x + state[at]
        state[at] = stage.b1 * x - stage.a1 * y + state[at + 1]
        state[at + 1] = stage.b2 * x - stage.a2 * y
        return y
    }

    /** A step is full: it closes a block once four steps are there. A partial step at the end is never counted. */
    private fun endStep() {
        var weighted = 0.0
        for (channel in 0 until channelCount) {
            weighted += weights[channel] * stepSums[channel]
            stepSums[channel] = 0.0
        }
        steps[(stepCount % STEPS_PER_BLOCK).toInt()] = weighted
        stepCount++
        framesInStep = 0
        if (stepCount < STEPS_PER_BLOCK) return
        val loudness = Loudness.lufsOf(steps.sum() / (STEPS_PER_BLOCK * stepFrames))
        if (loudness >= Loudness.HISTOGRAM_MIN_LUFS) histogram[Loudness.binOf(loudness)]++
    }

    /** 5.1 (L R C LFE Ls Rs) has no LFE and louder surrounds; every other layout counts all channels alike. */
    private fun weightOf(channel: Int): Double =
        when {
            channelCount != SURROUND_CHANNELS -> 1.0
            channel == LFE_CHANNEL -> 0.0
            channel > LFE_CHANNEL -> SURROUND_WEIGHT
            else -> 1.0
        }

    private companion object {
        const val MS_PER_SECOND = 1000
        const val STEPS_PER_BLOCK = Loudness.BLOCK_MS / Loudness.STEP_MS
        const val STAGE_STATE = 2
        const val STATE_SIZE = 2 * STAGE_STATE
        const val SURROUND_CHANNELS = 6
        const val LFE_CHANNEL = 3
        const val SURROUND_WEIGHT = 1.41
    }
}
