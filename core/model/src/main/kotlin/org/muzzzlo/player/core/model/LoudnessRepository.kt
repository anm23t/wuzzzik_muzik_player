package org.muzzzlo.player.core.model

import kotlinx.coroutines.flow.Flow

/** How far the library is measured: [measured] of the [untagged] present tracks without a gain in their tags. */
data class LoudnessCounts(
    val measured: Int = 0,
    val untagged: Int = 0,
)

/** Measured loudness of the library (decision 020). Implemented in `core:library`. */
interface LoudnessRepository {
    /** ReplayGain values from the measurements by track id; album gain and peak only when the album is whole. */
    fun observeMeasured(): Flow<Map<Long, ReplayGainInfo>>

    fun observeCounts(): Flow<LoudnessCounts>

    /** Tracks whose file gave no loudness (silence, unreadable); they are not tried again until the file changes. */
    fun observeFailedIds(): Flow<Set<Long>>

    /** Tracks of the library without a gain in the tags that are still to be measured, oldest first. */
    suspend fun unmeasuredTrackIds(limit: Int): List<Long>

    /** Whether the track is one of [unmeasuredTrackIds]: no gain in the tags, not measured, not failed. */
    suspend fun needsMeasuring(trackId: Long): Boolean

    /** Keeps the measurement of the file of [trackId] as it is now; an unknown track is ignored. */
    suspend fun save(
        trackId: Long,
        loudness: TrackLoudness,
    )

    /** Remembers that the file of [trackId] gives no loudness, so it is not tried again until it changes. */
    suspend fun markFailed(trackId: Long)
}
