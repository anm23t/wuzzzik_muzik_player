package org.muzzzlo.player.core.database

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/** Version 2: `track.is_damaged`, set for files that crashed the native tag reader (task 0.3.2). */
val MIGRATION_1_2 =
    object : Migration(1, 2) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE track ADD COLUMN is_damaged INTEGER NOT NULL DEFAULT 0")
        }
    }

/**
 * Version 3: no schema change. Album artists now come from the album artist tag (task 0.3.5a), so every file is
 * read again on the next scan: clearing `date_modified` makes the indexer treat each track as changed.
 */
val MIGRATION_2_3 =
    object : Migration(2, 3) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("UPDATE track SET date_modified = NULL")
        }
    }

/** Version 4: `artist_alias`, spellings that point to one artist (task 0.4.4, the "Check" button fills it in 0.4.5). */
val MIGRATION_3_4 =
    object : Migration(3, 4) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `artist_alias` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                    "`alias_key` TEXT NOT NULL, `alias_display` TEXT NOT NULL, `artist_id` INTEGER NOT NULL, " +
                    "FOREIGN KEY(`artist_id`) REFERENCES `artist`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE)",
            )
            db.execSQL(
                "CREATE UNIQUE INDEX IF NOT EXISTS `index_artist_alias_alias_key` ON `artist_alias` (`alias_key`)",
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_artist_alias_artist_id` ON `artist_alias` (`artist_id`)")
        }
    }

/** Version 5: `artist_compound`, artist names with a comma inside (task 0.4.6). */
val MIGRATION_4_5 =
    object : Migration(4, 5) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `artist_compound` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                    "`display_name` TEXT NOT NULL, `match_key` TEXT NOT NULL, `builtin_id` TEXT, " +
                    "`enabled` INTEGER NOT NULL DEFAULT 1, `created_at` INTEGER NOT NULL)",
            )
            db.execSQL(
                "CREATE UNIQUE INDEX IF NOT EXISTS `index_artist_compound_match_key` " +
                    "ON `artist_compound` (`match_key`)",
            )
            db.execSQL(
                "CREATE UNIQUE INDEX IF NOT EXISTS `index_artist_compound_builtin_id` " +
                    "ON `artist_compound` (`builtin_id`)",
            )
        }
    }

/**
 * Version 6: `track.track_total` and `track.disc_total` for the artist card sections (task 0.4.11). Clearing
 * `date_modified` makes the next scan read every file again, so the new columns get filled.
 */
val MIGRATION_5_6 =
    object : Migration(5, 6) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE track ADD COLUMN track_total INTEGER")
            db.execSQL("ALTER TABLE track ADD COLUMN disc_total INTEGER")
            db.execSQL("UPDATE track SET date_modified = NULL")
        }
    }

/**
 * Version 7: ReplayGain values of a track (task 0.5.3). Clearing `date_modified` makes the next scan read every file
 * again, so the new columns get filled.
 */
val MIGRATION_6_7 =
    object : Migration(6, 7) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE track ADD COLUMN rg_track_gain REAL")
            db.execSQL("ALTER TABLE track ADD COLUMN rg_track_peak REAL")
            db.execSQL("ALTER TABLE track ADD COLUMN rg_album_gain REAL")
            db.execSQL("ALTER TABLE track ADD COLUMN rg_album_peak REAL")
            db.execSQL("UPDATE track SET date_modified = NULL")
        }
    }

/** Version 8: `listen_event`, the listens of the statistics (task 0.6.1). */
val MIGRATION_7_8 =
    object : Migration(7, 8) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `listen_event` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                    "`track_id` INTEGER, `started_at` INTEGER NOT NULL, `played_ms` INTEGER NOT NULL, " +
                    "`duration_ms` INTEGER NOT NULL, `counted` INTEGER NOT NULL, `skipped` INTEGER NOT NULL, " +
                    "`title_snapshot` TEXT NOT NULL, `artists_snapshot` TEXT NOT NULL, " +
                    "FOREIGN KEY(`track_id`) REFERENCES `track`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL )",
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_listen_event_started_at` ON `listen_event` (`started_at`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_listen_event_track_id` ON `listen_event` (`track_id`)")
        }
    }

/**
 * Version 9: `playlist` and `playlist_track`, and `listen_event.playlist_id`, the playlist a listen was started from
 * (task 1.1.5).
 */
val MIGRATION_8_9 =
    object : Migration(8, 9) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `playlist` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                    "`name` TEXT NOT NULL, `created_at` INTEGER NOT NULL, `last_played_at` INTEGER)",
            )
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `playlist_track` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                    "`playlist_id` INTEGER NOT NULL, `track_id` INTEGER NOT NULL, `position` INTEGER NOT NULL, " +
                    "FOREIGN KEY(`playlist_id`) REFERENCES `playlist`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE , " +
                    "FOREIGN KEY(`track_id`) REFERENCES `track`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )",
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_playlist_track_playlist_id_position` " +
                    "ON `playlist_track` (`playlist_id`, `position`)",
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_playlist_track_track_id` ON `playlist_track` (`track_id`)")
            db.execSQL(
                "ALTER TABLE `listen_event` ADD COLUMN `playlist_id` INTEGER " +
                    "REFERENCES `playlist`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL",
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_listen_event_playlist_id` ON `listen_event` (`playlist_id`)")
        }
    }

