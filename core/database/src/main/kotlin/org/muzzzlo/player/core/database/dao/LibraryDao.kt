package org.muzzzlo.player.core.database.dao

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow
import org.muzzzlo.player.core.database.entity.AlbumArtistEntity
import org.muzzzlo.player.core.database.entity.AlbumEntity
import org.muzzzlo.player.core.database.entity.ArtistAliasEntity
import org.muzzzlo.player.core.database.entity.ArtistCompoundEntity
import org.muzzzlo.player.core.database.entity.ArtistEntity
import org.muzzzlo.player.core.database.entity.GenreEntity
import org.muzzzlo.player.core.database.entity.TrackArtistEntity
import org.muzzzlo.player.core.database.entity.TrackEntity
import org.muzzzlo.player.core.database.entity.TrackGenreEntity
import org.muzzzlo.player.core.database.entity.TrackScanFields

/**
 * Album row with the number of present tracks.
 *
 * @property dateAdded when the first of its tracks appeared on the device (MediaStore `date_added`, seconds).
 * @property ratedCount present tracks with a rating, [ratingSum] is the sum of those ratings in tenths.
 */
data class AlbumRow(
    val id: Long,
    val title: String,
    val year: Int?,
    @ColumnInfo(name = "track_count") val trackCount: Int,
    @ColumnInfo(name = "date_added") val dateAdded: Long?,
    @ColumnInfo(name = "rated_count") val ratedCount: Int,
    @ColumnInfo(name = "rating_sum") val ratingSum: Long,
)

/**
 * Artist with the number of present tracks.
 *
 * @property photoPath copy of the photo the user picked (column `photo_uri`).
 * @property dateAdded when the first of their tracks appeared on the device (MediaStore `date_added`, seconds).
 * @property ratedCount present tracks with a rating, [ratingSum] is the sum of those ratings in tenths.
 */
data class ArtistRow(
    val id: Long,
    val name: String,
    @ColumnInfo(name = "photo_uri") val photoPath: String?,
    @ColumnInfo(name = "track_count") val trackCount: Int,
    @ColumnInfo(name = "date_added") val dateAdded: Long?,
    @ColumnInfo(name = "rated_count") val ratedCount: Int,
    @ColumnInfo(name = "rating_sum") val ratingSum: Long,
)

/**
 * An album of an artist with the tag totals of its present tracks, which tell a single from an album.
 *
 * @property isOwn the artist is one of the album artists; false when they only appear on some of its tracks.
 * @property maxTrackTotal largest "total tracks" tag among the tracks, null when no track has one.
 * @property maxDiscTotal largest "total discs" tag among the tracks, null when no track has one.
 * @property maxDiscNumber largest disc number among the tracks, null when no track has one.
 */
data class ArtistAlbumRef(
    @ColumnInfo(name = "album_id") val albumId: Long,
    @ColumnInfo(name = "is_own") val isOwn: Boolean,
    @ColumnInfo(name = "max_track_total") val maxTrackTotal: Int? = null,
    @ColumnInfo(name = "max_disc_total") val maxDiscTotal: Int? = null,
    @ColumnInfo(name = "max_disc_number") val maxDiscNumber: Int? = null,
)

/** Track to artist name pair, already ordered by `position` in the query. */
data class TrackArtistName(
    @ColumnInfo(name = "track_id") val trackId: Long,
    val name: String,
)

/** Artist of one track with the photo copy, as the artist picker shows it. */
data class TrackArtistRow(
    val id: Long,
    val name: String,
    @ColumnInfo(name = "photo_uri") val photoPath: String?,
)

/** An artist of a track with the photo copy, for the cover of a generated playlist (task 2.7.11). */
data class TrackArtistPhoto(
    @ColumnInfo(name = "track_id") val trackId: Long,
    val id: Long,
    val name: String,
    @ColumnInfo(name = "photo_uri") val photoPath: String?,
)

/** Track to genre name pair, already ordered by `position` in the query (task 2.5.4). */
data class TrackGenreName(
    @ColumnInfo(name = "track_id") val trackId: Long,
    val name: String,
)

