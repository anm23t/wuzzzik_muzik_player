package org.muzzzlo.player.core.model

import kotlinx.coroutines.flow.Flow
import kotlin.math.roundToInt

/**
 * Volume of one track (task 2.9.4): an offset in tenths of a decibel added to the ReplayGain of the track, for the
 * tracks ReplayGain cannot even out. Kept only in the database and the backup (decision 4), never in the file.
 */
object TrackVolume {
    const val MIN_TENTHS = -120
    const val MAX_TENTHS = 120
    const val STEP_TENTHS = 5
    private const val TENTHS_PER_DB = 10f

    /** [rawTenths] of a slider snapped to [STEP_TENTHS] and kept within [MIN_TENTHS]..[MAX_TENTHS]. */
    fun snap(rawTenths: Float): Int {
        val value = if (rawTenths.isNaN()) 0f else rawTenths
        return ((value / STEP_TENTHS).roundToInt() * STEP_TENTHS).coerceIn(MIN_TENTHS, MAX_TENTHS)
    }

    /** A stored value brought into range, for values from the database or a backup. */
    fun clamp(tenths: Int): Int = snap(tenths.toFloat())

    fun toDb(tenths: Int): Float = tenths / TENTHS_PER_DB
}

/** The volume offsets of the tracks (task 2.9.4). Implemented in `core:library`. */
interface TrackVolumeRepository {
    /** Tracks with an offset other than 0, by track id, in tenths of a decibel. */
    fun observeOffsets(): Flow<Map<Long, Int>>

    /** Stores the offset of [trackId], brought into range ([TrackVolume.clamp]); 0 removes it. */
    suspend fun setOffset(
        trackId: Long,
        tenths: Int,
    )
}