/**
 * Version 10: `track.favorited_at`, the moment a track became a favorite, for the "Favorites" order (task 1.1.6).
 * Favorites that exist already (from a backup) get 0, so they come after the new ones.
 */
val MIGRATION_9_10 =
    object : Migration(9, 10) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE `track` ADD COLUMN `favorited_at` INTEGER")
            db.execSQL("UPDATE `track` SET `favorited_at` = 0 WHERE `is_favorite` = 1")
        }
    }

/**
 * Version 11: no new columns. The accent rules changed (task 1.2.2: a colorless cover gets a neutral grey instead of
 * the red or a dull tint), so every cached `album.accent_color` is dropped and computed again on the next play.
 */
val MIGRATION_10_11 =
    object : Migration(10, 11) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("UPDATE `album` SET `accent_color` = NULL")
        }
    }

/** The playlist gets a place for the cover the user picks (task 2.0.4); existing playlists keep the first track. */
val MIGRATION_11_12 =
    object : Migration(11, 12) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE `playlist` ADD COLUMN `cover_path` TEXT")
        }
    }

/**
 * The album gets a place for the cover picture found in its folder (task 2.0.5). Empty for every album: the next scan
 * fills it when the user turns folder covers on.
 */
val MIGRATION_12_13 =
    object : Migration(12, 13) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE `album` ADD COLUMN `folder_cover_uri` TEXT")
            db.execSQL("ALTER TABLE `album` ADD COLUMN `folder_cover_modified` INTEGER")
        }
    }

/** Tracks remember when the user deleted their file in the app (task 2.0.6), so the row is forgotten 30 days later. */
val MIGRATION_13_14 =
    object : Migration(13, 14) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE `track` ADD COLUMN `deleted_at` INTEGER")
        }
    }

/**
 * Genres in the database (task 2.5.4). The tables start empty; `date_modified` is cleared as in version 3, so the next
 * scan reads the tags of every file once more and fills them.
 */
val MIGRATION_14_15 =
    object : Migration(14, 15) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `genre` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                    "`name` TEXT NOT NULL, `name_key` TEXT NOT NULL)",
            )
            db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_genre_name_key` ON `genre` (`name_key`)")
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `track_genre` (`track_id` INTEGER NOT NULL, `genre_id` INTEGER NOT NULL, " +
                    "`position` INTEGER NOT NULL, PRIMARY KEY(`track_id`, `genre_id`), " +
                    "FOREIGN KEY(`track_id`) REFERENCES `track`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE , " +
                    "FOREIGN KEY(`genre_id`) REFERENCES `genre`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )",
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_track_genre_genre_id` ON `track_genre` (`genre_id`)")
            db.execSQL("UPDATE `track` SET `date_modified` = NULL")
        }
    }

/** Smart playlists of the user (task 2.5.6); the table starts empty. */
val MIGRATION_15_16 =
    object : Migration(15, 16) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `smart_playlist` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                    "`name` TEXT NOT NULL, `rules_json` TEXT NOT NULL, `created_at` INTEGER NOT NULL)",
            )
        }
    }

/**
 * Generated playlists of the home screen (task 2.5.7): their tables start empty and are filled on the next start,
 * listens remember the kind of generated playlist they came from, a kept generated playlist keeps its gradient.
 */
