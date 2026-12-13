package org.muzzzlo.player.core.database

import androidx.room.testing.MigrationTestHelper
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Every migration keeps the rows and ends in the schema Room exported for the new version. */
@RunWith(RobolectricTestRunner::class)
class MigrationTest {
    @get:Rule
    val helper = MigrationTestHelper(InstrumentationRegistry.getInstrumentation(), MuzzzloDatabase::class.java)

    @Test
    fun `1 to 2 adds is_damaged and keeps tracks`() {
        helper.createDatabase(DB_NAME, 1).use { db ->
            db.execSQL(
                "INSERT INTO track (id, media_store_id, uri, title, title_key, artist_tag_values, duration_ms, " +
                    "has_cover, has_lyrics, is_missing, is_favorite) " +
                    "VALUES (1, 10, 'content://media/10', 'Song', 'song', '[\"A\"]', 1000, 1, 0, 0, 1)",
            )
        }

        // Also validates the result against schemas/…/2.json.
        helper.runMigrationsAndValidate(DB_NAME, 2, true, MIGRATION_1_2).use { db ->
            db.query("SELECT title, has_cover, is_favorite, is_damaged FROM track WHERE id = 1").use { cursor ->
                cursor.moveToFirst()
                assertEquals("Song", cursor.getString(0))
                assertEquals(1, cursor.getInt(1))
                assertEquals(1, cursor.getInt(2))
                assertEquals(0, cursor.getInt(3))
            }
        }
    }

    @Test
    fun `2 to 3 clears date_modified so every file is read again`() {
        helper.createDatabase(DB_NAME, 2).use { db ->
            db.execSQL(
                "INSERT INTO track (id, media_store_id, uri, title, title_key, artist_tag_values, duration_ms, " +
                    "date_modified, has_cover, has_lyrics, is_missing, is_damaged, rating_tenths, is_favorite) " +
                    "VALUES (1, 10, 'content://media/10', 'Song', 'song', '[\"A\"]', 1000, 55, 1, 0, 0, 0, 67, 1)",
            )
        }

        helper.runMigrationsAndValidate(DB_NAME, 3, true, MIGRATION_2_3).use { db ->
            db.query("SELECT title, date_modified, rating_tenths, is_favorite FROM track WHERE id = 1").use { cursor ->
                cursor.moveToFirst()
                assertEquals("Song", cursor.getString(0))
                assertTrue(cursor.isNull(1))
                assertEquals(67, cursor.getInt(2))
                assertEquals(1, cursor.getInt(3))
            }
        }
    }

    @Test
    fun `3 to 4 adds artist_alias and keeps artists`() {
        helper.createDatabase(DB_NAME, 3).use { db ->
            db.execSQL("INSERT INTO artist (id, name, name_key) VALUES (1, 'Jay-Z', 'jay-z')")
        }

        helper.runMigrationsAndValidate(DB_NAME, 4, true, MIGRATION_3_4).use { db ->
            db.execSQL("INSERT INTO artist_alias (alias_key, alias_display, artist_id) VALUES ('jay z', 'Jay Z', 1)")
            db.query("SELECT a.name, l.alias_display FROM artist a JOIN artist_alias l ON l.artist_id = a.id").use {
                it.moveToFirst()
                assertEquals("Jay-Z", it.getString(0))
                assertEquals("Jay Z", it.getString(1))
            }
        }
    }

    @Test
    fun `4 to 5 adds artist_compound and keeps aliases`() {
        helper.createDatabase(DB_NAME, 4).use { db ->
            db.execSQL("INSERT INTO artist (id, name, name_key) VALUES (1, 'Jay-Z', 'jay-z')")
            db.execSQL("INSERT INTO artist_alias (alias_key, alias_display, artist_id) VALUES ('jay z', 'Jay Z', 1)")
        }

        helper.runMigrationsAndValidate(DB_NAME, 5, true, MIGRATION_4_5).use { db ->
            db.execSQL(
                "INSERT INTO artist_compound (display_name, match_key, builtin_id, created_at) " +
                    "VALUES ('Tyler, The Creator', 'tyler|the creator', 'tyler-the-creator', 1)",
            )
            db.query("SELECT enabled FROM artist_compound").use {
                it.moveToFirst()
                assertEquals(1, it.getInt(0))
            }
            db.query("SELECT alias_display FROM artist_alias").use {
                it.moveToFirst()
                assertEquals("Jay Z", it.getString(0))
            }
        }
    }

