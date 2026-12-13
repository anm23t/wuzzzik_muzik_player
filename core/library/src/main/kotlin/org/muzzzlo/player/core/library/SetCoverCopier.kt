package org.muzzzlo.player.core.library

import android.net.Uri
import org.muzzzlo.player.core.database.dao.PlaylistDao
import org.muzzzlo.player.core.model.CoverRepository
import org.muzzzlo.player.core.model.GeneratedCover
import java.io.File
import javax.inject.Inject

/**
 * Gives a playlist kept from a generated set the picture the set shows on the home screen (task 2.9.2): a reduced
 * copy of the artist photo or the album cover. Call off the main thread.
 */
internal class SetCoverCopier
    @Inject
    constructor(
        private val covers: CoverRepository,
        private val playlistCovers: PlaylistCoverStore,
        private val playlists: PlaylistDao,
    ) {
        /**
         * Copies the picture of [cover] to the playlist [playlistId]. A gradient set keeps the gradient, and so does a
         * playlist whose picture cannot be copied: "Add" does not fail because of the cover.
         */
        suspend fun copy(
            cover: GeneratedCover,
            playlistId: Long,
        ) {
            val source = coverPicturePath(cover, covers::albumCover) ?: return
            runCatching {
                val path = playlistCovers.save(playlistId, Uri.fromFile(File(source)).toString())
                playlists.setCoverPath(playlistId, path)
            }
        }
    }

/**
 * The file of the picture that covers a set: the artist photo, or the album cover from [albumCover]; null for a
 * gradient or an album without a cover.
 */
internal suspend fun coverPicturePath(
    cover: GeneratedCover,
    albumCover: suspend (Long) -> String?,
): String? =
    when (cover) {
        is GeneratedCover.Artist -> cover.photoPath
        is GeneratedCover.Album -> albumCover(cover.id)
        GeneratedCover.Gradient -> null
    }
