package org.muzzzlo.player.feature.tageditor

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import org.muzzzlo.player.core.designsystem.component.LocalLyricsSync

/** Opens the sync screen of [trackId]; null while the file has no lyrics to synchronise or the app gives no way. */
@Composable
internal fun rememberSyncLyrics(trackId: Long): (() -> Unit)? {
    val entry = LocalLyricsSync.current ?: return null
    var canSync by remember(trackId) { mutableStateOf(false) }
    LaunchedEffect(trackId) { canSync = entry.canSync(trackId) }
    return if (canSync) ({ entry.open(trackId) }) else null
}
