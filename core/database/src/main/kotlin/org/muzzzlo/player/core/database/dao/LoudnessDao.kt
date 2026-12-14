package org.muzzzlo.player.core.database.dao

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow
import org.muzzzlo.player.core.database.entity.TrackLoudnessEntity
import org.muzzzlo.player.core.database.entity.TrackLoudnessFailedEntity

/** What makes a measurement belong to the file as it is: the size and modification time of the track row. */
data class TrackStamps(
    @ColumnInfo(name = "file_size") val fileSize: Long?,
    @ColumnInfo(name = "date_modified") val dateModified: Long?,
)

/** A valid measurement of a present track, without the histogram. */
data class ValidLoudnessRow(
    @ColumnInfo(name = "track_id") val trackId: Long,
    @ColumnInfo(name = "album_id") val albumId: Long?,
    @ColumnInfo(name = "integrated_lufs") val integratedLufs: Double,
    @ColumnInfo(name = "sample_peak") val samplePeak: Float,
)

/** Present tracks without a gain in their tags, and how many of them have a valid measurement. */
data class LoudnessCountRow(
    val measured: Int,
    val untagged: Int,
)

/** Present tracks of an album: [count] of them. */
data class AlbumTrackCount(
    @ColumnInfo(name = "album_id") val albumId: Long,
    val count: Int,
)

/** Condition of a valid row `l` of the track `t`. */
private const val VALID =
    "l.file_size IS t.file_size AND l.date_modified IS t.date_modified AND l.analyzer_version = :version"

/** A present track `t` without a gain in the tags, without a valid measurement and without a valid failure. */
private const val UNMEASURED =
    "t.is_missing = 0 AND t.rg_track_gain IS NULL AND t.rg_album_gain IS NULL " +
        "AND NOT EXISTS (SELECT 1 FROM track_loudness l WHERE l.track_id = t.id AND $VALID) " +
        "AND NOT EXISTS (SELECT 1 FROM track_loudness_failed l WHERE l.track_id = t.id AND $VALID)"

/** Loudness measured by the app (decision 020). `version` is always the current analyzer version. */
@Dao
interface LoudnessDao {
    @Upsert
    suspend fun upsert(row: TrackLoudnessEntity)

    @Upsert
    suspend fun markFailed(row: TrackLoudnessFailedEntity)

    @Query("SELECT file_size, date_modified FROM track WHERE id = :trackId")
    suspend fun stampsOf(trackId: Long): TrackStamps?

    /** Stores the row [row] makes from the stamps of the track; nothing when the track is gone. */
    @Transaction
    suspend fun upsertFor(
        trackId: Long,
        row: (TrackStamps) -> TrackLoudnessEntity,
    ) {
        stampsOf(trackId)?.let { upsert(row(it)) }
    }

    /** Like [upsertFor], for a failure. */
    @Transaction
    suspend fun markFailedFor(
        trackId: Long,
        version: Int,
    ) {
        stampsOf(trackId)?.let {
            markFailed(TrackLoudnessFailedEntity(trackId, it.fileSize, it.dateModified, version))
        }
    }

    @Query(
        "SELECT l.track_id, t.album_id, l.integrated_lufs, l.sample_peak FROM track_loudness l " +
            "JOIN track t ON t.id = l.track_id WHERE t.is_missing = 0 AND $VALID ORDER BY l.track_id",
    )
    fun observeValid(version: Int): Flow<List<ValidLoudnessRow>>

    @Query(
        "SELECT COUNT(l.track_id) AS measured, COUNT(*) AS untagged FROM track t " +
            "LEFT JOIN track_loudness l ON l.track_id = t.id AND $VALID " +
            "WHERE t.is_missing = 0 AND t.rg_track_gain IS NULL AND t.rg_album_gain IS NULL",
    )
    fun observeCounts(version: Int): Flow<LoudnessCountRow>

    /** Histograms of the measured present tracks of an album. */
    @Query(
        "SELECT l.histogram FROM track_loudness l JOIN track t ON t.id = l.track_id " +
            "WHERE t.album_id = :albumId AND t.is_missing = 0 AND $VALID",
    )
    suspend fun histogramsOfAlbum(
        albumId: Long,
        version: Int,
    ): List<ByteArray>

    /** Present tracks whose file gave no loudness and has not changed since. */
    @Query(
        "SELECT l.track_id FROM track_loudness_failed l JOIN track t ON t.id = l.track_id " +
            "WHERE t.is_missing = 0 AND $VALID",
    )
    fun observeFailedIds(version: Int): Flow<List<Long>>

    /** Present tracks of every album, in one query: the album gain needs all of them measured. */
    @Query(
        "SELECT album_id, COUNT(*) AS count FROM track WHERE is_missing = 0 AND album_id IS NOT NULL " +
            "GROUP BY album_id",
    )
    suspend fun presentTrackCounts(): List<AlbumTrackCount>

    /** Present tracks without a gain in the tags, without a valid measurement and without a valid failure. */
    @Query("SELECT t.id FROM track t WHERE $UNMEASURED ORDER BY t.id LIMIT :limit")
    suspend fun unmeasuredTrackIds(
        limit: Int,
        version: Int,
    ): List<Long>

    /** Whether one track is among [unmeasuredTrackIds], without listing them all. */
    @Query("SELECT EXISTS (SELECT 1 FROM track t WHERE t.id = :trackId AND $UNMEASURED)")
    suspend fun needsMeasuring(
        trackId: Long,
        version: Int,
    ): Boolean
}
