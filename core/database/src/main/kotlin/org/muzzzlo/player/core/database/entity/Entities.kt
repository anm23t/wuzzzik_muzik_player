package org.muzzzlo.player.core.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "artist", indices = [Index(value = ["name_key"], unique = true)])
data class ArtistEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    @ColumnInfo(name = "name_key") val nameKey: String,
    @ColumnInfo(name = "sort_name") val sortName: String? = null,
    @ColumnInfo(name = "photo_uri") val photoUri: String? = null,
)

/** Another spelling of an artist: tags with this key go to [artistId] (DATABASE.md). */
@Entity(
    tableName = "artist_alias",
    foreignKeys = [ForeignKey(ArtistEntity::class, ["id"], ["artist_id"], onDelete = ForeignKey.CASCADE)],
    indices = [Index(value = ["alias_key"], unique = true), Index("artist_id")],
)
data class ArtistAliasEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "alias_key") val aliasKey: String,
    @ColumnInfo(name = "alias_display") val aliasDisplay: String,
    @ColumnInfo(name = "artist_id") val artistId: Long,
)

/**
 * An artist name with a comma inside, such as `Tyler, The Creator` (ARCHITECTURE.md, section 4).
 *
 * @property matchKey normalised fragments in order joined by `|`, for example `tyler|the creator`.
 * @property builtinId stable id of an entry of the built-in list, null for rules of the user.
 * @property enabled a built-in rule the user switched off stays here with 0 so an update does not bring it back.
 */
@Entity(
    tableName = "artist_compound",
    indices = [Index(value = ["match_key"], unique = true), Index(value = ["builtin_id"], unique = true)],
)
data class ArtistCompoundEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "display_name") val displayName: String,
    @ColumnInfo(name = "match_key") val matchKey: String,
    @ColumnInfo(name = "builtin_id") val builtinId: String? = null,
    @ColumnInfo(defaultValue = "1") val enabled: Boolean = true,
    @ColumnInfo(name = "created_at") val createdAt: Long,
)

@Entity(tableName = "album", indices = [Index("title_key")])
data class AlbumEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    @ColumnInfo(name = "title_key") val titleKey: String,
    val year: Int? = null,
    @ColumnInfo(name = "cover_hash") val coverHash: String? = null,
    @ColumnInfo(name = "accent_color") val accentColor: Int? = null,
    /** MediaStore URI of the cover picture lying next to the tracks (schema 13, task 2.0.5); null when none is used. */
    @ColumnInfo(name = "folder_cover_uri") val folderCoverUri: String? = null,
    /** `DATE_MODIFIED` of that picture, so a replaced picture gets a new thumbnail. */
    @ColumnInfo(name = "folder_cover_modified") val folderCoverModified: Long? = null,
)

@Entity(
    tableName = "album_artist",
    primaryKeys = ["album_id", "artist_id"],
    foreignKeys = [
        ForeignKey(AlbumEntity::class, ["id"], ["album_id"], onDelete = ForeignKey.CASCADE),
        ForeignKey(ArtistEntity::class, ["id"], ["artist_id"], onDelete = ForeignKey.CASCADE),
    ],
    indices = [Index("artist_id")],
)
data class AlbumArtistEntity(
    @ColumnInfo(name = "album_id") val albumId: Long,
    @ColumnInfo(name = "artist_id") val artistId: Long,
    val position: Int,
)

