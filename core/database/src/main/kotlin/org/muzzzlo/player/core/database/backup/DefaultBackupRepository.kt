package org.muzzzlo.player.core.database.backup

import androidx.room.withTransaction
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import org.muzzzlo.player.core.database.MuzzzloDatabase
import org.muzzzlo.player.core.database.dao.BackupDao
import org.muzzzlo.player.core.database.dao.DuplicateDao
import org.muzzzlo.player.core.database.dao.LibraryDao
import org.muzzzlo.player.core.database.dao.ListenEventDao
import org.muzzzlo.player.core.database.dao.PlaylistDao
import org.muzzzlo.player.core.database.dao.SmartPlaylistDao
import org.muzzzlo.player.core.database.dao.TrackIdentity
import org.muzzzlo.player.core.database.entity.ArtistAliasEntity
import org.muzzzlo.player.core.database.entity.ArtistEntity
import org.muzzzlo.player.core.database.entity.DismissedDuplicateEntity
import org.muzzzlo.player.core.database.entity.ListenEventEntity
import org.muzzzlo.player.core.database.entity.PlaylistEntity
import org.muzzzlo.player.core.database.entity.SmartPlaylistEntity
import org.muzzzlo.player.core.model.AppSettings
import org.muzzzlo.player.core.model.BackupAlias
import org.muzzzlo.player.core.model.BackupCompound
import org.muzzzlo.player.core.model.BackupData
import org.muzzzlo.player.core.model.BackupDuplicateGroup
import org.muzzzlo.player.core.model.BackupEvent
import org.muzzzlo.player.core.model.BackupImportResult
import org.muzzzlo.player.core.model.BackupJson
import org.muzzzlo.player.core.model.BackupPlaylist
import org.muzzzlo.player.core.model.BackupPlaylistTrack
import org.muzzzlo.player.core.model.BackupRepository
import org.muzzzlo.player.core.model.BackupSmartPlaylist
import org.muzzzlo.player.core.model.BackupTrackMark
import org.muzzzlo.player.core.model.CompoundRepository
import org.muzzzlo.player.core.model.DispatcherProvider
import org.muzzzlo.player.core.model.Duplicates
import org.muzzzlo.player.core.model.Json
import org.muzzzlo.player.core.model.ListenCsv
import org.muzzzlo.player.core.model.NameNormalizer
import org.muzzzlo.player.core.model.PlaylistNames
import org.muzzzlo.player.core.model.SettingsRepository
import org.muzzzlo.player.core.model.SmartRules
import org.muzzzlo.player.core.model.SmartRulesJson
import org.muzzzlo.player.core.model.TrackMatcher
import java.time.Clock
import java.time.Instant
import javax.inject.Inject

/**
 * [BackupRepository] over the database, the compound names and the settings (ARCHITECTURE.md, section 8).
 * The database part of an import is one transaction; compound names and settings follow it, because they have
 * their own storage. Nothing is written when the text is not a usable backup.
 */