    @Test
    fun `5 to 6 adds track and disc totals and clears date_modified`() {
        helper.createDatabase(DB_NAME, 5).use { db ->
            db.execSQL(
                "INSERT INTO track (id, media_store_id, uri, title, title_key, artist_tag_values, duration_ms, " +
                    "date_modified, has_cover, has_lyrics, is_missing, is_damaged, rating_tenths, is_favorite) " +
                    "VALUES (1, 10, 'content://media/10', 'Song', 'song', '[\"A\"]', 1000, 500, " +
                    "0, 0, 0, 0, 67, 1)",
            )
        }

        helper.runMigrationsAndValidate(DB_NAME, 6, true, MIGRATION_5_6).use { db ->
            db.query("SELECT title, track_total, disc_total, date_modified, rating_tenths, is_favorite FROM track")
                .use { cursor ->
                    cursor.moveToFirst()
                    assertEquals("Song", cursor.getString(0))
                    assertTrue(cursor.isNull(1))
                    assertTrue(cursor.isNull(2))
                    assertTrue(cursor.isNull(3))
                    assertEquals(67, cursor.getInt(4))
                    assertEquals(1, cursor.getInt(5))
                }
        }
    }

    @Test
    fun `6 to 7 adds ReplayGain columns and clears date_modified`() {
        helper.createDatabase(DB_NAME, 6).use { db ->
            db.execSQL(
                "INSERT INTO track (id, media_store_id, uri, title, title_key, artist_tag_values, duration_ms, " +
                    "track_total, date_modified, has_cover, has_lyrics, is_missing, is_damaged, rating_tenths, " +
                    "is_favorite) VALUES (1, 10, 'content://media/10', 'Song', 'song', '[\"A\"]', 1000, 12, 500, " +
                    "0, 0, 0, 0, 67, 1)",
            )
        }

        helper.runMigrationsAndValidate(DB_NAME, 7, true, MIGRATION_6_7).use { db ->
            db.query(
                "SELECT title, track_total, date_modified, rating_tenths, is_favorite, " +
                    "rg_track_gain, rg_track_peak, rg_album_gain, rg_album_peak FROM track",
            ).use { cursor ->
                cursor.moveToFirst()
                assertEquals("Song", cursor.getString(0))
                assertEquals(12, cursor.getInt(1))
                assertTrue(cursor.isNull(2))
                assertEquals(67, cursor.getInt(3))
                assertEquals(1, cursor.getInt(4))
                (5..8).forEach { assertTrue(cursor.isNull(it)) }
            }
        }
    }

    @Test
    fun `7 to 8 adds listen_event that keeps its rows when the track goes`() {
        helper.createDatabase(DB_NAME, 7).use { db ->
            db.execSQL(
                "INSERT INTO track (id, media_store_id, uri, title, title_key, artist_tag_values, duration_ms, " +
                    "date_modified, has_cover, has_lyrics, is_missing, is_damaged, rating_tenths, is_favorite) " +
                    "VALUES (1, 10, 'content://media/10', 'Song', 'song', '[\"A\"]', 1000, 500, " +
                    "0, 0, 0, 0, 67, 1)",
            )
        }

        helper.runMigrationsAndValidate(DB_NAME, 8, true, MIGRATION_7_8).use { db ->
            db.execSQL("PRAGMA foreign_keys = ON")
            db.execSQL(
                "INSERT INTO listen_event (track_id, started_at, played_ms, duration_ms, counted, skipped, " +
                    "title_snapshot, artists_snapshot) VALUES (1, 100, 900, 1000, 1, 0, 'Song', '[\"A\"]')",
            )
            db.execSQL("DELETE FROM track WHERE id = 1")
            db.query("SELECT track_id, title_snapshot, artists_snapshot, counted FROM listen_event").use { cursor ->
                cursor.moveToFirst()
                assertTrue(cursor.isNull(0))
                assertEquals("Song", cursor.getString(1))
                assertEquals("[\"A\"]", cursor.getString(2))
                assertEquals(1, cursor.getInt(3))
            }
        }
    }

