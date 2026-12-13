package org.muzzzlo.player.core.playback

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.muzzzlo.player.core.model.LoudnessRepository
import org.muzzzlo.player.core.model.TrackLoudness

/** Measures the file of one track; null when it gives no loudness. */
internal fun interface LoudnessAnalyzer {
    suspend fun analyze(trackId: Long): TrackLoudness?
}

/**
 * What [LoudnessWorker] does, without Android. A track is picked and measured under [lock] (the one of the waveform),
 * so a track measured meanwhile is not decoded twice and two decoders never run at once.
 */
internal class LoudnessSteps(
    private val repository: LoudnessRepository,
    private val analyzer: LoudnessAnalyzer,
    private val lock: Mutex,
) {
    /** Measures every track that needs it until none is left or [isStopped]. */
    suspend fun measureLibrary(
        isStopped: () -> Boolean,
        progress: suspend (done: Int, total: Int) -> Unit,
    ) {
        val total = repository.unmeasuredTrackIds(Int.MAX_VALUE).size
        var done = 0
        progress(done, total)
        while (!isStopped() && measureNext()) {
            done++
            // Tracks added during the run count too, so the total never falls behind.
            progress(done, maxOf(done, total))
        }
    }

    /** Measures the track of [trackId] if it still needs it. */
    suspend fun measureTrack(trackId: Long) =
        lock.withLock {
            if (trackId in repository.unmeasuredTrackIds(Int.MAX_VALUE)) measure(trackId)
        }

    private suspend fun measureNext(): Boolean =
        lock.withLock {
            val trackId = repository.unmeasuredTrackIds(1).firstOrNull()
            if (trackId != null) measure(trackId)
            trackId != null
        }

    private suspend fun measure(trackId: Long) {
        val loudness = analyzer.analyze(trackId)
        if (loudness == null) repository.markFailed(trackId) else repository.save(trackId, loudness)
    }
}
