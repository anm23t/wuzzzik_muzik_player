package org.muzzzlo.player.core.playback

import android.content.ComponentName
import android.content.Context
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.muzzzlo.player.core.model.DispatcherProvider
import org.muzzzlo.player.core.model.LibraryRepository
import org.muzzzlo.player.core.model.PlayerController
import org.muzzzlo.player.core.model.PlayerState
import org.muzzzlo.player.core.model.QueueSnapshot
import org.muzzzlo.player.core.model.RepeatMode
import org.muzzzlo.player.core.model.Track
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.random.Random

/** Talks to [PlaybackService] through a [MediaController] and exposes the player as [PlayerState]. */
@Singleton
internal class MediaControllerPlayer
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
        private val library: LibraryRepository,
        private val store: PlaybackStateStore,
        private val dispatchers: DispatcherProvider,
    ) : PlayerController {
        private val scope = CoroutineScope(SupervisorJob() + dispatchers.main)
        private val _state = MutableStateFlow(PlayerState())
        override val state: StateFlow<PlayerState> = _state.asStateFlow()

        /** Reconnects when the service has ended, so commands never go to a dead controller (task 2.6.2). */
        private val connection: ControllerConnection<MediaController> =
            ControllerConnection(
                connector = { onResult -> buildController(context, controllerListener, onResult) },
                isAlive = MediaController::isConnected,
                release = MediaController::release,
                onConnected = ::onControllerConnected,
                onLost = { player ->
                    // The service ended: nothing plays any more; the track stays on screen until the next connection.
                    player.removeListener(listener)
                    positionJob?.cancel()
                    restored = false
                    _state.update { it.copy(isPlaying = false) }
                },
            )
        private var positionJob: Job? = null
        private val errorSkips = ErrorSkips()

        /** Saving starts only after the previous run was restored, otherwise an empty queue would overwrite it. */
        private var restored = false

        /**
         * Track ids in the order the queue had before shuffle reordered it (task 2.5.3); null while the queue is in
         * that order. Shuffle on and this set always go together: [syncShuffleOrder] keeps them so.
         */
        private var originalIds: List<Long>? = null

        private val listener =
            object : Player.Listener {
                override fun onEvents(
                    player: Player,
                    events: Player.Events,
                ) {
                    if (events.contains(Player.EVENT_SHUFFLE_MODE_ENABLED_CHANGED)) syncShuffleOrder(player)
                    publish(player, queueChanged = events.contains(Player.EVENT_TIMELINE_CHANGED))
                    if (restored && PERSISTED_EVENTS.any(events::contains)) save(player)
                }

                override fun onPlayerError(error: PlaybackException) {
                    connection.current?.moveOnFromBrokenTrack(errorSkips)
                }

                override fun onIsPlayingChanged(isPlaying: Boolean) {
                    positionJob?.cancel()
                    if (isPlaying) positionJob = scope.launch { trackPosition() }
                }
            }

        private val controllerListener: MediaController.Listener =
            object : MediaController.Listener {
                override fun onDisconnected(controller: MediaController) = connection.onDisconnected(controller)
            }

        override fun connect() = connection.send { }

        private fun onControllerConnected(player: MediaController) {
            player.addListener(listener)
            publish(player, queueChanged = true)
            if (player.isPlaying) positionJob = scope.launch { trackPosition() }
            scope.launch { restoreThenRunCommands(player) }
        }

        private suspend fun restoreThenRunCommands(player: MediaController) {
            restoreIfStillEmpty(
                isEmpty = { player.mediaItemCount == 0 },
                load = { loadSavedQueue(store, library) },
                apply = { applySavedQueue(player, it) },
            )
            // Lost while restoring: the next connection restores again.
            if (connection.current !== player) return
            restored = true
            connection.onReady()
        }

        private fun applySavedQueue(
            player: Player,
            queue: ResumedQueue,
        ) {
            // The saved queue is already in play order; with the original order known, nothing is reshuffled.
            originalIds = queue.originalIds
            player.shuffleModeEnabled = queue.shuffleEnabled
            player.repeatMode = queue.repeatMode.toPlayerMode()
            player.setMediaItems(queue.tracks.map(Track::toMediaItem), queue.startIndex, queue.startPositionMs)
            player.prepare()
        }

        override fun play(
            tracks: List<Track>,
            startIndex: Int,
            playlistId: Long?,
            generatedKind: String?,
        ) = connection.send { player ->
            errorSkips.reset()
            val items = tracks.map { it.toMediaItem(playlistId, generatedKind) }
            if (player.shuffleModeEnabled) {
                // A new queue with shuffle on: the chosen track first, the rest shuffled.
                originalIds = tracks.map { it.id }
                val order = QueueShuffle.shuffledOrder(items.size, startIndex, Random.Default)
                player.setMediaItems(order.map(items::get), 0, 0)
            } else {
                player.setMediaItems(items, startIndex, 0)
            }
            player.prepare()
            player.play()
        }

        override fun saveQueue(): QueueSnapshot? {
            val player = connection.current ?: return null
            if (player.mediaItemCount == 0) return null
            return SavedQueue(
                items = (0 until player.mediaItemCount).map(player::getMediaItemAt),
                index = player.currentMediaItemIndex,
                positionMs = player.currentPosition.coerceAtLeast(0),
                playing = player.playWhenReady,
                originalIds = originalIds,
            )
        }

        override fun loadAlone(track: Track) =
            connection.send { player ->
                errorSkips.reset()
                originalIds = null
                player.setMediaItems(listOf(track.toMediaItem()), 0, 0)
                player.prepare()
                player.pause()
            }

        override fun restoreQueue(snapshot: QueueSnapshot) =
            connection.send { player ->
                val saved = snapshot as? SavedQueue ?: return@send
                errorSkips.reset()
                // Set as they were: the order is already the play order, so shuffle on does not mix it again.
                originalIds = saved.originalIds
                player.setMediaItems(saved.items, saved.index, saved.positionMs)
                player.prepare()
                if (saved.playing) player.play() else player.pause()
            }

        override fun togglePlayPause() = connection.send { if (it.isPlaying) it.pause() else it.play() }

        override fun next() = connection.send { it.seekToNextMediaItem() }

        override fun previous() = connection.send { it.seekToPreviousMediaItem() }

        override fun seekTo(positionMs: Long) = connection.send { it.seekTo(positionMs) }

        override fun playNext(track: Track) =
            connection.send { player ->
                if (player.mediaItemCount == 0) {
                    play(listOf(track), 0)
                } else {
                    player.addMediaItem(player.currentMediaItemIndex + 1, track.toMediaItem())
                }
            }

        override fun addToQueue(track: Track) =
            connection.send { player ->
                if (player.mediaItemCount == 0) play(listOf(track), 0) else player.addMediaItem(track.toMediaItem())
            }

        override fun skipTo(index: Int) =
            connection.send {
                if (index in 0 until it.mediaItemCount) {
                    errorSkips.reset()
                    it.seekTo(index, 0)
                    it.play()
                }
            }

        override fun moveQueueItem(
            from: Int,
            to: Int,
        ) = connection.send {
            if (from in 0 until it.mediaItemCount && to in 0 until it.mediaItemCount) it.moveMediaItem(from, to)
        }

        override fun removeQueueItem(index: Int) =
            connection.send {
                if (index in 0 until it.mediaItemCount) it.removeMediaItem(index)
            }

        override fun toggleShuffle() = connection.send { it.shuffleModeEnabled = !it.shuffleModeEnabled }

        /**
         * Reorders the queue after the shuffle flag changed, whoever changed it (this app or a Bluetooth control).
         * Does nothing when the queue already matches the flag, for example right after [applySavedQueue].
         */
        private fun syncShuffleOrder(player: Player) {
            val ids = player.queueIds()
            val current = player.currentMediaItemIndex
            val original = originalIds
            val nonStop = player.nonStopIndices()
            when {
                player.shuffleModeEnabled && original == null -> {
                    originalIds = ids
                    player.applyOrder(QueueShuffle.shuffledOrder(ids.size, current, Random.Default, nonStop))
                }
                !player.shuffleModeEnabled && original != null -> {
                    originalIds = null
                    player.applyOrder(QueueShuffle.unshuffledOrder(ids, current, original, nonStop))
                }
            }
        }

        override fun cycleRepeatMode() =
            connection.send {
                it.repeatMode =
                    when (it.repeatMode.toRepeatMode()) {
                        RepeatMode.OFF -> Player.REPEAT_MODE_ALL
                        RepeatMode.ALL -> Player.REPEAT_MODE_ONE
                        RepeatMode.ONE -> Player.REPEAT_MODE_OFF
                    }
            }

        private suspend fun trackPosition() {
            var ticks = 0
            while (true) {
                connection.current?.let { player ->
                    updatePosition(player)
                    if (restored && ++ticks % SAVE_EVERY_TICKS == 0) save(player)
                }
                delay(POSITION_INTERVAL_MS)
                // This job lives only while the player plays: a whole interval of sound means the file is fine.
                errorSkips.reset()
            }
        }

        private fun updatePosition(player: Player) =
            _state.update {
                it.copy(
                    positionMs = player.currentPosition.coerceAtLeast(0),
                    durationMs = durationOf(player, it.currentTrack),
                    speed = player.playbackParameters.speed,
                )
            }

        private fun publish(
            player: Player,
            queueChanged: Boolean,
        ) {
            val previous = _state.value
            val queue =
                if (queueChanged) {
                    (0 until player.mediaItemCount).mapNotNull { player.getMediaItemAt(it).toTrack() }
                } else {
                    previous.queue
                }
            val nonStopIndices =
                if (queueChanged) {
                    player.nonStopIndices()
                } else {
                    previous.nonStopIndices
                }
            val current = player.currentMediaItem?.toTrack()
            _state.value =
                PlayerState(
                    currentTrack = current,
                    isPlaying = player.isPlaying,
                    positionMs = player.currentPosition.coerceAtLeast(0),
                    durationMs = durationOf(player, current),
                    hasNext = player.hasNextMediaItem(),
                    hasPrevious = player.hasPreviousMediaItem(),
                    queue = queue,
                    nonStopIndices = nonStopIndices,
                    currentIndex = if (current == null) -1 else player.currentMediaItemIndex,
                    shuffleEnabled = player.shuffleModeEnabled,
                    repeatMode = player.repeatMode.toRepeatMode(),
                    problem = player.playerError?.let { PlaybackProblems.of(it.errorCode) },
                    speed = player.playbackParameters.speed,
                )
        }

        private fun save(player: Player) {
            val ids = (0 until player.mediaItemCount).mapNotNull { player.getMediaItemAt(it).toTrack()?.id }
            val snapshot =
                SavedPlayback(
                    trackIds = ids,
                    index = player.currentMediaItemIndex,
                    positionMs = player.currentPosition.coerceAtLeast(0),
                    shuffleEnabled = player.shuffleModeEnabled,
                    repeatMode = player.repeatMode.toRepeatMode(),
                    originalIds = originalIds,
                )
            scope.launch { withContext(dispatchers.io) { store.save(snapshot) } }
        }

        private companion object {
            const val POSITION_INTERVAL_MS = 500L
            const val SAVE_EVERY_TICKS = 10

            val PERSISTED_EVENTS =
                intArrayOf(
                    Player.EVENT_TIMELINE_CHANGED,
                    Player.EVENT_MEDIA_ITEM_TRANSITION,
                    Player.EVENT_SHUFFLE_MODE_ENABLED_CHANGED,
                    Player.EVENT_REPEAT_MODE_CHANGED,
                    Player.EVENT_PLAY_WHEN_READY_CHANGED,
                )
        }
    }