@Entity(
    tableName = "track",
    foreignKeys = [
        ForeignKey(AlbumEntity::class, ["id"], ["album_id"], onDelete = ForeignKey.SET_NULL),
    ],
    indices = [
        Index(value = ["uri"], unique = true),
        Index("album_id"),
        Index("title_key"),
        Index("date_modified"),
    ],
)
data class TrackEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "media_store_id") val mediaStoreId: Long?,
    val uri: String,
    @ColumnInfo(name = "relative_path") val relativePath: String? = null,
    val title: String,
    @ColumnInfo(name = "title_key") val titleKey: String,
    /** Artist tag values as read from the file (JSON array), lets the split be recomputed without reading files. */
    @ColumnInfo(name = "artist_tag_values") val artistTagValues: String,
    @ColumnInfo(name = "album_id") val albumId: Long? = null,
    @ColumnInfo(name = "track_number") val trackNumber: Int? = null,
    @ColumnInfo(name = "disc_number") val discNumber: Int? = null,
    /** Number of tracks on the disc from the tags (schema 6), decides the "Singles" section. */
    @ColumnInfo(name = "track_total") val trackTotal: Int? = null,
    /** Number of discs from the tags (schema 6). */
    @ColumnInfo(name = "disc_total") val discTotal: Int? = null,
    val year: Int? = null,
    @ColumnInfo(name = "duration_ms") val durationMs: Long,
    val format: String? = null,
    val bitrate: Int? = null,
    @ColumnInfo(name = "file_size") val fileSize: Long? = null,
    @ColumnInfo(name = "date_added") val dateAdded: Long? = null,
    @ColumnInfo(name = "date_modified") val dateModified: Long? = null,
    @ColumnInfo(name = "has_cover") val hasCover: Boolean = false,
    @ColumnInfo(name = "has_lyrics") val hasLyrics: Boolean = false,
    @ColumnInfo(name = "is_missing", defaultValue = "0") val isMissing: Boolean = false,
    /** The file crashed the native tag reader and is quarantined; the row holds MediaStore data only. */
    @ColumnInfo(name = "is_damaged", defaultValue = "0") val isDamaged: Boolean = false,
    /** Rating 0-100 (tenths of a point, 67 = 6.7); null when not rated. Stored only in the database. */
    @ColumnInfo(name = "rating_tenths") val ratingTenths: Int? = null,
    @ColumnInfo(name = "is_favorite", defaultValue = "0") val isFavorite: Boolean = false,
    /** Volume of the track set by the user, tenths of a dB (task 2.9.4, schema 22); 0 = as ReplayGain plays it. */
    @ColumnInfo(name = "volume_offset_tenths", defaultValue = "0") val volumeOffsetTenths: Int = 0,
    /** When the user said not to suggest the track in non-stop (task 2.9.6, schema 23); null = suggested. */
    @ColumnInfo(name = "non_stop_banned_at") val nonStopBannedAt: Long? = null,
    /** When the track became a favorite (schema 10), epoch milliseconds; 0 when unknown; null when not a favorite. */
    @ColumnInfo(name = "favorited_at") val favoritedAt: Long? = null,
    /** ReplayGain values from the tags (schema 7), decibels and linear peaks; null when the file has none. */
    @ColumnInfo(name = "rg_track_gain") val rgTrackGain: Float? = null,
    @ColumnInfo(name = "rg_track_peak") val rgTrackPeak: Float? = null,
    @ColumnInfo(name = "rg_album_gain") val rgAlbumGain: Float? = null,
    @ColumnInfo(name = "rg_album_peak") val rgAlbumPeak: Float? = null,
    /**
     * When the user deleted the file in the app (schema 14, task 2.0.6), epoch milliseconds; null otherwise. The row is
     * forgotten [org.muzzzlo.player.core.model.TrashRules.KEEP_DAYS] days later unless the file comes back.
     */
    @ColumnInfo(name = "deleted_at") val deletedAt: Long? = null,
)

/**
 * The columns of [TrackEntity] that the scanner derives from the file and MediaStore. A rescan updates only
 * these, so data that lives only in the database (rating, favorite) survives a file change.
 */
