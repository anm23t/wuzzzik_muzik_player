package org.muzzzlo.player.core.model

/** The backup file is unreadable, not a backup, or written by a newer version of the app. */
class BackupFormatException(
    message: String,
    cause: Throwable? = null,
) : Exception(message, cause)

/** An artist spelling kept by the user (`artist_alias`); the artist is named, ids differ between devices. */
data class BackupAlias(
    val aliasKey: String,
    val aliasDisplay: String,
    val artistName: String,
)

/** A compound artist name rule of the user, or a built-in one that the user switched off (`artist_compound`). */
data class BackupCompound(
    val displayName: String,
    val matchKey: String,
    val builtinId: String?,
    val enabled: Boolean,
)

/**
 * Rating and favorite of a track. The track is found again by title, artist tags and length, because ids and
 * URIs differ between devices.
 *
 * @property artistTags the values of the artist tag as in the file (`track.artist_tag_values`).
 */
data class BackupTrackMark(
    val title: String,
    val artistTags: List<String>,
    val durationMs: Long,
    val ratingTenths: Int?,
    val favorite: Boolean,
    /** When the track became a favorite (epoch ms), null when unknown or for older backups. */
    val favoritedAtMs: Long? = null,
    /** Volume of the track set by the user ([TrackVolume], task 2.9.4); 0 also for older backups. */
    val volumeOffsetTenths: Int = 0,
    /** When the user said not to suggest the track in non-stop ([NonStopBans], task 2.9.6); null if never. */
    val nonStopBannedAtMs: Long? = null,
)

/** A track of a backed up playlist, found again like in [BackupTrackMark]. */
data class BackupPlaylistTrack(
    val title: String,
    val artistTags: List<String>,
    val durationMs: Long,
)

/**
 * A playlist with its tracks in order (schema version 2). [createdAtMs] with [name] tells whether the playlist is
 * already there on import.
 */
data class BackupPlaylist(
    val name: String,
    val createdAtMs: Long,
    val lastPlayedAtMs: Long?,
    val tracks: List<BackupPlaylistTrack>,
    /** Gradient cover of a kept generated playlist (task 2.5.7); null for older backups and other playlists. */
    val coverGradient: Int? = null,
)

/** A smart playlist with its rules (schema version 3, task 2.5.6); [name] with [createdAtMs] tells a duplicate. */
data class BackupSmartPlaylist(
    val name: String,
    val createdAtMs: Long,
    val rules: SmartRules,
)

/**
 * A group of tracks the user called "Not duplicates" (schema version 4, task 2.7.10); its tracks are found again
 * like the tracks of a playlist.
 */
data class BackupDuplicateGroup(
    val tracks: List<BackupPlaylistTrack>,
)

/**
 * Everything the app keeps only in its own storage (ARCHITECTURE.md, section 8). Tags are not here, they live in
 * the files.
 */
data class BackupData(
    val createdAtMs: Long,
    val settings: AppSettings,
    val aliases: List<BackupAlias>,
    val compounds: List<BackupCompound>,
    val marks: List<BackupTrackMark>,
    val events: List<BackupEvent>,
    val playlists: List<BackupPlaylist> = emptyList(),
    val smartPlaylists: List<BackupSmartPlaylist> = emptyList(),
    val dismissedDuplicates: List<BackupDuplicateGroup> = emptyList(),
)

/** A listen event without database ids; the track is found again like in [BackupTrackMark]. */
data class BackupEvent(
    val startedAtMs: Long,
    val playedMs: Long,
    val durationMs: Long,
    val counted: Boolean,
    val skipped: Boolean,
    val title: String,
    val artists: List<String>,
    /** The kind of the generated playlist the listen came from (task 2.5.7); null otherwise. */
    val generatedKind: String? = null,
) {
    /** Two events with the same key are one listen; used to merge without duplicates. */
    val key: String get() = "$startedAtMs|$playedMs|$title"
}

/**
 * Reads and writes the JSON backup. `schemaVersion` is [VERSION]; a newer file is refused, an older one is read.
 * Version 2 (task 1.1.5) added `playlists`; a version 1 file reads with none. Version 3 (task 2.5.6) added
 * `smartPlaylists`; an older file reads with none. Version 4 (task 2.7.10) added `dismissedDuplicates`; an older
 * file reads with none.
 */
object BackupJson {
    const val VERSION = 4
    private const val FORMAT = "muzzzlo-backup"

    fun encode(data: BackupData): String =
        Json.write(
            mapOf(
                "format" to FORMAT,
                "schemaVersion" to VERSION,
                "createdAt" to data.createdAtMs,
                "settings" to BackupSettingsJson.settingsMap(data.settings),
                "aliases" to
                    data.aliases.map {
                        mapOf("key" to it.aliasKey, "display" to it.aliasDisplay, "artist" to it.artistName)
                    },
                "compounds" to
                    data.compounds.map {
                        mapOf(
                            "name" to it.displayName,
                            "matchKey" to it.matchKey,
                            "builtinId" to it.builtinId,
                            "enabled" to it.enabled,
                        )
                    },
                "marks" to
                    data.marks.map {
                        mapOf(
                            "title" to it.title,
                            "artists" to it.artistTags,
                            "durationMs" to it.durationMs,
                            "rating" to it.ratingTenths,
                            "favorite" to it.favorite,
                            "favoritedAt" to it.favoritedAtMs,
                            "volumeOffset" to it.volumeOffsetTenths.takeIf { v -> v != 0 },
                            "nonStopBannedAt" to it.nonStopBannedAtMs,
                        )
                    },
                "events" to
                    data.events.map {
                        mapOf(
                            "startedAt" to it.startedAtMs,
                            "playedMs" to it.playedMs,
                            "durationMs" to it.durationMs,
                            "counted" to it.counted,
                            "skipped" to it.skipped,
                            "title" to it.title,
                            "artists" to it.artists,
                            "sourceKind" to it.generatedKind,
                        )
                    },
                "playlists" to data.playlists.map(::playlistMap),
                "smartPlaylists" to
                    data.smartPlaylists.map {
                        mapOf(
                            "name" to it.name,
                            "createdAt" to it.createdAtMs,
                            "rules" to SmartRulesJson.toMap(it.rules),
                        )
                    },
                "dismissedDuplicates" to data.dismissedDuplicates.map { mapOf("tracks" to it.tracks.map(::trackMap)) },
            ),
            pretty = true,
        )

