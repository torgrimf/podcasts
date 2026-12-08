package app.earshot.playback

import android.content.ComponentName
import android.content.Context
import android.net.Uri
import androidx.core.content.ContextCompat
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class PlayerState(
    val mediaId: String? = null,
    val title: String = "",
    val artist: String = "",
    val artworkUri: Uri? = null,
    val isPlaying: Boolean = false,
    val buffering: Boolean = false,
    val positionMs: Long = 0,
    val durationMs: Long = 0,
    val speed: Float = 1f,
    /** Everything in the player's playlist; [index] is the one playing. */
    val queue: List<QueueItem> = emptyList(),
    val index: Int = 0,
)

data class QueueItem(val id: String, val title: String, val artist: String, val artworkUri: Uri?)

/** Talks to [PlaybackService] through a MediaController and exposes its state to the UI. */
class PlayerConnection(context: Context, scope: CoroutineScope) {
    private var controller: MediaController? = null
    private val future = MediaController.Builder(
        context, SessionToken(context, ComponentName(context, PlaybackService::class.java))
    ).buildAsync()

    private val _state = MutableStateFlow(PlayerState())
    val state: StateFlow<PlayerState> = _state.asStateFlow()

    private var pending: ((MediaController) -> Unit)? = null

    init {
        future.addListener({
            val c = runCatching { future.get() }.getOrNull() ?: return@addListener
            controller = c
            c.addListener(object : Player.Listener {
                override fun onEvents(player: Player, events: Player.Events) = refresh()
            })
            pending?.invoke(c)
            pending = null
            refresh()
        }, ContextCompat.getMainExecutor(context))

        scope.launch {
            while (isActive) {
                delay(if (_state.value.isPlaying) 250 else 1000)
                refresh()
            }
        }
    }

    private fun refresh() {
        val c = controller ?: return
        val item = c.currentMediaItem
        val m = item?.mediaMetadata
        _state.value = PlayerState(
            mediaId = item?.mediaId,
            title = m?.title?.toString() ?: "",
            artist = m?.artist?.toString() ?: "",
            artworkUri = m?.artworkUri,
            isPlaying = c.isPlaying,
            buffering = c.playbackState == Player.STATE_BUFFERING && c.playWhenReady,
            positionMs = c.currentPosition.coerceAtLeast(0),
            durationMs = c.duration.takeIf { it != C.TIME_UNSET }?.coerceAtLeast(0) ?: 0,
            speed = c.playbackParameters.speed,
            queue = List(c.mediaItemCount) { i ->
                val q = c.getMediaItemAt(i)
                QueueItem(
                    id = q.mediaId,
                    title = q.mediaMetadata.title?.toString() ?: "",
                    artist = q.mediaMetadata.artist?.toString() ?: "",
                    artworkUri = q.mediaMetadata.artworkUri,
                )
            },
            index = c.currentMediaItemIndex,
        )
    }

    private fun withController(block: (MediaController) -> Unit) {
        val c = controller
        if (c != null) block(c) else pending = block
    }

    fun play(items: List<MediaItem>, startPositionMs: Long) = withController { c ->
        c.setMediaItems(items, 0, startPositionMs)
        c.prepare()
        c.play()
    }

    fun playPause() = withController { c ->
        if (c.isPlaying) {
            c.pause()
        } else {
            if (c.playbackState == Player.STATE_ENDED) c.seekTo(0)
            if (c.playbackState == Player.STATE_IDLE) c.prepare()
            c.play()
        }
    }

    fun seekTo(ms: Long) = withController { it.seekTo(ms); refresh() }
    fun seekBack() = withController { it.seekBack(); refresh() }
    fun seekForward() = withController { it.seekForward(); refresh() }
    fun setSpeed(speed: Float) = withController { it.setPlaybackSpeed(speed); refresh() }

    fun jumpTo(index: Int, positionMs: Long) = withController { it.seekTo(index, positionMs); it.play(); refresh() }
    fun removeAt(index: Int) = withController { it.removeMediaItem(index); refresh() }
    fun addNext(item: MediaItem) = withController { c ->
        c.addMediaItem((c.currentMediaItemIndex + 1).coerceAtMost(c.mediaItemCount), item)
        refresh()
    }
    fun addToEnd(item: MediaItem) = withController { it.addMediaItem(item); refresh() }

    fun release() {
        MediaController.releaseFuture(future)
        controller = null
    }
}