/** Album to artist name pair, already ordered by `position` in the query. */
data class AlbumArtistName(
    @ColumnInfo(name = "album_id") val albumId: Long,
    val name: String,
)

/** Track id with the raw value of its artist tag (JSON array of strings). */
data class TrackTagValues(
    val id: Long,
    @ColumnInfo(name = "artist_tag_values") val artistTagValues: String,
)

/** Track uri and title pair. */
data class UriTitle(val uri: String, val title: String)

/** Album id and title pair. */
data class AlbumTitle(val id: Long, val title: String)

/** Fields of a track used to decide whether a file must be rescanned. */
data class TrackStamp(
    val id: Long,
    val uri: String,
    @ColumnInfo(name = "date_modified") val dateModified: Long?,
    @ColumnInfo(name = "is_missing") val isMissing: Boolean,
    @ColumnInfo(name = "is_damaged") val isDamaged: Boolean,
)

/** Where a track of an album without a cover in its tags lies, for the folder cover (task 2.0.5). */
data class AlbumTrackFolder(
    @ColumnInfo(name = "album_id") val albumId: Long,
    @ColumnInfo(name = "relative_path") val relativePath: String,
    @ColumnInfo(name = "disc_number") val discNumber: Int?,
    @ColumnInfo(name = "track_number") val trackNumber: Int?,
)

/** The folder cover an album uses; both null when it uses none. */
data class AlbumFolderCover(
    val id: Long,
    @ColumnInfo(name = "folder_cover_uri") val uri: String?,
    @ColumnInfo(name = "folder_cover_modified") val modified: Long?,
)

/** Rating and favorite flag of a track. */
data class TrackMarksRow(
    @ColumnInfo(name = "rating_tenths") val ratingTenths: Int?,
    @ColumnInfo(name = "is_favorite") val isFavorite: Boolean,
)

/** The volume of one track set by the user (task 2.9.4). */
data class TrackVolumeRow(
    val id: Long,
    @ColumnInfo(name = "volume_offset_tenths") val volumeOffsetTenths: Int,
)

@Dao
interface LibraryDao {
    // ---- reads for the UI ----

    @Query("SELECT t.* FROM track t LEFT JOIN album a ON a.id = t.album_id WHERE t.is_missing = 0 ORDER BY t.title_key")
    fun observeTracks(): Flow<List<TrackEntity>>

    /** Favorites, the latest added first; those restored from an older backup (moment 0) come last. */
    @Query(
        "SELECT * FROM track WHERE is_missing = 0 AND is_favorite = 1 " +
            "ORDER BY IFNULL(favorited_at, 0) DESC, title_key, id",
    )
    fun observeFavoriteTracks(): Flow<List<TrackEntity>>

    /** Rated tracks, the highest rating first; tracks without a rating are not in the list. */
    @Query(
        "SELECT * FROM track WHERE is_missing = 0 AND rating_tenths IS NOT NULL " +
            "ORDER BY rating_tenths DESC, title_key, id",
    )
    fun observeRatedTracks(): Flow<List<TrackEntity>>

    @Query("SELECT rating_tenths, is_favorite FROM track WHERE id = :trackId")
    suspend fun marksOf(trackId: Long): TrackMarksRow?

    @Query("SELECT is_favorite FROM track WHERE id = :trackId")
    suspend fun isFavorite(trackId: Long): Boolean?

    @Query("UPDATE track SET is_favorite = :favorite, favorited_at = :favoritedAt WHERE id = :trackId")
    suspend fun setFavorite(
        trackId: Long,
        favorite: Boolean,
        favoritedAt: Long?,
    )

    @Query("UPDATE track SET rating_tenths = :ratingTenths WHERE id = :trackId")
    suspend fun setRating(
        trackId: Long,
        ratingTenths: Int?,
    )

