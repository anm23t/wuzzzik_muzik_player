package org.muzzzlo.player.core.playback

import android.content.Context
import androidx.media3.common.util.UnstableApi
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.withContext
import org.muzzzlo.player.core.model.DispatcherProvider
import org.muzzzlo.player.core.model.LibraryRepository
import org.muzzzlo.player.core.model.LoudnessMeter
import org.muzzzlo.player.core.model.LoudnessRepository
import org.muzzzlo.player.core.model.TrackLoudness

/** What the worker needs; WorkManager creates the worker itself, so the objects come from Hilt by hand. */
@UnstableApi
@EntryPoint
@InstallIn(SingletonComponent::class)
internal interface LoudnessEntryPoint {
    fun loudness(): LoudnessRepository

    fun library(): LibraryRepository

    fun decoder(): AudioDecoder

    fun decodeLock(): DecodeLock

    fun dispatchers(): DispatcherProvider
}

/** Decodes the file of a track for the loudness meter only; the waveform cache is left alone. */
@UnstableApi
internal class FileLoudnessAnalyzer(
    private val library: LibraryRepository,
    private val decoder: AudioDecoder,
) : LoudnessAnalyzer {
    override suspend fun analyze(trackId: Long): TrackLoudness? {
        val track = library.tracksByIds(listOf(trackId)).firstOrNull() ?: return null
        var meter: LoudnessMeter? = null
        val complete =
            decoder.decode(track.uri) { format ->
                val created = LoudnessMeter(format.sampleRate, format.channelCount).also { meter = it }
                listOf(PcmConsumer(created::add))
            }
        return if (complete) meter?.result() else null
    }
}

/**
 * Measures loudness in the background (task 2.10.3): the whole library ([MODE_LIBRARY], with a progress), or one
 * track ([MODE_TRACK]). A stopped run saves nothing of the track it was at; WorkManager starts it again later.
 */
@UnstableApi
internal class LoudnessWorker(
    context: Context,
    params: WorkerParameters,
) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val deps = EntryPointAccessors.fromApplication(applicationContext, LoudnessEntryPoint::class.java)
        withContext(deps.dispatchers().io) {
            val analyzer = FileLoudnessAnalyzer(deps.library(), deps.decoder())
            val steps = LoudnessSteps(deps.loudness(), analyzer, deps.decodeLock().mutex)
            if (inputData.getString(MODE) == MODE_TRACK) {
                steps.measureTrack(inputData.getLong(TRACK_ID, 0))
            } else {
                steps.measureLibrary({ isStopped }) { done, total ->
                    setProgress(workDataOf(DONE to done, TOTAL to total))
                }
            }
        }
        return Result.success()
    }

    companion object {
        const val MODE = "mode"
        const val MODE_LIBRARY = "library"
        const val MODE_TRACK = "track"
        const val TRACK_ID = "track_id"
        const val DONE = "done"
        const val TOTAL = "total"

        fun libraryInput(): Data = workDataOf(MODE to MODE_LIBRARY)

        fun trackInput(trackId: Long): Data = workDataOf(MODE to MODE_TRACK, TRACK_ID to trackId)
    }
}
