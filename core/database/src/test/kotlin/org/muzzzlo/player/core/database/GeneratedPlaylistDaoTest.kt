package org.muzzzlo.player.core.database

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.muzzzlo.player.core.database.entity.AlbumEntity
import org.muzzzlo.player.core.database.entity.ArtistEntity
import org.muzzzlo.player.core.database.entity.GeneratedPlaylistEntity
import org.muzzzlo.player.core.database.entity.ListenEventEntity
import org.muzzzlo.player.core.database.entity.PlaylistEntity
import org.muzzzlo.player.core.database.entity.TrackArtistEntity
import org.muzzzlo.player.core.database.entity.TrackEntity
import org.robolectric.RobolectricTestRunner

/** Generated playlists and what they change around them (task 2.5.7). */
@RunWith(RobolectricTestRunner::class)
class GeneratedPlaylistDaoTest {
    private lateinit var db: MuzzzloDatabase

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, MuzzzloDatabase::class.java).allowMainThreadQueries().build()
    }

    @After
    fun tearDown() = db.close()

    private suspend fun track(
        id: Long,
        missing: Boolean = false,
        albumId: Long? = null,
    ): Long =
        db.libraryDao().insertTrack(
            TrackEntity(
                id = id,
                mediaStoreId = null,
                uri = "content://$id",
                title = "Song $id",
                titleKey = "song $id",
                artistTagValues = "[]",
                albumId = albumId,
                durationMs = 1000,
                isMissing = missing,
            ),
        )

    private fun set(
        kind: String,
        day: Long = 100,
        createdAt: Long = 1000,
    ) = GeneratedPlaylistEntity(kind = kind, day = day, gradient = 3, createdAt = createdAt)

    private fun event(
        trackId: Long,
        startedAt: Long,
        sourceKind: String? = null,
    ) = ListenEventEntity(
        trackId = trackId,
        startedAt = startedAt,
        playedMs = 1000,
        durationMs = 1000,
        counted = true,
        skipped = false,
        titleSnapshot = "Song",
        artistsSnapshot = "[]",
        sourceKind = sourceKind,
    )

    @Test
    fun `a new set replaces the old one of its kind with its tracks`() =
        runBlocking {
            val dao = db.generatedPlaylistDao()
            (1L..4L).forEach { track(it) }
            dao.replace(set("onRepeat", day = 99), listOf(1, 2))
            dao.replace(set("onRepeat", day = 100), listOf(4, 3, 1))
            dao.replace(set("bestRated"), listOf(2))

            assertEquals(listOf(4L, 3L, 1L), dao.trackIds("onRepeat"))
            assertEquals(100L, dao.byKind("onRepeat")?.day)
            assertEquals(2, dao.all().size)
            assertEquals(listOf(4L, 3L, 1L), dao.observeTracks("onRepeat").first().map { it.id })
        }

    @Test
    fun `counts skip missing files and the latest listen counts only from the set`() =
        runBlocking {
            val dao = db.generatedPlaylistDao()
            track(1)
            track(2, missing = true)
            track(3)
            dao.replace(set("onRepeat", createdAt = 1000), listOf(1, 2, 3))
            db.listenEventDao().insert(event(1, startedAt = 900, sourceKind = "onRepeat"))
            db.listenEventDao().insert(event(3, startedAt = 1200, sourceKind = "bestRated"))

            val row = dao.observe("onRepeat").first()
            assertEquals(2, row?.trackCount)
            assertNull(row?.lastStartedAt)
            assertEquals(listOf(1L, 3L), dao.trackIds("onRepeat"))

            db.listenEventDao().insert(event(3, startedAt = 1500, sourceKind = "onRepeat"))
            assertEquals(1500L, dao.observe("onRepeat").first()?.lastStartedAt)
        }

    @Test
    fun `a deleted track leaves the set`() =
        runBlocking {
            val dao = db.generatedPlaylistDao()
            track(1)
            track(2)
            dao.replace(set("onRepeat"), listOf(1, 2))
            db.libraryDao().markDeleted(1, nowMs = 0)
            db.libraryDao().deleteExpiredTracks(cutoffMs = 1)
            assertEquals(listOf(2L), dao.trackIds("onRepeat"))
        }

    @Test
    fun `listens from a generated playlist do not move the album up`() =
        runBlocking {
            val album = db.libraryDao().insertAlbum(AlbumEntity(title = "A", titleKey = "a"))
            val other = db.libraryDao().insertAlbum(AlbumEntity(title = "B", titleKey = "b"))
            track(1, albumId = album)
            track(2, albumId = other)
            db.listenEventDao().insert(event(1, startedAt = 10))
            db.listenEventDao().insert(event(2, startedAt = 20, sourceKind = "onRepeat"))

            assertEquals(listOf(album), db.listenEventDao().observeRecentAlbums(5).first().map { it.albumId })
        }

    @Test
    fun `a kept generated playlist keeps its gradient`() =
        runBlocking {
            val id =
                db.playlistDao().insertPlaylist(
                    PlaylistEntity(name = "On Repeat", createdAt = 1, coverGradient = 7),
                )
            assertEquals(7, db.playlistDao().observePlaylist(id).first()?.coverGradient)
        }

    @Test
    fun `the saved playlist of a set counts only while it is there and goes with a new set`() =
        runBlocking {
            val dao = db.generatedPlaylistDao()
            track(1)
            dao.replace(set("onRepeat"), listOf(1))
            assertNull(dao.savedPlaylistId("onRepeat"))

            val id = db.playlistDao().insertPlaylist(PlaylistEntity(name = "On Repeat", createdAt = 1))
            dao.setSavedPlaylist("onRepeat", id)
            assertEquals(id, dao.savedPlaylistId("onRepeat"))
            assertEquals(id, dao.observe("onRepeat").first()?.savedPlaylistId)

            db.playlistDao().deletePlaylist(id)
            assertNull(dao.savedPlaylistId("onRepeat"))
            assertNull(dao.observe("onRepeat").first()?.savedPlaylistId)

            val again = db.playlistDao().insertPlaylist(PlaylistEntity(name = "On Repeat", createdAt = 2))
            dao.setSavedPlaylist("onRepeat", again)
            dao.replace(set("onRepeat", day = 101), listOf(1))
            assertNull(dao.savedPlaylistId("onRepeat"))
        }

    @Test
    fun `the daily mix reads counted listens oldest first with their source`() =
        runBlocking {
            track(1)
            db.listenEventDao().insert(event(1, startedAt = 30, sourceKind = "dailyMix"))
            db.listenEventDao().insert(event(1, startedAt = 10))
            db.listenEventDao().insert(event(1, startedAt = 20).copy(counted = false, skipped = true))

            val listens = db.listenEventDao().countedListens()
            assertEquals(listOf(10L, 30L), listens.map { it.startedAt })
            assertEquals(listOf(null, "dailyMix"), listens.map { it.sourceKind })
        }

    @Test
    fun `a seasonal set keeps its period and counts listens of its range only`() =
        runBlocking {
            (1L..2L).forEach { track(it) }
            val dao = db.generatedPlaylistDao()
            dao.replace(set("mostPlayedSeason").copy(period = "season:2026-autumn"), listOf(2))
            assertEquals("season:2026-autumn", dao.observe("mostPlayedSeason").first()?.period)

            listOf(99L, 100L, 150L, 150L, 200L).forEach { db.listenEventDao().insert(event(1, startedAt = it)) }
            db.listenEventDao().insert(event(2, startedAt = 120))
            db.listenEventDao().insert(event(2, startedAt = 130).copy(counted = false, skipped = true))

            val stats = db.listenEventDao().trackPlayStatsBetween(100, 200).associate { it.trackId to it.plays }
            assertEquals(mapOf(1L to 3, 2L to 1), stats)
        }

    @Test
    fun `the row carries the cover chosen for the set with the photo of its artist`() =
        runBlocking {
            val dao = db.generatedPlaylistDao()
            val artist =
                db.libraryDao().insertArtist(ArtistEntity(name = "A", nameKey = "a", photoUri = "/photos/a.jpg"))
            track(1)
            dao.replace(set("onRepeat").copy(coverArtistId = artist, coverAlbumId = 4), listOf(1))
            dao.replace(set("bestRated"), listOf(1))

            val row = dao.observe("onRepeat").first()
            assertEquals(artist, row?.coverArtistId)
            assertEquals("/photos/a.jpg", row?.coverArtistPhoto)
            assertEquals(4L, row?.coverAlbumId)
            assertNull(dao.observe("bestRated").first()?.coverArtistId)

            db.libraryDao().setArtistPhotoPath(artist, null)
            assertNull(dao.observe("onRepeat").first()?.coverArtistPhoto)
        }

    @Test
    fun `cover queries give the artists with photos of the tracks and the albums that have a cover`() =
        runBlocking {
            val lib = db.libraryDao()
            val withPhoto = lib.insertArtist(ArtistEntity(name = "A", nameKey = "a", photoUri = "/a.jpg"))
            val without = lib.insertArtist(ArtistEntity(name = "B", nameKey = "b"))
            val inTags = lib.insertAlbum(AlbumEntity(title = "T", titleKey = "t"))
            val inFolder =
                lib.insertAlbum(AlbumEntity(title = "F", titleKey = "f", folderCoverUri = "content://folder/1"))
            val bare = lib.insertAlbum(AlbumEntity(title = "N", titleKey = "n"))
            val lost = lib.insertAlbum(AlbumEntity(title = "L", titleKey = "l"))
            track(1, albumId = inTags)
            lib.insertTrack(coverTrack(2, inTags, hasCover = true, missing = false))
            lib.insertTrack(coverTrack(3, lost, hasCover = true, missing = true))
            lib.insertTrackArtists(
                listOf(
                    TrackArtistEntity(1, without, 0),
                    TrackArtistEntity(1, withPhoto, 1),
                    TrackArtistEntity(2, without, 0),
                ),
            )

            val artists = lib.artistPhotosFor(listOf(1, 2))
            assertEquals(listOf(without, withPhoto, without), artists.map { it.id })
            assertEquals(listOf(null, "/a.jpg", null), artists.map { it.photoPath })
            assertEquals(
                setOf(inTags, inFolder),
                lib.albumIdsWithCover(listOf(inTags, inFolder, bare, lost)).toSet(),
            )
            assertTrue(lib.albumIdsWithCover(emptyList()).isEmpty())
        }

    private fun coverTrack(
        id: Long,
        albumId: Long,
        hasCover: Boolean,
        missing: Boolean,
    ) = TrackEntity(
        id = id,
        mediaStoreId = null,
        uri = "content://$id",
        title = "Song $id",
        titleKey = "song $id",
        artistTagValues = "[]",
        albumId = albumId,
        durationMs = 1000,
        hasCover = hasCover,
        isMissing = missing,
    )
}