val MIGRATION_16_17 =
    object : Migration(16, 17) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `generated_playlist` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                    "`kind` TEXT NOT NULL, `day` INTEGER NOT NULL, `gradient` INTEGER NOT NULL, " +
                    "`created_at` INTEGER NOT NULL)",
            )
            db.execSQL(
                "CREATE UNIQUE INDEX IF NOT EXISTS `index_generated_playlist_kind` ON `generated_playlist` (`kind`)",
            )
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `generated_playlist_track` (`generated_id` INTEGER NOT NULL, " +
                    "`track_id` INTEGER NOT NULL, `position` INTEGER NOT NULL, " +
                    "PRIMARY KEY(`generated_id`, `position`), " +
                    "FOREIGN KEY(`generated_id`) REFERENCES `generated_playlist`(`id`) ON UPDATE NO ACTION " +
                    "ON DELETE CASCADE , FOREIGN KEY(`track_id`) REFERENCES `track`(`id`) ON UPDATE NO ACTION " +
                    "ON DELETE CASCADE )",
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_generated_playlist_track_track_id` ON `generated_playlist_track` " +
                    "(`track_id`)",
            )
            db.execSQL("ALTER TABLE `listen_event` ADD COLUMN `source_kind` TEXT")
            db.execSQL("ALTER TABLE `playlist` ADD COLUMN `cover_gradient` INTEGER")
        }
    }

/** 17 to 18 (task 2.5.9): the calendar period of seasonal generated playlists. */
val MIGRATION_17_18 =
    object : Migration(17, 18) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE `generated_playlist` ADD COLUMN `period` TEXT")
        }
    }

/** 18 to 19 (task 2.7.10): the groups the user called "Not duplicates". */
val MIGRATION_18_19 =
    object : Migration(18, 19) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `dismissed_duplicate` (`group_key` TEXT NOT NULL, " +
                    "`dismissed_at` INTEGER NOT NULL, PRIMARY KEY(`group_key`))",
            )
        }
    }

/**
 * 19 to 20 (task 2.7.11): the artist and the album whose picture covers a generated playlist. The sets of today are
 * marked as old (`day = 0`), so they are built again at the first start and get their covers at once; seasonal sets
 * keep the gradient and stay.
 */
val MIGRATION_19_20 =
    object : Migration(19, 20) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE `generated_playlist` ADD COLUMN `cover_artist_id` INTEGER")
            db.execSQL("ALTER TABLE `generated_playlist` ADD COLUMN `cover_album_id` INTEGER")
            db.execSQL("UPDATE `generated_playlist` SET `day` = 0 WHERE `period` IS NULL")
        }
    }

/**
 * 20 to 21 (task 2.9.1): the playlist "Add" made from a generated set, so the set is added once. Sets saved before
 * stay unmarked.
 */
val MIGRATION_20_21 =
    object : Migration(20, 21) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE `generated_playlist` ADD COLUMN `saved_playlist_id` INTEGER")
        }
    }

/** 21 to 22 (task 2.9.4): the volume of a track set by the user. */
val MIGRATION_21_22 =
    object : Migration(21, 22) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE `track` ADD COLUMN `volume_offset_tenths` INTEGER NOT NULL DEFAULT 0")
        }
    }

/** 22 to 23 (task 2.9.6): the tracks the user said not to suggest in non-stop. */
val MIGRATION_22_23 =
    object : Migration(22, 23) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE `track` ADD COLUMN `non_stop_banned_at` INTEGER")
        }
    }

/** 23 to 24 (task 2.10.2): the loudness the app measured, a cache like the waveform. */
val MIGRATION_23_24 =
    object : Migration(23, 24) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `track_loudness` (`track_id` INTEGER NOT NULL, " +
                    "`integrated_lufs` REAL NOT NULL, `sample_peak` REAL NOT NULL, `histogram` BLOB NOT NULL, " +
                    "`file_size` INTEGER, `date_modified` INTEGER, `analyzer_version` INTEGER NOT NULL, " +
                    "`measured_at` INTEGER NOT NULL, PRIMARY KEY(`track_id`), " +
                    "FOREIGN KEY(`track_id`) REFERENCES `track`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )",
            )
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `track_loudness_failed` (`track_id` INTEGER NOT NULL, " +
                    "`file_size` INTEGER, `date_modified` INTEGER, `analyzer_version` INTEGER NOT NULL, " +
                    "PRIMARY KEY(`track_id`), " +
                    "FOREIGN KEY(`track_id`) REFERENCES `track`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )",
            )
        }
    }
