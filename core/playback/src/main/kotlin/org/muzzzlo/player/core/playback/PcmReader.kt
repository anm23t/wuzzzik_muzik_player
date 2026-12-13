package org.muzzzlo.player.core.playback

import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import org.muzzzlo.player.core.model.PeakCollector
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs

/** Takes decoded sound: [frames] frames of interleaved samples, full scale is 1. */
internal fun interface PcmConsumer {
    /** [samples] is reused by the caller and may be longer than the frames in it. */
    fun add(
        samples: FloatArray,
        frames: Int,
    )
}

/**
 * Turns decoded PCM into float samples and gives them to every consumer. [encoding] is a Media3 `C.ENCODING_PCM_*`
 * value (the same numbers as the platform `AudioFormat`), samples are interleaved little-endian as decoders write
 * them.
 */
@UnstableApi
internal class PcmReader(
    private val encoding: Int,
    private val channelCount: Int,
    private val consumers: List<PcmConsumer>,
) {
    private val bytesPerSample =
        when (encoding) {
            C.ENCODING_PCM_16BIT -> SHORT_BYTES
            C.ENCODING_PCM_24BIT -> INT24_BYTES
            C.ENCODING_PCM_32BIT, C.ENCODING_PCM_FLOAT -> INT_BYTES
            else -> throw IllegalArgumentException("Unsupported PCM encoding $encoding")
        }

    init {
        require(channelCount > 0) { "No channels" }
    }

    /** Samples of one bulk read: 16-bit PCM is read in chunks instead of one call per sample. */
    private var shorts = ShortArray(0)
    private var samples = FloatArray(0)

    /** Reads all whole frames of [buffer] from its position; a partial frame at the end is skipped. */
    fun add(buffer: ByteBuffer) {
        val data = buffer.duplicate().order(ByteOrder.LITTLE_ENDIAN)
        val frames = data.remaining() / (bytesPerSample * channelCount)
        val count = frames * channelCount
        if (samples.size < count) samples = FloatArray(count)
        when (encoding) {
            C.ENCODING_PCM_16BIT -> read16(data, count)
            C.ENCODING_PCM_FLOAT -> data.asFloatBuffer().get(samples, 0, count)
            C.ENCODING_PCM_24BIT -> for (i in 0 until count) samples[i] = read24(data)
            else -> for (i in 0 until count) samples[i] = data.getInt() / INT_SCALE
        }
        consumers.forEach { it.add(samples, frames) }
    }

    private fun read16(
        data: ByteBuffer,
        count: Int,
    ) {
        if (shorts.size < count) shorts = ShortArray(count)
        data.asShortBuffer().get(shorts, 0, count)
        for (i in 0 until count) samples[i] = shorts[i] / SHORT_SCALE
    }

    private fun read24(data: ByteBuffer): Float {
        val low = data.get().toInt() and BYTE_MASK
        val mid = data.get().toInt() and BYTE_MASK
        val high = data.get().toInt()
        return ((high shl SHIFT_16) or (mid shl SHIFT_8) or low) / INT24_SCALE
    }

    private companion object {
        const val SHORT_BYTES = 2
        const val INT24_BYTES = 3
        const val INT_BYTES = 4
        const val BYTE_MASK = 0xFF
        const val SHIFT_8 = 8
        const val SHIFT_16 = 16
        const val SHORT_SCALE = 32768f
        const val INT24_SCALE = 8388608f
        const val INT_SCALE = 2147483648f
    }
}

/** Gives a [PeakCollector] the largest absolute sample of the channels of every frame. */
internal class PeakConsumer(
    private val collector: PeakCollector,
    private val channelCount: Int,
) : PcmConsumer {
    override fun add(
        samples: FloatArray,
        frames: Int,
    ) {
        var i = 0
        repeat(frames) {
            var peak = 0f
            repeat(channelCount) { peak = maxOf(peak, abs(samples[i++])) }
            collector.add(peak)
        }
    }
}
