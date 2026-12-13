package org.muzzzlo.player.core.playback

import androidx.work.WorkInfo
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.muzzzlo.player.core.model.LoudnessRun

class LibraryRunTest {
    @Test
    fun `the state of the work becomes the state of the run`() {
        assertEquals(LoudnessRun.Running(2, 5), libraryRunOf(WorkInfo.State.RUNNING, 2, 5, true))
        assertEquals(LoudnessRun.WaitingForCharging, libraryRunOf(WorkInfo.State.ENQUEUED, 0, 0, false))
        assertEquals(LoudnessRun.Running(0, 0), libraryRunOf(WorkInfo.State.ENQUEUED, 0, 0, true))
        assertEquals(LoudnessRun.Done, libraryRunOf(WorkInfo.State.SUCCEEDED, 0, 0, true))
        assertEquals(LoudnessRun.Idle, libraryRunOf(WorkInfo.State.CANCELLED, 0, 0, true))
        assertEquals(LoudnessRun.Idle, libraryRunOf(null, 0, 0, false))
    }
}
