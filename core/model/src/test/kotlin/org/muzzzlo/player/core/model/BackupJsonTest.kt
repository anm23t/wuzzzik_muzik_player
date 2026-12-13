package org.muzzzlo.player.core.model

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test

class BackupJsonTest {
    private val sample =
        BackupData(
            createdAtMs = 1_700_000_000_000,
            settings =
                AppSettings(
                    excludedFolders = setOf("Music/Podcasts/", "Music/\"Q\"/"),
                    onlySelectedFolders = true,
                    selectedFolders = setOf("Music/", "Download/Rock/"),
                    minTrackSeconds = 45,
                    language = AppLanguage.RUSSIAN,
                    replayGain = ReplayGainSettings(mode = ReplayGainMode.TRACK, preampDb = 2.5f),
                    crossfade = CrossfadeSettings(seconds = 5, withinAlbum = true),
                    playbackBehavior = PlaybackBehaviorSettings(transientFocus = TransientFocusAction.PAUSE),
                    stats = StatsSettings(thresholdPercent = 30, thresholdMinutes = 2, privateMode = true),
                    theme = InterfaceTheme.HUGE,
                    fontPair = FontPair.MONOCRAFT,
                    waveform = false,
                    folderCovers = true,
                    animatedBackground = false,
                    equalizer = EqualizerSettings(true, EqualizerPreset.CUSTOM, List(10) { it * 0.5f - 2f }, -1.5f),
                    sound = SoundSettings(tuningHz = 432, speedHundredths = 125, preset = SoundPreset.NIGHTCORE),
                    approximateWordHighlight = false,
                    renameTemplate = "{artist} - {title}",
                    listSorts =
                        mapOf(
                            SortedList.ALBUMS to StoredSort("Rating", ascending = false),
                            SortedList.ARTISTS to StoredSort("Name", ascending = true),
                        ),
                ),
            aliases = listOf(BackupAlias("tyler", "Tyler", "Tyler, The Creator")),
            compounds =
                listOf(
                    BackupCompound("Tyler, The Creator", "tyler|the creator", null, true),
                    BackupCompound("X", "x", "b1", false),
                ),
            marks =
                listOf(
                    BackupTrackMark(
                        "Song \u0442\u0435\u0441\u0442 \uD83C\uDFB5",
                        listOf("A", "B"),
                        123_456,
                        67,
                        true,
                        1_700_000_000_000,
                    ),
                    BackupTrackMark("Plain", emptyList(), 1, null, false),
                    BackupTrackMark("Quiet", emptyList(), 2, null, false, volumeOffsetTenths = 75),
                ),
            events =
                listOf(
                    BackupEvent(
                        10,
                        20,
                        30,
                        counted = true,
                        skipped = false,
                        title = "Line\nbreak \"q\"",
                        artists = listOf("A"),
                    ),
                    BackupEvent(
                        11,
                        20,
                        30,
                        counted = true,
                        skipped = false,
                        title = "G",
                        artists = emptyList(),
                        generatedKind = "onRepeat",
                    ),
                ),
            playlists =
                listOf(
                    BackupPlaylist(
                        "Mix \uD83D\uDE97",
                        5,
                        9,
                        List(2) { BackupPlaylistTrack("Song", listOf("A"), 1000) },
                    ),
                    BackupPlaylist("Empty", 6, null, emptyList()),
                    BackupPlaylist("On Repeat", 7, null, emptyList(), coverGradient = 3),
                ),
            smartPlaylists =
                listOf(
                    BackupSmartPlaylist("Top 50", 7, AutoPlaylist.TopSongs.rules.copy(limit = 50)),
                    BackupSmartPlaylist("All", 8, SmartRules()),
                ),
        )

    @Test
    fun `round trip keeps everything`() {
        assertEquals(sample, BackupJson.decode(BackupJson.encode(sample)))
    }

    @Test
    fun `a version 1 file reads with no playlists`() {
        val v1 = """{"format":"muzzzlo-backup","schemaVersion":1,"marks":[]}"""

        assertEquals(emptyList<BackupPlaylist>(), BackupJson.decode(v1).playlists)
    }