/** Connects to [PlaybackService] and reports the controller, or why it could not connect. */
private fun buildController(
    context: Context,
    listener: MediaController.Listener,
    onResult: (Result<MediaController>) -> Unit,
) {
    val token = SessionToken(context, ComponentName(context, PlaybackService::class.java))
    val future = MediaController.Builder(context, token).setListener(listener).buildAsync()
    future.addListener({ onResult(runCatching { future.get() }) }, Runnable::run)
}

/** The saved queue with the tracks still in the library, ready to resume; null when there is none. */
internal suspend fun loadSavedQueue(
    store: PlaybackStateStore,
    library: LibraryRepository,
): ResumedQueue? {
    val saved = store.load() ?: return null
    return resumedQueue(saved, library.tracksByIds(saved.trackIds))
}

/**
 * A broken file must not stop the queue: moves on to the next track, playing or paused as before. When there is
 * nowhere left to go, the message about the file stays.
 */
private fun Player.moveOnFromBrokenTrack(skips: ErrorSkips) {
    when (skips.onError(hasNextMediaItem(), mediaItemCount)) {
        AfterError.SKIP -> {
            seekToNextMediaItem()
            prepare()
        }
        AfterError.STOP -> pause()
        AfterError.STAY -> Unit
    }
}

/** Id of a queue item not made by this app; such items never match an original position. */
private const val UNKNOWN_ID = -1L

