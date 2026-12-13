package org.muzzzlo.player.feature.tageditor

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.muzzzlo.player.core.model.Album
import org.muzzzlo.player.core.model.Artist
import org.muzzzlo.player.core.model.ArtistDiscography
import org.muzzzlo.player.core.model.ArtistRef
import org.muzzzlo.player.core.model.AudioFormat
import org.muzzzlo.player.core.model.EmbeddedPicture
import org.muzzzlo.player.core.model.FileTags
import org.muzzzlo.player.core.model.LibraryRepository
import org.muzzzlo.player.core.model.Lyrics
import org.muzzzlo.player.core.model.LyricsFileResult
import org.muzzzlo.player.core.model.LyricsFileStore
import org.muzzzlo.player.core.model.LyricsFileType
import org.muzzzlo.player.core.model.LyricsRepository
import org.muzzzlo.player.core.model.LyricsSource
import org.muzzzlo.player.core.model.PlayerController
import org.muzzzlo.player.core.model.PlayerState
import org.muzzzlo.player.core.model.QueueSnapshot
import org.muzzzlo.player.core.model.SyncDraft
import org.muzzzlo.player.core.model.TagEdit
import org.muzzzlo.player.core.model.TagReadResult
import org.muzzzlo.player.core.model.TagWriteResult
import org.muzzzlo.player.core.model.Track
import org.muzzzlo.player.core.model.TrackLyrics
import org.muzzzlo.player.core.model.TrackTagRepository
import org.muzzzlo.player.core.model.TrackTags
import org.muzzzlo.player.core.model.WaveformPeaks
import org.muzzzlo.player.core.model.WaveformRepository
import org.muzzzlo.player.core.tags.WritePermissionRequest

/** The lyrics in these tests are made up for them. */
@OptIn(ExperimentalCoroutinesApi::class)
class LyricsSyncViewModelTest {
    private val track = Track(TRACK_ID, "content://media/7", "Song", listOf("A"), null, null, 180_000, 1)
    private val other = Track(2, "content://media/2", "Other", listOf("B"), null, null, 200_000, 1)
    private val player = FakePlayer()
    private val tagWrites = mutableListOf<TagEdit>()
    private var tagAnswers = ArrayDeque<TagWriteResult>()
    private var fileAnswer: LyricsFileResult = LyricsFileResult.Success
    private val fileWrites = mutableListOf<Pair<LyricsFileType, String>>()
    private val grantedFolders = mutableListOf<String>()
    private var lyrics: TrackLyrics? = TrackLyrics(Lyrics.Plain("One\nTwo"), LyricsSource.TAG)
    private var now = 0L
    private val peaks = WaveformPeaks(floatArrayOf(0.2f, 0.8f))

    @BeforeEach
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterEach
    fun tearDown() = Dispatchers.resetMain()

    private fun build() =
        LyricsSyncViewModel(
            player = player,
            library = FakeLibrary(listOf(track, other)),
            lyrics = LyricsRepository { id -> lyrics.takeIf { id == TRACK_ID } },
            tags = FakeTags(),
            files = FakeFiles(),
            permissions = { WritePermissionRequest.RuntimePermission("write") },
            clock = { now },
            waveforms =
                object : WaveformRepository {
                    override suspend fun peaks(track: Track): WaveformPeaks = peaks

                    override suspend fun forget(track: Track) = Unit
                },
            savedState = SavedStateHandle(mapOf(TRACK_ID_ARG to TRACK_ID)),
        )

