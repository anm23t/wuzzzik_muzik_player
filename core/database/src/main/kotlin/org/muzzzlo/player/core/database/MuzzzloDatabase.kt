package org.muzzzlo.player.core.database

import androidx.room.Database
import androidx.room.RoomDatabase
import org.muzzzlo.player.core.database.dao.BackupDao
import org.muzzzlo.player.core.database.dao.DuplicateDao
import org.muzzzlo.player.core.database.dao.GeneratedPlaylistDao
import org.muzzzlo.player.core.database.dao.LibraryDao
import org.muzzzlo.player.core.database.dao.ListenEventDao
import org.muzzzlo.player.core.database.dao.LoudnessDao
import org.muzzzlo.player.core.database.dao.PlaylistDao
import org.muzzzlo.player.core.database.dao.SmartPlaylistDao
import org.muzzzlo.player.core.database.entity.AlbumArtistEntity
import org.muzzzlo.player.core.database.entity.AlbumEntity
import org.muzzzlo.player.core.database.entity.ArtistAliasEntity
import org.muzzzlo.player.core.database.entity.ArtistCompoundEntity
import org.muzzzlo.player.core.database.entity.ArtistEntity
import org.muzzzlo.player.core.database.entity.DismissedDuplicateEntity
import org.muzzzlo.player.core.database.entity.GeneratedPlaylistEntity
import org.muzzzlo.player.core.database.entity.GeneratedPlaylistTrackEntity
import org.muzzzlo.player.core.database.entity.GenreEntity
import org.muzzzlo.player.core.database.entity.ListenEventEntity
import org.muzzzlo.player.core.database.entity.PlaylistEntity
import org.muzzzlo.player.core.database.entity.PlaylistTrackEntity
import org.muzzzlo.player.core.database.entity.SmartPlaylistEntity
import org.muzzzlo.player.core.database.entity.TrackArtistEntity
import org.muzzzlo.player.core.database.entity.TrackEntity
import org.muzzzlo.player.core.database.entity.TrackGenreEntity
import org.muzzzlo.player.core.database.entity.TrackLoudnessEntity
import org.muzzzlo.player.core.database.entity.TrackLoudnessFailedEntity
import org.muzzzlo.player.core.model.AppSettings

/** Library cache, the listen events of the statistics and the playlists. Schema is described in DATABASE.md. */
@Database(
    entities = [
        ArtistEntity::class,
        ArtistAliasEntity::class,
        ArtistCompoundEntity::class,
        AlbumEntity::class,
        AlbumArtistEntity::class,
        TrackEntity::class,
        TrackArtistEntity::class,
        ListenEventEntity::class,
        PlaylistEntity::class,
        PlaylistTrackEntity::class,
        GenreEntity::class,
        TrackGenreEntity::class,
        SmartPlaylistEntity::class,
        GeneratedPlaylistEntity::class,
        GeneratedPlaylistTrackEntity::class,
        DismissedDuplicateEntity::class,
        TrackLoudnessEntity::class,
        TrackLoudnessFailedEntity::class,
    ],
    version = 24,
    exportSchema = true,
)
abstract class MuzzzloDatabase : RoomDatabase() {
    abstract fun libraryDao(): LibraryDao

    abstract fun listenEventDao(): ListenEventDao

    abstract fun backupDao(): BackupDao

    abstract fun playlistDao(): PlaylistDao

    abstract fun smartPlaylistDao(): SmartPlaylistDao

    abstract fun generatedPlaylistDao(): GeneratedPlaylistDao

    abstract fun duplicateDao(): DuplicateDao

    abstract fun loudnessDao(): LoudnessDao

    companion object {
        const val NAME = AppSettings.LIBRARY_DATABASE_NAME
    }
}
