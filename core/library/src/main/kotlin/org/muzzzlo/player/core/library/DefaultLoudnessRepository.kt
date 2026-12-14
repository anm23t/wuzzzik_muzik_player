package org.muzzzlo.player.core.library

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.muzzzlo.player.core.database.dao.LoudnessDao
import org.muzzzlo.player.core.database.dao.ValidLoudnessRow
import org.muzzzlo.player.core.database.entity.TrackLoudnessEntity
import org.muzzzlo.player.core.model.DispatcherProvider
import org.muzzzlo.player.core.model.Loudness
import org.muzzzlo.player.core.model.LoudnessCounts
import org.muzzzlo.player.core.model.LoudnessHistogram
import org.muzzzlo.player.core.model.LoudnessRepository
import org.muzzzlo.player.core.model.ReplayGainInfo
import org.muzzzlo.player.core.model.TrackLoudness
import java.time.Clock
import javax.inject.Inject
import javax.inject.Singleton

/**
 * [LoudnessRepository] over [LoudnessDao]. Album values are not stored: they come from the histograms of the tracks
 * and are kept in memory until the measured tracks of the album or their number change.
 */
@Singleton
internal class DefaultLoudnessRepository
    @Inject
    constructor(
        private val dao: LoudnessDao,
        private val dispatchers: DispatcherProvider,
        private val clock: Clock,
    ) : LoudnessRepository {
        /** Gain and peak of a whole album. */
        private data class AlbumValues(
            val gainDb: Float,
            val peak: Float,
        )

        /** What [values] were computed from. */
        private data class CachedAlbum(
            val rows: List<ValidLoudnessRow>,
            val trackCount: Int,
            val values: AlbumValues?,
        )

        private val albums = HashMap<Long, CachedAlbum>()
        private val albumsLock = Mutex()

        override fun observeMeasured(): Flow<Map<Long, ReplayGainInfo>> =
            dao.observeValid(Loudness.ANALYZER_VERSION).map(::measuredOf).flowOn(dispatchers.io)

        override fun observeCounts(): Flow<LoudnessCounts> =
            dao.observeCounts(Loudness.ANALYZER_VERSION)
                .map { LoudnessCounts(it.measured, it.untagged) }
                .flowOn(dispatchers.io)

        override fun observeFailedIds(): Flow<Set<Long>> =
            dao.observeFailedIds(Loudness.ANALYZER_VERSION).map { it.toSet() }.flowOn(dispatchers.io)

        override suspend fun unmeasuredTrackIds(limit: Int): List<Long> =
            withContext(dispatchers.io) { dao.unmeasuredTrackIds(limit, Loudness.ANALYZER_VERSION) }

        override suspend fun needsMeasuring(trackId: Long): Boolean =
            withContext(dispatchers.io) { dao.needsMeasuring(trackId, Loudness.ANALYZER_VERSION) }

        override suspend fun save(
            trackId: Long,
            loudness: TrackLoudness,
        ) = withContext(dispatchers.io) {
            dao.upsertFor(trackId) {
                TrackLoudnessEntity(
                    trackId = trackId,
                    integratedLufs = loudness.integratedLufs,
                    samplePeak = loudness.samplePeak,
                    histogram = loudness.histogram.encode(),
                    fileSize = it.fileSize,
                    dateModified = it.dateModified,
                    analyzerVersion = Loudness.ANALYZER_VERSION,
                    measuredAt = clock.millis(),
                )
            }
        }

        override suspend fun markFailed(trackId: Long) =
            withContext(dispatchers.io) { dao.markFailedFor(trackId, Loudness.ANALYZER_VERSION) }

        private suspend fun measuredOf(rows: List<ValidLoudnessRow>): Map<Long, ReplayGainInfo> {
            val values = albumValues(rows)
            return rows.associate { row ->
                val album = row.albumId?.let(values::get)
                row.trackId to
                    ReplayGainInfo(
                        trackGainDb = Loudness.gainDb(row.integratedLufs),
                        trackPeak = row.samplePeak,
                        albumGainDb = album?.gainDb,
                        albumPeak = album?.peak,
                    )
            }
        }

        /** Values of the albums whose present tracks are all measured. */
        private suspend fun albumValues(rows: List<ValidLoudnessRow>): Map<Long, AlbumValues> =
            albumsLock.withLock {
                val result = HashMap<Long, AlbumValues>()
                val byAlbum = rows.filter { it.albumId != null }.groupBy { checkNotNull(it.albumId) }
                // One query for all albums: this runs on every change of the measurements or the tracks.
                val trackCounts =
                    if (byAlbum.isEmpty()) emptyMap() else dao.presentTrackCounts().associate { it.albumId to it.count }
                for ((albumId, members) in byAlbum) {
                    val trackCount = trackCounts[albumId] ?: 0
                    var cached = albums[albumId]
                    if (cached == null || cached.rows != members || cached.trackCount != trackCount) {
                        val whole = members.size == trackCount
                        val computed = if (whole) computeAlbum(albumId, members) else null
                        cached = CachedAlbum(members, trackCount, computed)
                        albums[albumId] = cached
                    }
                    cached.values?.let { result[albumId] = it }
                }
                result
            }

        /** The gated loudness of all blocks of the album; null when a histogram is broken or nothing is loud. */
        private suspend fun computeAlbum(
            albumId: Long,
            members: List<ValidLoudnessRow>,
        ): AlbumValues? {
            val blobs = dao.histogramsOfAlbum(albumId, Loudness.ANALYZER_VERSION)
            val histograms = blobs.mapNotNull(LoudnessHistogram::decode)
            if (histograms.size != members.size) return null
            val lufs = Loudness.integrated(histograms.reduce(LoudnessHistogram::plus)) ?: return null
            return AlbumValues(Loudness.gainDb(lufs), members.maxOf { it.samplePeak })
        }
    }
