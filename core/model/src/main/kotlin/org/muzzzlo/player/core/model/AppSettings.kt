package org.muzzzlo.player.core.model

import kotlinx.coroutines.flow.Flow

/** Interface language, independent of the system language unless [SYSTEM]. */
enum class AppLanguage(val tag: String?) {
    SYSTEM(null),
    ENGLISH("en"),
    RUSSIAN("ru"),
}

/**
 * How screens are framed (task 1.2.6): [WINDOW] is the rounded window with borders of the mockup, [HUGE] drops the
 * frame and the inner borders and keeps the content 12 dp from the screen edges.
 */
enum class InterfaceTheme {
    WINDOW,
    HUGE,
}

/**
 * The fonts of the interface (task 2.8.5): ready pairs of a heading font and a body font, not two separate choices.
 * [CLASSIC] is the font pair of the mockup; [SYSTEM] is the font of the phone. The fonts of each pair are in
 * `docs/decisions/017-font-pairs.md`.
 */
enum class FontPair {
    CLASSIC,
    MODERN,
    GROTESK,
    MONO,
    MONOCRAFT,
    NEO,
    ELEGANT,
    POSTER,
    HEAVY,
    SOFT,
    SYSTEM,
}

/** The lists whose sort is remembered between runs (task 2.0.2). */
enum class SortedList {
    ALBUMS,
    ARTISTS,
}

/**
 * The last sort the user chose in a list. [field] is the name of the sort field as `feature:library` writes it;
 * a name that no field has any more is read as "no choice".
 */
data class StoredSort(
    val field: String,
    val ascending: Boolean,
)

/**
 * The settings of the app (ARCHITECTURE.md, section 9). The default values live here, in one place; a later task
 * adds its own fields with defaults.
 *
 * @property excludedFolders MediaStore `RELATIVE_PATH` values (for example `Music/Podcasts/`) of folders that stay
 *   out of the library; matched exactly, a subfolder is its own entry. Empty: every folder is included.
 * @property onlySelectedFolders the library takes only [selectedFolders] and their subfolders (task 2.5.5); the rule
 *   is [FolderSelection]. The two lists are kept apart, switching the mode clears neither.
 * @property selectedFolders folders of the selected mode, MediaStore `RELATIVE_PATH` values.
 * @property minTrackSeconds shorter files are left out of the library; 0 keeps everything.
 * @property id3v2VersionForNewTags 3 or 4: the ID3v2 version for an MP3 file that has no ID3v2 tag yet.
 * @property confirmBeforeWrite show the "was, will be" dialog before the tag editor writes one track; the album
 *   and artist editors always ask.
 * @property dynamicAccent the accent follows the cover of the playing track; off means always the default red.
 * @property gapless the encoder delay and padding of MP3, M4A and similar files are cut off, so albums play without
 *   a pause between tracks; off for files where this causes clicks or cut-off sound.
 * @property nonStop when the queue ends and repeat is off, tracks in the spirit of what played are added
 *   ([NonStop], task 2.9.5).
 * @property replayGain loudness levelling by ReplayGain tags.
 * @property crossfade overlap of the end of a track with the start of the next one.
 * @property playbackBehavior audio focus, headset and silence handling.
 * @property stats the listen threshold and the private mode of the statistics.
 * @property theme framing of the screens. The default here is what an app that was in use before version 2.6 and
 *   an old backup without a theme read as; a new install is given [NEW_INSTALL_THEME] on its first start.
 * @property fontPair the fonts of the interface (task 2.8.5), kept in the backup.
 * @property waveform the big player shows the waveform of the track instead of the plain progress bar.
 * @property equalizer the 10-band equalizer of playback.
 * @property folderCovers albums without a cover in their tags take the picture lying next to their tracks
 *   (`cover.jpg` and the like, task 2.0.5); needs the permission to read images on Android 13 and newer.
 * @property lyricsFolder the tree URI of the folder the user opened for `.lrc` files on Android 10 and newer
 *   (task 2.0.7); null when none. Not in the backup: the permission belongs to this device.
 * @property lyricsShown the big player shows the lyrics instead of the cover (task 2.0.7); kept between runs,
 *   not in the backup.
 * @property animatedBackground the live background of cover colors behind the screens (task 2.0.8); off is
 *   a black background.
 * @property listSorts the last sort chosen in each list; a list that is not here uses its default sort.
 * @property sound tuning and playback speed (task 2.7.1), kept between runs and in the backup.
 * @property approximateWordHighlight synchronised lines without word times light up word by word on approximate
 *   times (task 2.7.5); off lights such lines whole.
 * @property renameTemplate the template of "Rename files" (task 2.7.9, [RenameTemplate]).
 */