    @Test
    fun `8 to 9 adds playlists that follow their tracks`() {
        helper.createDatabase(DB_NAME, 8).use { db ->
            db.execSQL(
                "INSERT INTO track (id, media_store_id, uri, title, title_key, artist_tag_values, duration_ms, " +
                    "date_modified, has_cover, has_lyrics, is_missing, is_damaged, rating_tenths, is_favorite) " +
                    "VALUES (1, 10, 'content://media/10', 'Song', 'song', '[\"A\"]', 1000, 500, 0, 0, 0, 0, 67, 1)",
            )
        }

        helper.runMigrationsAndValidate(DB_NAME, 9, true, MIGRATION_8_9).use { db ->
            db.execSQL("PRAGMA foreign_keys = ON")
            db.execSQL("INSERT INTO playlist (id, name, created_at) VALUES (1, 'Mix', 5)")
            db.execSQL("INSERT INTO playlist_track (playlist_id, track_id, position) VALUES (1, 1, 0), (1, 1, 1)")
            db.query("SELECT COUNT(*) FROM playlist_track").use {
                it.moveToFirst()
                assertEquals(2, it.getInt(0))
            }
            db.execSQL("DELETE FROM track WHERE id = 1")
            db.query("SELECT COUNT(*), (SELECT name FROM playlist) FROM playlist_track").use {
                it.moveToFirst()
                assertEquals(0, it.getInt(0))
                assertEquals("Mix", it.getString(1))
            }
        }
    }

    @Test
    fun `9 to 10 dates the existing favorites with zero`() {
        helper.createDatabase(DB_NAME, 9).use { db ->
            db.execSQL(
                "INSERT INTO track (id, media_store_id, uri, title, title_key, artist_tag_values, duration_ms, " +
                    "date_modified, has_cover, has_lyrics, is_missing, is_damaged, rating_tenths, is_favorite) " +
                    "VALUES (1, 10, 'content://media/10', 'Song', 'song', '[\"A\"]', 1000, 500, 0, 0, 0, 0, 67, 1), " +
                    "(2, 11, 'content://media/11', 'Other', 'other', '[]', 1000, 500, 0, 0, 0, 0, NULL, 0)",
            )
        }

        helper.runMigrationsAndValidate(DB_NAME, 10, true, MIGRATION_9_10).use { db ->
            db.query("SELECT id, rating_tenths, is_favorite, favorited_at FROM track ORDER BY id").use {
                it.moveToFirst()
                assertEquals(67, it.getInt(1))
                assertEquals(1, it.getInt(2))
                assertEquals(0L, it.getLong(3))
                it.moveToNext()
                assertEquals(0, it.getInt(2))
                assertTrue(it.isNull(3))
            }
        }
    }

    @Test
    fun `10 to 11 drops every cached accent`() {
        helper.createDatabase(DB_NAME, 10).use { db ->
            db.execSQL(
                "INSERT INTO album (id, title, title_key, accent_color) " +
                    "VALUES (1, 'Grey', 'grey', 0), (2, 'Blue', 'blue', -14531363), (3, 'New', 'new', NULL)",
            )
        }

        helper.runMigrationsAndValidate(DB_NAME, 11, true, MIGRATION_10_11).use { db ->
            db.query("SELECT COUNT(*), COUNT(accent_color) FROM album").use {
                it.moveToFirst()
                assertEquals(3, it.getInt(0))
                assertEquals(0, it.getInt(1))
            }
        }
    }

    @Test
    fun `11 to 12 adds the playlist cover and keeps playlists without one`() {
        helper.createDatabase(DB_NAME, 11).use { db ->
            db.execSQL("INSERT INTO playlist (id, name, created_at) VALUES (1, 'Mix', 5)")
        }

        helper.runMigrationsAndValidate(DB_NAME, 12, true, MIGRATION_11_12).use { db ->
            db.execSQL(
                "INSERT INTO playlist (id, name, created_at, cover_path) VALUES (2, 'Own', 6, '/covers/2-1.jpg')",
            )
            db.query("SELECT name, cover_path FROM playlist ORDER BY id").use {
                it.moveToFirst()
                assertEquals("Mix", it.getString(0))
                assertTrue(it.isNull(1))
                it.moveToNext()
                assertEquals("/covers/2-1.jpg", it.getString(1))
            }
        }
    }

