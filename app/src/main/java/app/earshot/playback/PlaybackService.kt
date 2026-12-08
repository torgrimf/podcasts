package app.earshot.playback

import android.app.PendingIntent
import android.content.Intent
import android.net.Uri
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.CommandButton
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import app.earshot.MainActivity
import app.earshot.data.Prefs
import app.earshot.data.ProgressStore
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class PlaybackService : MediaSessionService() {
    private var session: MediaSession? = null
    private lateinit var player: ExoPlayer
    private val scope = MainScope()
    private var currentId: String? = null

    override fun onCreate() {
        super.onCreate()
        player = ExoPlayer.Builder(this)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_SPEECH)
                    .build(),
                /* handleAudioFocus = */ true,
            )
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_LOCAL)
            .build()
        player.setPlaybackSpeed(Prefs.speed)
        player.addListener(listener)

        val open = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        session = MediaSession.Builder(this, SessionPlayer(player))
            .setCallback(Callback())
            .setMediaButtonPreferences(skipButtons(Prefs.skipBackSeconds.value, Prefs.skipForwardSeconds.value))
            .setSessionActivity(open)
            .build()

        Playback.exo = player

        // Keep the notification's skip buttons in step with the settings.
        scope.launch {
            combine(Prefs.skipBackSeconds, Prefs.skipForwardSeconds, ::Pair).collect { (back, fwd) ->
                session?.setMediaButtonPreferences(skipButtons(back, fwd))
            }
        }
        scope.launch {
            while (isActive) {
                delay(5_000)
                if (player.isPlaying) save()
            }
        }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = session

    override fun onDestroy() {
        save()
        Playback.cancelSleep()
        Playback.exo = null
        scope.cancel()
        session?.run {
            player.release()
            release()
        }
        session = null
        super.onDestroy()
    }

    private fun save() {
        val item = player.currentMediaItem ?: return
        if (player.playbackState == Player.STATE_IDLE) return
        val dur = player.duration.takeIf { it != C.TIME_UNSET } ?: 0L
        ProgressStore.savePosition(item.mediaId, player.currentPosition, dur)
    }

    private fun skipButtons(backSeconds: Int, forwardSeconds: Int): List<CommandButton> {
        val backIcon = when (backSeconds) {
            5 -> CommandButton.ICON_SKIP_BACK_5
            10 -> CommandButton.ICON_SKIP_BACK_10
            15 -> CommandButton.ICON_SKIP_BACK_15
            30 -> CommandButton.ICON_SKIP_BACK_30
            else -> CommandButton.ICON_SKIP_BACK
        }
        val forwardIcon = when (forwardSeconds) {
            5 -> CommandButton.ICON_SKIP_FORWARD_5
            10 -> CommandButton.ICON_SKIP_FORWARD_10
            15 -> CommandButton.ICON_SKIP_FORWARD_15
            30 -> CommandButton.ICON_SKIP_FORWARD_30
            else -> CommandButton.ICON_SKIP_FORWARD
        }
        return listOf(
            CommandButton.Builder(backIcon)
                .setDisplayName("Back $backSeconds seconds")
                .setPlayerCommand(Player.COMMAND_SEEK_BACK)
                .setSlots(CommandButton.SLOT_BACK)
                .build(),
            CommandButton.Builder(forwardIcon)
                .setDisplayName("Forward $forwardSeconds seconds")
                .setPlayerCommand(Player.COMMAND_SEEK_FORWARD)
                .setSlots(CommandButton.SLOT_FORWARD)
                .build(),
        )
    }

    private val listener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) = save()

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO) {
                // The previous episode played to the end.
                currentId?.let { ProgressStore.setPlayed(it, true) }
            }
            if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO || reason == Player.MEDIA_ITEM_TRANSITION_REASON_SEEK) {
                // Moving to another episode in the queue: pick it up where you left it.
                mediaItem?.let { item ->
                    val pos = ProgressStore.resumePosition(item.mediaId)
                    if (pos > 0 && player.currentPosition < 1_000) player.seekTo(pos)
                }
            }
            currentId = mediaItem?.mediaId
            mediaItem?.let(ProgressStore::setLastPlayed)
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            if (playbackState == Player.STATE_ENDED) {
                player.currentMediaItem?.let { ProgressStore.setPlayed(it.mediaId, true) }
            }
        }

        override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
            if (!playWhenReady && reason == Player.PLAY_WHEN_READY_CHANGE_REASON_END_OF_MEDIA_ITEM) {
                // "Sleep at end of episode" fired.
                Playback.cancelSleep()
            }
        }
    }

    /**
     * What the outside world (notification, lock screen, headphones, watch) controls.
     * Skips use the lengths from settings, and next/previous can be turned into skips so
     * headphone swipes don't change the episode.
     */
    private class SessionPlayer(player: Player) : ForwardingPlayer(player) {
        private val skipCommands = intArrayOf(
            COMMAND_SEEK_TO_NEXT, COMMAND_SEEK_TO_NEXT_MEDIA_ITEM,
            COMMAND_SEEK_TO_PREVIOUS, COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM,
        )
        private val remap get() = Prefs.headphoneSkips.value

        override fun getSeekBackIncrement(): Long = Prefs.skipBackSeconds.value * 1000L
        override fun getSeekForwardIncrement(): Long = Prefs.skipForwardSeconds.value * 1000L

        override fun seekBack() {
            val p = wrappedPlayer
            p.seekTo((p.currentPosition - seekBackIncrement).coerceAtLeast(0))
        }

        override fun seekForward() {
            val p = wrappedPlayer
            val target = p.currentPosition + seekForwardIncrement
            val dur = p.duration
            p.seekTo(if (dur != C.TIME_UNSET) target.coerceAtMost(dur) else target)
        }

        override fun seekToNext() = if (remap) seekForward() else super.seekToNext()
        override fun seekToNextMediaItem() = if (remap) seekForward() else super.seekToNextMediaItem()
        override fun seekToPrevious() = if (remap) seekBack() else super.seekToPrevious()
        override fun seekToPreviousMediaItem() = if (remap) seekBack() else super.seekToPreviousMediaItem()

        override fun getAvailableCommands(): Player.Commands {
            val base = super.getAvailableCommands()
            return if (remap) base.buildUpon().addAll(*skipCommands).build() else base
        }

        override fun isCommandAvailable(command: Int): Boolean =
            (remap && command in skipCommands) || super.isCommandAvailable(command)
    }

    private inner class Callback : MediaSession.Callback {
        /** Items from the UI carry the file URI in their media id. */
        override fun onAddMediaItems(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            mediaItems: MutableList<MediaItem>,
        ): ListenableFuture<MutableList<MediaItem>> = Futures.immediateFuture(
            mediaItems.map { item ->
                if (item.localConfiguration != null) item
                else item.buildUpon().setUri(Uri.parse(item.mediaId)).build()
            }.toMutableList()
        )

        @Deprecated("Deprecated in Java")
        override fun onPlaybackResumption(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
        ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> {
            val last = ProgressStore.lastPlayed()
                ?: return Futures.immediateFailedFuture(UnsupportedOperationException("nothing to resume"))
            return Futures.immediateFuture(
                MediaSession.MediaItemsWithStartPosition(listOf(last), 0, ProgressStore.resumePosition(last.mediaId))
            )
        }
    }
}