    /** Throws [BackupFormatException] for text that is not a backup of this or an older version. */
    fun decode(text: String): BackupData {
        val root = parseRoot(text)
        checkHeader(root)
        return try {
            dataOf(root)
        } catch (e: ClassCastException) {
            throw BackupFormatException("Wrong shape of the backup", e)
        }
    }

    private fun parseRoot(text: String): Map<*, *> =
        try {
            Json.parse(text) as? Map<*, *> ?: throw BackupFormatException("Not a backup file")
        } catch (e: JsonException) {
            throw BackupFormatException("Not a backup file: ${e.message}", e)
        }

    private fun checkHeader(root: Map<*, *>) {
        val version = root["schemaVersion"] as? Long
        val problem =
            when {
                root["format"] != FORMAT -> "Not a backup file"
                version == null -> "No schemaVersion"
                version > VERSION -> "The backup is from a newer version ($version)"
                version < 1 -> "Bad schemaVersion $version"
                else -> null
            }
        if (problem != null) throw BackupFormatException(problem)
    }

    private fun dataOf(root: Map<*, *>): BackupData =
        BackupData(
            createdAtMs = root.long("createdAt") ?: 0L,
            settings = BackupSettingsJson.settingsOf(root["settings"] as? Map<*, *> ?: emptyMap<String, Any?>()),
            aliases = root.items("aliases").map { BackupAlias(it.str("key"), it.str("display"), it.str("artist")) },
            compounds = root.items("compounds").map(::compoundOf),
            marks = root.items("marks").map(::markOf),
            events = root.items("events").map(::eventOf),
            playlists = root.items("playlists").map(::playlistOf),
            smartPlaylists = root.items("smartPlaylists").map(::smartPlaylistOf),
            dismissedDuplicates =
                root.items("dismissedDuplicates").map { BackupDuplicateGroup(it.items("tracks").map(::trackOf)) },
        )

    private fun playlistMap(it: BackupPlaylist) =
        mapOf(
            "name" to it.name,
            "createdAt" to it.createdAtMs,
            "lastPlayedAt" to it.lastPlayedAtMs,
            "coverGradient" to it.coverGradient,
            "tracks" to it.tracks.map(::trackMap),
        )

    private fun playlistOf(it: Map<*, *>) =
        BackupPlaylist(
            it.str("name"),
            it.long("createdAt") ?: 0L,
            it.long("lastPlayedAt"),
            it.items("tracks").map(::trackOf),
            it.long("coverGradient")?.toInt()?.takeIf { gradient -> gradient in 0 until CoverGradients.COUNT },
        )

    private fun compoundOf(it: Map<*, *>) =
        BackupCompound(
            it.str("name"),
            it.str("matchKey"),
            it["builtinId"] as? String,
            it["enabled"] as? Boolean ?: true,
        )

    private fun markOf(it: Map<*, *>) =
        BackupTrackMark(
            it.str("title"),
            it.strings("artists"),
            it.long("durationMs") ?: 0L,
            it.long("rating")?.toInt()?.coerceIn(0, MAX_RATING),
            it["favorite"] as? Boolean ?: false,
            it.long("favoritedAt"),
            TrackVolume.clamp(it.long("volumeOffset")?.toInt() ?: 0),
            it.long("nonStopBannedAt"),
        )

    private fun eventOf(it: Map<*, *>) =
        BackupEvent(
            it.long("startedAt") ?: throw BackupFormatException("Event without startedAt"),
            it.long("playedMs") ?: 0L,
            it.long("durationMs") ?: 0L,
            it["counted"] as? Boolean ?: false,
            it["skipped"] as? Boolean ?: false,
            it.str("title"),
            it.strings("artists"),
            it["sourceKind"] as? String,
        )

    private const val MAX_RATING = 100
}

/** Rules that are not a JSON object read as rules that match nothing, the playlist is still kept. */
private fun smartPlaylistOf(it: Map<*, *>) =
    BackupSmartPlaylist(
        it.str("name"),
        it.long("createdAt") ?: 0L,
        (it["rules"] as? Map<*, *>)?.let(SmartRulesJson::fromMap) ?: SmartRules.NOTHING,
    )

/** A track of a playlist or a duplicate group as the backup writes it. */
private fun trackMap(track: BackupPlaylistTrack) =
    mapOf("title" to track.title, "artists" to track.artistTags, "durationMs" to track.durationMs)

private fun trackOf(track: Map<*, *>) =
    BackupPlaylistTrack(track.str("title"), track.strings("artists"), track.long("durationMs") ?: 0L)
