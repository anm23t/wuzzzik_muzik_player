package org.muzzzlo.player.feature.tageditor

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.muzzzlo.player.core.model.LibraryRepository
import org.muzzzlo.player.core.model.Lyrics
import org.muzzzlo.player.core.model.LyricsFileStore
import org.muzzzlo.player.core.model.LyricsRepository
import org.muzzzlo.player.core.model.LyricsSaveResult
import org.muzzzlo.player.core.model.LyricsSaver
import org.muzzzlo.player.core.model.LyricsTarget
import org.muzzzlo.player.core.model.PlayerController
import org.muzzzlo.player.core.model.PlayerState
import org.muzzzlo.player.core.model.PositionClock
import org.muzzzlo.player.core.model.QueueSnapshot
import org.muzzzlo.player.core.model.SyncDraft
import org.muzzzlo.player.core.model.TagWriteResult
import org.muzzzlo.player.core.model.Track
import org.muzzzlo.player.core.model.TrackTagRepository
import org.muzzzlo.player.core.model.WaveformPeaks
import org.muzzzlo.player.core.model.WaveformRepository
import org.muzzzlo.player.core.tags.WritePermissionRequest
import java.util.Locale
import javax.inject.Inject

/** A monotonic clock in milliseconds; replaced by a fake in tests. */
fun interface SyncClock {
    fun nowMs(): Long
}

/** Dialog over the sync screen. */
sealed interface SyncDialog {
    /** Confirmation before the lyrics are written, naming where. */
    data object ConfirmSave : SyncDialog

    /** Leaving with marks that are not saved. */
    data object Discard : SyncDialog

    /** The lyrics file needs the "Lyrics files" folder opened again with the right to write. */
    data object NeedsFolder : SyncDialog

    /** The user did not let the app change the audio file. */
    data object PermissionDenied : SyncDialog

    /** Nothing was saved; [tagResult] says why a tag write failed, null for a lyrics file. */
    data class Failed(val tagResult: TagWriteResult?) : SyncDialog
}

/**
 * State of the sync screen.
 *
 * @property draft the lines with their times; null while loading or when the track has no lyrics.
 * @property target where Save writes; null until loaded.
 * @property noLyrics the track has no lyrics (any more): the screen shows a note.
 * @property playback position and play state of the player, for the time shown and the preview.
 * @property playingThisTrack the player plays the track of the screen; the controls work only then.
 * @property changed the draft differs from the lyrics read.
 * @property permissionRequest the screen shows this request to let the app change the audio file.
 */
data class LyricsSyncState(
    val title: String = "",
    val artists: String = "",
    val draft: SyncDraft? = null,
    val target: LyricsTarget? = null,
    val noLyrics: Boolean = false,
    val playback: PlayerState = PlayerState(),
    val playingThisTrack: Boolean = false,
    val preview: Boolean = false,
    val changed: Boolean = false,
    val saving: Boolean = false,
    val dialog: SyncDialog? = null,
    val permissionRequest: WritePermissionRequest? = null,
    val done: Boolean = false,
    /** The waveform of the track, to find a moment by eye (task 2.9.9); null while decoding or for a failed file. */
    val peaks: WaveformPeaks? = null,
) {
    val isLoading: Boolean get() = draft == null && !noLyrics

    val canSave: Boolean get() = draft?.canSave == true && changed && !saving
}

/**
 * Manual sync of the lyrics of one track (task 2.7.7, rules [SyncDraft], writing [LyricsSaver]).
 *
 * The screen plays its own track (assistant's decision): when the player plays another one, the queue is kept
 * ([PlayerController.saveQueue]) and replaced by this track, paused at its start; leaving the screen brings the queue
 * back where it was. When the player already plays this track, it is used as it is and nothing is brought back.
 *
 * A tap marks the selected line at the position of the player now, which runs on between the player's reports
 * ([PositionClock]) so the mark is not up to half a second late.
 */