    @Test
    fun `12 to 13 adds the folder cover and keeps albums and their accent`() {
        helper.createDatabase(DB_NAME, 12).use { db ->
            db.execSQL("INSERT INTO album (id, title, title_key, accent_color) VALUES (1, 'Album', 'album', 255)")
        }

        helper.runMigrationsAndValidate(DB_NAME, 13, true, MIGRATION_12_13).use { db ->
            db.query("SELECT title, accent_color, folder_cover_uri, folder_cover_modified FROM album").use {
                it.moveToFirst()
                assertEquals("Album", it.getString(0))
                assertEquals(255, it.getInt(1))
                assertTrue(it.isNull(2))
                assertTrue(it.isNull(3))
            }
        }
    }

    @Test
    fun `13 to 14 adds deleted_at and keeps tracks not deleted`() {
        helper.createDatabase(DB_NAME, 13).use { db ->
            db.execSQL(
                "INSERT INTO track (id, media_store_id, uri, title, title_key, artist_tag_values, duration_ms, " +
                    "has_cover, has_lyrics, is_missing, is_favorite, rating_tenths) " +
                    "VALUES (1, 10, 'content://media/10', 'Song', 'song', '[]', 1000, 0, 0, 1, 1, 67)",
            )
        }

        helper.runMigrationsAndValidate(DB_NAME, 14, true, MIGRATION_13_14).use { db ->
            db.query("SELECT title, is_missing, rating_tenths, deleted_at FROM track WHERE id = 1").use {
                it.moveToFirst()
                assertEquals("Song", it.getString(0))
                assertEquals(1, it.getInt(1))
                assertEquals(67, it.getInt(2))
                assertTrue(it.isNull(3))
            }
        }
    }

    @Test
    fun `14 to 15 adds genre tables and makes the next scan read every file`() {
        helper.createDatabase(DB_NAME, 14).use { db ->
            db.execSQL(
                "INSERT INTO track (id, media_store_id, uri, title, title_key, artist_tag_values, duration_ms, " +
                    "date_modified, has_cover, has_lyrics, is_missing, is_favorite, rating_tenths) " +
                    "VALUES (1, 10, 'content://media/10', 'Song', 'song', '[]', 1000, 55, 0, 0, 0, 1, 67)",
            )
        }

        helper.runMigrationsAndValidate(DB_NAME, 15, true, MIGRATION_14_15).use { db ->
            db.query("SELECT title, date_modified, rating_tenths, is_favorite FROM track WHERE id = 1").use {
                it.moveToFirst()
                assertEquals("Song", it.getString(0))
                assertTrue(it.isNull(1))
                assertEquals(67, it.getInt(2))
                assertEquals(1, it.getInt(3))
            }
            db.execSQL("INSERT INTO genre (id, name, name_key) VALUES (1, 'Rock', 'rock')")
            db.execSQL("INSERT INTO track_genre (track_id, genre_id, position) VALUES (1, 1, 0)")
            db.query("SELECT COUNT(*) FROM track_genre").use {
                it.moveToFirst()
                assertEquals(1, it.getInt(0))
            }
        }
    }

    @Test
    fun `15 to 16 adds the smart playlist table`() {
        helper.createDatabase(DB_NAME, 15).use { db ->
            db.execSQL("INSERT INTO playlist (id, name, created_at) VALUES (1, 'Mine', 5)")
        }

        helper.runMigrationsAndValidate(DB_NAME, 16, true, MIGRATION_15_16).use { db ->
            db.execSQL("INSERT INTO smart_playlist (name, rules_json, created_at) VALUES ('Top', '{}', 7)")
            db.query("SELECT (SELECT name FROM playlist), (SELECT name FROM smart_playlist)").use {
                it.moveToFirst()
                assertEquals("Mine", it.getString(0))
                assertEquals("Top", it.getString(1))
            }
        }
    }