    /** Tracks not to suggest in non-stop, the latest first (task 2.9.6). */
    @Query("SELECT id FROM track WHERE non_stop_banned_at IS NOT NULL ORDER BY non_stop_banned_at DESC, id")
    fun observeNonStopBannedIds(): Flow<List<Long>>

    @Query("SELECT id FROM track WHERE non_stop_banned_at IS NOT NULL")
    suspend fun nonStopBannedIds(): List<Long>

    /** [bannedAt] null suggests the track again. */
    @Query("UPDATE track SET non_stop_banned_at = :bannedAt WHERE id = :trackId")
    suspend fun setNonStopBan(
        trackId: Long,
        bannedAt: Long?,
    )

    /** Tracks whose volume the user changed (task 2.9.4). */
    @Query("SELECT id, volume_offset_tenths FROM track WHERE volume_offset_tenths != 0")
    fun observeVolumeOffsets(): Flow<List<TrackVolumeRow>>

    @Query("UPDATE track SET volume_offset_tenths = :tenths WHERE id = :trackId")
    suspend fun setVolumeOffset(
        trackId: Long,
        tenths: Int,
    )

    @Query(
        "SELECT * FROM track WHERE is_missing = 0 AND album_id = :albumId " +
            "ORDER BY disc_number, track_number, title_key",
    )
    fun observeAlbumTracks(albumId: Long): Flow<List<TrackEntity>>

    @Query(
        "SELECT a.id, a.title, a.year, COUNT(t.id) AS track_count, MIN(t.date_added) AS date_added, " +
            "COUNT(t.rating_tenths) AS rated_count, COALESCE(SUM(t.rating_tenths), 0) AS rating_sum FROM album a " +
            "JOIN track t ON t.album_id = a.id AND t.is_missing = 0 " +
            "GROUP BY a.id ORDER BY a.title_key",
    )
    fun observeAlbums(): Flow<List<AlbumRow>>

    @Query(
        "SELECT ta.track_id, ar.name FROM track_artist ta JOIN artist ar ON ar.id = ta.artist_id " +
            "ORDER BY ta.track_id, ta.position",
    )
    fun observeTrackArtists(): Flow<List<TrackArtistName>>

    @Query(
        "SELECT aa.album_id, ar.name FROM album_artist aa JOIN artist ar ON ar.id = aa.artist_id " +
            "ORDER BY aa.album_id, aa.position",
    )
    fun observeAlbumArtists(): Flow<List<AlbumArtistName>>

    @Query(
        "SELECT ar.id, ar.name, ar.photo_uri, COUNT(t.id) AS track_count, MIN(t.date_added) AS date_added, " +
            "COUNT(t.rating_tenths) AS rated_count, COALESCE(SUM(t.rating_tenths), 0) AS rating_sum " +
            "FROM artist ar JOIN track_artist ta ON ta.artist_id = ar.id " +
            "JOIN track t ON t.id = ta.track_id AND t.is_missing = 0 " +
            "GROUP BY ar.id ORDER BY ar.name_key",
    )
    fun observeArtists(): Flow<List<ArtistRow>>

    @Query(
        "SELECT t.* FROM track t JOIN track_artist ta ON ta.track_id = t.id " +
            "WHERE ta.artist_id = :artistId AND t.is_missing = 0 ORDER BY t.title_key",
    )
    fun observeArtistTracks(artistId: Long): Flow<List<TrackEntity>>

    /**
     * Albums credited to the artist and albums with at least one present track of theirs. The totals are taken
     * over all present tracks of the album, not only the artist's.
     */
    @Query(
        "SELECT a.id AS album_id, " +
            "EXISTS (SELECT 1 FROM album_artist aa WHERE aa.album_id = a.id AND aa.artist_id = :artistId) AS is_own, " +
            "MAX(t.track_total) AS max_track_total, MAX(t.disc_total) AS max_disc_total, " +
            "MAX(t.disc_number) AS max_disc_number " +
            "FROM album a LEFT JOIN track t ON t.album_id = a.id AND t.is_missing = 0 " +
            "WHERE a.id IN (SELECT album_id FROM album_artist WHERE artist_id = :artistId) " +
            "OR a.id IN (SELECT t2.album_id FROM track t2 JOIN track_artist ta ON ta.track_id = t2.id " +
            "WHERE ta.artist_id = :artistId AND t2.is_missing = 0) " +
            "GROUP BY a.id",
    )
    fun observeArtistAlbumRefs(artistId: Long): Flow<List<ArtistAlbumRef>>