data class TrackScanFields(
    val id: Long = 0,
    @ColumnInfo(name = "media_store_id") val mediaStoreId: Long?,
    val uri: String,
    @ColumnInfo(name = "relative_path") val relativePath: String?,
    val title: String,
    @ColumnInfo(name = "title_key") val titleKey: String,
    @ColumnInfo(name = "artist_tag_values") val artistTagValues: String,
    @ColumnInfo(name = "album_id") val albumId: Long?,
    @ColumnInfo(name = "track_number") val trackNumber: Int?,
    @ColumnInfo(name = "disc_number") val discNumber: Int?,
    @ColumnInfo(name = "track_total") val trackTotal: Int?,
    @ColumnInfo(name = "disc_total") val discTotal: Int?,
    val year: Int?,
    @ColumnInfo(name = "duration_ms") val durationMs: Long,
    val format: String?,
    val bitrate: Int?,
    @ColumnInfo(name = "file_size") val fileSize: Long?,
    @ColumnInfo(name = "date_added") val dateAdded: Long?,
    @ColumnInfo(name = "date_modified") val dateModified: Long?,
    @ColumnInfo(name = "has_cover") val hasCover: Boolean,
    @ColumnInfo(name = "has_lyrics") val hasLyrics: Boolean,
    /** A scanned file is present, so an update also brings a reappeared track back. */
    @ColumnInfo(name = "is_missing") val isMissing: Boolean = false,
    @ColumnInfo(name = "is_damaged") val isDamaged: Boolean,
    @ColumnInfo(name = "rg_track_gain") val rgTrackGain: Float? = null,
    @ColumnInfo(name = "rg_track_peak") val rgTrackPeak: Float? = null,
    @ColumnInfo(name = "rg_album_gain") val rgAlbumGain: Float? = null,
    @ColumnInfo(name = "rg_album_peak") val rgAlbumPeak: Float? = null,
    /** A scanned file is present, so a file brought back from the trash is no longer deleted. */
    @ColumnInfo(name = "deleted_at") val deletedAt: Long? = null,
) {
    /** A new track row with these fields and default user data. */
    fun toNewEntity() =
        TrackEntity(
            mediaStoreId = mediaStoreId,
            uri = uri,
            relativePath = relativePath,
            title = title,
            titleKey = titleKey,
            artistTagValues = artistTagValues,
            albumId = albumId,
            trackNumber = trackNumber,
            discNumber = discNumber,
            trackTotal = trackTotal,
            discTotal = discTotal,
            year = year,
            durationMs = durationMs,
            format = format,
            bitrate = bitrate,
            fileSize = fileSize,
            dateAdded = dateAdded,
            dateModified = dateModified,
            hasCover = hasCover,
            hasLyrics = hasLyrics,
            isMissing = isMissing,
            isDamaged = isDamaged,
            rgTrackGain = rgTrackGain,
            rgTrackPeak = rgTrackPeak,
            rgAlbumGain = rgAlbumGain,
            rgAlbumPeak = rgAlbumPeak,
        )
}

@Entity(
    tableName = "track_artist",
    primaryKeys = ["track_id", "artist_id"],
    foreignKeys = [
        ForeignKey(TrackEntity::class, ["id"], ["track_id"], onDelete = ForeignKey.CASCADE),
        ForeignKey(ArtistEntity::class, ["id"], ["artist_id"], onDelete = ForeignKey.CASCADE),
    ],
    indices = [Index("artist_id")],
)
data class TrackArtistEntity(
    @ColumnInfo(name = "track_id") val trackId: Long,
    @ColumnInfo(name = "artist_id") val artistId: Long,
    val position: Int,
)

/** A genre (task 2.5.4); genres come from the files, so the table is rebuilt by a scan like the artists. */
@Entity(tableName = "genre", indices = [Index(value = ["name_key"], unique = true)])
data class GenreEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    @ColumnInfo(name = "name_key") val nameKey: String,
)

/** A genre of a track at [position] in tag order (task 2.5.4). */
@Entity(
    tableName = "track_genre",
    primaryKeys = ["track_id", "genre_id"],
    foreignKeys = [
        ForeignKey(TrackEntity::class, ["id"], ["track_id"], onDelete = ForeignKey.CASCADE),
        ForeignKey(GenreEntity::class, ["id"], ["genre_id"], onDelete = ForeignKey.CASCADE),
    ],
    indices = [Index("genre_id")],
)
data class TrackGenreEntity(
    @ColumnInfo(name = "track_id") val trackId: Long,
    @ColumnInfo(name = "genre_id") val genreId: Long,
    val position: Int,
)

