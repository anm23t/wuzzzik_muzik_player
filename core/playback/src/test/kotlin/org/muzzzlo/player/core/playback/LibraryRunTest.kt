package org.muzzzlo.player.core.playback

import androidx.work.WorkInfo
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.muzzzlo.player.core.model.LoudnessRun

class LibraryRunTest {
    @Test
    fun `the state of the work becomes the state of the run`() {
        assertEquals(LoudnessRun.Running(2, 5), libraryRunOf(WorkInfo.State.RUNNING, 2, 5))
        // Enqueued is waiting whatever holds it back: the charger, the battery or the system.
        assertEquals(LoudnessRun.WaitingForCharging, libraryRunOf(WorkInfo.State.ENQUEUED, 0, 0))
        assertEquals(LoudnessRun.WaitingForCharging, libraryRunOf(WorkInfo.State.BLOCKED, 3, 9))
        assertEquals(LoudnessRun.Done, libraryRunOf(WorkInfo.State.SUCCEEDED, 0, 0))
        assertEquals(LoudnessRun.Idle, libraryRunOf(WorkInfo.State.CANCELLED, 0, 0))
        assertEquals(LoudnessRun.Idle, libraryRunOf(null, 0, 0))
    }
}
