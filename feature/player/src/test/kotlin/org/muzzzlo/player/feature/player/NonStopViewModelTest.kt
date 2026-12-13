package org.muzzzlo.player.feature.player

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

@OptIn(ExperimentalCoroutinesApi::class)
class NonStopViewModelTest {
    private val settings = FakeSettings()

    @BeforeEach
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterEach
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun `the queue switch shows and stores the non-stop setting`() =
        runTest {
            val vm = NonStopViewModel(settings)
            assertFalse(vm.enabled.value)

            vm.onEnabledChanged(true)

            assertTrue(settings.settings.value.nonStop)
            assertTrue(vm.enabled.value)
        }
}