    @Query("SELECT photo_uri FROM artist WHERE id = :artistId")
    suspend fun artistPhotoPath(artistId: Long): String?

    /** Photos are user data: a rescan finds artists by name key and leaves this column alone. */
    @Query("UPDATE artist SET photo_uri = :path WHERE id = :artistId")
    suspend fun setArtistPhotoPath(
        artistId: Long,
        path: String?,
    )

    @Query("SELECT * FROM track WHERE is_missing = 0 AND id IN (:ids)")
    suspend fun tracksByIds(ids: List<Long>): List<TrackEntity>

    /** The track whose cover stands for the album: the first one in play order that has a picture. */
    @Query(
        "SELECT * FROM track WHERE is_missing = 0 AND album_id = :albumId AND has_cover = 1 " +
            "ORDER BY disc_number, track_number, title_key LIMIT 1",
    )
    suspend fun firstCoverTrackOfAlbum(albumId: Long): TrackEntity?

    @Query(
        "SELECT ta.track_id, ar.name FROM track_artist ta JOIN artist ar ON ar.id = ta.artist_id " +
            "WHERE ta.track_id IN (:trackIds) ORDER BY ta.track_id, ta.position",
    )
    suspend fun artistNamesFor(trackIds: List<Long>): List<TrackArtistName>

    @Query(
        "SELECT ar.id, ar.name, ar.photo_uri FROM track_artist ta JOIN artist ar ON ar.id = ta.artist_id " +
            "WHERE ta.track_id = :trackId ORDER BY ta.position",
    )
    suspend fun artistsOfTrack(trackId: Long): List<TrackArtistRow>

    /** The artists of [trackIds] with their photos, in the order of each track's artists. */
    @Query(
        "SELECT ta.track_id, ar.id, ar.name, ar.photo_uri FROM track_artist ta " +
            "JOIN artist ar ON ar.id = ta.artist_id " +
            "WHERE ta.track_id IN (:trackIds) ORDER BY ta.track_id, ta.position",
    )
    suspend fun artistPhotosFor(trackIds: List<Long>): List<TrackArtistPhoto>

    /** Those of [albumIds] that have a cover: a picture in a present track or one lying in the folder. */
    @Query(
        "SELECT id FROM album WHERE id IN (:albumIds) AND (folder_cover_uri IS NOT NULL OR id IN " +
            "(SELECT album_id FROM track WHERE is_missing = 0 AND has_cover = 1 AND album_id IS NOT NULL))",
    )
    suspend fun albumIdsWithCover(albumIds: List<Long>): List<Long>

    @Query("SELECT uri, title FROM track WHERE uri IN (:uris)")
    suspend fun titlesByUris(uris: List<String>): List<UriTitle>

    @Query("SELECT id, title FROM album WHERE id IN (:ids)")
    suspend fun albumTitles(ids: List<Long>): List<AlbumTitle>

    // ---- writes for the scanner ----

    @Query("SELECT id, uri, date_modified, is_missing, is_damaged FROM track")
    suspend fun trackStamps(): List<TrackStamp>

    @Query("SELECT id FROM track WHERE uri = :uri")
    suspend fun trackIdByUri(uri: String): Long?

    @Query("SELECT album_id FROM track WHERE id = :trackId")
    suspend fun albumIdOfTrack(trackId: Long): Long?

    /** Null when the accent was not computed yet or was reset, 0 when the cover gives none (DATABASE.md). */
    @Query("SELECT accent_color FROM album WHERE id = :albumId")
    suspend fun albumAccent(albumId: Long): Int?

