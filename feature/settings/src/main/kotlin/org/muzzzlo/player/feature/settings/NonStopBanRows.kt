package org.muzzzlo.player.feature.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.muzzzlo.player.core.designsystem.component.MuzzzloDialog
import org.muzzzlo.player.core.designsystem.component.RoundIconButton
import org.muzzzlo.player.core.designsystem.component.RoundIconButtonSize
import org.muzzzlo.player.core.designsystem.component.ValueRow
import org.muzzzlo.player.core.designsystem.theme.MuzzzloColors
import org.muzzzlo.player.core.designsystem.theme.MuzzzloDimens
import org.muzzzlo.player.core.model.Track
import org.muzzzlo.player.core.designsystem.R as DesignR

/**
 * "Not in Non-stop" under the non-stop switch (task 2.9.6, no mockup, the value row and the choice dialog): the
 * number of tracks the user kept out of non-stop; the dialog lists them with a cross that takes a track back.
 */
@Composable
internal fun NonStopBanRows(viewModel: NonStopBansViewModel = hiltViewModel()) {
    val tracks by viewModel.tracks.collectAsStateWithLifecycle()
    var open by remember { mutableStateOf(false) }
    ValueRow(
        text = stringResource(R.string.settings_non_stop_bans),
        onClick = { open = true },
        value = tracks.size.toString(),
    )
    if (open) NonStopBanDialog(tracks, viewModel::onUnban, onDismiss = { open = false })
}

@Composable
private fun NonStopBanDialog(
    tracks: List<Track>,
    onUnban: (Long) -> Unit,
    onDismiss: () -> Unit,
) {
    MuzzzloDialog(stringResource(R.string.settings_non_stop_bans), onDismiss) {
        if (tracks.isEmpty()) {
            Text(
                text = stringResource(R.string.settings_non_stop_bans_empty),
                style = MaterialTheme.typography.bodyMedium,
                color = MuzzzloColors.TextSecondary,
            )
        }
        tracks.forEach { track ->
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(MuzzzloDimens.ItemGap),
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = track.title,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MuzzzloColors.TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = track.artistsText,
                        style = MaterialTheme.typography.bodySmall,
                        color = MuzzzloColors.TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                RoundIconButton(
                    icon = DesignR.drawable.ic_close,
                    contentDescription = stringResource(R.string.settings_non_stop_unban, track.title),
                    onClick = { onUnban(track.id) },
                    size = RoundIconButtonSize.Small,
                )
            }
        }
    }
}
