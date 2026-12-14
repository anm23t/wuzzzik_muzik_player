package org.muzzzlo.player.core.playback

import android.content.Intent
import android.os.Handler
import android.os.Looper
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSession.MediaItemsWithStartPosition
import androidx.media3.session.MediaSessionService
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.SettableFuture
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.muzzzlo.player.core.model.AccentRepository
import org.muzzzlo.player.core.model.CoverRepository
import org.muzzzlo.player.core.model.LibraryRepository
import org.muzzzlo.player.core.model.ListenRecorder
import org.muzzzlo.player.core.model.LoudnessRepository
import org.muzzzlo.player.core.model.LoudnessScheduler
import org.muzzzlo.player.core.model.NonStopSource
import org.muzzzlo.player.core.model.NowPlayingWidget
import org.muzzzlo.player.core.model.PlaybackBehaviorSettings
import org.muzzzlo.player.core.model.ReplayGainMode
import org.muzzzlo.player.core.model.SettingsRepository
import org.muzzzlo.player.core.model.SleepTimer
import org.muzzzlo.player.core.model.TrackVolumeRepository
import javax.inject.Inject

/**
 * Owns the player and the media session. The player is a [CrossfadePlayer] over two ExoPlayers; Media3 provides the
 * notification, lock screen controls and headset buttons. The home screen widget follows the player through
 * [WidgetDriver] (task 2.8.6); a play command with an empty player resumes the saved queue.
 */
@AndroidEntryPoint
@androidx.annotation.OptIn(UnstableApi::class)
class PlaybackService : MediaSessionService() {
    @Inject lateinit var settings: SettingsRepository

    @Inject lateinit var listenRecorder: ListenRecorder

    @Inject lateinit var sleepTimer: SleepTimer

    @Inject lateinit var trackVolumes: TrackVolumeRepository

    @Inject lateinit var loudness: LoudnessRepository

    @Inject lateinit var loudnessScheduler: LoudnessScheduler

    @Inject lateinit var nonStopSource: NonStopSource

    @Inject lateinit var widget: NowPlayingWidget

    @Inject lateinit var accents: AccentRepository

    @Inject lateinit var covers: CoverRepository

    @Inject lateinit var library: LibraryRepository

    @Inject internal lateinit var playbackStore: PlaybackStateStore

    private var session: MediaSession? = null
    private var headsetResumer: HeadsetResumer? = null
    private var listenTracker: ListenTracker? = null
    private var sleepTimerDriver: SleepTimerDriver? = null
    private var nonStopDriver: NonStopDriver? = null
    private var widgetDriver: WidgetDriver? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override fun onCreate() {
        super.onCreate()
        // One quick DataStore read so the very first track already follows the settings.
        val initial = runBlocking { settings.settings.first() }
        val renderers = List(DECKS) { AudioRenderersFactory(this, initial.gapless, initial.replayGain) }
        renderers.forEach { it.equalizer.settings = initial.equalizer }
        scope.launch {
            // Both decks play through their own equalizer, so a crossfade keeps the same sound.
            settings.settings
                .map { it.equalizer to it.replayGain.clipProtection }
                .distinctUntilChanged()
                .collect { (equalizer, clipProtection) ->
                    renderers.forEach {
                        it.equalizer.settings = equalizer
                        it.equalizer.clipProtection = clipProtection
                    }
                }
        }
        scope.launch {
            settings.settings.map { it.gapless }.distinctUntilChanged().collect { gapless ->
                renderers.forEach { it.gapless = gapless }
            }
        }
        scope.launch {
            settings.settings
                .map { it.replayGain }
                .distinctUntilChanged()
                .collect { replayGain -> renderers.forEach { it.replayGain.settings = replayGain } }
        }
        scope.launch {
            trackVolumes.observeOffsets().distinctUntilChanged().collect { offsets ->
                renderers.forEach { it.replayGain.volumeOffsets = offsets }
            }
        }
        val player = CrossfadePlayer(this, renderers.map(::buildDeck), Looper.getMainLooper())
        player.crossfade = initial.crossfade
        scope.launch(Dispatchers.Main) {
            settings.settings.map { it.crossfade }.distinctUntilChanged().collect { player.crossfade = it }
        }
        player.sound = initial.sound.toPlaybackParameters()
        scope.launch(Dispatchers.Main) {
            settings.settings.map { it.sound.toPlaybackParameters() }.distinctUntilChanged().collect {
                player.sound = it
            }
        }
        val resumer = HeadsetResumer(this, player, Handler(Looper.getMainLooper()))
        resumer.start()
        headsetResumer = resumer
        listenTracker = ListenTracker(player, listenRecorder).also(ListenTracker::start)
        val driver = SleepTimerDriver(player, sleepTimer, Handler(Looper.getMainLooper())).also(SleepTimerDriver::start)
        sleepTimerDriver = driver
        scope.launch(Dispatchers.Main) { sleepTimer.mode.collect(driver::onModeChanged) }
        applyBehavior(initial.playbackBehavior, player, renderers, resumer)
        scope.launch(Dispatchers.Main) {
            settings.settings.map { it.playbackBehavior }.distinctUntilChanged().collect {
                applyBehavior(it, player, renderers, resumer)
            }
        }
        followLoudness(player, renderers, initial.replayGain.mode)
        session = MediaSession.Builder(this, player).setCallback(ResumingCallback(player)).build()
        val mainScope = CoroutineScope(scope.coroutineContext + Dispatchers.Main)
        val nonStop = NonStopDriver(player, nonStopSource, mainScope).also(NonStopDriver::start)
        nonStopDriver = nonStop
        mainScope.launch {
            settings.settings.map { it.nonStop }.distinctUntilChanged().collect { nonStop.enabled = it }
        }
        widgetDriver = WidgetDriver(player, settings, accents, covers, widget, mainScope).also(WidgetDriver::start)
        setMediaNotificationProvider(
            DefaultMediaNotificationProvider(this).apply { setSmallIcon(R.drawable.ic_notification) },
        )
    }