class DefaultBackupRepository
    @Inject
    constructor(
        private val database: MuzzzloDatabase,
        private val library: LibraryDao,
        private val events: ListenEventDao,
        private val backup: BackupDao,
        private val playlists: PlaylistDao,
        private val compounds: CompoundRepository,
        private val settings: SettingsRepository,
        private val dispatchers: DispatcherProvider,
        private val clock: Clock,
    ) : BackupRepository {
        private val smartPlaylists: SmartPlaylistDao get() = database.smartPlaylistDao()
        private val duplicates: DuplicateDao get() = database.duplicateDao()

        override suspend fun exportJson(): String = withContext(dispatchers.io) { BackupJson.encode(collect()) }

        override suspend fun exportEventsCsv(): String =
            withContext(dispatchers.io) {
                ListenCsv.encode(eventsOf()) { Instant.ofEpochMilli(it).toString() }
            }

        override suspend fun importJson(text: String): BackupImportResult =
            withContext(dispatchers.io) {
                val data = BackupJson.decode(text)
                val result = database.withTransaction { mergeDatabase(data) }
                val compoundCount = mergeCompounds(data.compounds)
                applySettings(data.settings)
                result.copy(compounds = compoundCount)
            }

        private suspend fun collect(): BackupData {
            val marked =
                backup.trackIdentities().filter {
                    it.ratingTenths != null || it.isFavorite || it.volumeOffsetTenths != 0 || it.nonStopBannedAt != null
                }
            return BackupData(
                createdAtMs = clock.millis(),
                settings = settings.settings.first(),
                aliases = backup.aliases().map { BackupAlias(it.aliasKey, it.aliasDisplay, it.artistName) },
                compounds =
                    compounds.observeRules().first()
                        .filter { it.builtinId == null || !it.enabled }
                        .map {
                            BackupCompound(
                                it.displayName,
                                NameNormalizer.key(it.displayName),
                                it.builtinId,
                                it.enabled,
                            )
                        },
                marks =
                    marked.map {
                        BackupTrackMark(
                            it.title,
                            tagValues(it),
                            it.durationMs,
                            it.ratingTenths,
                            it.isFavorite,
                            it.favoritedAt.takeIf { _ -> it.isFavorite },
                            it.volumeOffsetTenths,
                            it.nonStopBannedAt,
                        )
                    },
                events = eventsOf(),
                playlists = playlistsOf(),
                smartPlaylists = smartPlaylists.all().map(::smartPlaylistOf),
                dismissedDuplicates = dismissedDuplicatesOf(),
            )
        }

        /** Dismissed duplicate groups by their tracks; a group with fewer than two tracks left is not kept. */
        private suspend fun dismissedDuplicatesOf(): List<BackupDuplicateGroup> {
            val byId = backup.trackIdentities().associateBy { it.id }
            return duplicates.dismissed().mapNotNull { row ->
                val tracks =
                    row.groupKey.split(',').mapNotNull { it.toLongOrNull()?.let(byId::get) }.map {
                        BackupPlaylistTrack(it.title, tagValues(it), it.durationMs)
                    }
                tracks.takeIf { it.size > 1 }?.let(::BackupDuplicateGroup)
            }
        }

        /** Dismissed groups whose tracks are all in the library come back under the ids of this device. */
        private suspend fun mergeDismissedDuplicates(
            groups: List<BackupDuplicateGroup>,
            matcher: TrackMatcher<TrackIdentity>,
        ) {
            for (group in groups) {
                // Copies share title and artists: each takes the closest length not taken by another copy.
                val ids = mutableListOf<Long>()
                group.tracks.forEach { track ->
                    matcher.findAll(track.title, track.artistTags, track.durationMs)
                        .firstOrNull { it.id !in ids }
                        ?.let { ids += it.id }
                }
                if (ids.size == group.tracks.size && ids.size > 1) {
                    duplicates.dismiss(DismissedDuplicateEntity(Duplicates.keyOf(ids), clock.millis()))
                }
            }
        }

        /** Broken stored rules go out as rules that match nothing, so the backup still holds the playlist. */
        private fun smartPlaylistOf(row: SmartPlaylistEntity) =
            BackupSmartPlaylist(row.name, row.createdAt, SmartRulesJson.decode(row.rulesJson) ?: SmartRules.NOTHING)

        private suspend fun playlistsOf(): List<BackupPlaylist> {
            val entries = backup.playlistEntries().groupBy { it.playlistId }
            return backup.playlists().map { playlist ->
                BackupPlaylist(
                    playlist.name,
                    playlist.createdAt,
                    playlist.lastPlayedAt,
                    entries[playlist.id].orEmpty().map {
                        BackupPlaylistTrack(it.title, stringList(it.artistTagValues), it.durationMs)
                    },
                    playlist.coverGradient,
                )
            }
        }

        private suspend fun eventsOf(): List<BackupEvent> =
            events.all().map {
                BackupEvent(
                    it.startedAt,
                    it.playedMs,
                    it.durationMs,
                    it.counted,
                    it.skipped,
                    it.titleSnapshot,
                    stringList(it.artistsSnapshot),
                    it.sourceKind,
                )
            }

        private suspend fun mergeDatabase(data: BackupData): BackupImportResult {
            val aliases = mergeAliases(data.aliases)
            val tracks = backup.trackIdentities()
            val matcher = TrackMatcher(tracks, { it.title }, ::tagValues, { it.durationMs })
            var matchedMarks = 0
            for (mark in data.marks) {
                val track = matcher.find(mark.title, mark.artistTags, mark.durationMs)
                if (track != null && mergeMark(track, mark)) matchedMarks++
            }
            val newEvents = mergeEvents(data.events, matcher)
            val playlistsResult = mergePlaylists(data.playlists, matcher)
            mergeDismissedDuplicates(data.dismissedDuplicates, matcher)
            return BackupImportResult(
                aliases = aliases,
                compounds = 0,
                marks = matchedMarks,
                events = newEvents,
                unmatchedMarks = data.marks.size - matchedMarks,
                playlists = playlistsResult.first,
                unmatchedPlaylistTracks = playlistsResult.second,
                smartPlaylists = mergeSmartPlaylists(data.smartPlaylists),
            )
        }

        /** Adds smart playlists that are not there yet (same name and creation time). */
        private suspend fun mergeSmartPlaylists(incoming: List<BackupSmartPlaylist>): Int {
            val known = smartPlaylists.all().mapTo(HashSet()) { it.name to it.createdAt }
            val fresh =
                incoming.mapNotNull { playlist ->
                    PlaylistNames.clean(playlist.name)?.let { playlist.copy(name = it) }
                }.filter { known.add(it.name to it.createdAtMs) }
            for (playlist in fresh) {
                smartPlaylists.insert(
                    SmartPlaylistEntity(
                        name = playlist.name,
                        rulesJson = SmartRulesJson.encode(playlist.rules),
                        createdAt = playlist.createdAtMs,
                    ),
                )
            }
            return fresh.size
        }

        /**
         * Adds playlists that are not there yet (same name and creation time); tracks that are not in the library
         * are dropped. Returns the playlists added and the tracks dropped.
         */
        private suspend fun mergePlaylists(
            incoming: List<BackupPlaylist>,
            matcher: TrackMatcher<TrackIdentity>,
        ): Pair<Int, Int> {
            val known = backup.playlists().mapTo(HashSet()) { it.name to it.createdAt }
            val fresh =
                incoming.mapNotNull { playlist ->
                    PlaylistNames.clean(playlist.name)?.let { playlist.copy(name = it) }
                }.filter { known.add(it.name to it.createdAtMs) }
            var unmatched = 0
            for (playlist in fresh) {
                val trackIds = playlist.tracks.mapNotNull { matcher.find(it.title, it.artistTags, it.durationMs)?.id }
                unmatched += playlist.tracks.size - trackIds.size
                val entity =
                    PlaylistEntity(
                        name = playlist.name,
                        createdAt = playlist.createdAtMs,
                        lastPlayedAt = playlist.lastPlayedAtMs,
                        coverGradient = playlist.coverGradient,
                    )
                playlists.append(playlists.insertPlaylist(entity), trackIds)
            }
            val added = fresh.size
            return added to unmatched
        }

        private suspend fun mergeAliases(aliases: List<BackupAlias>): Int {
            var added = 0
            for (alias in aliases) {
                if (library.aliasArtistId(alias.aliasKey) != null) continue
                val artistKey = NameNormalizer.key(alias.artistName)
                val artistId =
                    library.artistIdByKey(artistKey)
                        ?: library.insertArtist(ArtistEntity(name = alias.artistName, nameKey = artistKey))
                library.insertAlias(
                    ArtistAliasEntity(
                        aliasKey = alias.aliasKey,
                        aliasDisplay = alias.aliasDisplay,
                        artistId = artistId,
                    ),
                )
                added++
            }
            return added
        }

        /**
         * A rating fills an empty one and never replaces the user's newer choice; favorite is added, never removed;
         * a volume fills a track whose volume was not changed (task 2.9.4); "not in non-stop" is added, never removed
         * (task 2.9.6).
         */
        private suspend fun mergeMark(
            track: TrackIdentity,
            mark: BackupTrackMark,
        ): Boolean {
            val volumeFilled = track.volumeOffsetTenths == 0 && mark.volumeOffsetTenths != 0
            if (volumeFilled) backup.setVolumeOffset(track.id, mark.volumeOffsetTenths)
            val bannedAt = mark.nonStopBannedAtMs
            val banAdded = track.nonStopBannedAt == null && bannedAt != null
            if (banAdded) backup.setNonStopBan(track.id, checkNotNull(bannedAt))
            return mergeRatingAndFavorite(track, mark) || volumeFilled || banAdded
        }

        private suspend fun mergeRatingAndFavorite(
            track: TrackIdentity,
            mark: BackupTrackMark,
        ): Boolean {
            val rating = track.ratingTenths ?: mark.ratingTenths
            val favorite = track.isFavorite || mark.favorite
            if (rating == track.ratingTenths && favorite == track.isFavorite) return false
            val favoritedAt =
                when {
                    !favorite -> null
                    track.isFavorite -> track.favoritedAt
                    else -> mark.favoritedAtMs ?: 0L
                }
            backup.setMark(track.id, rating, favorite, favoritedAt)
            return true
        }

        private suspend fun mergeEvents(
            incoming: List<BackupEvent>,
            matcher: TrackMatcher<TrackIdentity>,
        ): Int {
            val known = eventsOf().mapTo(HashSet()) { it.key }
            var added = 0
            for (event in incoming) {
                if (!known.add(event.key)) continue
                val trackId = matcher.findUnique(event.title, event.durationMs)?.id
                events.insert(
                    ListenEventEntity(
                        trackId = trackId,
                        startedAt = event.startedAtMs,
                        playedMs = event.playedMs,
                        durationMs = event.durationMs,
                        counted = event.counted,
                        skipped = event.skipped,
                        titleSnapshot = event.title,
                        artistsSnapshot = Json.write(event.artists),
                        sourceKind = event.generatedKind,
                    ),
                )
                added++
            }
            return added
        }

        private suspend fun mergeCompounds(incoming: List<BackupCompound>): Int {
            var changed = 0
            for (rule in incoming) {
                if (rule.builtinId == null) {
                    if (compounds.remember(rule.displayName) >= 0) changed++
                } else if (!rule.enabled) {
                    val existing = compounds.observeRules().first().firstOrNull { it.builtinId == rule.builtinId }
                    if (existing != null && existing.enabled) {
                        compounds.remove(existing.id)
                        changed++
                    }
                }
            }
            return changed
        }

        private suspend fun applySettings(incoming: AppSettings) {
            val current = settings.settings.first()
            val folders = current.excludedFolders + incoming.excludedFolders
            folders.forEach { settings.setFolderIncluded(it, it !in incoming.excludedFolders) }
            val selected = current.selectedFolders + incoming.selectedFolders
            selected.forEach { settings.setFolderSelected(it, it in incoming.selectedFolders) }
            settings.setOnlySelectedFolders(incoming.onlySelectedFolders)
            settings.setMinTrackSeconds(incoming.minTrackSeconds)
            settings.setId3v2VersionForNewTags(incoming.id3v2VersionForNewTags)
            settings.setConfirmBeforeWrite(incoming.confirmBeforeWrite)
            settings.setLanguage(incoming.language)
            settings.setDynamicAccent(incoming.dynamicAccent)
            settings.setGapless(incoming.gapless)
            settings.setReplayGain(incoming.replayGain)
            settings.setCrossfade(incoming.crossfade)
            settings.setPlaybackBehavior(incoming.playbackBehavior)
            settings.setStats(incoming.stats)
            settings.setTheme(incoming.theme)
            settings.setFontPair(incoming.fontPair)
            settings.setWaveform(incoming.waveform)
            settings.setAnimatedBackground(incoming.animatedBackground)
            settings.setFolderCovers(incoming.folderCovers)
            settings.setEqualizer(incoming.equalizer)
            settings.setSound(incoming.sound)
            settings.setApproximateWordHighlight(incoming.approximateWordHighlight)
            settings.setRenameTemplate(incoming.renameTemplate)
            incoming.listSorts.forEach { (list, sort) -> settings.setListSort(list, sort) }
        }

        private fun tagValues(track: TrackIdentity) = stringList(track.artistTagValues)

        private fun stringList(json: String): List<String> =
            runCatching {
                (
                    Json.parse(
                        json,
                    ) as? List<*>
                ).orEmpty().filterIsInstance<String>()
            }.getOrDefault(emptyList())
    }
