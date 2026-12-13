package org.muzzzlo.player.core.model

import kotlinx.coroutines.flow.StateFlow

/** What a running sleep timer waits for (task 1.2.9). */
sealed interface SleepTimerMode {
    /** Playback pauses at [endAtMs] of the monotonic clock of [SleepTimer.nowMs]. */
    data class After(
        val endAtMs: Long,
    ) : SleepTimerMode

    /** Playback pauses when the track that plays now ends; a track chosen by hand becomes the one to wait for. */
    data object EndOfTrack : SleepTimerMode

    /**
     * Playback pauses when the player leaves the album [albumId] by itself (task 2.9.3): at the end of its last track
     * in the queue, or when the queue ends.
     */
    data class EndOfAlbum(
        val albumId: Long,
    ) : SleepTimerMode
}

/**
 * What the playback should do on a tick of a running timer.
 *
 * @property volume share of the normal volume in [0, 1] while the timer fades the sound out.
 * @property pause the timer ran out: pause, restore the volume and clear the timer.
 */
data class SleepTimerStep(
    val volume: Float,
    val pause: Boolean,
)

/**
 * Rules of the sleep timer, pure Kotlin so they are tested on virtual time (ARCHITECTURE.md, section 6).
 *
 * - "After N minutes" counts on the monotonic clock, also while playback is paused. The last [FADE_MS] fade the
 *   sound out; at the end playback pauses. A timer that ends while paused only clears.
 * - "End of track" fades the last [TRACK_FADE_MS] before the end of the current track (before the crossfade, when
 *   one is planned) and pauses when the player moves on by itself ([pausesOnTransition]); the next track is put
 *   back to its start, so "Play" starts it from the beginning.
 * - "End of album" acts as "end of track" on the last track of the album in the queue (the next track is of
 *   another album or there is none) and does nothing on the tracks before it.
 */
object SleepTimerRules {
    const val FADE_MS = 30_000L
    const val TRACK_FADE_MS = 10_000L
    private const val MS_PER_MINUTE = 60_000L

    /** Lengths offered in the dialog, in minutes. */
    val MINUTE_OPTIONS = listOf(15, 30, 45, 60, 90, 120)

    /** A timer that ends [minutes] after [nowMs]. */
    fun after(
        minutes: Int,
        nowMs: Long,
    ): SleepTimerMode.After {
        require(minutes > 0) { "A sleep timer needs a length" }
        return SleepTimerMode.After(nowMs + minutes * MS_PER_MINUTE)
    }

    /**
     * Time left until the timer acts, at least 0; for "end of track" the time to [trackEndMs] (the end of the
     * track or the start of its crossfade), null while the length of the track is unknown.
     */
    fun remainingMs(
        mode: SleepTimerMode,
        nowMs: Long,
        positionMs: Long,
        trackEndMs: Long?,
        nextAlbumId: Long? = null,
    ): Long? =
        when (mode) {
            is SleepTimerMode.After -> (mode.endAtMs - nowMs).coerceAtLeast(0)
            SleepTimerMode.EndOfTrack -> timeToEnd(positionMs, trackEndMs)
            is SleepTimerMode.EndOfAlbum ->
                if (nextAlbumId == mode.albumId) null else timeToEnd(positionMs, trackEndMs)
        }

    private fun timeToEnd(
        positionMs: Long,
        trackEndMs: Long?,
    ): Long? = trackEndMs?.takeIf { it > 0 }?.let { (it - positionMs).coerceAtLeast(0) }

    /**
     * The step of one tick; "end of track" and "end of album" never pause here, the end of the track does
     * ([pausesOnTransition]). [nextAlbumId] is the album of the next track in the queue, null when there is none.
     */
    fun step(
        mode: SleepTimerMode,
        nowMs: Long,
        positionMs: Long,
        trackEndMs: Long?,
        nextAlbumId: Long? = null,
    ): SleepTimerStep {
        val remaining =
            remainingMs(mode, nowMs, positionMs, trackEndMs, nextAlbumId) ?: return SleepTimerStep(1f, pause = false)
        val fade = if (mode is SleepTimerMode.After) FADE_MS else TRACK_FADE_MS
        return SleepTimerStep(volumeFor(remaining, fade), pause = mode is SleepTimerMode.After && remaining == 0L)
    }

    /**
     * True when a change of the current track ends the timer: in "end of track" mode, when the player moved on by
     * itself (the end of the track, a crossfade or gapless); in "end of album" mode, when it moved on by itself to
     * [newAlbumId] of another album. A track chosen by hand does not end it.
     */
    fun pausesOnTransition(
        mode: SleepTimerMode?,
        automatic: Boolean,
        newAlbumId: Long? = null,
    ): Boolean =
        automatic &&
            when (mode) {
                SleepTimerMode.EndOfTrack -> true
                is SleepTimerMode.EndOfAlbum -> newAlbumId != mode.albumId
                is SleepTimerMode.After, null -> false
            }

    /** True for the modes that wait for the end of a track and so end with the queue. */
    fun endsWithQueue(mode: SleepTimerMode?): Boolean =
        mode == SleepTimerMode.EndOfTrack || mode is SleepTimerMode.EndOfAlbum

    /** Volume [remainingMs] before the end of a fade of [fadeMs]: 1 before it, falling to 0 as a square curve. */
    fun volumeFor(
        remainingMs: Long,
        fadeMs: Long,
    ): Float {
        if (fadeMs <= 0 || remainingMs >= fadeMs) return 1f
        val share = (remainingMs.toFloat() / fadeMs).coerceIn(0f, 1f)
        // The ear hears loudness roughly by the square of the amplitude, so the fade sounds even.
        return share * share
    }
}

/**
 * The sleep timer of the playback service (task 1.2.9). It lives in `core:playback` for the whole process, so it
 * runs on when the screen closes; the service fades the sound and pauses. Implemented in `core:playback`.
 */
interface SleepTimer {
    /** The running timer, null when none runs. */
    val mode: StateFlow<SleepTimerMode?>

    /** Now on the monotonic clock the timer counts on, in milliseconds. */
    fun nowMs(): Long

    /** Pauses [minutes] from now. */
    fun start(minutes: Int)

    /** Pauses at the end of the current track. */
    fun startEndOfTrack()

    /** Pauses when the player leaves the album [albumId] (task 2.9.3). */
    fun startEndOfAlbum(albumId: Long)

    fun cancel()
}