/** One listen (DATABASE.md, `listen_event`); survives the track through the snapshot columns. */
@Entity(
    tableName = "listen_event",
    foreignKeys = [
        ForeignKey(TrackEntity::class, ["id"], ["track_id"], onDelete = ForeignKey.SET_NULL),
        ForeignKey(PlaylistEntity::class, ["id"], ["playlist_id"], onDelete = ForeignKey.SET_NULL),
    ],
    indices = [Index("started_at"), Index("track_id"), Index("playlist_id")],
)
data class ListenEventEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "track_id") val trackId: Long?,
    @ColumnInfo(name = "started_at") val startedAt: Long,
    @ColumnInfo(name = "played_ms") val playedMs: Long,
    @ColumnInfo(name = "duration_ms") val durationMs: Long,
    val counted: Boolean,
    val skipped: Boolean,
    @ColumnInfo(name = "title_snapshot") val titleSnapshot: String,
    /** JSON array of artist names. */
    @ColumnInfo(name = "artists_snapshot") val artistsSnapshot: String,
    /** The playlist the queue was started from (version 9); a deleted playlist leaves null. */
    @ColumnInfo(name = "playlist_id") val playlistId: Long? = null,
    /** The kind of the generated playlist the queue was started from (version 17, task 2.5.7); null otherwise. */
    @ColumnInfo(name = "source_kind") val sourceKind: String? = null,
)

/** A playlist of the user (DATABASE.md, `playlist`); lives only in the database and in the backup. */
@Entity(tableName = "playlist")
data class PlaylistEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    /** Milliseconds since the epoch. */
    @ColumnInfo(name = "created_at") val createdAt: Long,
    /** When playback last started from the playlist, for "Continue listening"; null before the first time. */
    @ColumnInfo(name = "last_played_at") val lastPlayedAt: Long? = null,
    /** Picture the user picked, a file in the app's private folder; null: the cover of the first track. */
    @ColumnInfo(name = "cover_path") val coverPath: String? = null,
    /** Gradient of a kept generated playlist (version 17, task 2.5.7); a picked picture is shown over it. */
    @ColumnInfo(name = "cover_gradient") val coverGradient: Int? = null,
)

/**
 * A track in a playlist at [position] (0 first). A track may be in a playlist more than once, so an entry has its
 * own id. A missing file keeps its entries: they are hidden while the track is missing and come back with it.
 */
@Entity(
    tableName = "playlist_track",
    foreignKeys = [
        ForeignKey(PlaylistEntity::class, ["id"], ["playlist_id"], onDelete = ForeignKey.CASCADE),
        ForeignKey(TrackEntity::class, ["id"], ["track_id"], onDelete = ForeignKey.CASCADE),
    ],
    indices = [Index("playlist_id", "position"), Index("track_id")],
)
data class PlaylistTrackEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "playlist_id") val playlistId: Long,
    @ColumnInfo(name = "track_id") val trackId: Long,
    val position: Int,
)

/**
 * A smart playlist of the user (task 2.5.6): its rules as JSON (`SmartRulesJson`). Lives only in the database and in
 * the backup (decision 4).
 */
@Entity(tableName = "smart_playlist")
data class SmartPlaylistEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    @ColumnInfo(name = "rules_json") val rulesJson: String,
    /** Milliseconds since the epoch. */
    @ColumnInfo(name = "created_at") val createdAt: Long,
)

/**
 * Today's set of one generated playlist (task 2.5.7): one row per kind, replaced on the first start of a new day.
 * Not in the backup: the sets can be made again.
 *
 * @property day the local day of the set (`LocalDate.toEpochDay`).
 * @property gradient index of the gradient cover (`CoverGradients`).
 */
