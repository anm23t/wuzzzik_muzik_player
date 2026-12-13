package org.muzzzlo.player.core.model

import kotlinx.coroutines.flow.StateFlow

/** What happens when the queue reaches its end or a track ends. */
enum class RepeatMode { OFF, ALL, ONE }

/** Why the current track does not play. */
enum class PlaybackProblem {
    /** The file is gone or cannot be opened. */
    FILE_MISSING,

    /** The device cannot decode the format. */
    UNSUPPORTED,

    /** Any other failure. */
    OTHER,
}

/** Snapshot of the player that the UI renders. */
data class PlayerState(
    val currentTrack: Track? = null,
    val isPlaying: Boolean = false,
    val positionMs: Long = 0,
    val durationMs: Long = 0,
    val hasNext: Boolean = false,
    val hasPrevious: Boolean = false,
    /** Queue in the order of playback; turning shuffle on really reorders it (task 2.5.3). */
    val queue: List<Track> = emptyList(),
    /** Positions in [queue] of the tracks non-stop added (task 2.9.5). */
    val nonStopIndices: Set<Int> = emptySet(),
    /** Index of [currentTrack] in [queue], -1 when the queue is empty. */
    val currentIndex: Int = -1,
    val shuffleEnabled: Boolean = false,
    val repeatMode: RepeatMode = RepeatMode.OFF,
    /** Set while [currentTrack] failed to play; the player has already moved on when there is a next track. */
    val problem: PlaybackProblem? = null,
    /** The playback speed of the tuning and speed setting (task 2.7.1); the position moves this fast. */
    val speed: Float = 1f,
) {
    /** The current track was added by non-stop (task 2.9.5). */
    val isCurrentNonStop: Boolean get() = currentIndex in nonStopIndices
}

/** A copy of the queue taken by [PlayerController.saveQueue]; what it holds is the player's business. */
interface QueueSnapshot

/** Remote control of the playback service. Implemented in `core:playback`. One call per command of the player. */
@Suppress("TooManyFunctions")
interface PlayerController {
    val state: StateFlow<PlayerState>

    /** Connects to the playback service and restores the queue saved by the previous run. Safe to call twice. */
    fun connect()

    /**
     * Replaces the queue with [tracks] and starts playing at [startIndex]. [playlistId] marks a queue started from
     * a playlist: its listens remember the playlist (`listen_event.playlist_id`). Tracks added later with
     * [playNext] or [addToQueue] carry no mark.
     */
    fun play(
        tracks: List<Track>,
        startIndex: Int,
        playlistId: Long? = null,
        generatedKind: String? = null,
    )

    fun togglePlayPause()

    fun next()

    fun previous()

    fun seekTo(positionMs: Long)

    /** Inserts [track] right after the current one. Starts playing when the queue is empty. */
    fun playNext(track: Track)

    /** Appends [track] to the end of the queue. Starts playing when the queue is empty. */
    fun addToQueue(track: Track)

    /** Jumps to the queue item at [index] and plays it. */
    fun skipTo(index: Int)

    fun moveQueueItem(
        from: Int,
        to: Int,
    )

    fun removeQueueItem(index: Int)

    fun toggleShuffle()

    /** Cycles off, repeat all, repeat one. */
    fun cycleRepeatMode()

    /**
     * Keeps the queue as it is now, with the playlist marks of its items, the current item, its position and whether
     * it plays, for [restoreQueue] (task 2.7.7); null when the queue is empty. Fakes of tests may keep nothing.
     */
    fun saveQueue(): QueueSnapshot? = null

    /** Replaces the queue with [track] alone, paused at its start (the lyrics sync screen, task 2.7.7). */
    fun loadAlone(track: Track) = play(listOf(track), 0)

    /** Brings back a queue kept by [saveQueue], in the same order even with shuffle on. */
    fun restoreQueue(snapshot: QueueSnapshot) = Unit
}
