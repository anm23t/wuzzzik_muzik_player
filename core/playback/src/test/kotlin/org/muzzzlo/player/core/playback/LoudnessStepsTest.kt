package org.muzzzlo.player.core.playback

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.muzzzlo.player.core.model.LoudnessCounts
import org.muzzzlo.player.core.model.LoudnessHistogram
import org.muzzzlo.player.core.model.LoudnessRepository
import org.muzzzlo.player.core.model.ReplayGainInfo
import org.muzzzlo.player.core.model.TrackLoudness

class LoudnessStepsTest {
    private class FakeRepository(
        vararg ids: Long,
    ) : LoudnessRepository {
        val waiting = ids.toMutableList()
        val saved = mutableListOf<Long>()
        val failed = mutableListOf<Long>()

        override fun observeMeasured(): Flow<Map<Long, ReplayGainInfo>> = emptyFlow()

        override fun observeCounts(): Flow<LoudnessCounts> = emptyFlow()

        override fun observeFailedIds(): Flow<Set<Long>> = emptyFlow()

        override suspend fun unmeasuredTrackIds(limit: Int): List<Long> = waiting.take(limit)

        override suspend fun needsMeasuring(trackId: Long) = trackId in waiting

        override suspend fun save(
            trackId: Long,
            loudness: TrackLoudness,
        ) {
            saved += trackId
            waiting -= trackId
        }

        override suspend fun markFailed(trackId: Long) {
            failed += trackId
            waiting -= trackId
        }
    }

    private val result = TrackLoudness(-20.0, 0.5f, LoudnessHistogram())
    private val analyzed = mutableListOf<Long>()
    private val progress = mutableListOf<Pair<Int, Int>>()

    /** Track 2 cannot be read. */
    private fun steps(repository: LoudnessRepository) =
        LoudnessSteps(repository, { id -> result.takeIf { id != 2L }.also { analyzed += id } }, Mutex())

    private fun run(
        repository: LoudnessRepository,
        isStopped: () -> Boolean = { false },
    ) = runBlocking { steps(repository).measureLibrary(isStopped) { done, total -> progress += done to total } }

    @Test
    fun `the library run saves what it can read, marks the rest and reports progress`() {
        val repository = FakeRepository(1, 2, 3)

        run(repository)

        assertEquals(listOf(1L, 3L), repository.saved)
        assertEquals(listOf(2L), repository.failed)
        assertEquals(listOf(0 to 3, 1 to 3, 2 to 3, 3 to 3), progress)
    }

    @Test
    fun `a stopped run takes no further track`() {
        val repository = FakeRepository(1, 3, 4)

        run(repository, isStopped = { analyzed.isNotEmpty() })

        assertEquals(listOf(1L), analyzed)
    }

    @Test
    fun `nothing to measure is a finished run`() {
        run(FakeRepository())

        assertEquals(listOf(0 to 0), progress)
    }

    @Test
    fun `a single track is measured only while it needs it`() {
        val repository = FakeRepository(1)

        runBlocking {
            steps(repository).measureTrack(1)
            steps(repository).measureTrack(1)
            steps(repository).measureTrack(9)
        }

        assertEquals(listOf(1L), analyzed)
    }
}
