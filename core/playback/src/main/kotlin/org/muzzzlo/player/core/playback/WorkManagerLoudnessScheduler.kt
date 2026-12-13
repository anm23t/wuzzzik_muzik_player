package org.muzzzlo.player.core.playback

import android.content.Context
import android.os.BatteryManager
import androidx.media3.common.util.UnstableApi
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import org.muzzzlo.player.core.model.LoudnessRun
import org.muzzzlo.player.core.model.LoudnessScheduler
import javax.inject.Inject

/**
 * What the row in the settings shows for the library run. WorkManager does not say which constraint holds a waiting
 * run back, so [charging] tells a run waiting for the charger from one that is about to go on.
 */
internal fun libraryRunOf(
    state: WorkInfo.State?,
    done: Int,
    total: Int,
    charging: Boolean,
): LoudnessRun =
    when (state) {
        WorkInfo.State.RUNNING -> LoudnessRun.Running(done, total)
        WorkInfo.State.ENQUEUED, WorkInfo.State.BLOCKED ->
            if (charging) LoudnessRun.Running(done, total) else LoudnessRun.WaitingForCharging
        WorkInfo.State.SUCCEEDED -> LoudnessRun.Done
        WorkInfo.State.FAILED, WorkInfo.State.CANCELLED, null -> LoudnessRun.Idle
    }

/** [LoudnessScheduler] on WorkManager: one library run that survives restarts, and a chain of single tracks. */
@UnstableApi
internal class WorkManagerLoudnessScheduler
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
    ) : LoudnessScheduler {
        private val work get() = WorkManager.getInstance(context)

        override fun startLibrary() {
            val constraints =
                Constraints.Builder().setRequiresCharging(true).setRequiresBatteryNotLow(true).build()
            val request =
                OneTimeWorkRequestBuilder<LoudnessWorker>()
                    .setInputData(LoudnessWorker.libraryInput())
                    .setConstraints(constraints)
                    .build()
            work.enqueueUniqueWork(LIBRARY, ExistingWorkPolicy.KEEP, request)
        }

        override fun cancelLibrary() {
            work.cancelUniqueWork(LIBRARY)
        }

        override fun measureTrack(trackId: Long) {
            val request =
                OneTimeWorkRequestBuilder<LoudnessWorker>()
                    .setInputData(LoudnessWorker.trackInput(trackId))
                    .build()
            work.enqueueUniqueWork(TRACK, ExistingWorkPolicy.APPEND_OR_REPLACE, request)
        }

        override fun observeLibraryRun(): Flow<LoudnessRun> =
            work.getWorkInfosForUniqueWorkFlow(LIBRARY)
                .map { infos ->
                    val info = infos.lastOrNull()
                    libraryRunOf(
                        info?.state,
                        info?.progress?.getInt(LoudnessWorker.DONE, 0) ?: 0,
                        info?.progress?.getInt(LoudnessWorker.TOTAL, 0) ?: 0,
                        context.getSystemService(BatteryManager::class.java).isCharging,
                    )
                }
                .distinctUntilChanged()

        private companion object {
            const val LIBRARY = "loudness-library"
            const val TRACK = "loudness-track"
        }
    }
