package org.muzzzlo.player.feature.tageditor

import androidx.lifecycle.SavedStateHandle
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
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.MethodSource
import org.muzzzlo.player.core.model.Album
import org.muzzzlo.player.core.model.AppLanguage
import org.muzzzlo.player.core.model.AppSettings
import org.muzzzlo.player.core.model.Artist
import org.muzzzlo.player.core.model.ArtistDiscography
import org.muzzzlo.player.core.model.ArtistRef
import org.muzzzlo.player.core.model.AudioFormat
import org.muzzzlo.player.core.model.CoverEdit
import org.muzzzlo.player.core.model.CrossfadeSettings
import org.muzzzlo.player.core.model.EmbeddedPicture
import org.muzzzlo.player.core.model.EqualizerSettings
import org.muzzzlo.player.core.model.FileTags
import org.muzzzlo.player.core.model.FontPair
import org.muzzzlo.player.core.model.FoundLyrics
import org.muzzzlo.player.core.model.InterfaceTheme
import org.muzzzlo.player.core.model.LibraryRepository
import org.muzzzlo.player.core.model.LyricsQuery
import org.muzzzlo.player.core.model.MbRecording
import org.muzzzlo.player.core.model.MbReleaseRef
import org.muzzzlo.player.core.model.MusicBrainzSource
import org.muzzzlo.player.core.model.OnlineLookup
import org.muzzzlo.player.core.model.OnlineLyricsSource
import org.muzzzlo.player.core.model.OnlineSource
import org.muzzzlo.player.core.model.OnlineSourceSwitches
import org.muzzzlo.player.core.model.PlaybackBehaviorSettings
import org.muzzzlo.player.core.model.ReplayGainSettings
import org.muzzzlo.player.core.model.SettingsRepository
import org.muzzzlo.player.core.model.SortedList
import org.muzzzlo.player.core.model.SoundSettings
import org.muzzzlo.player.core.model.StatsSettings
import org.muzzzlo.player.core.model.StoredSort
import org.muzzzlo.player.core.model.TagEdit
import org.muzzzlo.player.core.model.TagReadResult
import org.muzzzlo.player.core.model.TagWriteResult
import org.muzzzlo.player.core.model.Track
import org.muzzzlo.player.core.model.TrackTagRepository
import org.muzzzlo.player.core.model.TrackTags
import org.muzzzlo.player.core.tags.WritePermissionRequest

@OptIn(ExperimentalCoroutinesApi::class)
class TagEditorViewModelTest {
    private val track = Track(TRACK_ID, "content://media/7", "Song", listOf("A"), null, null, 1_000, 1)
    private val cover = EmbeddedPicture(byteArrayOf(1, 2), "image/jpeg", EmbeddedPicture.TYPE_FRONT_COVER)
    private val picked = EmbeddedPicture(byteArrayOf(3), "image/png", EmbeddedPicture.TYPE_FRONT_COVER)
    private val tags = TrackTags(title = "Song", artists = listOf("A"), hasCover = true)

    private val repository = FakeTrackTags(TagReadResult.Success(FileTags(AudioFormat.MP3, 4, tags, null)), cover)
    private val pictures = PictureReader { uri -> if (uri == PICKED_URI) picked else null }
    private var permissionRequest: WritePermissionRequest = WritePermissionRequest.RuntimePermission(PERMISSION)
    private val permissionUris = mutableListOf<String>()
    private val settings = FakeSettings()
    private val switches = FakeSwitches()
    private val musicBrainz = FakeMusicBrainz()
    private val lyricsQueries = mutableListOf<LyricsQuery>()
    private var lyricsFound: OnlineLookup<FoundLyrics> = OnlineLookup.NotFound
    private val pictureBytes = PictureBytes { bytes -> if (bytes.contentEquals(COVER_BYTES)) picked else null }

    @BeforeEach
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterEach
    fun tearDown() = Dispatchers.resetMain()

