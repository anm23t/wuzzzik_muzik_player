package org.muzzzlo.player.feature.player

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.muzzzlo.player.core.designsystem.component.CoverImage
import org.muzzzlo.player.core.designsystem.component.CoverSource
import org.muzzzlo.player.core.designsystem.component.SwitchRow
import org.muzzzlo.player.core.designsystem.component.TrackAction
import org.muzzzlo.player.core.designsystem.component.TrackActionsMenu
import org.muzzzlo.player.core.designsystem.gesture.rememberReorderState
import org.muzzzlo.player.core.designsystem.gesture.reorderHandle
import org.muzzzlo.player.core.designsystem.gesture.reorderableItem
import org.muzzzlo.player.core.designsystem.gesture.stableKeys
import org.muzzzlo.player.core.designsystem.theme.MuzzzloDimens
import org.muzzzlo.player.core.model.PlayerState
import org.muzzzlo.player.core.model.Track
import org.muzzzlo.player.core.designsystem.R as DesignR

private val RowHeight = 64.dp

/**
 * Playback queue: tap to jump, long press for the track menu (no "more" button, to keep the row free; task 1.2.3),
 * drag the handle to reorder, cross to remove. Every track shows its own cover on the left, as in the "Songs" lists:
 * a queue mixes albums (task 1.1.3). Above the list the non-stop switch (task 2.9.5, no mockup, the settings switch
 * row); the tracks non-stop added say so before their artists.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QueueScreen(
    onBack: () -> Unit,
    onEditTags: (Long) -> Unit,
    onOpenArtist: (Long) -> Unit,
    onOpenAlbum: (Long) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: PlayerViewModel = hiltViewModel(),
    nonStopViewModel: NonStopViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val nonStop by nonStopViewModel.enabled.collectAsStateWithLifecycle()
    // The only screen without ScreenFrame: it keeps clear of the system bars and the keyboard itself.
    Column(modifier.fillMaxSize().safeDrawingPadding()) {
        TopAppBar(
            title = { Text(stringResource(R.string.queue_title)) },
            navigationIcon = {
                IconButton(onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.player_back))
                }
            },
        )
        SwitchRow(
            text = stringResource(R.string.queue_non_stop),
            checked = nonStop,
            onCheckedChange = nonStopViewModel::onEnabledChanged,
            modifier = Modifier.padding(horizontal = MuzzzloDimens.ItemGap),
            secondary = stringResource(R.string.queue_non_stop_hint),
        )
        Spacer(Modifier.height(MuzzzloDimens.ItemGap))
        if (state.queue.isEmpty()) {
            Text(stringResource(R.string.queue_empty), Modifier.padding(24.dp))
        } else {
            QueueList(state, viewModel, onEditTags, onOpenArtist, onOpenAlbum)
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun QueueList(
    state: PlayerState,
    viewModel: PlayerViewModel,
    onEditTags: (Long) -> Unit,
    onOpenArtist: (Long) -> Unit,
    onOpenAlbum: (Long) -> Unit,
) {
    val queue = state.queue
    val currentIndex = state.currentIndex
    val rowHeightPx = with(LocalDensity.current) { RowHeight.toPx() }
    val listState = rememberLazyListState()
    val reorder = rememberReorderState(listState, viewModel::onQueueItemMoved)
    // The same track may stand twice in the queue: its keys stay with the rows when they move (task 2.0.9).
    val keys = remember(queue) { stableKeys(queue) { it.id } }
    reorder.keys = keys
    reorder.stepPx = rowHeightPx
    var menuTrack by remember { mutableStateOf<Track?>(null) }
    menuTrack?.let { track ->
        TrackActionsMenu(
            title = track.title,
            artists = track.artistsText,
            onAction = { action ->
                viewModel.onTrackAction(track, action)
                if (action == TrackAction.EditTags) onEditTags(track.id)
            },
            onDismiss = { menuTrack = null },
            loadArtists = { viewModel.artistChoices(track.id) },
            onOpenArtist = onOpenArtist,
            addToPlaylist = remember(track.id) { viewModel.addToPlaylist(track.id) },
            marks = remember(track.id) { viewModel.trackMarks(track.id) },
            shareUri = track.uri,
            albumId = track.albumId,
            onOpenAlbum = onOpenAlbum,
            trackId = track.id,
        )
    }

    LazyColumn(Modifier.fillMaxSize(), state = listState) {
        itemsIndexed(queue, key = { index, _ -> keys[index] }) { index, track ->
            val key = keys[index]
            Surface(
                color = if (index == currentIndex) MaterialTheme.colorScheme.primaryContainer else Color.Unspecified,
                modifier =
                    reorderableItem(reorder, key, index)
                        .fillMaxWidth()
                        .height(RowHeight)
                        .combinedClickable(
                            onLongClickLabel = stringResource(DesignR.string.designsystem_track_menu),
                            onLongClick = { menuTrack = track },
                            onClick = { viewModel.onQueueItemClicked(index) },
                        ),
            ) {
                Row(Modifier.padding(start = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                    CoverImage(
                        CoverSource.Track(track.id),
                        Modifier.size(MuzzzloDimens.MiniPlayerCover).clip(MuzzzloDimens.RowShape),
                    )
                    Spacer(Modifier.width(MuzzzloDimens.ItemGap))
                    Column(Modifier.weight(1f)) {
                        Text(track.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            if (index in state.nonStopIndices) {
                                stringResource(R.string.queue_non_stop_artists, track.artistsText)
                            } else {
                                track.artistsText
                            },
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    IconButton({ viewModel.onQueueItemRemoved(index) }) {
                        Icon(Icons.Filled.Close, stringResource(R.string.queue_remove))
                    }
                    Icon(
                        Icons.Filled.DragHandle,
                        stringResource(R.string.queue_reorder),
                        Modifier
                            .padding(horizontal = 12.dp)
                            .reorderHandle(reorder, key),
                    )
                }
            }
        }
    }
}