    /** The view model inside a store, so leaving the screen can be played out with [ViewModelStore.clear]. */
    private fun buildInStore(store: ViewModelStore): LyricsSyncViewModel =
        ViewModelProvider(
            store,
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T = build() as T
            },
        )[LyricsSyncViewModel::class.java]

    private fun playAt(
        positionMs: Long,
        playing: Boolean = true,
    ) {
        player.state.value = PlayerState(currentTrack = track, isPlaying = playing, positionMs = positionMs)
    }

    @Test
    fun `plain lyrics load as lines without times and the track of the screen is loaded alone`() {
        player.state.value = PlayerState(currentTrack = other, queue = listOf(other), currentIndex = 0)

        val state = build().state.value

        assertEquals(listOf("One", "Two"), state.draft?.lines?.map { it.text })
        assertEquals(listOf(track), player.loadedAlone)
        assertEquals(1, player.saved)
    }

    @Test
    fun `a track already playing is used as it is`() {
        playAt(5_000)

        build()

        assertEquals(emptyList<Track>(), player.loadedAlone)
        assertEquals(0, player.saved)
    }

    @Test
    fun `leaving the screen brings the queue back, only when it was taken over`() {
        player.state.value = PlayerState(currentTrack = other)
        val store = ViewModelStore()
        buildInStore(store)

        store.clear()

        assertSame(player.snapshot, player.restored.single())
    }

    @Test
    fun `leaving the screen of the playing track leaves the queue alone`() {
        playAt(0)
        val store = ViewModelStore()
        buildInStore(store)

        store.clear()

        assertEquals(emptyList<QueueSnapshot>(), player.restored)
    }

    @Test
    fun `a tap marks the selected line at the position run on since the last report`() {
        playAt(10_000)
        val vm = build()

        now = 300
        vm.onTap()

        assertEquals(10_300, vm.state.value.draft?.lines?.first()?.timeMs)
        assertEquals(1, vm.state.value.draft?.selected)
        assertTrue(vm.state.value.changed)
    }

    @Test
    fun `paused, a tap takes the reported position`() {
        playAt(10_000, playing = false)
        val vm = build()

        now = 5_000
        vm.onTap()

        assertEquals(10_000, vm.state.value.draft?.lines?.first()?.timeMs)
    }

    @Test
    fun `undo, selecting and nudging change the draft`() {
        playAt(1_000)
        val vm = build()
        vm.onTap()
        playAt(2_000)
        vm.onTap()

        vm.onSelect(0)
        vm.onNudge(allLines = false, SyncDraft.NUDGE_MS)
        assertEquals(listOf(1_100L, 2_000L), vm.state.value.draft?.lines?.map { it.timeMs })
        vm.onNudge(allLines = true, -SyncDraft.NUDGE_MS)
        assertEquals(listOf(1_000L, 1_900L), vm.state.value.draft?.lines?.map { it.timeMs })
        vm.onUndo()
        vm.onUndo()
        assertEquals(listOf(1_000L, 2_000L), vm.state.value.draft?.lines?.map { it.timeMs })
    }

    @Test
    fun `undoing every mark leaves nothing to save`() {
        playAt(1_000)
        val vm = build()
        vm.onTap()

        vm.onUndo()

        assertFalse(vm.state.value.changed)
    }

    @Test
    fun `save asks first and writes LRC into the tag`() {
        playAt(1_000)
        val vm = build()
        vm.onTap()
        playAt(2_000)
        vm.onTap()

        vm.onSave()
        assertEquals(SyncDialog.ConfirmSave, vm.state.value.dialog)
        vm.onConfirmSave()

        assertEquals("[00:01.00]One\n[00:02.00]Two\n", tagWrites.single().lyrics)
        assertTrue(vm.state.value.done)
    }

    @Test
    fun `save is not offered while a line has no time`() {
        playAt(1_000)
        val vm = build()
        vm.onTap()

        vm.onSave()

        assertFalse(vm.state.value.canSave)
        assertNull(vm.state.value.dialog)
    }

    @Test
    fun `a tag write that needs permission asks for it and writes after a yes`() {
        tagAnswers += listOf(TagWriteResult.NeedsPermission, TagWriteResult.Success)
        val vm = markedViewModel()

        vm.onConfirmSave()
        assertEquals(WritePermissionRequest.RuntimePermission("write"), vm.state.value.permissionRequest)
        vm.onPermissionResult(granted = true)

        assertEquals(2, tagWrites.size)
        assertTrue(vm.state.value.done)
    }

    @Test
    fun `a failed tag write shows why and keeps the marks`() {
        tagAnswers += listOf(TagWriteResult.WriteFailed)
        val vm = markedViewModel()

        vm.onConfirmSave()

        assertEquals(SyncDialog.Failed(TagWriteResult.WriteFailed), vm.state.value.dialog)
        assertTrue(vm.state.value.changed)
        assertFalse(vm.state.value.done)
    }

    @Test
    fun `lyrics of a file go to the file, a missing write right asks for the folder and retries`() {
        lyrics = TrackLyrics(Lyrics.Plain("One\nTwo"), LyricsSource.FILE, LyricsFileType.LRC)
        fileAnswer = LyricsFileResult.NeedsFolderAccess
        val vm = markedViewModel()

        vm.onConfirmSave()
        assertEquals(SyncDialog.NeedsFolder, vm.state.value.dialog)
        fileAnswer = LyricsFileResult.Success
        vm.onFolderChosen("content://tree/primary%3AMusic")

        assertEquals(listOf("content://tree/primary%3AMusic"), grantedFolders)
        assertEquals(2, fileWrites.size)
        assertEquals(emptyList<TagEdit>(), tagWrites)
        assertTrue(vm.state.value.done)
    }

    @Test
    fun `back without changes closes, with changes asks`() {
        playAt(1_000)
        val clean = build()
        clean.onBack()
        assertTrue(clean.state.value.done)

        val dirty = build()
        dirty.onTap()
        dirty.onBack()
        assertEquals(SyncDialog.Discard, dirty.state.value.dialog)
        dirty.onDiscard()
        assertTrue(dirty.state.value.done)
    }

    @Test
    fun `a track without lyrics shows a note`() {
        lyrics = null

        val state = build().state.value

        assertTrue(state.noLyrics)
        assertNull(state.draft)
    }

    @Test
    fun `forward moves by three seconds and stops at the end, and the waveform comes with the track`() {
        val vm = build()
        assertEquals(peaks, vm.state.value.peaks)
        player.state.value = PlayerState(currentTrack = track, positionMs = 10_000, durationMs = 12_000)
        vm.onSkip(forward = true)
        assertEquals(listOf(12_000L), player.seeks)
    }

    @Test
    fun `the controls work only while the player plays the track of the screen`() {
        player.state.value = PlayerState(currentTrack = other, positionMs = 50_000)
        val vm = build()

        vm.onSkip(forward = false)
        assertEquals(emptyList<Long>(), player.seeks)
        playAt(10_000)
        vm.onSkip(forward = false)
        assertEquals(listOf(7_000L), player.seeks)
    }

    private fun markedViewModel(): LyricsSyncViewModel {
        playAt(1_000)
        val vm = build()
        vm.onTap()
        playAt(2_000)
        vm.onTap()
        return vm
    }

    private inner class FakeTags : TrackTagRepository {
        override suspend fun readTags(trackId: Long): TagReadResult =
            TagReadResult.Success(FileTags(AudioFormat.MP3, 4, TrackTags(title = "Song", lyrics = "One\nTwo"), null))

        override suspend fun readCover(trackId: Long): EmbeddedPicture? = null

        override suspend fun writeTags(
            trackId: Long,
            edit: TagEdit,
        ): TagWriteResult {
            tagWrites += edit
            return tagAnswers.removeFirstOrNull() ?: TagWriteResult.Success
        }
    }

    private inner class FakeFiles : LyricsFileStore {
        override suspend fun replace(
            trackId: Long,
            type: LyricsFileType,
            text: String,
        ): LyricsFileResult {
            fileWrites += type to text
            return fileAnswer
        }

        override suspend fun grantFolder(treeUri: String) {
            grantedFolders += treeUri
        }
    }

    private class FakePlayer : PlayerController {
        override val state = MutableStateFlow(PlayerState())
        val loadedAlone = mutableListOf<Track>()
        val restored = mutableListOf<QueueSnapshot>()
        val seeks = mutableListOf<Long>()
        val snapshot = object : QueueSnapshot {}
        var saved = 0

        override fun saveQueue(): QueueSnapshot {
            saved++
            return snapshot
        }

        override fun loadAlone(track: Track) {
            loadedAlone += track
        }

        override fun restoreQueue(snapshot: QueueSnapshot) {
            restored += snapshot
        }

        override fun connect() = Unit

        override fun play(
            tracks: List<Track>,
            startIndex: Int,
            playlistId: Long?,
            generatedKind: String?,
        ) = Unit

        override fun togglePlayPause() = Unit

        override fun next() = Unit

        override fun previous() = Unit

        override fun seekTo(positionMs: Long) {
            seeks += positionMs
        }

        override fun playNext(track: Track) = Unit

        override fun addToQueue(track: Track) = Unit

        override fun skipTo(index: Int) = Unit

        override fun moveQueueItem(
            from: Int,
            to: Int,
        ) = Unit

        override fun removeQueueItem(index: Int) = Unit

        override fun toggleShuffle() = Unit

        override fun cycleRepeatMode() = Unit
    }

    private class FakeLibrary(private val tracks: List<Track>) : LibraryRepository {
        override fun observeTracks(): Flow<List<Track>> = emptyFlow()

        override fun observeAlbums(): Flow<List<Album>> = emptyFlow()

        override fun observeAlbumTracks(albumId: Long): Flow<List<Track>> = emptyFlow()

        override fun observeArtists(): Flow<List<Artist>> = emptyFlow()

        override fun observeArtistTracks(artistId: Long): Flow<List<Track>> = emptyFlow()

        override fun observeArtistAlbums(artistId: Long): Flow<ArtistDiscography> = emptyFlow()

        override suspend fun artistId(name: String): Long? = null

        override suspend fun artistsOfTrack(trackId: Long): List<ArtistRef> = emptyList()

        override suspend fun setArtistPhoto(
            artistId: Long,
            sourceUri: String,
        ) = Unit

        override suspend fun removeArtistPhoto(artistId: Long) = Unit

        override suspend fun tracksByIds(ids: List<Long>): List<Track> = tracks.filter { it.id in ids }

        override suspend fun scan() = Unit
    }

    private companion object {
        const val TRACK_ID = 7L
    }
}