private fun Player.queueIds(): List<Long> =
    (0 until mediaItemCount).map { getMediaItemAt(it).toTrack()?.id ?: UNKNOWN_ID }

/** Indices of the items non-stop added. */
private fun Player.nonStopIndices(): Set<Int> =
    (0 until mediaItemCount).filterTo(HashSet()) { getMediaItemAt(it).isNonStop() }

/**
 * Puts the items in [order] (old indices) without touching the playing item: it is moved, everything around it is
 * replaced, so playback goes on.
 */
private fun Player.applyOrder(order: List<Int>) {
    if (order.size != mediaItemCount || order == order.indices.toList()) return
    val items = order.map(::getMediaItemAt)
    val target = order.indexOf(currentMediaItemIndex)
    if (target < 0) {
        replaceMediaItems(0, items.size, items)
        return
    }
    moveMediaItem(currentMediaItemIndex, target)
    val after = target + 1
    if (after < items.size) replaceMediaItems(after, items.size, items.subList(after, items.size))
    if (target > 0) replaceMediaItems(0, target, items.subList(0, target))
}

/** What [MediaControllerPlayer.saveQueue] keeps: the items with their marks and the place in them. */
private class SavedQueue(
    val items: List<MediaItem>,
    val index: Int,
    val positionMs: Long,
    val playing: Boolean,
    val originalIds: List<Long>?,
) : QueueSnapshot

/** The length of the current item: the player's once known, the library's before. */
private fun durationOf(
    player: Player,
    track: Track?,
): Long = player.duration.takeIf { it > 0 } ?: track?.durationMs ?: 0

internal fun Int.toRepeatMode() =
    when (this) {
        Player.REPEAT_MODE_ALL -> RepeatMode.ALL
        Player.REPEAT_MODE_ONE -> RepeatMode.ONE
        else -> RepeatMode.OFF
    }

internal fun RepeatMode.toPlayerMode() =
    when (this) {
        RepeatMode.ALL -> Player.REPEAT_MODE_ALL
        RepeatMode.ONE -> Player.REPEAT_MODE_ONE
        RepeatMode.OFF -> Player.REPEAT_MODE_OFF
    }