    private fun viewModel() =
        TagEditorViewModel(
            tags = repository,
            library = FakeLibrary(track),
            pictures = pictures,
            permissions = { uris ->
                permissionUris += uris
                permissionRequest
            },
            settings = settings,
            musicBrainzSource = musicBrainz,
            lyricsSource =
                OnlineLyricsSource { query ->
                    lyricsQueries += query
                    lyricsFound
                },
            pictureBytes = pictureBytes,
            onlineSources = switches,
            savedState = SavedStateHandle(mapOf(TRACK_ID_ARG to TRACK_ID)),
        )

    private fun TagEditorViewModel.retitle(title: String) = onDraftChange(state.value.draft!!.copy(title = title))

    @Test
    fun `with lrclib off the lyrics search asks first and sends nothing`() {
        val viewModel = viewModel()
        viewModel.onFindLyrics()

        assertEquals(OnlineSource.LRCLIB, viewModel.state.value.consent)
        viewModel.onConsent(false)
        assertNull(viewModel.state.value.consent)
        assertEquals(emptyList<LyricsQuery>(), lyricsQueries)
        assertNull(viewModel.state.value.lyricsSearch)
    }

    @Test
    fun `found lyrics are shown and fill the field only on use`() {
        lyricsFound = OnlineLookup.Found(FoundLyrics.Text("[00:01.00] words", synced = true))
        val viewModel = viewModel()
        viewModel.onFindLyrics()
        viewModel.onConsent(true)

        assertEquals(listOf(LyricsQuery("A", "Song", "", 1_000)), lyricsQueries)
        assertEquals(LyricsSearch.Found("[00:01.00] words", synced = true), viewModel.state.value.lyricsSearch)
        assertEquals("", viewModel.state.value.draft?.lyrics)

        viewModel.onUseLyrics()

        assertEquals("[00:01.00] words", viewModel.state.value.draft?.lyrics)
        assertNull(viewModel.state.value.lyricsSearch)
        assertTrue(viewModel.state.value.canSave)
        assertEquals(emptyList<TagEdit>(), repository.writes)
    }

    @Test
    fun `no lyrics, no words and a failure are told apart`() {
        switches.enabled.value = setOf(OnlineSource.LRCLIB)
        val viewModel = viewModel()

        val answers =
            listOf(
                OnlineLookup.NotFound to LyricsSearch.NothingFound,
                OnlineLookup.Found(FoundLyrics.Instrumental) to LyricsSearch.Instrumental,
                OnlineLookup.Failed to LyricsSearch.Failed,
            )
        answers.forEach { (answer, shown) ->
            lyricsFound = answer
            viewModel.onFindLyrics()
            assertEquals(shown, viewModel.state.value.lyricsSearch)
        }
        viewModel.onDismissLyrics()
        assertNull(viewModel.state.value.lyricsSearch)
    }

    @Test
    fun `the editor shows the tags and the cover of the file`() {
        val state = viewModel().state.value

        assertEquals("Song", state.trackTitle)
        assertEquals(TagDraft.from(tags), state.draft)
        assertEquals(cover, state.cover)
        assertFalse(state.canSave)
    }

    @Test
    fun `a file that cannot be read shows why`() {
        repository.read = TagReadResult.Quarantined
        val state = viewModel().state.value

        assertEquals(LoadError.Quarantined, state.loadError)
        assertFalse(state.isLoading)
    }

    @Test
    fun `nothing is written before the user confirms`() {
        val viewModel = viewModel()
        viewModel.retitle("New")

        viewModel.onSave()

        assertEquals(EditorDialog.ConfirmWrite, viewModel.state.value.dialog)
        assertEquals(listOf(TagChange(TagField.Title, "Song", "New")), viewModel.state.value.changes)
        assertEquals(emptyList<TagEdit>(), repository.writes)

        viewModel.onDismissDialog()
        assertEquals(emptyList<TagEdit>(), repository.writes)
    }

    @Test
    fun `with the confirmation switched off save writes at once`() {
        settings.state.value = AppSettings(confirmBeforeWrite = false)
        val viewModel = viewModel()
        viewModel.retitle("New")

        viewModel.onSave()

        assertEquals(listOf(TagEdit.from(tags).copy(title = "New")), repository.writes)
        assertNull(viewModel.state.value.dialog)
        assertTrue(viewModel.state.value.done)
    }