    @Test
    fun `a version 2 file reads with no smart playlists`() {
        val v2 = """{"format":"muzzzlo-backup","schemaVersion":2,"playlists":[]}"""

        assertEquals(emptyList<BackupSmartPlaylist>(), BackupJson.decode(v2).smartPlaylists)
    }

    @Test
    fun `a smart playlist with unknown rules is kept, its broken rules match nothing`() {
        val text =
            """{"format":"muzzzlo-backup","schemaVersion":3,"smartPlaylists":[""" +
                """{"name":"A","createdAt":1,"rules":{"groups":[{"conditions":[{"field":"mood","op":"is"}]}]}},""" +
                """{"name":"B","createdAt":2,"rules":"broken"}]}"""
        val playlists = BackupJson.decode(text).smartPlaylists
        assertEquals(listOf(RuleGroup()), playlists[0].rules.groups)
        assertEquals(SmartRules.NOTHING, playlists[1].rules)
    }

    @Test
    fun `empty backup round trips`() {
        val empty = BackupData(0, AppSettings(), emptyList(), emptyList(), emptyList(), emptyList())
        assertEquals(empty, BackupJson.decode(BackupJson.encode(empty)))
    }

    @Test
    fun `missing settings read as defaults and bad values are clamped`() {
        val text =
            """{"format":"muzzzlo-backup","schemaVersion":1,""" +
                """"settings":{"crossfadeSeconds":99,"language":"KLINGON","id3v2VersionForNewTags":5,""" +
                """"theme":"NEON","fontPair":"COMIC_SANS",""" +
                """"equalizerPreset":"LOUD","equalizerCustomDb":[40,"x"],"equalizerPreampDb":-30}}"""
        val settings = BackupJson.decode(text).settings
        assertEquals(CrossfadeSettings.MAX_SECONDS, settings.crossfade.seconds)
        assertEquals(AppLanguage.SYSTEM, settings.language)
        assertEquals(AppSettings().id3v2VersionForNewTags, settings.id3v2VersionForNewTags)
        assertEquals(InterfaceTheme.WINDOW, settings.theme)
        assertEquals(FontPair.CLASSIC, settings.fontPair)
        assertEquals(EqualizerSettings(customDb = listOf(12f) + List(9) { 0f }, preampDb = -12f), settings.equalizer)
    }

    @Test
    fun `dismissed duplicate groups round trip and an older file has none`() {
        val group =
            BackupDuplicateGroup(
                listOf(
                    BackupPlaylistTrack("Twin", listOf("A"), 1_000),
                    BackupPlaylistTrack("Twin", listOf("A"), 1_500),
                ),
            )
        val data =
            BackupData(
                5,
                AppSettings(),
                emptyList(),
                emptyList(),
                emptyList(),
                emptyList(),
                dismissedDuplicates = listOf(group),
            )

        assertEquals(data, BackupJson.decode(BackupJson.encode(data)))
        val older = """{"format":"muzzzlo-backup","schemaVersion":3,"settings":{}}"""
        assertEquals(emptyList<BackupDuplicateGroup>(), BackupJson.decode(older).dismissedDuplicates)
    }

    @Test
    fun `an older backup without the sound reads as 440 Hz and normal speed`() {
        val text = """{"format":"muzzzlo-backup","schemaVersion":1,"settings":{"gapless":false}}"""

        assertEquals(SoundSettings(), BackupJson.decode(text).settings.sound)
        assertEquals(true, BackupJson.decode(text).settings.approximateWordHighlight)
        assertEquals(RenameTemplate.DEFAULT, BackupJson.decode(text).settings.renameTemplate)
    }

    @Test
    fun `sound values out of range are brought back`() {
        val text =
            """{"format":"muzzzlo-backup","schemaVersion":1,""" +
                """"settings":{"soundTuningHz":500,"soundSpeedHundredths":33,"soundPreset":"VAPOR"}}"""

        assertEquals(SoundSettings(tuningHz = 466, speedHundredths = 50), BackupJson.decode(text).settings.sound)
    }