@Entity(tableName = "generated_playlist", indices = [Index(value = ["kind"], unique = true)])
data class GeneratedPlaylistEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val kind: String,
    val day: Long,
    val gradient: Int,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    /** [org.muzzzlo.player.core.model.CalendarPeriod.key] of a seasonal set (task 2.5.9); null for the others. */
    val period: String? = null,
    /** Artist whose photo is the cover of the set (task 2.7.11, schema 20); null when it has none. */
    @ColumnInfo(name = "cover_artist_id") val coverArtistId: Long? = null,
    /** Album whose cover is the cover of the set (task 2.7.11, schema 20); null when it has none. */
    @ColumnInfo(name = "cover_album_id") val coverAlbumId: Long? = null,
    /** Playlist of the user that "Add" made from this set (task 2.9.1, schema 21); null before "Add". */
    @ColumnInfo(name = "saved_playlist_id") val savedPlaylistId: Long? = null,
)

/** A track of a generated set at [position] (0 first). */
@Entity(
    tableName = "generated_playlist_track",
    primaryKeys = ["generated_id", "position"],
    foreignKeys = [
        ForeignKey(GeneratedPlaylistEntity::class, ["id"], ["generated_id"], onDelete = ForeignKey.CASCADE),
        ForeignKey(TrackEntity::class, ["id"], ["track_id"], onDelete = ForeignKey.CASCADE),
    ],
    indices = [Index("track_id")],
)
data class GeneratedPlaylistTrackEntity(
    @ColumnInfo(name = "generated_id") val generatedId: Long,
    @ColumnInfo(name = "track_id") val trackId: Long,
    val position: Int,
)

/**
 * A group of tracks the user called "Not duplicates" (task 2.7.10): [groupKey] is the sorted ids of its tracks
 * ([org.muzzzlo.player.core.model.Duplicates.keyOf]). Lives only in the database and in the backup (decision 4).
 */
@Entity(tableName = "dismissed_duplicate")
data class DismissedDuplicateEntity(
    @PrimaryKey @ColumnInfo(name = "group_key") val groupKey: String,
    /** Milliseconds since the epoch. */
    @ColumnInfo(name = "dismissed_at") val dismissedAt: Long,
)

/**
 * Loudness of a file measured by the app (schema 24, decision 020): a cache, not in the backup. The row is valid
 * while [fileSize] and [dateModified] equal those of the track and [analyzerVersion] is the current one.
 */
@Entity(
    tableName = "track_loudness",
    foreignKeys = [ForeignKey(TrackEntity::class, ["id"], ["track_id"], onDelete = ForeignKey.CASCADE)],
)
data class TrackLoudnessEntity(
    @PrimaryKey @ColumnInfo(name = "track_id") val trackId: Long,
    @ColumnInfo(name = "integrated_lufs") val integratedLufs: Double,
    @ColumnInfo(name = "sample_peak") val samplePeak: Float,
    /** Block loudness histogram (`LoudnessHistogram.encode`), for the album gain. */
    val histogram: ByteArray,
    @ColumnInfo(name = "file_size") val fileSize: Long?,
    @ColumnInfo(name = "date_modified") val dateModified: Long?,
    @ColumnInfo(name = "analyzer_version") val analyzerVersion: Int,
    @ColumnInfo(name = "measured_at") val measuredAt: Long,
)

/** A file that gave no loudness (schema 24); it is not tried again until it changes. */
@Entity(
    tableName = "track_loudness_failed",
    foreignKeys = [ForeignKey(TrackEntity::class, ["id"], ["track_id"], onDelete = ForeignKey.CASCADE)],
)
data class TrackLoudnessFailedEntity(
    @PrimaryKey @ColumnInfo(name = "track_id") val trackId: Long,
    @ColumnInfo(name = "file_size") val fileSize: Long?,
    @ColumnInfo(name = "date_modified") val dateModified: Long?,
    @ColumnInfo(name = "analyzer_version") val analyzerVersion: Int,
)