    @Test
    fun `16 to 17 adds generated playlists, the source of listens and the gradient of playlists`() {
        helper.createDatabase(DB_NAME, 16).use { db ->
            db.execSQL(
                "INSERT INTO listen_event (id, track_id, started_at, played_ms, duration_ms, counted, skipped, " +
                    "title_snapshot, artists_snapshot) VALUES (1, NULL, 5, 1, 1, 1, 0, 'Song', '[]')",
            )
            db.execSQL("INSERT INTO playlist (id, name, created_at) VALUES (1, 'Mine', 5)")
        }

        helper.runMigrationsAndValidate(DB_NAME, 17, true, MIGRATION_16_17).use { db ->
            db.query("SELECT (SELECT source_kind FROM listen_event), (SELECT cover_gradient FROM playlist)").use {
                it.moveToFirst()
                assertTrue(it.isNull(0))
                assertTrue(it.isNull(1))
            }
            db.execSQL("INSERT INTO generated_playlist (kind, day, gradient, created_at) VALUES ('onRepeat', 1, 0, 2)")
            db.query("SELECT kind FROM generated_playlist").use {
                it.moveToFirst()
                assertEquals("onRepeat", it.getString(0))
            }
        }
    }

    @Test
    fun `migration 17 to 18 adds the period of seasonal sets`() {
        helper.createDatabase(DB_NAME, 17).use { db ->
            db.execSQL("INSERT INTO generated_playlist (kind, day, gradient, created_at) VALUES ('onRepeat', 1, 0, 2)")
        }

        helper.runMigrationsAndValidate(DB_NAME, 18, true, MIGRATION_17_18).use { db ->
            db.query("SELECT period FROM generated_playlist").use {
                it.moveToFirst()
                assertTrue(it.isNull(0))
            }
            db.execSQL(
                "INSERT INTO generated_playlist (kind, day, gradient, created_at, period) " +
                    "VALUES ('mostPlayedYear', 1, 8, 2, 'year:2026')",
            )
            db.query("SELECT period FROM generated_playlist WHERE kind = 'mostPlayedYear'").use {
                it.moveToFirst()
                assertEquals("year:2026", it.getString(0))
            }
        }
    }

    @Test
    fun `migration 18 to 19 adds the dismissed duplicate groups and keeps the tracks`() {
        helper.createDatabase(DB_NAME, 18).use { db ->
            db.execSQL(
                "INSERT INTO track (id, media_store_id, uri, title, title_key, artist_tag_values, duration_ms, " +
                    "has_cover, has_lyrics, is_missing, is_damaged, is_favorite) " +
                    "VALUES (1, 10, 'content://media/10', 'Song', 'song', '[\"A\"]', 1000, 0, 0, 0, 0, 1)",
            )
        }

        helper.runMigrationsAndValidate(DB_NAME, 19, true, MIGRATION_18_19).use { db ->
            db.query("SELECT title, is_favorite FROM track WHERE id = 1").use {
                it.moveToFirst()
                assertEquals("Song", it.getString(0))
                assertEquals(1, it.getInt(1))
            }
            db.execSQL("INSERT INTO dismissed_duplicate (group_key, dismissed_at) VALUES ('1,2', 5)")
            db.query("SELECT group_key FROM dismissed_duplicate").use {
                it.moveToFirst()
                assertEquals("1,2", it.getString(0))
            }
        }
    }

    @Test
    fun `migration 19 to 20 adds the cover of generated sets and marks the daily sets as old`() {
        helper.createDatabase(DB_NAME, 19).use { db ->
            db.execSQL(
                "INSERT INTO generated_playlist (kind, day, gradient, created_at, period) " +
                    "VALUES ('onRepeat', 20000, 0, 1, NULL), ('mostPlayedYear', 20000, 8, 2, 'year:2026')",
            )
        }

        helper.runMigrationsAndValidate(DB_NAME, 20, true, MIGRATION_19_20).use { db ->
            db.query("SELECT kind, day, cover_artist_id, cover_album_id FROM generated_playlist ORDER BY id").use {
                it.moveToFirst()
                assertEquals("onRepeat", it.getString(0))
                assertEquals(0, it.getLong(1))
                assertTrue(it.isNull(2))
                assertTrue(it.isNull(3))
                it.moveToNext()
                assertEquals("mostPlayedYear", it.getString(0))
                assertEquals(20000, it.getLong(1))
            }
            db.execSQL("UPDATE generated_playlist SET cover_artist_id = 5, cover_album_id = 6 WHERE kind = 'onRepeat'")
            db.query("SELECT cover_artist_id, cover_album_id FROM generated_playlist WHERE kind = 'onRepeat'").use {
                it.moveToFirst()
                assertEquals(5, it.getLong(0))
                assertEquals(6, it.getLong(1))
            }
        }
    }

