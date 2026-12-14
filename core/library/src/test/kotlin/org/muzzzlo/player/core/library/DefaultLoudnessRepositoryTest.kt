package org.muzzzlo.player.core.library

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import org.muzzzlo.player.core.database.dao.AlbumTrackCount
import org.muzzzlo.player.core.database.dao.LoudnessCountRow
import org.muzzzlo.player.core.database.dao.LoudnessDao
import org.muzzzlo.player.core.database.dao.TrackStamps
import org.muzzzlo.player.core.database.dao.ValidLoudnessRow
import org.muzzzlo.player.core.database.entity.TrackLoudnessEntity
import org.muzzzlo.player.core.database.entity.TrackLoudnessFailedEntity
import org.muzzzlo.player.core.model.DispatcherProvider
import org.muzzzlo.player.core.model.Loudness
import org.muzzzlo.player.core.model.LoudnessCounts
import org.muzzzlo.player.core.model.LoudnessHistogram
import org.muzzzlo.player.core.model.TrackLoudness
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset

class DefaultLoudnessRepositoryTest {
    private class FakeDao : LoudnessDao {
        val rows = MutableStateFlow<List<ValidLoudnessRow>>(emptyList())
        val histograms = mutableMapOf<Long, ByteArray>()
        val albumSizes = mutableMapOf<Long, Int>()
        val saved = mutableListOf<TrackLoudnessEntity>()
        val failed = mutableListOf<TrackLoudnessFailedEntity>()
        var histogramReads = 0

        override suspend fun upsert(row: TrackLoudnessEntity) {
            saved += row
        }

        override suspend fun markFailed(row: TrackLoudnessFailedEntity) {
            failed += row
        }

        override suspend fun stampsOf(trackId: Long) = TrackStamps(10, 20).takeIf { trackId < 100 }

        override fun observeCounts(version: Int) = flowOf(LoudnessCountRow(measured = 2, untagged = 5))

        override fun observeValid(version: Int): Flow<List<ValidLoudnessRow>> = rows

        override fun observeFailedIds(version: Int) = flowOf(listOf(9L))

        override suspend fun histogramsOfAlbum(
            albumId: Long,
            version: Int,
        ): List<ByteArray> {
            histogramReads++
            return rows.value.filter { it.albumId == albumId }.mapNotNull { histograms[it.trackId] }
        }

        override suspend fun presentTrackCounts() = albumSizes.map { (album, count) -> AlbumTrackCount(album, count) }

        override suspend fun needsMeasuring(
            trackId: Long,
            version: Int,
        ) = trackId == 7L

        override suspend fun unmeasuredTrackIds(
            limit: Int,
            version: Int,
        ): List<Long> = listOf(7L).take(limit)
    }

    private val dao = FakeDao()
    private val repository =
        DefaultLoudnessRepository(
            dao,
            object : DispatcherProvider {
                override val main = Dispatchers.Unconfined
                override val io = Dispatchers.Unconfined
                override val default = Dispatchers.Unconfined
            },
            Clock.fixed(Instant.ofEpochMilli(5), ZoneOffset.UTC),
        )

    private fun histogramAt(lufs: Double) =
        LoudnessHistogram(IntArray(Loudness.HISTOGRAM_BINS).also { it[Loudness.binOf(lufs)] = 100 })

    private fun row(
        id: Long,
        albumId: Long?,
        lufs: Double,
        peak: Float,
    ): ValidLoudnessRow {
        dao.histograms[id] = histogramAt(lufs).encode()
        return ValidLoudnessRow(id, albumId, lufs, peak)
    }

    private fun measured() = runBlocking { repository.observeMeasured().first() }

    @Test
    fun `a whole album gets the gain of its blocks and the largest peak`() {
        dao.albumSizes[1] = 2
        dao.rows.value = listOf(row(1, 1, -20.0, 0.5f), row(2, 1, -20.0, 0.9f), row(3, null, -8.0, 1f))

        val result = measured()

        assertEquals(2f, result.getValue(1).trackGainDb)
        assertEquals(0.5f, result.getValue(1).trackPeak)
        assertEquals(2f, checkNotNull(result.getValue(1).albumGainDb), 0.06f)
        assertEquals(0.9f, result.getValue(2).albumPeak)
        assertEquals(-10f, result.getValue(3).trackGainDb)
        assertNull(result.getValue(3).albumGainDb)
    }

    @Test
    fun `an album with an unmeasured track has no album values until it is measured`() {
        dao.albumSizes[1] = 2
        dao.rows.value = listOf(row(1, 1, -20.0, 0.5f))
        assertNull(measured().getValue(1).albumGainDb)

        dao.rows.value += row(2, 1, -20.0, 0.5f)

        assertEquals(2f, checkNotNull(measured().getValue(1).albumGainDb), 0.06f)
    }

    @Test
    fun `album values are computed again only when the album changes`() {
        dao.albumSizes[1] = 1
        dao.rows.value = listOf(row(1, 1, -20.0, 0.5f))
        measured()
        measured()
        assertEquals(1, dao.histogramReads)

        dao.albumSizes[1] = 2

        assertNull(measured().getValue(1).albumGainDb)
    }

    @Test
    fun `a broken histogram leaves the album without values`() {
        dao.albumSizes[1] = 1
        dao.rows.value = listOf(row(1, 1, -20.0, 0.5f))
        dao.histograms[1] = byteArrayOf(9)

        assertNull(measured().getValue(1).albumGainDb)
    }

    @Test
    fun `counts come from the database`() =
        assertEquals(LoudnessCounts(measured = 2, untagged = 5), runBlocking { repository.observeCounts().first() })

    @Test
    fun `save keeps the stamps of the track and ignores an unknown one`() {
        val loudness = TrackLoudness(-20.0, 0.5f, histogramAt(-20.0))

        runBlocking {
            repository.save(1, loudness)
            repository.save(200, loudness)
            repository.markFailed(2)
        }

        val row = dao.saved.single()
        assertEquals(1L, row.trackId)
        assertEquals(10L to 20L, row.fileSize to row.dateModified)
        assertEquals(Loudness.ANALYZER_VERSION, row.analyzerVersion)
        assertEquals(5L, row.measuredAt)
        assertEquals(histogramAt(-20.0), LoudnessHistogram.decode(row.histogram))
        assertEquals(2L, dao.failed.single().trackId)
    }
}
