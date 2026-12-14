package org.muzzzlo.player.core.playback

import android.content.Context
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
 * What the row in the settings shows for the library run. A run that is not running waits: for the charger, for
 * enough battery, or for the system to start it again after it stopped the run. WorkManager does not say which, and
 * guessing from the charger showed a waiting run as starting (review of 2.10).
 */
internal fun libraryRunOf(
    state: WorkInfo.State?,
    done: Int,
    total: Int,
): LoudnessRun =
    when (state) {
        WorkInfo.State.RUNNING -> LoudnessRun.Running(done, total)
        WorkInfo.State.ENQUEUED, WorkInfo.State.BLOCKED -> LoudnessRun.WaitingForCharging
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
                    )
                }
                .distinctUntilChanged()

        private companion object {
            const val LIBRARY = "loudness-library"
            const val TRACK = "loudness-track"
        }
    }
