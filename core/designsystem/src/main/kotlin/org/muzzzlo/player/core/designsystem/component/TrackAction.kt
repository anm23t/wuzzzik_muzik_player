package org.muzzzlo.player.core.designsystem.component

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import org.muzzzlo.player.core.designsystem.R

/**
 * Everything the track menu can do (DESIGN.md, section 3, "Поведение"), in display order.
 * A ViewModel receives the chosen item in `onTrackAction(track, action)`.
 */
enum class TrackAction(
    @DrawableRes val icon: Int,
    @StringRes val label: Int,
) {
    PlayNext(R.drawable.ic_list_start, R.string.track_action_play_next),
    AddToQueue(R.drawable.ic_list_end, R.string.track_action_add_to_queue),

    /**
     * Navigation: [TrackActionsMenu] opens the album card itself (task 1.2.10, instead of "Open queue", which has a
     * button of its own in the player). Shown only for a track with an album and outside its album card.
     */
    GoToAlbum(R.drawable.ic_disc, R.string.track_action_go_to_album),

    /** Navigation: [TrackActionsMenu] opens the artist card or the artist picker itself. */
    GoToArtist(R.drawable.ic_users, R.string.track_action_go_to_artist),

    /** Opens the playlist picker of [TrackActionsMenu]; the ViewModel has nothing to do. */
    AddToPlaylist(R.drawable.ic_list_plus, R.string.track_action_add_to_playlist),

    /** Only in the playlist card: removes this entry of the playlist. */
    RemoveFromPlaylist(R.drawable.ic_list_minus, R.string.track_action_remove_from_playlist),

    /** Toggles the favorite flag through [TrackMarksMenu]; the ViewModel has nothing to do. */
    AddToFavorites(R.drawable.ic_heart, R.string.track_action_add_to_favorites),

    /** Opens [RatingDialog]; the rating is saved through [TrackMarksMenu], the ViewModel has nothing to do. */
    Rate(R.drawable.ic_star, R.string.track_action_rate),

    /** Opens the system share sheet; [TrackActionsMenu] does it itself when it knows the track's address. */
    Share(R.drawable.ic_share, R.string.track_action_share),

    /**
     * Opens the screen of manual lyrics sync through [LocalLyricsSync] (task 2.7.7); shown only for a track with
     * lyrics. The ViewModel has nothing to do.
     */
    SyncLyrics(R.drawable.ic_text, R.string.track_action_sync_lyrics),

    /** Opens the tag editor. */
    EditTags(R.drawable.ic_pencil, R.string.track_action_edit_tags),

    /** Deletes the file through [LocalTrackDeleter] (task 2.0.6); the ViewModel has nothing to do. Always last. */
    DeleteFile(R.drawable.ic_trash_2, R.string.track_action_delete_file),
    ;

    companion object {
        /**
         * The items of every track menu; the playlist card adds [RemoveFromPlaylist]. The sleep timer has a button of
         * its own in the player (task 2.9.3).
         */
        val Default: List<TrackAction> = entries - RemoveFromPlaylist

        /** The menu of the big player. */
        val Player: List<TrackAction> = Default

        /** The menu of a track in the playlist card. */
        val Playlist: List<TrackAction> = entries
    }
}
