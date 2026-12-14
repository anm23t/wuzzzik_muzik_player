package org.muzzzlo.player.feature.settings

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.muzzzlo.player.core.model.LoudnessCounts
import org.muzzzlo.player.core.model.LoudnessRepository
import org.muzzzlo.player.core.model.LoudnessRun
import org.muzzzlo.player.core.model.LoudnessScheduler
import org.muzzzlo.player.core.model.ReplayGainInfo
import org.muzzzlo.player.core.model.TrackLoudness

@OptIn(ExperimentalCoroutinesApi::class)
class LoudnessViewModelTest {
    private class FakeScheduler : LoudnessScheduler {
        val run = MutableStateFlow<LoudnessRun>(LoudnessRun.Idle)
        val calls = mutableListOf<String>()

        override fun startLibrary() {
            calls += "start"
        }

        override fun cancelLibrary() {
            calls += "cancel"
        }

        override fun measureTrack(trackId: Long) = Unit

        override fun observeLibraryRun() = run
    }

    private object CountsOnly : LoudnessRepository {
        override fun observeMeasured(): Flow<Map<Long, ReplayGainInfo>> = emptyFlow()

        override fun observeCounts() = MutableStateFlow(LoudnessCounts(measured = 3, untagged = 8))

        override fun observeFailedIds(): Flow<Set<Long>> = emptyFlow()

        override suspend fun unmeasuredTrackIds(limit: Int): List<Long> = emptyList()

        override suspend fun needsMeasuring(trackId: Long) = false

        override suspend fun save(
            trackId: Long,
            loudness: TrackLoudness,
        ) = Unit

        override suspend fun markFailed(trackId: Long) = Unit
    }

    private val scheduler = FakeScheduler()
    private val viewModel by lazy { LoudnessViewModel(scheduler, CountsOnly) }

    @BeforeEach
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterEach
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun `the row shows the run and the counts`() {
        assertEquals(LoudnessCounts(3, 8), viewModel.state.value.counts)
        assertFalse(viewModel.state.value.isActive)

        scheduler.run.value = LoudnessRun.Running(1, 5)
        assertEquals(LoudnessRun.Running(1, 5), viewModel.state.value.run)
        assertTrue(viewModel.state.value.isActive)
    }

    @Test
    fun `a tap starts a run when none is going on`() {
        viewModel.onRowClicked()
        scheduler.run.value = LoudnessRun.Done
        viewModel.onRowClicked()

        assertEquals(listOf("start", "start"), scheduler.calls)
    }

    @Test
    fun `a tap on a run asks before stopping it`() {
        scheduler.run.value = LoudnessRun.WaitingForCharging
        viewModel.onRowClicked()
        assertTrue(viewModel.state.value.confirmStop)
        assertEquals(emptyList<String>(), scheduler.calls)

        viewModel.onStopDismissed()
        assertFalse(viewModel.state.value.confirmStop)

        viewModel.onRowClicked()
        viewModel.onStopConfirmed()
        assertEquals(listOf("cancel"), scheduler.calls)
    }

    @Test
    fun `the question goes away when the run ends`() {
        scheduler.run.value = LoudnessRun.Running(4, 5)
        viewModel.onRowClicked()

        scheduler.run.value = LoudnessRun.Done

        assertFalse(viewModel.state.value.confirmStop)
    }
}