data class AppSettings(
    val excludedFolders: Set<String> = emptySet(),
    val onlySelectedFolders: Boolean = false,
    val selectedFolders: Set<String> = emptySet(),
    val minTrackSeconds: Int = DEFAULT_MIN_TRACK_SECONDS,
    val id3v2VersionForNewTags: Int = TagWriter.DEFAULT_ID3V2_VERSION,
    val confirmBeforeWrite: Boolean = true,
    val language: AppLanguage = AppLanguage.SYSTEM,
    val dynamicAccent: Boolean = true,
    val gapless: Boolean = true,
    val nonStop: Boolean = false,
    val replayGain: ReplayGainSettings = ReplayGainSettings(),
    val crossfade: CrossfadeSettings = CrossfadeSettings(),
    val playbackBehavior: PlaybackBehaviorSettings = PlaybackBehaviorSettings(),
    val stats: StatsSettings = StatsSettings(),
    val theme: InterfaceTheme = InterfaceTheme.WINDOW,
    val fontPair: FontPair = FontPair.CLASSIC,
    val waveform: Boolean = true,
    val equalizer: EqualizerSettings = EqualizerSettings(),
    val listSorts: Map<SortedList, StoredSort> = emptyMap(),
    val animatedBackground: Boolean = true,
    val lyricsShown: Boolean = false,
    val lyricsFolder: String? = null,
    val folderCovers: Boolean = false,
    val sound: SoundSettings = SoundSettings(),
    val approximateWordHighlight: Boolean = true,
    val renameTemplate: String = RenameTemplate.DEFAULT,
) {
    companion object {
        const val DEFAULT_MIN_TRACK_SECONDS = 30
        const val MAX_MIN_TRACK_SECONDS = 600

        /**
         * The file of the library database. It is named here because the settings tell a new install from an app
         * already in use by it, and `core:database` is not theirs to depend on.
         */
        const val LIBRARY_DATABASE_NAME = "muzzzlo.db"

        /** The theme of a new install (task 2.6.10). */
        val NEW_INSTALL_THEME = InterfaceTheme.HUGE

        /** The version options the user can choose from. */
        val ID3V2_VERSIONS = listOf(3, 4)

        /** Brings [seconds] into the allowed range. */
        fun clampMinTrackSeconds(seconds: Int): Int = seconds.coerceIn(0, MAX_MIN_TRACK_SECONDS)
    }
}

/**
 * Reads and changes [AppSettings]; stored in DataStore, implemented in `feature:settings`. One setter per setting
 * keeps each change small and testable, so the interface grows with the settings.
 */
@Suppress("TooManyFunctions")
interface SettingsRepository {
    val settings: Flow<AppSettings>

    suspend fun setFolderIncluded(
        relativePath: String,
        included: Boolean,
    )

    /** Turns the mode "Only selected folders" on or off (task 2.5.5); neither folder list changes. */
    suspend fun setOnlySelectedFolders(enabled: Boolean)

    /** Adds [relativePath] to the folders of the selected mode or takes it out. */
    suspend fun setFolderSelected(
        relativePath: String,
        selected: Boolean,
    )

    suspend fun setMinTrackSeconds(seconds: Int)

    suspend fun setId3v2VersionForNewTags(version: Int)

    suspend fun setConfirmBeforeWrite(enabled: Boolean)

    suspend fun setLanguage(language: AppLanguage)

    suspend fun setDynamicAccent(enabled: Boolean)

    suspend fun setGapless(enabled: Boolean)

    suspend fun setNonStop(enabled: Boolean)

    /** Stores [settings] with their decibel values clamped ([ReplayGainSettings.clamped]). */
    suspend fun setReplayGain(settings: ReplayGainSettings)

    /** Stores [settings] with the length clamped ([CrossfadeSettings.clamped]). */
    suspend fun setCrossfade(settings: CrossfadeSettings)

    suspend fun setPlaybackBehavior(settings: PlaybackBehaviorSettings)

    /** Stores [settings] with the threshold clamped ([StatsSettings.clamped]). */
    suspend fun setStats(settings: StatsSettings)

    suspend fun setTheme(theme: InterfaceTheme)

    suspend fun setFontPair(pair: FontPair)

    suspend fun setWaveform(enabled: Boolean)

    suspend fun setAnimatedBackground(enabled: Boolean)

    suspend fun setLyricsShown(value: Boolean)

    suspend fun setLyricsFolder(value: String?)

    suspend fun setFolderCovers(enabled: Boolean)

    /** Stores [settings] with the decibel values clamped ([EqualizerSettings.clamped]). */
    suspend fun setEqualizer(settings: EqualizerSettings)

    /** Stores [settings] with the values brought into range ([SoundSettings.clamped]). */
    suspend fun setSound(settings: SoundSettings)

    suspend fun setApproximateWordHighlight(enabled: Boolean)

    suspend fun setRenameTemplate(template: String)

    /** Remembers the sort chosen in [list]. */
    suspend fun setListSort(
        list: SortedList,
        sort: StoredSort,
    )
}
