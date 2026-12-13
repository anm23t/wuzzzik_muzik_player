package org.muzzzlo.player.feature.player

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.StateFlow
import org.muzzzlo.player.core.designsystem.component.AddToPlaylist
import org.muzzzlo.player.core.designsystem.component.ArtistChoice
import org.muzzzlo.player.core.designsystem.component.TrackAction
import org.muzzzlo.player.core.designsystem.component.TrackMarksMenu
import org.muzzzlo.player.core.model.LibraryRepository
import org.muzzzlo.player.core.model.PlayerController
import org.muzzzlo.player.core.model.PlayerState
import org.muzzzlo.player.core.model.PlaylistRepository
import org.muzzzlo.player.core.model.Track
import org.muzzzlo.player.core.model.TrackMarksRepository
import javax.inject.Inject

@HiltViewModel
class PlayerViewModel
    @Inject
    constructor(
        private val player: PlayerController,
        private val library: LibraryRepository,
        private val playlists: PlaylistRepository,
        private val marks: TrackMarksRepository,
    ) : ViewModel() {
        val state: StateFlow<PlayerState> = player.state

        fun onPlayPause() = player.togglePlayPause()

        fun onNext() = player.next()

        fun onPrevious() = player.previous()

        fun onSeek(positionMs: Long) = player.seekTo(positionMs)

        fun onToggleShuffle() = player.toggleShuffle()

        fun onCycleRepeat() = player.cycleRepeatMode()

        fun onQueueItemClicked(index: Int) = player.skipTo(index)

        fun onQueueItemMoved(
            from: Int,
            to: Int,
        ) = player.moveQueueItem(from, to)

        fun onQueueItemRemoved(index: Int) = player.removeQueueItem(index)

        /** Artists of the track with their photos, for the artist picker. */
        suspend fun artistChoices(trackId: Long): List<ArtistChoice> =
            library.artistsOfTrack(trackId).map { ArtistChoice(it.id, it.name, it.photoPath) }

        /**
         * The album a tap on the track title opens; null when the track has none. Asked from the library, because
         * the queue holds the track as it was added and its album may have changed in the tags since.
         */
        suspend fun albumOf(trackId: Long): Long? = library.tracksByIds(listOf(trackId)).firstOrNull()?.albumId

        /** "Add to playlist" of the track menu. */
        fun addToPlaylist(trackId: Long): AddToPlaylist = playlists.addToPlaylist(viewModelScope, trackId)

        /** "Add to favorites" and "Rate" of the track menu. */
        fun trackMarks(trackId: Long): TrackMarksMenu = marks.menuFor(viewModelScope, trackId)

        /** Item chosen in the track menu. Navigation items are handled by the screen. */
        fun onTrackAction(
            track: Track,
            action: TrackAction,
        ) {
            when (action) {
                TrackAction.PlayNext -> player.playNext(track)
                TrackAction.AddToQueue -> player.addToQueue(track)
                TrackAction.GoToAlbum, TrackAction.EditTags, TrackAction.GoToArtist, TrackAction.Share,
                TrackAction.SyncLyrics,
                -> Unit
                TrackAction.AddToPlaylist, TrackAction.RemoveFromPlaylist -> Unit
                // The app deletes the file through LocalTrackDeleter.
                TrackAction.DeleteFile -> Unit
                // Favorites and rating go through TrackMarksMenu, the menu does not report them.
                TrackAction.AddToFavorites,
                TrackAction.Rate,
                -> Unit
            }
        }
    }