    @Test
    fun `migration 20 to 21 adds the saved playlist of generated sets`() {
        helper.createDatabase(DB_NAME, 20).use { db ->
            db.execSQL(
                "INSERT INTO generated_playlist (kind, day, gradient, created_at) VALUES ('onRepeat', 20000, 0, 1)",
            )
        }

        helper.runMigrationsAndValidate(DB_NAME, 21, true, MIGRATION_20_21).use { db ->
            db.query("SELECT kind, saved_playlist_id FROM generated_playlist").use {
                it.moveToFirst()
                assertEquals("onRepeat", it.getString(0))
                assertTrue(it.isNull(1))
            }
            db.execSQL("UPDATE generated_playlist SET saved_playlist_id = 7 WHERE kind = 'onRepeat'")
            db.query("SELECT saved_playlist_id FROM generated_playlist").use {
                it.moveToFirst()
                assertEquals(7, it.getLong(0))
            }
        }
    }

    @Test
    fun `migration 21 to 22 adds the track volume at 0`() {
        helper.createDatabase(DB_NAME, 21).use { db ->
            db.execSQL(
                "INSERT INTO track (id, media_store_id, uri, title, title_key, artist_tag_values, duration_ms, " +
                    "has_cover, has_lyrics, is_missing, is_damaged, is_favorite) " +
                    "VALUES (1, 10, 'content://media/10', 'Song', 'song', '[]', 1000, 0, 0, 0, 0, 0)",
            )
        }

        helper.runMigrationsAndValidate(DB_NAME, 22, true, MIGRATION_21_22).use { db ->
            db.query("SELECT volume_offset_tenths FROM track WHERE id = 1").use {
                it.moveToFirst()
                assertEquals(0, it.getInt(0))
            }
        }
    }

    @Test
    fun `migration 22 to 23 adds the non-stop ban, empty`() {
        helper.createDatabase(DB_NAME, 22).use { db ->
            db.execSQL(
                "INSERT INTO track (id, media_store_id, uri, title, title_key, artist_tag_values, duration_ms, " +
                    "has_cover, has_lyrics, is_missing, is_damaged, is_favorite) " +
                    "VALUES (1, 10, 'content://media/10', 'Song', 'song', '[]', 1000, 0, 0, 0, 0, 0)",
            )
        }

        helper.runMigrationsAndValidate(DB_NAME, 23, true, MIGRATION_22_23).use { db ->
            db.query("SELECT non_stop_banned_at FROM track WHERE id = 1").use {
                it.moveToFirst()
                assertTrue(it.isNull(0))
            }
        }
    }

    @Test
    fun `migration 23 to 24 adds the measured loudness, empty`() {
        helper.createDatabase(DB_NAME, 23).use { db ->
            db.execSQL(
                "INSERT INTO track (id, media_store_id, uri, title, title_key, artist_tag_values, duration_ms, " +
                    "has_cover, has_lyrics, is_missing, is_damaged, is_favorite) " +
                    "VALUES (1, 10, 'content://media/10', 'Song', 'song', '[]', 1000, 0, 0, 0, 0, 0)",
            )
        }

        helper.runMigrationsAndValidate(DB_NAME, 24, true, MIGRATION_23_24).use { db ->
            for (table in listOf("track_loudness", "track_loudness_failed")) {
                db.query("SELECT COUNT(*) FROM $table").use {
                    it.moveToFirst()
                    assertEquals(0, it.getInt(0))
                }
            }
            db.query("SELECT title FROM track WHERE id = 1").use {
                it.moveToFirst()
                assertEquals("Song", it.getString(0))
            }
        }
    }

    private companion object {
        const val DB_NAME = "migration-test.db"
    }
}