    @Test
    fun `a backup without sorts, or with half a sort, has no remembered sorts`() {
        val text =
            """{"format":"muzzzlo-backup","schemaVersion":1,"settings":{"albumSortField":"Year",""" +
                """"artistSortField":3,"artistSortAscending":true}}"""

        assertEquals(emptyMap<SortedList, StoredSort>(), BackupJson.decode(text).settings.listSorts)
        assertEquals(emptyMap<SortedList, StoredSort>(), AppSettings().listSorts)
    }

    @Test
    fun `rating is clamped and unknown fields are ignored`() {
        val text =
            """{"format":"muzzzlo-backup","schemaVersion":1,"extra":1,""" +
                """"marks":[{"title":"t","durationMs":1,"rating":500,"x":null}]}"""
        assertEquals(100, BackupJson.decode(text).marks.single().ratingTenths)
    }

    @Test
    fun `a mark of an older backup has no favorite moment`() {
        val text =
            """{"format":"muzzzlo-backup","schemaVersion":2,"marks":[""" +
                """{"title":"t","durationMs":1,"favorite":true},""" +
                """{"title":"u","durationMs":1,"favorite":true,"favoritedAt":1700000000000}]}"""
        val marks = BackupJson.decode(text).marks
        assertEquals(listOf(null, 1_700_000_000_000), marks.map { it.favoritedAtMs })
    }

    @Test
    fun `a track volume is read back, brought into range, and missing in older backups`() {
        val text =
            """{"format":"muzzzlo-backup","schemaVersion":2,"marks":[""" +
                """{"title":"t","durationMs":1},""" +
                """{"title":"u","durationMs":1,"volumeOffset":-35},""" +
                """{"title":"v","durationMs":1,"volumeOffset":900}]}"""
        assertEquals(listOf(0, -35, 120), BackupJson.decode(text).marks.map { it.volumeOffsetTenths })
    }

    @Test
    fun `newer version is refused`() {
        assertThrows(BackupFormatException::class.java) {
            BackupJson.decode("""{"format":"muzzzlo-backup","schemaVersion":${BackupJson.VERSION + 1}}""")
        }
    }

    @Test
    fun `not a backup is refused`() {
        listOf(
            "",
            "not json",
            "[]",
            "{}",
            """{"format":"other","schemaVersion":1}""",
            """{"format":"muzzzlo-backup"}""",
            """{"format":"muzzzlo-backup","schemaVersion":0}""",
            """{"format":"muzzzlo-backup","schemaVersion":1,"events":[{"title":"t"}]}""",
            """{"format":"muzzzlo-backup","schemaVersion":1,"events":[5]}""",
            """{"format":"muzzzlo-backup","schemaVersion":1,"aliases":[{"key":"k"}]}""",
            """{"format":"muzzzlo-backup","schemaVersion":1""",
        ).forEach { text ->
            assertThrows(BackupFormatException::class.java, { BackupJson.decode(text) }, "text: $text")
        }
    }

    @Test
    fun `json parser handles escapes numbers and nesting`() {
        val value = Json.parse(""" {"a":[1,-2,3.5,1e2,true,false,null,"\u0041\n\/"],"b":{}} """) as Map<*, *>
        assertEquals(listOf(1L, -2L, 3.5, 100.0, true, false, null, "A\n/"), value["a"])
        assertEquals(emptyMap<String, Any?>(), value["b"])
        assertNull(Json.parse("null"))
    }

    @Test
    fun `json parser rejects broken text`() {
        listOf("{", "[1,]", """{"a":}""", "\"abc", "tru", "1 2", """{"a" 1}""", "\"\\x\"", "\"\\u12\"", "01x").forEach {
            assertThrows(JsonException::class.java, { Json.parse(it) }, "text: $it")
        }
    }

    @Test
    fun `json writer escapes control characters`() {
        assertEquals("\"a\\u0001\\\"\\\\\"", Json.write("a\u0001\"\\"))
    }
}
