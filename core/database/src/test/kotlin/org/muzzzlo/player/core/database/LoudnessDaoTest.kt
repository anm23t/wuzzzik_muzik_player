package org.muzzzlo.player.core.database

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.muzzzlo.player.core.database.dao.AlbumTrackCount
import org.muzzzlo.player.core.database.dao.LoudnessCountRow
import org.muzzzlo.player.core.database.entity.AlbumEntity
import org.muzzzlo.player.core.database.entity.TrackEntity
import org.muzzzlo.player.core.database.entity.TrackLoudnessEntity
import org.robolectric.RobolectricTestRunner

/** Measured loudness and when it counts (task 2.10.2). */
@RunWith(RobolectricTestRunner::class)
class LoudnessDaoTest {
    private lateinit var db: MuzzzloDatabase
    private val dao get() = db.loudnessDao()

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, MuzzzloDatabase::class.java).allowMainThreadQueries().build()
    }

    @After
    fun tearDown() = db.close()

    private fun track(
        id: Long,
        albumId: Long? = null,
        fileSize: Long? = 100,
        dateModified: Long? = 200,
        missing: Boolean = false,
        trackGain: Float? = null,
        albumGain: Float? = null,
    ) = TrackEntity(
        id = id,
        mediaStoreId = null,
        uri = "content://$id",
        title = "Song $id",
        titleKey = "song $id",
        artistTagValues = "[]",
        albumId = albumId,
        durationMs = 1000,
        fileSize = fileSize,
        dateModified = dateModified,
        isMissing = missing,
        rgTrackGain = trackGain,
        rgAlbumGain = albumGain,
    )

    private suspend fun add(track: TrackEntity): Long = db.libraryDao().insertTrack(track)

    private fun change(
        id: Long,
        set: String,
    ) = db.openHelper.writableDatabase.execSQL("UPDATE track SET $set WHERE id = $id")

    private suspend fun measure(
        id: Long,
        version: Int = VERSION,
    ) = dao.upsertFor(id) {
        TrackLoudnessEntity(id, -20.0, 0.5f, byteArrayOf(id.toByte()), it.fileSize, it.dateModified, version, 1)
    }

    private suspend fun validIds() = dao.observeValid(VERSION).first().map { it.trackId }

    @Test
    fun `a row counts while size, date and version are the same`() =
        runBlocking {
            (1L..3L).forEach { add(track(it)) }
            measure(1)
            measure(2)
            measure(3, version = VERSION - 1)

            assertEquals(listOf(1L, 2L), validIds())

            change(1, "file_size = 101")
            change(2, "date_modified = 201")
            assertEquals(emptyList<Long>(), validIds())
            assertEquals(listOf(1L, 2L, 3L), dao.unmeasuredTrackIds(10, VERSION))
        }

    @Test
    fun `a file without size and date keeps its measurement`() =
        runBlocking {
            add(track(1, fileSize = null, dateModified = null))
            measure(1)

            assertEquals(listOf(1L), validIds())
        }

    @Test
    fun `deleting a track deletes its rows`() =
        runBlocking {
            add(track(1))
            add(track(2))
            measure(1)
            dao.markFailedFor(2, VERSION)

            db.openHelper.writableDatabase.execSQL("DELETE FROM track")

            for (table in listOf("track_loudness", "track_loudness_failed")) {
                db.query("SELECT COUNT(*) FROM $table", null).use {
                    it.moveToFirst()
                    assertEquals(table, 0, it.getInt(0))
                }
            }
        }

    @Test
    fun `an unknown track is ignored`() =
        runBlocking {
            measure(9)
            dao.markFailedFor(9, VERSION)

            assertEquals(emptyList<Long>(), validIds())
        }

    @Test
    fun `tracks to measure skip tagged, measured, failed and missing ones`() =
        runBlocking {
            add(track(1))
            add(track(2, trackGain = -3f))
            add(track(3, albumGain = -3f))
            add(track(4))
            add(track(5))
            add(track(6, missing = true))
            add(track(7))
            measure(4)
            dao.markFailedFor(5, VERSION)

            assertEquals(listOf(1L, 7L), dao.unmeasuredTrackIds(10, VERSION))
            assertEquals(LoudnessCountRow(measured = 1, untagged = 4), dao.observeCounts(VERSION).first())
            assertEquals(listOf(1L), dao.unmeasuredTrackIds(1, VERSION))
            assertTrue(dao.needsMeasuring(1L, VERSION))
            assertFalse(dao.needsMeasuring(2L, VERSION))
            assertFalse(dao.needsMeasuring(4L, VERSION))
            assertFalse(dao.needsMeasuring(5L, VERSION))
            assertEquals(listOf(5L), dao.observeFailedIds(VERSION).first())

            change(5, "file_size = 101")
            assertEquals(listOf(1L, 5L, 7L), dao.unmeasuredTrackIds(10, VERSION))
        }

    @Test
    fun `album queries count present tracks and their histograms`() =
        runBlocking {
            val album = db.libraryDao().insertAlbum(AlbumEntity(title = "A", titleKey = "a"))
            add(track(1, albumId = album))
            add(track(2, albumId = album))
            add(track(3, albumId = album, missing = true))
            measure(1)
            measure(3)

            assertEquals(listOf(AlbumTrackCount(album, 2)), dao.presentTrackCounts())
            val histograms = dao.histogramsOfAlbum(album, VERSION)
            assertEquals(1, histograms.size)
            assertArrayEquals(byteArrayOf(1), histograms.single())
            assertEquals(listOf(album), dao.observeValid(VERSION).first().map { it.albumId })
        }

    private companion object {
        const val VERSION = 1
    }
}
