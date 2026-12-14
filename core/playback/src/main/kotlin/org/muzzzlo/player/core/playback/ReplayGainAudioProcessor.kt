package org.muzzzlo.player.core.playback

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor.AudioFormat
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import org.muzzzlo.player.core.model.ReplayGain
import org.muzzzlo.player.core.model.ReplayGainInfo
import org.muzzzlo.player.core.model.ReplayGainSettings
import org.muzzzlo.player.core.model.TrackVolume
import java.nio.ByteBuffer
import kotlin.math.roundToInt

/**
 * What the audio sink needs to know about the track whose samples come next. It rides from the renderer to the
 * sink in `Format.customData`, so it switches exactly where the samples of the next track start.
 *
 * @property albumInOrder the track plays between tracks of its own album, see [playsAlbumInOrder].
 * @property trackId the track, for its volume set by the user (task 2.9.4); null for items of other apps.
 */
internal data class ReplayGainStream(
    val info: ReplayGainInfo,
    val albumInOrder: Boolean,
    val trackId: Long? = null,
) {
    companion object {
        /** A track without ReplayGain values, outside of an album. */
        val NONE = ReplayGainStream(ReplayGainInfo.NONE, albumInOrder = false)
    }
}

/**
 * True when the track plays as part of its album: the track before or after it in play order is from the same
 * album. Decides [org.muzzzlo.player.core.model.ReplayGainMode.AUTO].
 */
internal fun playsAlbumInOrder(
    albumId: Long?,
    previousAlbumId: Long?,
    nextAlbumId: Long?,
): Boolean = albumId != null && (albumId == previousAlbumId || albumId == nextAlbumId)

/**
 * Multiplies 16-bit and float PCM samples by the ReplayGain factor of the current track. Unlike the player volume
 * it can also make a track louder. Samples that would go over full scale are clamped; with clip protection on and a
 * peak in the tags this does not happen. A change of the factor is spread over [RAMP_MS] to avoid a click.
 *
 * The volume the user set for the track ([volumeOffsets], task 2.9.4) is added to the ReplayGain and follows a change
 * at once, so the user hears the new volume while moving the slider.
 *
 * A track without a gain in the tags plays by the loudness the app measured ([measuredGains], decision 020). The
 * measurement is taken when the track starts: one that arrives after its first samples (the track was measured
 * while it played) waits for its next start, so the volume never jumps in the middle of a song.
 *
 * [settings], [stream], [volumeOffsets] and [measuredGains] may be set from any thread; the samples are processed on
 * the playback thread.
 */
@UnstableApi
internal class ReplayGainAudioProcessor(
    settings: ReplayGainSettings = ReplayGainSettings(),
) : BaseAudioProcessor() {
    @Volatile var settings: ReplayGainSettings = settings
        set(value) {
            field = value
            updateTarget()
        }

    @Volatile var stream: ReplayGainStream = ReplayGainStream.NONE
        set(value) {
            field = value
            streamStarted = false
            streamMeasured = measuredOf(value)
            updateTarget()
        }

    /** Volume of the tracks set by the user, tenths of a dB by track id; tracks not in it play at 0. */
    @Volatile var volumeOffsets: Map<Long, Int> = emptyMap()
        set(value) {
            field = value
            updateTarget()
        }

    /** Values measured by the app, by track id; used for a track without a gain in its tags. */
    @Volatile var measuredGains: Map<Long, ReplayGainInfo> = emptyMap()
        set(value) {
            field = value
            if (streamStarted) return
            streamMeasured = measuredOf(stream)
            updateTarget()
        }

    /** The measurement of [stream] as it was when the stream started. */
    @Volatile private var streamMeasured: ReplayGainInfo? = null

    /** Samples of [stream] have been processed; a new measurement no longer applies to it. */
    @Volatile private var streamStarted = false

    /** The factor the samples are moving towards. */
    @Volatile var targetFactor: Float = factorOf(settings, stream, emptyMap(), null)
        private set

    private var currentFactor = targetFactor
    private var rampTarget = targetFactor
    private var rampStep = 0f
    private var rampFrames = 1

    override fun onConfigure(inputAudioFormat: AudioFormat): AudioFormat =
        when (inputAudioFormat.encoding) {
            C.ENCODING_PCM_16BIT, C.ENCODING_PCM_FLOAT -> inputAudioFormat
            // Other encodings reach the sink only when float output is on; they pass through untouched.
            else -> AudioFormat.NOT_SET
        }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining == 0) return
        val output = replaceOutputBuffer(remaining)
        streamStarted = true
        val channels = inputAudioFormat.channelCount
        if (inputAudioFormat.encoding == C.ENCODING_PCM_16BIT) {
            while (inputBuffer.remaining() >= channels * Short.SIZE_BYTES) {
                val factor = nextFactor()
                repeat(channels) { output.putShort(scale(inputBuffer.getShort(), factor)) }
            }
        } else {
            while (inputBuffer.remaining() >= channels * Float.SIZE_BYTES) {
                val factor = nextFactor()
                repeat(channels) { output.putFloat((inputBuffer.getFloat() * factor).coerceIn(-1f, 1f)) }
            }
        }
        // A partial frame (never sent by the sink) is dropped rather than left in the input.
        inputBuffer.position(inputBuffer.limit())
        output.flip()
    }

    override fun onFlush() {
        // A flush comes with a seek or a new configuration: there is no sound to blend with, jump to the target.
        rampFrames = maxOf(1, inputAudioFormat.sampleRate * RAMP_MS / MS_PER_SECOND)
        jumpToTarget()
    }

    override fun onReset() = jumpToTarget()

    private fun jumpToTarget() {
        currentFactor = targetFactor
        rampTarget = currentFactor
        rampStep = 0f
    }

    private fun updateTarget() {
        targetFactor = factorOf(settings, stream, volumeOffsets, streamMeasured)
    }

    private fun measuredOf(stream: ReplayGainStream): ReplayGainInfo? = stream.trackId?.let(measuredGains::get)

    private fun nextFactor(): Float {
        val target = targetFactor
        if (currentFactor == target) return target
        if (target != rampTarget) {
            rampTarget = target
            rampStep = (target - currentFactor) / rampFrames
        }
        currentFactor += rampStep
        val reached = rampStep == 0f || (rampStep > 0f) == (currentFactor >= target)
        if (reached) currentFactor = target
        return currentFactor
    }

    private companion object {
        const val RAMP_MS = 30
        const val MS_PER_SECOND = 1000

        fun factorOf(
            settings: ReplayGainSettings,
            stream: ReplayGainStream,
            volumeOffsets: Map<Long, Int>,
            measured: ReplayGainInfo?,
        ): Float {
            val offsetTenths = stream.trackId?.let(volumeOffsets::get) ?: 0
            val info = stream.info.orMeasured(measured)
            return ReplayGain.factor(settings, info, stream.albumInOrder, TrackVolume.toDb(offsetTenths))
        }

        fun scale(
            sample: Short,
            factor: Float,
        ): Short = (sample * factor).roundToInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
    }
}
