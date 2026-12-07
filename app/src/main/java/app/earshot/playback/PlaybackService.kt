package app.earshot.playback

import android.app.PendingIntent
import android.content.Intent
import android.net.Uri
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.CommandButton
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import app.earshot.MainActivity
import app.earshot.data.Prefs
import app.earshot.data.ProgressStore
import com.google.common.collect.ImmutableList
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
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
            .setSeekBackIncrementMs(SEEK_BACK_MS)
            .setSeekForwardIncrementMs(SEEK_FORWARD_MS)
            .build()
        player.setPlaybackSpeed(Prefs.speed)
        player.addListener(listener)

        val back = CommandButton.Builder(CommandButton.ICON_SKIP_BACK_10)
            .setDisplayName("Back 10 seconds")
            .setPlayerCommand(Player.COMMAND_SEEK_BACK)
            .setSlots(CommandButton.SLOT_BACK)
            .build()
        val forward = CommandButton.Builder(CommandButton.ICON_SKIP_FORWARD_30)
            .setDisplayName("Forward 30 seconds")
            .setPlayerCommand(Player.COMMAND_SEEK_FORWARD)
            .setSlots(CommandButton.SLOT_FORWARD)
            .build()

        val open = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        session = MediaSession.Builder(this, player)
            .setCallback(Callback())
            .setMediaButtonPreferences(ImmutableList.of(back, forward))
            .setSessionActivity(open)
            .build()

        Sleep.player = player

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
        Sleep.cancel()
        Sleep.player = null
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

    private val listener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) = save()

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO) {
                // The previous episode played to the end.
                currentId?.let { ProgressStore.setPlayed(it, true) }
                mediaItem?.let { item ->
                    val pos = ProgressStore.resumePosition(item.mediaId)
                    if (pos > 0) player.seekTo(pos)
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
                Sleep.cancel()
            }
        }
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

    companion object {
        const val SEEK_BACK_MS = 10_000L
        const val SEEK_FORWARD_MS = 30_000L
    }
}

/** Sleep timer. Lives alongside the player so it keeps working with the app closed. */
object Sleep {
    internal var player: ExoPlayer? = null
    private val scope = MainScope()
    private var job: kotlinx.coroutines.Job? = null

    /** Epoch millis when playback will pause, or [END_OF_EPISODE], or null when off. */
    private val _endsAt = MutableStateFlow<Long?>(null)
    val endsAt: StateFlow<Long?> = _endsAt.asStateFlow()

    const val END_OF_EPISODE = -1L

    fun start(minutes: Int) {
        cancel()
        val p = player ?: return
        val end = System.currentTimeMillis() + minutes * 60_000L
        _endsAt.value = end
        job = scope.launch {
            delay(end - System.currentTimeMillis())
            p.pause()
            _endsAt.value = null
        }
    }

    fun endOfEpisode() {
        cancel()
        val p = player ?: return
        p.pauseAtEndOfMediaItems = true
        _endsAt.value = END_OF_EPISODE
    }

    fun cancel() {
        job?.cancel()
        job = null
        player?.pauseAtEndOfMediaItems = false
        _endsAt.value = null
    }
}
