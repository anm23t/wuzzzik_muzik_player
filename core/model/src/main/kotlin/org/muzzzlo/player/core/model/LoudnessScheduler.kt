package org.muzzzlo.player.core.model

import kotlinx.coroutines.flow.Flow

/** What the measuring of the whole library is doing. */
sealed interface LoudnessRun {
    /** Not asked for, or cancelled. */
    data object Idle : LoudnessRun

    /** Asked for and waiting until the phone charges. */
    data object WaitingForCharging : LoudnessRun

    /** Measuring: [done] of [total] tracks; both 0 until the first count. */
    data class Running(
        val done: Int,
        val total: Int,
    ) : LoudnessRun

    /** The last run went through the whole library. */
    data object Done : LoudnessRun
}

/** Measures loudness in the background (task 2.10.3). Implemented in `core:playback`, which has the decoders. */
interface LoudnessScheduler {
    /** Measures every track that needs it, only while the phone charges; a run that is going on is kept. */
    fun startLibrary()

    fun cancelLibrary()

    /** Measures one track soon, without waiting for the charger. */
    fun measureTrack(trackId: Long)

    fun observeLibraryRun(): Flow<LoudnessRun>
}