    @Test
    fun `a confirmed write goes into the file and closes the editor`() {
        val viewModel = viewModel()
        viewModel.retitle("New")

        viewModel.onSave()
        viewModel.onConfirmWrite()

        assertEquals(listOf(TagEdit.from(tags).copy(title = "New")), repository.writes)
        assertTrue(viewModel.state.value.done)
    }

    @Test
    fun `save is not offered without changes or with an invalid field`() {
        val viewModel = viewModel()
        viewModel.onSave()
        assertNull(viewModel.state.value.dialog)

        viewModel.onDraftChange(viewModel.state.value.draft!!.copy(title = "New", year = "20x1"))
        viewModel.onSave()

        assertFalse(viewModel.state.value.canSave)
        assertNull(viewModel.state.value.dialog)
    }

    @Test
    fun `a missing permission is asked for and the write is retried after allow`() {
        repository.results += TagWriteResult.NeedsPermission
        val viewModel = viewModel()
        viewModel.retitle("New")
        viewModel.onSave()
        viewModel.onConfirmWrite()

        assertEquals(WritePermissionRequest.RuntimePermission(PERMISSION), viewModel.state.value.permissionRequest)
        assertEquals(listOf(track.uri), permissionUris)

        viewModel.onPermissionResult(granted = true)

        assertNull(viewModel.state.value.permissionRequest)
        assertEquals(2, repository.writes.size)
        assertTrue(viewModel.state.value.done)
    }

    @Test
    fun `a refused permission is reported and nothing is retried`() {
        repository.results += TagWriteResult.NeedsPermission
        val viewModel = viewModel()
        viewModel.retitle("New")
        viewModel.onSave()
        viewModel.onConfirmWrite()

        viewModel.onPermissionResult(granted = false)

        assertEquals(EditorDialog.Problem(WriteProblem.PermissionDenied), viewModel.state.value.dialog)
        assertEquals(1, repository.writes.size)
    }

    @Test
    fun `a second refusal after allow is reported instead of asking again`() {
        repository.results += listOf(TagWriteResult.NeedsPermission, TagWriteResult.NeedsPermission)
        val viewModel = viewModel()
        viewModel.retitle("New")
        viewModel.onSave()
        viewModel.onConfirmWrite()

        viewModel.onPermissionResult(granted = true)

        assertEquals(EditorDialog.Problem(WriteProblem.PermissionDenied), viewModel.state.value.dialog)
        assertNull(viewModel.state.value.permissionRequest)
        assertEquals(listOf(track.uri), permissionUris)
    }

    @ParameterizedTest
    @MethodSource("failures")
    fun `a failed write is shown and the draft is kept`(failure: TagWriteResult) {
        repository.results += failure
        val viewModel = viewModel()
        viewModel.retitle("New")
        viewModel.onSave()
        viewModel.onConfirmWrite()

        val state = viewModel.state.value
        assertEquals(EditorDialog.Problem(WriteProblem.Failed(failure)), state.dialog)
        assertEquals("New", state.draft?.title)
        assertFalse(state.writing)
        assertFalse(state.done)
    }

    @Test
    fun `a picked image becomes the new cover`() {
        val viewModel = viewModel()
        viewModel.onCoverClicked()
        assertEquals(EditorDialog.CoverMenu, viewModel.state.value.dialog)

        viewModel.onCoverPicked(PICKED_URI)

        val state = viewModel.state.value
        assertNull(state.dialog)
        assertEquals(picked, state.cover)
        assertEquals(CoverEdit.Replace(picked), state.draft?.cover)
        assertEquals(listOf(TagChange(TagField.Cover, "", "")), state.changes)
    }

    @Test
    fun `an image that cannot be read keeps the cover`() {
        val viewModel = viewModel()
        viewModel.onCoverPicked("content://broken")

        assertEquals(EditorDialog.Problem(WriteProblem.CoverUnreadable), viewModel.state.value.dialog)
        assertEquals(cover, viewModel.state.value.cover)
    }