@HiltViewModel
class LyricsSyncViewModel
    @Inject
    constructor(
        private val player: PlayerController,
        private val library: LibraryRepository,
        private val lyrics: LyricsRepository,
        tags: TrackTagRepository,
        files: LyricsFileStore,
        private val permissions: WritePermissions,
        private val clock: SyncClock,
        private val waveforms: WaveformRepository,
        savedState: SavedStateHandle,
    ) : ViewModel() {
        private val trackId: Long = checkNotNull(savedState[TRACK_ID_ARG])
        private val saver = LyricsSaver(tags, files)
        private val fileStore = files
        private val mutableState = MutableStateFlow(LyricsSyncState())
        val state: StateFlow<LyricsSyncState> = mutableState.asStateFlow()

        private var track: Track? = null
        private var source: Lyrics? = null
        private var original: SyncDraft? = null
        private var keptQueue: QueueSnapshot? = null
        private var tookOverQueue = false
        private var reportedAtMs = 0L
        private var permissionGranted = false

        init {
            viewModelScope.launch { load() }
            viewModelScope.launch {
                player.state.collect { playback ->
                    reportedAtMs = clock.nowMs()
                    mutableState.update {
                        it.copy(playback = playback, playingThisTrack = playback.currentTrack?.id == trackId)
                    }
                }
            }
        }

        private suspend fun load() {
            val found = library.tracksByIds(listOf(trackId)).firstOrNull()
            val read = lyrics.lyricsOf(trackId)
            if (found == null || read == null) {
                mutableState.update { it.copy(noLyrics = true) }
                return
            }
            track = found
            source = read.lyrics
            val draft = SyncDraft.of(read.lyrics)
            original = draft
            mutableState.update {
                it.copy(
                    title = found.title,
                    artists = found.artists.joinToString(", "),
                    draft = draft,
                    target = LyricsTarget.of(read),
                )
            }
            takeOverPlayer(found)
            val peaks = waveforms.peaks(found)
            mutableState.update { it.copy(peaks = peaks) }
        }

        private fun takeOverPlayer(found: Track) {
            if (player.state.value.currentTrack?.id == found.id) return
            keptQueue = player.saveQueue()
            tookOverQueue = true
            player.loadAlone(found)
        }

        /** The position of the player now, run on from its last report. */
        private fun positionNow(): Long {
            val playback = mutableState.value.playback
            return PositionClock.positionAt(
                playback.positionMs,
                reportedAtMs,
                clock.nowMs(),
                playback.isPlaying,
                playback.speed,
                playback.durationMs,
            )
        }

        /** The big button: the selected line starts now, the next line is selected. */
        fun onTap() = changeDraft { it.mark(positionNow()) }

        fun onSelect(index: Int) = changeDraft { it.select(index) }

        /** Moves the selected line, or with [allLines] the whole text, by [deltaMs] (±[SyncDraft.NUDGE_MS]). */
        fun onNudge(
            allLines: Boolean,
            deltaMs: Long,
        ) = changeDraft { if (allLines) it.shiftAll(deltaMs) else it.shiftSelected(deltaMs) }

        fun onUndo() = changeDraft(SyncDraft::undo)

        fun onPlayPause() {
            if (mutableState.value.playingThisTrack) player.togglePlayPause()
        }

        /** Back or [forward] by [REWIND_MS], within the track (forward: task 2.9.9). */
        fun onSkip(forward: Boolean) {
            val state = mutableState.value
            if (!state.playingThisTrack) return
            val end = state.playback.durationMs.takeIf { it > 0 } ?: Long.MAX_VALUE
            val target = positionNow() + if (forward) REWIND_MS else -REWIND_MS
            player.seekTo(target.coerceIn(0, end))
        }

        /** A tap on a line in the preview plays from it. */
        fun onSeek(positionMs: Long) {
            if (mutableState.value.playingThisTrack) player.seekTo(positionMs)
        }

        fun onTogglePreview() = mutableState.update { it.copy(preview = !it.preview) }

        /** Save asks first, like the tag editor. */
        fun onSave() {
            if (mutableState.value.canSave) showDialog(SyncDialog.ConfirmSave)
        }

        fun onConfirmSave() {
            dismissDialog()
            save()
        }

        /** Back with unsaved marks asks first. */
        fun onBack() {
            val current = mutableState.value
            when {
                current.saving -> Unit
                current.changed -> showDialog(SyncDialog.Discard)
                else -> mutableState.update { it.copy(done = true) }
            }
        }

        fun onDiscard() = mutableState.update { it.copy(dialog = null, done = true) }

        fun onDismissDialog() = dismissDialog()

        /** The answer to [LyricsSyncState.permissionRequest]. */
        fun onPermissionResult(granted: Boolean) {
            mutableState.update { it.copy(permissionRequest = null) }
            if (granted) {
                permissionGranted = true
                save()
            } else {
                showDialog(SyncDialog.PermissionDenied)
            }
        }

        /** The user opened the "Lyrics files" folder again ([treeUri]); the save is tried once more. */
        fun onFolderChosen(treeUri: String) {
            dismissDialog()
            viewModelScope.launch {
                fileStore.grantFolder(treeUri)
                save()
            }
        }

        private fun save() {
            val current = mutableState.value
            val draft = current.draft ?: return
            val target = current.target ?: return
            if (current.saving || !draft.canSave) return
            mutableState.update { it.copy(saving = true) }
            viewModelScope.launch {
                val result = saver.save(trackId, draft.toLyrics(source), target)
                mutableState.update { it.copy(saving = false) }
                when (result) {
                    LyricsSaveResult.Saved -> mutableState.update { it.copy(changed = false, done = true) }
                    LyricsSaveResult.NeedsPermission ->
                        if (permissionGranted) showDialog(SyncDialog.PermissionDenied) else askPermission()
                    LyricsSaveResult.NeedsFolderAccess -> showDialog(SyncDialog.NeedsFolder)
                    is LyricsSaveResult.Failed -> showDialog(SyncDialog.Failed(result.tagResult))
                }
            }
        }

        private suspend fun askPermission() {
            when (val request = track?.uri?.let { permissions.requestFor(listOf(it)) }) {
                null -> showDialog(SyncDialog.PermissionDenied)
                // The system has nothing to ask: try once more, a second refusal is reported.
                WritePermissionRequest.NotNeeded -> onPermissionResult(granted = true)
                else -> mutableState.update { it.copy(permissionRequest = request) }
            }
        }

        private fun changeDraft(rule: (SyncDraft) -> SyncDraft) {
            mutableState.update { current ->
                val draft = current.draft ?: return@update current
                val next = rule(draft)
                current.copy(draft = next, changed = next.lines != original?.lines)
            }
        }

        private fun showDialog(dialog: SyncDialog) = mutableState.update { it.copy(dialog = dialog) }

        private fun dismissDialog() = mutableState.update { it.copy(dialog = null) }

        /** Leaving the screen gives the queue back as it was before the screen took it over. */
        override fun onCleared() {
            if (tookOverQueue) keptQueue?.let(player::restoreQueue)
        }

        companion object {
            /** How far the rewind button goes back. */
            const val REWIND_MS = 3_000L
        }
    }

/** `mm:ss.xx`, as the times of LRC. */
internal fun syncTime(ms: Long): String {
    val centiseconds = ms.coerceAtLeast(0) / MS_PER_CENTISECOND
    return String.format(
        Locale.ROOT,
        "%02d:%02d.%02d",
        centiseconds / CENTISECONDS_PER_MINUTE,
        centiseconds / CENTISECONDS_PER_SECOND % SECONDS_PER_MINUTE,
        centiseconds % CENTISECONDS_PER_SECOND,
    )
}

private const val MS_PER_CENTISECOND = 10L
private const val CENTISECONDS_PER_SECOND = 100L
private const val SECONDS_PER_MINUTE = 60L
private const val CENTISECONDS_PER_MINUTE = CENTISECONDS_PER_SECOND * SECONDS_PER_MINUTE
