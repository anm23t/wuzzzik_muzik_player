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

/** Condition of a valid row `l` of the track `t`. */
private const val VALID =
    "l.file_size IS t.file_size AND l.date_modified IS t.date_modified AND l.analyzer_version = :version"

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

    @Query("SELECT COUNT(*) FROM track WHERE album_id = :albumId AND is_missing = 0")
    suspend fun presentTrackCountOfAlbum(albumId: Long): Int

    /** Present tracks without a gain in the tags, without a valid measurement and without a valid failure. */
    @Query(
        "SELECT t.id FROM track t WHERE t.is_missing = 0 AND t.rg_track_gain IS NULL AND t.rg_album_gain IS NULL " +
            "AND NOT EXISTS (SELECT 1 FROM track_loudness l WHERE l.track_id = t.id AND $VALID) " +
            "AND NOT EXISTS (SELECT 1 FROM track_loudness_failed l WHERE l.track_id = t.id AND $VALID) " +
            "ORDER BY t.id LIMIT :limit",
    )
    suspend fun unmeasuredTrackIds(
        limit: Int,
        version: Int,
    ): List<Long>
}