    @Test
    fun `a removed cover leaves the card empty`() {
        val viewModel = viewModel()
        viewModel.onCoverRemoved()

        assertNull(viewModel.state.value.cover)
        assertEquals(CoverEdit.Remove, viewModel.state.value.draft?.cover)
    }

    @Test
    fun `back without changes closes and back with changes asks first`() {
        val untouched = viewModel()
        untouched.onBack()
        assertTrue(untouched.state.value.done)

        val edited = viewModel()
        edited.retitle("New")
        edited.onBack()
        assertEquals(EditorDialog.Discard, edited.state.value.dialog)
        assertFalse(edited.state.value.done)

        edited.onDiscard()
        assertTrue(edited.state.value.done)
        assertEquals(emptyList<TagEdit>(), repository.writes)
    }

    @Test
    fun `back with a field that is not a number yet asks first`() {
        val viewModel = viewModel()
        viewModel.onDraftChange(viewModel.state.value.draft!!.copy(year = "2o24"))

        viewModel.onBack()

        assertEquals(EditorDialog.Discard, viewModel.state.value.dialog)
    }

    private fun recording(
        title: String = "Found",
        lengthMs: Long? = 1_000,
        releaseId: String? = "rel",
    ) = MbRecording(
        id = "rec-$title",
        title = title,
        artists = listOf("Ada", "Tyler, The Tester"),
        lengthMs = lengthMs,
        score = 100,
        genres = listOf("Hip Hop"),
        releases =
            listOfNotNull(
                releaseId?.let { MbReleaseRef(it, "Album", listOf("Ada"), 2020, 3, 12, 1, 2) },
            ),
        firstReleaseYear = 2019,
    )

    private fun searchedViewModel(): TagEditorViewModel {
        switches.enabled.value = setOf(OnlineSource.MUSICBRAINZ)
        return viewModel().also { it.musicBrainz.find() }
    }

    @Test
    fun `with MusicBrainz off the search asks first and sends nothing`() {
        val viewModel = viewModel()
        viewModel.musicBrainz.find()

        assertEquals(OnlineSource.MUSICBRAINZ, viewModel.state.value.consent)
        assertEquals(emptyList<Pair<String, String>>(), musicBrainz.searches)

        viewModel.musicBrainz.onConsent(false)
        assertNull(viewModel.state.value.consent)
        assertEquals(emptyList<Pair<String, String>>(), musicBrainz.searches)
        assertEquals(emptySet<OnlineSource>(), switches.enabled.value)
    }

    @Test
    fun `turning MusicBrainz on in the window searches at once`() {
        musicBrainz.found = OnlineLookup.Found(listOf(recording()))
        val viewModel = viewModel()
        viewModel.musicBrainz.find()
        viewModel.musicBrainz.onConsent(true)

        assertEquals(listOf("A" to "Song"), musicBrainz.searches)
        assertTrue(viewModel.state.value.musicBrainz is MbSearch.Results)
    }

    @Test
    fun `candidates of the track length come first`() {
        musicBrainz.found = OnlineLookup.Found(listOf(recording("Far", 90_000), recording("Near", 2_000)))
        val results = searchedViewModel().state.value.musicBrainz as MbSearch.Results

        assertEquals(listOf("Near", "Far"), results.candidates.map { it.recording.title })
    }

    @Test
    fun `nothing found and a failure are told apart`() {
        musicBrainz.found = OnlineLookup.NotFound
        assertEquals(MbSearch.NothingFound, searchedViewModel().state.value.musicBrainz)

        musicBrainz.found = OnlineLookup.Failed
        assertEquals(MbSearch.Failed, searchedViewModel().state.value.musicBrainz)
    }

