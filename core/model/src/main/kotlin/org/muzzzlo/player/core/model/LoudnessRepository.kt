package org.muzzzlo.player.core.model

import kotlinx.coroutines.flow.Flow

/** Measured loudness of the library (decision 020). Implemented in `core:library`. */
interface LoudnessRepository {
    /** ReplayGain values from the measurements by track id; album gain and peak only when the album is whole. */
    fun observeMeasured(): Flow<Map<Long, ReplayGainInfo>>

    /** Tracks of the library without a gain in the tags that are still to be measured, oldest first. */
    suspend fun unmeasuredTrackIds(limit: Int): List<Long>

    /** Keeps the measurement of the file of [trackId] as it is now; an unknown track is ignored. */
    suspend fun save(
        trackId: Long,
        loudness: TrackLoudness,
    )

    /** Remembers that the file of [trackId] gives no loudness, so it is not tried again until it changes. */
    suspend fun markFailed(trackId: Long)
}