    /**
     * Present tracks of albums none of whose present tracks has a cover in its tags: only these albums may take
     * a cover from their folder. Tracks without a known folder (Android 9 and older) are left out.
     */
    @Query(
        "SELECT album_id, relative_path, disc_number, track_number FROM track " +
            "WHERE is_missing = 0 AND album_id IS NOT NULL AND relative_path IS NOT NULL AND album_id NOT IN " +
            "(SELECT album_id FROM track WHERE is_missing = 0 AND has_cover = 1 AND album_id IS NOT NULL)",
    )
    suspend fun tracksOfAlbumsWithoutCover(): List<AlbumTrackFolder>

    @Query("SELECT id, folder_cover_uri, folder_cover_modified FROM album")
    suspend fun albumFolderCovers(): List<AlbumFolderCover>

    @Query("SELECT id, folder_cover_uri, folder_cover_modified FROM album WHERE id = :albumId")
    suspend fun albumFolderCover(albumId: Long): AlbumFolderCover?

    /** Sets the folder cover of an album and drops its accent, which came from the old cover. */
    @Query(
        "UPDATE album SET folder_cover_uri = :uri, folder_cover_modified = :modified, accent_color = NULL " +
            "WHERE id = :albumId",
    )
    suspend fun setAlbumFolderCover(
        albumId: Long,
        uri: String?,
        modified: Long?,
    )

    @Query("UPDATE album SET accent_color = :color WHERE id = :albumId")
    suspend fun setAlbumAccent(
        albumId: Long,
        color: Int?,
    )

    @Query("SELECT id FROM artist WHERE name_key = :key")
    suspend fun artistIdByKey(key: String): Long?

    @Query("SELECT id FROM album WHERE title_key = :key AND IFNULL(year, 0) = IFNULL(:year, 0)")
    suspend fun albumIdsByKey(
        key: String,
        year: Int?,
    ): List<Long>

    @Query("SELECT artist_id FROM album_artist WHERE album_id = :albumId ORDER BY position")
    suspend fun albumArtistIds(albumId: Long): List<Long>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertArtist(artist: ArtistEntity): Long