    @Test
    fun `a chosen candidate fills the fields as an unsaved change`() {
        musicBrainz.found = OnlineLookup.Found(listOf(recording()))
        val viewModel = searchedViewModel()
        val candidate = (viewModel.state.value.musicBrainz as MbSearch.Results).candidates.single()

        viewModel.musicBrainz.choose(candidate)

        val draft = checkNotNull(viewModel.state.value.draft)
        assertEquals("Found", draft.title)
        assertEquals(listOf("Ada", "Tyler, The Tester"), draft.artists)
        assertEquals("Album", draft.album)
        assertEquals(listOf("Hip Hop"), draft.genres)
        assertNull(viewModel.state.value.musicBrainz)
        assertTrue(viewModel.state.value.canUndoMusicBrainz)
        assertEquals(emptyList<TagEdit>(), repository.writes)
    }

    @Test
    fun `undo brings back the draft from before MusicBrainz`() {
        musicBrainz.found = OnlineLookup.Found(listOf(recording()))
        val viewModel = searchedViewModel()
        val before = viewModel.state.value.draft
        viewModel.musicBrainz.choose((viewModel.state.value.musicBrainz as MbSearch.Results).candidates.single())

        viewModel.musicBrainz.undo()

        assertEquals(before, viewModel.state.value.draft)
        assertEquals(emptyList<TagChange>(), viewModel.state.value.changes)
        assertFalse(viewModel.state.value.canUndoMusicBrainz)
    }

    @Test
    fun `with the cover switch the release cover is shown and taken`() {
        musicBrainz.found = OnlineLookup.Found(listOf(recording()))
        musicBrainz.cover = OnlineLookup.Found(COVER_BYTES)
        val viewModel = searchedViewModel()
        viewModel.musicBrainz.onCoverWanted(true)
        viewModel.musicBrainz.choose((viewModel.state.value.musicBrainz as MbSearch.Results).candidates.single())

        assertEquals(listOf("rel"), musicBrainz.coverRequests)
        assertEquals(MbSearch.CoverPreview(picked), viewModel.state.value.musicBrainz)

        viewModel.musicBrainz.acceptCover()
        assertEquals(picked, viewModel.state.value.cover)
        assertEquals(CoverEdit.Replace(picked), viewModel.state.value.draft?.cover)
    }

    @Test
    fun `a release without a cover says so and keeps the filled fields`() {
        musicBrainz.found = OnlineLookup.Found(listOf(recording()))
        musicBrainz.cover = OnlineLookup.NotFound
        val viewModel = searchedViewModel()
        viewModel.musicBrainz.onCoverWanted(true)
        viewModel.musicBrainz.choose((viewModel.state.value.musicBrainz as MbSearch.Results).candidates.single())

        assertEquals(MbSearch.CoverMissing, viewModel.state.value.musicBrainz)
        assertEquals("Found", viewModel.state.value.draft?.title)
        assertEquals(cover, viewModel.state.value.cover)
    }

    @Test
    fun `without the cover switch no picture is asked for`() {
        musicBrainz.found = OnlineLookup.Found(listOf(recording()))
        val viewModel = searchedViewModel()
        viewModel.musicBrainz.choose((viewModel.state.value.musicBrainz as MbSearch.Results).candidates.single())

        assertEquals(emptyList<String>(), musicBrainz.coverRequests)
    }

    private class FakeSwitches : OnlineSourceSwitches {
        override val enabled = MutableStateFlow<Set<OnlineSource>>(emptySet())

        override suspend fun setEnabled(
            source: OnlineSource,
            enabled: Boolean,
        ) {
            this.enabled.value = if (enabled) this.enabled.value + source else this.enabled.value - source
        }
    }

    private class FakeMusicBrainz : MusicBrainzSource {
        var found: OnlineLookup<List<MbRecording>> = OnlineLookup.NotFound
        var cover: OnlineLookup<ByteArray> = OnlineLookup.NotFound
        val searches = mutableListOf<Pair<String, String>>()
        val coverRequests = mutableListOf<String>()

        override suspend fun searchRecordings(
            artist: String,
            title: String,
        ): OnlineLookup<List<MbRecording>> {
            searches += artist to title
            return found
        }

        override suspend fun frontCover(releaseId: String): OnlineLookup<ByteArray> {
            coverRequests += releaseId
            return cover
        }
    }

