package org.muzzzlo.player.core.playback

import android.content.Context
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import android.os.Build
import androidx.media3.common.C
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.nio.ByteBuffer
import javax.inject.Inject

/** The sound a file decodes to, as known once the decoder has started. */
internal data class DecodedFormat(
    val sampleRate: Int,
    val channelCount: Int,
    /** Length from the file header; 0 when unknown. */
    val durationUs: Long,
)

/**
 * Decodes a whole audio file once and gives its samples to the consumers: the waveform, the loudness meter or both.
 * The platform extractor splits the file into packets; ALAC goes to the bundled Apple decoder ([AlacStreamDecoder])
 * because vendor ALAC codecs crash on some phones (`docs/decisions/012-alac-decoder.md`), everything else to
 * `MediaCodec`. Runs on the calling thread and stops when the coroutine is cancelled.
 */
@UnstableApi
internal class AudioDecoder
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
    ) {
        /**
         * Decodes the file at [uri]. [onFormat] makes the consumers once the real output format is known. False when
         * the file has no audio track, cannot be decoded or changes its format on the way; then the consumers hold
         * only a part of it.
         */
        suspend fun decode(
            uri: String,
            onFormat: (DecodedFormat) -> List<PcmConsumer>,
        ): Boolean {
            val extractor = MediaExtractor()
            return try {
                runCatching { decodeWith(extractor, uri, onFormat) }.getOrElse { error ->
                    // A broken or unsupported file only means no result; cancellation goes on up.
                    if (error is CancellationException) throw error
                    false
                }
            } finally {
                extractor.release()
            }
        }

        private suspend fun decodeWith(
            extractor: MediaExtractor,
            uri: String,
            onFormat: (DecodedFormat) -> List<PcmConsumer>,
        ): Boolean {
            extractor.setDataSource(context, Uri.parse(uri), null)
            val track =
                (0 until extractor.trackCount).firstOrNull { extractor.mimeOf(it).startsWith("audio/") }
                    ?: return false
            extractor.selectTrack(track)
            val format = extractor.getTrackFormat(track)
            val output = PcmOutput(format.longOr(MediaFormat.KEY_DURATION, 0L), onFormat)
            return if (format.getString(MediaFormat.KEY_MIME) == MimeTypes.AUDIO_ALAC) {
                decodeAlac(extractor, format, output)
            } else {
                decodeWithCodec(extractor, format, output)
            }
        }

        /** The reader of the decoded buffers; it is made for the first output format and keeps it. */
        private class PcmOutput(
            private val durationUs: Long,
            private val onFormat: (DecodedFormat) -> List<PcmConsumer>,
        ) {
            private var shape: Triple<Int, Int, Int>? = null
            private var reader: PcmReader? = null

            val isReady: Boolean get() = reader != null

            fun format(
                sampleRate: Int,
                channelCount: Int,
                encoding: Int,
            ) {
                val new = Triple(sampleRate, channelCount, encoding)
                check(shape == null || shape == new) { "The format changed in the middle of the file" }
                if (reader == null) {
                    val consumers = onFormat(DecodedFormat(sampleRate, channelCount, durationUs))
                    reader = PcmReader(encoding, channelCount, consumers)
                    shape = new
                }
            }

            fun add(buffer: ByteBuffer) = checkNotNull(reader).add(buffer)
        }

        private suspend fun decodeAlac(
            extractor: MediaExtractor,
            format: MediaFormat,
            output: PcmOutput,
        ): Boolean {
            val cookie =
                format.getByteBuffer(CSD_0)?.let(::bytesOf)?.let(::alacCookies)
                    ?.firstOrNull { AlacConfig.parse(listOf(it)) != null }
            if (cookie == null || !AlacNative.isAvailable) return false
            AlacStreamDecoder.create(listOf(cookie)).use { decoder ->
                val config = decoder.config
                output.format(config.sampleRate, config.channelCount, config.pcmEncoding)
                val inputSize = format.intOr(MediaFormat.KEY_MAX_INPUT_SIZE, config.maxOutputSize)
                val packet = ByteBuffer.allocateDirect(inputSize)
                val decoded = ByteBuffer.allocateDirect(config.maxOutputSize)
                while (true) {
                    currentCoroutineContext().ensureActive()
                    packet.clear()
                    val size = extractor.readSampleData(packet, 0)
                    if (size < 0) return true
                    packet.position(0)
                    packet.limit(size)
                    decoder.decode(packet, decoded)
                    output.add(decoded)
                    extractor.advance()
                }
            }
        }

        private suspend fun decodeWithCodec(
            extractor: MediaExtractor,
            format: MediaFormat,
            output: PcmOutput,
        ): Boolean {
            val mime = format.getString(MediaFormat.KEY_MIME) ?: return false
            val codec = MediaCodec.createDecoderByType(mime)
            try {
                codec.configure(format, null, null, 0)
                codec.start()
                val drain = CodecOutput(codec, output)
                var input = CodecInput.QUEUED
                while (!drain.ended) {
                    currentCoroutineContext().ensureActive()
                    if (input != CodecInput.ENDED) input = queueInput(extractor, codec)
                    // Wait for output only when there is nothing to feed: waiting on every packet made a
                    // 3-minute MP3 take seconds (found on the test phone).
                    drain.drainOne(if (input == CodecInput.QUEUED) 0 else TIMEOUT_US)
                }
                return true
            } finally {
                runCatching { codec.stop() }
                codec.release()
            }
        }

        /** Takes one output buffer of [codec] into [output], if one is ready. */
        private inner class CodecOutput(
            private val codec: MediaCodec,
            private val output: PcmOutput,
        ) {
            private val info = MediaCodec.BufferInfo()

            var ended = false
                private set

            fun drainOne(timeoutUs: Long) {
                val index = codec.dequeueOutputBuffer(info, timeoutUs)
                if (index == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) formatOf(codec.outputFormat, output)
                if (index < 0) return
                val buffer = codec.getOutputBuffer(index)
                if (buffer != null && info.size > 0) {
                    buffer.position(info.offset)
                    buffer.limit(info.offset + info.size)
                    if (!output.isReady) formatOf(codec.outputFormat, output)
                    output.add(buffer)
                }
                codec.releaseOutputBuffer(index, false)
                ended = info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0
            }
        }

        /** What [queueInput] did. */
        private enum class CodecInput { QUEUED, NO_BUFFER, ENDED }

        /** Gives the codec the next packet if it has a free input buffer, without waiting. */
        private fun queueInput(
            extractor: MediaExtractor,
            codec: MediaCodec,
        ): CodecInput {
            val index = codec.dequeueInputBuffer(0)
            val buffer = if (index >= 0) codec.getInputBuffer(index) else null
            val size = buffer?.let { extractor.readSampleData(it, 0) } ?: return CodecInput.NO_BUFFER
            return if (size < 0) {
                codec.queueInputBuffer(index, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                CodecInput.ENDED
            } else {
                codec.queueInputBuffer(index, 0, size, extractor.sampleTime, 0)
                extractor.advance()
                CodecInput.QUEUED
            }
        }

        private fun formatOf(
            format: MediaFormat,
            output: PcmOutput,
        ) {
            val encoding =
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                    format.intOr(MediaFormat.KEY_PCM_ENCODING, AudioFormat.ENCODING_PCM_16BIT)
                } else {
                    C.ENCODING_PCM_16BIT
                }
            output.format(
                format.getInteger(MediaFormat.KEY_SAMPLE_RATE),
                format.intOr(MediaFormat.KEY_CHANNEL_COUNT, 1),
                encoding,
            )
        }

        private fun MediaExtractor.mimeOf(track: Int): String =
            getTrackFormat(
                track,
            ).getString(MediaFormat.KEY_MIME).orEmpty()

        private fun MediaFormat.intOr(
            key: String,
            default: Int,
        ): Int = if (containsKey(key)) getInteger(key) else default

        private fun MediaFormat.longOr(
            key: String,
            default: Long,
        ): Long = if (containsKey(key)) getLong(key) else default

        private fun bytesOf(buffer: ByteBuffer): ByteArray {
            val copy = buffer.duplicate()
            return ByteArray(copy.remaining()).also { copy.get(it) }
        }

        private companion object {
            const val TIMEOUT_US = 10_000L
            const val CSD_0 = "csd-0"
        }
    }

/**
 * The magic cookie as the platform extractor may give it: as it is, or with the 4 bytes of version and flags of the
 * `alac` box in front.
 */
internal fun alacCookies(csd: ByteArray): List<ByteArray> =
    buildList {
        add(csd)
        if (csd.size == AlacConfig.COOKIE_SIZE + BOX_VERSION_SIZE) add(csd.copyOfRange(BOX_VERSION_SIZE, csd.size))
    }

private const val BOX_VERSION_SIZE = 4