    /** Gives the measured loudness to the decks and asks for the missing ones (tasks 2.10.2 and 2.10.3). */
    private fun followLoudness(
        player: CrossfadePlayer,
        renderers: List<AudioRenderersFactory>,
        initialMode: ReplayGainMode,
    ) {
        val driver = LoudnessDriver(loudnessScheduler).apply { mode = initialMode }
        player.addListener(driver)
        scope.launch(Dispatchers.Main) {
            settings.settings.map { it.replayGain.mode }.distinctUntilChanged().collect { driver.mode = it }
        }
        scope.launch(Dispatchers.Main) {
            loudness.observeMeasured().distinctUntilChanged().collect { gains ->
                driver.measured = gains.keys
                renderers.forEach { it.replayGain.measuredGains = gains }
            }
        }
        scope.launch(Dispatchers.Main) {
            loudness.observeFailedIds().distinctUntilChanged().collect { driver.failed = it }
        }
    }

    private fun applyBehavior(
        behavior: PlaybackBehaviorSettings,
        player: CrossfadePlayer,
        renderers: List<AudioRenderersFactory>,
        resumer: HeadsetResumer,
    ) {
        player.transientFocus = behavior.transientFocus
        resumer.enabled = behavior.resumeOnHeadset
        renderers.forEach { it.silenceTrim.enabled = behavior.skipSilence }
    }

    /**
     * One deck of [CrossfadePlayer]. Audio focus is off here: the crossfade player holds it for both decks, otherwise
     * the decks would take it from each other.
     */
    private fun buildDeck(renderers: AudioRenderersFactory): ExoPlayer =
        ExoPlayer.Builder(this, renderers)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                    .build(),
                // handleAudioFocus =
                false,
            )
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_LOCAL)
            .build()

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = session

    override fun onTaskRemoved(rootIntent: Intent?) {
        val player = session?.player
        if (player == null || !player.playWhenReady || player.mediaItemCount == 0) stopSelf()
    }

    /**
     * Resumes the saved queue when a play command finds the player empty: the play button of the widget or a headset
     * after the process was killed (task 2.8.6). The app restores the queue itself when it connects
     * ([MediaControllerPlayer]); then the player is not empty and this is not asked.
     */
    private inner class ResumingCallback(
        private val player: CrossfadePlayer,
    ) : MediaSession.Callback {
        override fun onPlaybackResumption(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
        ): ListenableFuture<MediaItemsWithStartPosition> {
            val future = SettableFuture.create<MediaItemsWithStartPosition>()
            scope.launch(Dispatchers.Main) {
                val queue = runCatching { loadSavedQueue(playbackStore, library) }.getOrNull()
                if (queue == null) {
                    future.setException(UnsupportedOperationException("No saved queue"))
                    return@launch
                }
                player.shuffleModeEnabled = queue.shuffleEnabled
                player.repeatMode = queue.repeatMode.toPlayerMode()
                future.set(
                    MediaItemsWithStartPosition(
                        queue.tracks.map { it.toMediaItem() },
                        queue.startIndex,
                        queue.startPositionMs,
                    ),
                )
            }
            return future
        }
    }

    override fun onDestroy() {
        widgetDriver?.stop()
        widgetDriver = null
        listenTracker?.stop()
        listenTracker = null
        sleepTimerDriver?.stop()
        sleepTimerDriver = null
        nonStopDriver?.stop()
        nonStopDriver = null
        // The timer belongs to this playback; a new service starts without one.
        sleepTimer.cancel()
        headsetResumer?.stop()
        headsetResumer = null
        session?.run {
            player.release()
            release()
        }
        session = null
        scope.cancel()
        super.onDestroy()
    }

    private companion object {
        const val DECKS = 2
    }
}