    private class FakeTrackTags(
        var read: TagReadResult,
        val cover: EmbeddedPicture?,
    ) : TrackTagRepository {
        val writes = mutableListOf<TagEdit>()

        /** Results of the next writes in order; [TagWriteResult.Success] once they run out. */
        val results = ArrayDeque<TagWriteResult>()

        override suspend fun readTags(trackId: Long) = read

        override suspend fun readCover(trackId: Long) = cover

        override suspend fun writeTags(
            trackId: Long,
            edit: TagEdit,
        ): TagWriteResult {
            writes += edit
            return results.removeFirstOrNull() ?: TagWriteResult.Success
        }

        operator fun ArrayDeque<TagWriteResult>.plusAssign(items: List<TagWriteResult>) {
            addAll(items)
        }
    }

    private class FakeLibrary(private val track: Track) : LibraryRepository {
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

        override suspend fun tracksByIds(ids: List<Long>): List<Track> = listOf(track).filter { it.id in ids }

        override suspend fun scan() = Unit
    }

    companion object {
        private const val TRACK_ID = 7L
        private const val PICKED_URI = "content://picked"
        private val COVER_BYTES = byteArrayOf(9, 9, 9)
        private const val PERMISSION = "android.permission.WRITE_EXTERNAL_STORAGE"

        @JvmStatic
        fun failures(): List<TagWriteResult> =
            listOf(
                TagWriteResult.NotEnoughSpace(10),
                TagWriteResult.Unreadable,
                TagWriteResult.Quarantined,
                TagWriteResult.WriteFailed,
                TagWriteResult.VerificationFailed("audio"),
                TagWriteResult.FileChanged,
                TagWriteResult.ReplaceFailed(restored = true),
                TagWriteResult.ReplaceFailed(restored = false),
            )
    }
}

internal class FakeSettings : SettingsRepository {
    override suspend fun setListSort(
        list: SortedList,
        sort: StoredSort,
    ) = Unit

    val state = MutableStateFlow(AppSettings())
    override val settings: Flow<AppSettings> = state

    override suspend fun setFolderIncluded(
        relativePath: String,
        included: Boolean,
    ) = Unit

    override suspend fun setOnlySelectedFolders(enabled: Boolean) = Unit

    override suspend fun setFolderSelected(
        relativePath: String,
        selected: Boolean,
    ) = Unit

    override suspend fun setMinTrackSeconds(seconds: Int) = Unit

    override suspend fun setId3v2VersionForNewTags(version: Int) = Unit

    override suspend fun setConfirmBeforeWrite(enabled: Boolean) = Unit

    override suspend fun setLanguage(language: AppLanguage) = Unit

    override suspend fun setDynamicAccent(enabled: Boolean) = Unit

    override suspend fun setGapless(enabled: Boolean) = Unit

    override suspend fun setNonStop(enabled: Boolean) = Unit

    override suspend fun setReplayGain(settings: ReplayGainSettings) = Unit

    override suspend fun setCrossfade(settings: CrossfadeSettings) = Unit

    override suspend fun setPlaybackBehavior(settings: PlaybackBehaviorSettings) = Unit

    override suspend fun setWaveform(enabled: Boolean) = Unit

    override suspend fun setAnimatedBackground(enabled: Boolean) = Unit

    override suspend fun setLyricsShown(value: Boolean) = Unit

    override suspend fun setLyricsFolder(value: String?) = Unit

    override suspend fun setFolderCovers(enabled: Boolean) = Unit

    override suspend fun setEqualizer(settings: EqualizerSettings) = Unit

    override suspend fun setSound(settings: SoundSettings) = Unit

    override suspend fun setApproximateWordHighlight(enabled: Boolean) = Unit

    override suspend fun setRenameTemplate(template: String) = Unit

    override suspend fun setTheme(theme: InterfaceTheme) = Unit

    override suspend fun setFontPair(pair: FontPair) = Unit

    override suspend fun setStats(settings: StatsSettings) = Unit
}
