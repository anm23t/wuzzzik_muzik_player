package org.muzzzlo.player.core.playback

import android.content.Context
import android.net.Uri
import android.provider.MediaStore
import androidx.media3.common.util.UnstableApi
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.muzzzlo.player.core.model.DispatcherProvider
import org.muzzzlo.player.core.model.LoudnessMeter
import org.muzzzlo.player.core.model.LoudnessRepository
import org.muzzzlo.player.core.model.PeakCollector
import org.muzzzlo.player.core.model.Track
import org.muzzzlo.player.core.model.TrackLoudness
import org.muzzzlo.player.core.model.WaveformPeaks
import org.muzzzlo.player.core.model.WaveformRepository
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * [WaveformRepository] over [AudioDecoder] and [WaveformDiskCache]. One file is decoded at a time ([DecodeLock]), so
 * a quick skip through the queue does not start several decoders; a cancelled caller leaves the lock at once. The
 * cache key is the URI with the size and modification time from MediaStore, so an edited file is decoded again.
 *
 * The same pass measures the loudness of a track that has no gain in its tags and no measurement yet (decision 020).
 */
@UnstableApi
@Singleton
internal class DefaultWaveformRepository
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
        private val decoder: AudioDecoder,
        private val loudness: LoudnessRepository,
        private val lock: DecodeLock,
        private val dispatchers: DispatcherProvider,
    ) : WaveformRepository {
        private val cache = WaveformDiskCache(File(context.cacheDir, FOLDER))

        override suspend fun peaks(track: Track): WaveformPeaks? =
            withContext(dispatchers.io) {
                val key = keyOf(track.uri) ?: return@withContext null
                cache.get(key)
                    ?: lock.mutex.withLock {
                        // Another caller may have decoded it while this one waited.
                        cache.get(key) ?: decode(track)?.also { cache.put(key, it) }
                    }
            }

        /** The peaks of the file; saves the loudness too when the track needs it. */
        private suspend fun decode(track: Track): WaveformPeaks? {
            // Asked for this track alone: building the whole measured map here cost queries for every album.
            val measure = !track.replayGain.hasGain && loudness.needsMeasuring(track.id)
            var collector: PeakCollector? = null
            var meter: LoudnessMeter? = null
            val complete =
                decoder.decode(track.uri) { format ->
                    val totalFrames = format.durationUs * format.sampleRate / US_PER_SECOND
                    listOfNotNull(
                        totalFrames.takeIf { it > 0 }
                            ?.let { PeakCollector(it).also { peaks -> collector = peaks } }
                            ?.let { PeakConsumer(it, format.channelCount) },
                        LoudnessMeter(format.sampleRate, format.channelCount)
                            .takeIf { measure }
                            ?.also { meter = it }
                            ?.let { PcmConsumer(it::add) },
                    )
                }
            if (!complete) return null
            meter?.let { save(track.id, it.result()) }
            return collector?.takeIf { it.frames > 0 }?.result()
        }

        /** A file without a loudness (silence, too short) is remembered, so it is not measured again and again. */
        private suspend fun save(
            trackId: Long,
            result: TrackLoudness?,
        ) = if (result == null) loudness.markFailed(trackId) else loudness.save(trackId, result)

        override suspend fun forget(track: Track) =
            withContext(dispatchers.io) {
                keyOf(track.uri)?.let(cache::remove) ?: Unit
            }

        private fun keyOf(uri: String): String? {
            val projection = arrayOf(MediaStore.MediaColumns.SIZE, MediaStore.MediaColumns.DATE_MODIFIED)
            val row =
                runCatching {
                    context.contentResolver.query(Uri.parse(uri), projection, null, null, null)?.use {
                        if (it.moveToFirst()) it.getLong(0) to it.getLong(1) else null
                    }
                }.getOrNull() ?: return null
            return WaveformDiskCache.keyOf(uri, row.first, row.second)
        }

        private companion object {
            const val FOLDER = "waveforms"
            const val US_PER_SECOND = 1_000_000L
        }
    }