/**
 * Direct access to the player for things only this app does: a real "next episode"
 * (headphone next is turned into a skip) and the sleep timer, which keeps working with
 * the app closed.
 */
object Playback {
    internal var exo: ExoPlayer? = null
    private val scope = MainScope()
    private var job: Job? = null

    /** Moves to the next item in the queue. Returns false when there is none. */
    fun skipToNextInQueue(): Boolean {
        val p = exo ?: return false
        if (!p.hasNextMediaItem()) return false
        p.currentMediaItem?.let { item ->
            val dur = p.duration.takeIf { it != C.TIME_UNSET } ?: 0L
            ProgressStore.savePosition(item.mediaId, p.currentPosition, dur)
        }
        p.seekToNextMediaItem()
        return true
    }

    /** Epoch millis when playback will pause, or [END_OF_EPISODE], or null when off. */
    private val _sleepEndsAt = MutableStateFlow<Long?>(null)
    val sleepEndsAt: StateFlow<Long?> = _sleepEndsAt.asStateFlow()

    const val END_OF_EPISODE = -1L

    fun sleepIn(minutes: Int) {
        cancelSleep()
        val p = exo ?: return
        val end = System.currentTimeMillis() + minutes * 60_000L
        _sleepEndsAt.value = end
        job = scope.launch {
            delay(end - System.currentTimeMillis())
            p.pause()
            _sleepEndsAt.value = null
        }
    }

    fun sleepAtEndOfEpisode() {
        cancelSleep()
        val p = exo ?: return
        p.pauseAtEndOfMediaItems = true
        _sleepEndsAt.value = END_OF_EPISODE
    }

    fun cancelSleep() {
        job?.cancel()
        job = null
        exo?.pauseAtEndOfMediaItems = false
        _sleepEndsAt.value = null
    }
}
