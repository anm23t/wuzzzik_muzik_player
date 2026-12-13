package org.muzzzlo.player.feature.player

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.muzzzlo.player.core.model.NonStopBans
import org.muzzzlo.player.core.model.PlayerState
import org.muzzzlo.player.core.model.Track

@OptIn(ExperimentalCoroutinesApi::class)
class NonStopViewModelTest {
    private val settings = FakeSettings()
    private val player = FakePlayerController()
    private val bans = FakeBans()

    private class FakeBans : NonStopBans {
        val banned = MutableStateFlow<List<Long>>(emptyList())

        override fun observeBannedIds(): Flow<List<Long>> = banned

        override suspend fun ban(trackId: Long) {
            banned.value = listOf(trackId) + banned.value
        }

        override suspend fun unban(trackId: Long) {
            banned.value = banned.value - trackId
        }
    }

    private val track = Track(5, "content://5", "T", listOf("A"), null, null, 1_000, null)

    @BeforeEach
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterEach
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun `the queue switch shows and stores the non-stop setting`() =
        runTest {
            val vm = NonStopViewModel(settings, player, bans)
            assertFalse(vm.enabled.value)

            vm.onEnabledChanged(true)

            assertTrue(settings.settings.value.nonStop)
            assertTrue(vm.enabled.value)
        }

    @Test
    fun `the cross keeps a non-stop track out and moves on`() =
        runTest {
            val vm = NonStopViewModel(settings, player, bans)
            player.state.value = PlayerState(currentTrack = track, queue = listOf(track), currentIndex = 0)
            assertFalse(vm.isCurrentNonStop.value)
            vm.onDontSuggest()
            assertTrue(bans.banned.value.isEmpty())

            player.state.value = player.state.value.copy(nonStopIndices = setOf(0))
            assertTrue(vm.isCurrentNonStop.value)
            vm.onDontSuggest()

            assertEquals(listOf(5L), bans.banned.value)
            assertEquals(1, player.nextCalls)
        }
}
