package org.muzzzlo.player.feature.player

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import org.muzzzlo.player.core.designsystem.component.ActionRow
import org.muzzzlo.player.core.designsystem.component.ChoiceChip
import org.muzzzlo.player.core.designsystem.component.LevelSlider
import org.muzzzlo.player.core.designsystem.component.MuzzzloDialog
import org.muzzzlo.player.core.designsystem.theme.MuzzzloColors
import org.muzzzlo.player.core.designsystem.theme.MuzzzloDimens
import org.muzzzlo.player.core.designsystem.theme.MuzzzloTheme
import org.muzzzlo.player.core.model.SoundPreset
import org.muzzzlo.player.core.model.SoundSettings
import org.muzzzlo.player.core.model.TrackVolume
import java.util.Locale
import kotlin.math.abs
import org.muzzzlo.player.core.designsystem.R as DesignR

/**
 * The tuning and speed dialog of the big player (task 2.7.2, no mockup, as the choice dialogs 15:111 and 41:894):
 * first "Track volume" of the current track with its slider and a reset row while it is not 0 dB (task 2.9.4), then
 * the section "Tuning" with its value, the slider, the pitch shift in semitones while there is one (task 2.7.16: a
 * preset shifts the pitch too, which the tuning value alone does not show) and a reset row while it differs from
 * 440 Hz, then "Speed" with its value, the slider, the preset chips and a reset row while it differs from 1.0×.
 */
@Composable
internal fun SoundDialog(
    sound: SoundSettings,
    trackVolume: TrackVolumeUi?,
    actions: SoundActions,
    onDismiss: () -> Unit,
) {
    MuzzzloDialog(stringResource(R.string.sound_title), onDismiss) {
        if (trackVolume != null) TrackVolumeSection(trackVolume, actions)
        val tuningText = stringResource(R.string.sound_tuning_value, sound.tuningHz)
        SoundSection(stringResource(R.string.sound_tuning), tuningText) {
            LevelSlider(
                value = sound.tuningHz.toFloat(),
                range = SoundSettings.MIN_TUNING_HZ.toFloat()..SoundSettings.MAX_TUNING_HZ.toFloat(),
                onValueChange = actions.onTuning,
                label = stringResource(R.string.sound_tuning),
                valueText = tuningText,
            )
            if (sound.pitchSemitoneTenths != 0) {
                Text(
                    text = stringResource(R.string.sound_pitch_value, semitoneLabel(sound.pitchSemitoneTenths)),
                    style = MaterialTheme.typography.bodySmall,
                    color = MuzzzloColors.TextSecondary,
                )
            }
            if (sound.tuningHz != SoundSettings.DEFAULT_TUNING_HZ) {
                ActionRow(
                    icon = DesignR.drawable.ic_rotate_ccw,
                    text = stringResource(R.string.sound_reset_tuning),
                    onClick = actions.onResetTuning,
                )
            }
        }
        val speedText = speedText(sound.speed)
        SoundSection(stringResource(R.string.sound_speed), speedText) {
            LevelSlider(
                value = sound.speedHundredths.toFloat(),
                range = SoundSettings.MIN_SPEED.toFloat()..SoundSettings.MAX_SPEED.toFloat(),
                onValueChange = actions.onSpeed,
                label = stringResource(R.string.sound_speed),
                valueText = speedText,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(MuzzzloDimens.SmallGap)) {
                PRESET_CHIPS.forEach { (preset, label) ->
                    ChoiceChip(
                        text = stringResource(label),
                        selected = sound.preset == preset,
                        onClick = { actions.onPreset(preset) },
                    )
                }
            }
            if (sound.speedHundredths != SoundSettings.DEFAULT_SPEED || sound.preset != SoundPreset.NONE) {
                ActionRow(
                    icon = DesignR.drawable.ic_rotate_ccw,
                    text = stringResource(R.string.sound_reset_speed),
                    onClick = actions.onResetSpeed,
                )
            }
        }
    }
}

@Composable
private fun TrackVolumeSection(
    volume: TrackVolumeUi,
    actions: SoundActions,
) {
    val valueText = stringResource(R.string.sound_track_volume_value, decibelLabel(volume.tenths))
    SoundSection(stringResource(R.string.sound_track_volume), valueText) {
        LevelSlider(
            value = volume.tenths.toFloat(),
            range = TrackVolume.MIN_TENTHS.toFloat()..TrackVolume.MAX_TENTHS.toFloat(),
            onValueChange = actions.onTrackVolume,
            label = stringResource(R.string.sound_track_volume),
            valueText = valueText,
        )
        Text(
            text = stringResource(R.string.sound_track_volume_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MuzzzloColors.TextSecondary,
        )
        if (volume.tenths != 0) {
            ActionRow(
                icon = DesignR.drawable.ic_rotate_ccw,
                text = stringResource(R.string.sound_reset_track_volume),
                onClick = actions.onResetTrackVolume,
            )
        }
    }
}

/** A titled part of the dialog: the name on the left, the current value in the accent on the right. */
@Composable
private fun SoundSection(
    title: String,
    value: String,
    content: @Composable () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(MuzzzloDimens.ItemGap)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = title,
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.titleMedium,
                color = MuzzzloColors.TextPrimary,
            )
            Text(text = value, style = MaterialTheme.typography.titleMedium, color = MuzzzloTheme.accent.accent)
        }
        content()
    }
}

/** "1.25×", "0.8×", "1.0×": at least one decimal, no trailing zeros beyond it. */
internal fun speedLabel(speed: Float): String {
    val text = String.format(Locale.ROOT, "%.2f", speed).trimEnd('0')
    return if (text.endsWith('.')) "${text}0" else text
}

/** "+3.9", "−0.3" (with a minus sign): a pitch shift in tenths of a semitone, always signed, one decimal. */
internal fun semitoneLabel(tenths: Int): String {
    val sign = if (tenths < 0) "\u2212" else "+"
    val value = abs(tenths)
    return String.format(Locale.ROOT, "%s%d.%d", sign, value / TENTHS, value % TENTHS)
}

/** "+3.5", "−12.0" (with a minus sign), "0.0": decibels from tenths, signed unless 0, one decimal. */
internal fun decibelLabel(tenths: Int): String = if (tenths == 0) "0.0" else semitoneLabel(tenths)

private const val TENTHS = 10

@Composable
private fun speedText(speed: Float): String = stringResource(R.string.sound_speed_value, speedLabel(speed))

private val PRESET_CHIPS =
    listOf(
        SoundPreset.NIGHTCORE to R.string.sound_preset_nightcore,
        SoundPreset.SLOWED to R.string.sound_preset_slowed,
    )