    @Insert
    suspend fun insertAlbum(album: AlbumEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAlbumArtists(rows: List<AlbumArtistEntity>)

    @Insert
    suspend fun insertTrack(track: TrackEntity): Long

    /** Updates only the scan-derived columns; rating and favorite are left as they are. */
    @Update(entity = TrackEntity::class)
    suspend fun updateScannedTrack(fields: TrackScanFields)

    @Query("DELETE FROM track_artist WHERE track_id = :trackId")
    suspend fun clearTrackArtists(trackId: Long)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTrackArtists(rows: List<TrackArtistEntity>)

    /** The user deleted the file of the track in the app (task 2.0.6): hidden like a missing file, dated. */
    @Query("UPDATE track SET is_missing = 1, deleted_at = :nowMs WHERE id = :trackId")
    suspend fun markDeleted(
        trackId: Long,
        nowMs: Long,
    )

    /**
     * Forgets tracks deleted in the app before [cutoffMs] whose files did not come back; their playlist places and
     * artist links go with them, listen events keep their snapshot (decision 5).
     */
    @Query("DELETE FROM track WHERE is_missing = 1 AND deleted_at IS NOT NULL AND deleted_at < :cutoffMs")
    suspend fun deleteExpiredTracks(cutoffMs: Long): Int

    @Query("UPDATE track SET is_missing = :missing WHERE id IN (:ids)")
    suspend fun setMissing(
        ids: List<Long>,
        missing: Boolean,
    )

    @Query("DELETE FROM album WHERE id NOT IN (SELECT DISTINCT album_id FROM track WHERE album_id IS NOT NULL)")
    suspend fun deleteEmptyAlbums()

    @Query("SELECT id FROM genre WHERE name_key = :key")
    suspend fun genreIdByKey(key: String): Long?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertGenre(genre: GenreEntity): Long

    /** Finds a genre by its comparison key or creates it; the first spelling met names it. */
    @Transaction
    suspend fun genreId(
        name: String,
        key: String,
    ): Long {
        genreIdByKey(key)?.let { return it }
        insertGenre(GenreEntity(name = name, nameKey = key))
        return checkNotNull(genreIdByKey(key))
    }

    @Query("DELETE FROM track_genre WHERE track_id = :trackId")
    suspend fun clearTrackGenres(trackId: Long)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTrackGenres(rows: List<TrackGenreEntity>)

    /** Genres no track has any more; a missing track keeps its genres until it is forgotten. */
    @Query("DELETE FROM genre WHERE id NOT IN (SELECT DISTINCT genre_id FROM track_genre)")
    suspend fun deleteEmptyGenres()

    /** Genres of every track in tag order (task 2.5.4). */
    @Query(
        "SELECT tg.track_id, g.name FROM track_genre tg JOIN genre g ON g.id = tg.genre_id " +
            "ORDER BY tg.track_id, tg.position",
    )
    fun observeTrackGenres(): Flow<List<TrackGenreName>>

    @Query(
        "SELECT tg.track_id, g.name FROM track_genre tg JOIN genre g ON g.id = tg.genre_id " +
            "WHERE tg.track_id IN (:trackIds) ORDER BY tg.track_id, tg.position",
    )
    suspend fun genreNamesFor(trackIds: List<Long>): List<TrackGenreName>

    @Query("SELECT artist_id FROM artist_alias WHERE alias_key = :key")
    suspend fun aliasArtistId(key: String): Long?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAlias(alias: ArtistAliasEntity)

    /** Every old spelling of every artist, for the search (task 1.2.4). */
    @Query("SELECT * FROM artist_alias ORDER BY artist_id, alias_key")
    fun observeAliases(): Flow<List<ArtistAliasEntity>>

    @Query("SELECT * FROM artist_alias WHERE alias_key IN (:keys)")
    suspend fun aliasesByKeys(keys: List<String>): List<ArtistAliasEntity>

    @Query("DELETE FROM artist_alias WHERE alias_key IN (:keys)")
    suspend fun deleteAliasesByKeys(keys: List<String>)

    @Query("UPDATE artist_alias SET artist_id = :to WHERE artist_id = :from")
    suspend fun moveAliases(
        from: Long,
        to: Long,
    )

    @Query("SELECT name FROM artist WHERE id = :artistId")
    suspend fun artistName(artistId: Long): String?

    @Query("UPDATE artist SET name = :name WHERE id = :artistId")
    suspend fun setArtistName(
        artistId: Long,
        name: String,
    )

    /** Present tracks that credit the artist as a track artist or through their album's artists. */
    @Query(
        "SELECT t.id FROM track t WHERE t.is_missing = 0 AND (" +
            "EXISTS (SELECT 1 FROM track_artist ta WHERE ta.track_id = t.id AND ta.artist_id = :artistId) " +
            "OR t.album_id IN (SELECT album_id FROM album_artist WHERE artist_id = :artistId)) ORDER BY t.id",
    )
    suspend fun trackIdsOfArtist(artistId: Long): List<Long>

    /** Deletes the artist when no track or album credits them and they have no photo. Aliases go with the row. */
    @Query(
        "DELETE FROM artist WHERE id = :artistId AND photo_uri IS NULL " +
            "AND NOT EXISTS (SELECT 1 FROM track_artist WHERE artist_id = :artistId) " +
            "AND NOT EXISTS (SELECT 1 FROM album_artist WHERE artist_id = :artistId)",
    )
    suspend fun deleteArtistIfOrphan(artistId: Long)

    /** Finds an artist by its comparison key, an alias first, or creates it. */
    @Transaction
    suspend fun artistId(
        name: String,
        key: String,
    ): Long {
        aliasArtistId(key)?.let { return it }
        artistIdByKey(key)?.let { return it }
        insertArtist(ArtistEntity(name = name, nameKey = key))
        return checkNotNull(artistIdByKey(key))
    }

    /** Gives the tracks of [from] to [to]; a track that already has [to] simply loses [from]. */
    @Query("UPDATE OR IGNORE track_artist SET artist_id = :to WHERE artist_id = :from")
    suspend fun moveTrackCredits(
        from: Long,
        to: Long,
    )

    @Query("DELETE FROM track_artist WHERE artist_id = :artistId")
    suspend fun deleteTrackCredits(artistId: Long)

    @Query("UPDATE OR IGNORE album_artist SET artist_id = :to WHERE artist_id = :from")
    suspend fun moveAlbumCredits(
        from: Long,
        to: Long,
    )

    @Query("DELETE FROM album_artist WHERE artist_id = :artistId")
    suspend fun deleteAlbumCredits(artistId: Long)

    @Query("SELECT name_key FROM artist WHERE id = :artistId")
    suspend fun artistKey(artistId: Long): String?

    /**
     * Folds artist [from] into [to] (the "Check" button): credits and aliases move, the old name becomes an alias
     * of [to], the photo goes along when [to] has none, and [from] is deleted. Files are not touched.
     */
    @Transaction
    suspend fun mergeArtists(
        from: Long,
        to: Long,
    ) {
        if (from == to) return
        val name = artistName(from) ?: return
        val key = artistKey(from) ?: return
        moveTrackCredits(from, to)
        deleteTrackCredits(from)
        moveAlbumCredits(from, to)
        deleteAlbumCredits(from)
        moveAliases(from, to)
        insertAlias(ArtistAliasEntity(aliasKey = key, aliasDisplay = name, artistId = to))
        val photo = artistPhotoPath(from)
        if (photo != null && artistPhotoPath(to) == null) {
            setArtistPhotoPath(to, photo)
            setArtistPhotoPath(from, null)
        }
        deleteArtistIfOrphan(from)
    }

    @Query("SELECT * FROM artist_compound ORDER BY display_name COLLATE NOCASE")
    fun observeCompoundRules(): Flow<List<ArtistCompoundEntity>>

    @Query("SELECT * FROM artist_compound ORDER BY display_name COLLATE NOCASE")
    suspend fun compoundRules(): List<ArtistCompoundEntity>

    @Query("SELECT match_key FROM artist_compound WHERE enabled = 1")
    suspend fun enabledCompoundKeys(): List<String>

    /** Ignored when the match key or the built-in id is already there. Returns -1 then. */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertCompoundRule(rule: ArtistCompoundEntity): Long

    @Query("DELETE FROM artist_compound WHERE id = :id")
    suspend fun deleteCompoundRule(id: Long)

    @Query("UPDATE artist_compound SET enabled = :enabled WHERE id = :id")
    suspend fun setCompoundRuleEnabled(
        id: Long,
        enabled: Boolean,
    )

    @Query("SELECT builtin_id FROM artist_compound WHERE builtin_id IS NOT NULL")
    suspend fun knownBuiltinIds(): List<String>

    /** Raw artist tag values of every present track, to cut them again after the compound names changed. */
    @Query("SELECT id, artist_tag_values FROM track WHERE is_missing = 0")
    suspend fun trackArtistTagValues(): List<TrackTagValues>

    /** Makes the next scan read these files again (album artists are not stored raw, only the file knows them). */
    @Query("UPDATE track SET date_modified = NULL WHERE id IN (:ids)")
    suspend fun forgetDateModified(ids: List<Long>)

    /** Deletes artists nothing refers to: no track, no album, no photo and no alias. */
    @Query(
        "DELETE FROM artist WHERE photo_uri IS NULL " +
            "AND NOT EXISTS (SELECT 1 FROM track_artist WHERE artist_id = artist.id) " +
            "AND NOT EXISTS (SELECT 1 FROM album_artist WHERE artist_id = artist.id) " +
            "AND NOT EXISTS (SELECT 1 FROM artist_alias WHERE artist_id = artist.id)",
    )
    suspend fun deleteOrphanArtists()
}
