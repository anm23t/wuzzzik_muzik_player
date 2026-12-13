package org.muzzzlo.player.feature.player

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import org.muzzzlo.player.core.model.PlayerState
import org.muzzzlo.player.core.model.SoundPreset
import org.muzzzlo.player.core.model.SoundSettings
import org.muzzzlo.player.core.model.Track

@OptIn(ExperimentalCoroutinesApi::class)
class SoundViewModelTest {
    private val settings = FakeSettings()
    private val player = FakePlayerController()
    private val volumes = FakeTrackVolumes()

    @BeforeEach
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterEach
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun `the button is lit only while the sound differs from the recording`() =
        runTest {
            val vm = SoundViewModel(settings, player, volumes)
            assertTrue(vm.state.value.isDefault)

            vm.onTuningMoved(432.3f)
            assertFalse(vm.state.value.isDefault)

            vm.onResetTuning()
            assertTrue(vm.state.value.isDefault)
        }

    @Test
    fun `the stored setting shows when the dialog opens`() =
        runTest {
            settings.settings.value = settings.settings.value.copy(sound = SoundSettings(tuningHz = 450))

            assertEquals(450, SoundViewModel(settings, player, volumes).state.value.tuningHz)
        }

    @Test
    fun `choosing a preset sets its speed and the same chip again turns it off`() =
        runTest {
            val vm = SoundViewModel(settings, player, volumes)

            vm.onPresetPressed(SoundPreset.NIGHTCORE)
            assertEquals(SoundSettings(speedHundredths = 125, preset = SoundPreset.NIGHTCORE), vm.state.value)

            vm.onPresetPressed(SoundPreset.SLOWED)
            assertEquals(SoundPreset.SLOWED, vm.state.value.preset)

            vm.onPresetPressed(SoundPreset.SLOWED)
            assertEquals(SoundSettings(), vm.state.value)
        }

    @Test
    fun `moving the speed slider drops the preset`() =
        runTest {
            val vm = SoundViewModel(settings, player, volumes)
            vm.onPresetPressed(SoundPreset.NIGHTCORE)

            vm.onSpeedMoved(141f)

            assertEquals(SoundSettings(speedHundredths = 140), vm.state.value)
        }

    @Test
    fun `reset of the speed keeps the tuning`() =
        runTest {
            val vm = SoundViewModel(settings, player, volumes)
            vm.onTuningMoved(432f)
            vm.onPresetPressed(SoundPreset.SLOWED)

            vm.onResetSpeed()

            assertEquals(SoundSettings(tuningHz = 432), settings.settings.value.sound)
        }

    @ParameterizedTest(name = "slider moves {0}, {1} give {2} writes")
    @CsvSource("100.5, 101.9, 0", "120.0, 121.0, 1", "432.0, 432.6, 1")
    fun `every change is stored at once, a move to the same snapped value stores nothing`(
        first: Float,
        second: Float,
        writes: Int,
    ) = runTest {
        val vm = SoundViewModel(settings, player, volumes)

        if (first > SoundSettings.MAX_SPEED) {
            vm.onTuningMoved(first)
            vm.onTuningMoved(second)
        } else {
            vm.onSpeedMoved(first)
            vm.onSpeedMoved(second)
        }

        assertEquals(writes, settings.soundWrites.size)
        assertEquals(vm.state.value, settings.settings.value.sound)
    }

    @ParameterizedTest(name = "{0} reads {1}")
    @CsvSource("1.0, 1.0", "1.25, 1.25", "0.8, 0.8", "2.0, 2.0", "0.55, 0.55", "1.5, 1.5")
    fun `the speed reads with at least one decimal`(
        speed: Float,
        expected: String,
    ) {
        assertEquals(expected, speedLabel(speed))
    }

    @Test
    fun `the track volume follows the current track and is stored snapped`() =
        runTest {
            volumes.offsets.value = mapOf(2L to -30)
            val vm = SoundViewModel(settings, player, volumes)
            assertNull(vm.trackVolume.value)

            player.state.value = PlayerState(currentTrack = track(1))
            assertEquals(TrackVolumeUi(1, 0), vm.trackVolume.value)

            vm.onTrackVolumeMoved(41f)
            vm.onTrackVolumeMoved(39f)
            assertEquals(TrackVolumeUi(1, 40), vm.trackVolume.value)
            assertEquals(listOf(1L to 40), volumes.stored)

            player.state.value = PlayerState(currentTrack = track(2))
            assertEquals(TrackVolumeUi(2, -30), vm.trackVolume.value)
            vm.onResetTrackVolume()
            assertEquals(TrackVolumeUi(2, 0), vm.trackVolume.value)
            assertEquals(listOf(1L to 40, 2L to 0), volumes.stored)
        }

    @Test
    fun `nothing playing stores no track volume`() =
        runTest {
            val vm = SoundViewModel(settings, player, volumes)
            vm.onTrackVolumeMoved(50f)
            assertTrue(volumes.stored.isEmpty())
        }

    private fun track(id: Long) = Track(id, "content://$id", "T$id", listOf("A"), null, null, 1_000, null)
}
