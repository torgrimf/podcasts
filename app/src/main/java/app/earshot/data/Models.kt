package app.earshot.data

import android.net.Uri
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import java.io.File

/** A folder of audio files. */
data class Show(
    val id: String,
    val title: String,
    val artPath: String?,
    val episodes: List<Episode>,
)

/** One audio file. [id] is its document URI. */
data class Episode(
    val id: String,
    val showId: String,
    val title: String,
    val fileName: String,
    val durationMs: Long,
    val modified: Long,
)

data class Progress(
    val positionMs: Long,
    val durationMs: Long,
    val played: Boolean,
    val updatedAt: Long,
) {
    val fraction: Float
        get() = if (durationMs > 0) (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f
    val inProgress: Boolean get() = !played && positionMs > 1_000
}

/** A folder the user granted access to. */
data class Folder(val uri: String, val name: String)

fun Show.artUri(): Uri? = artPath?.let { Uri.fromFile(File(it)) }

fun Episode.toMediaItem(show: Show): MediaItem =
    MediaItem.Builder()
        .setMediaId(id)
        .setUri(Uri.parse(id))
        .setMediaMetadata(
            MediaMetadata.Builder()
                .setTitle(title)
                .setArtist(show.title)
                .setAlbumTitle(show.title)
                .setArtworkUri(show.artUri())
                .setIsPlayable(true)
                .setIsBrowsable(false)
                .setMediaType(MediaMetadata.MEDIA_TYPE_PODCAST_EPISODE)
                .build()
        )
        .build()

/** Compares strings so that "Episode 2" sorts before "Episode 10". */
object NaturalOrder : Comparator<String> {
    private val chunk = Regex("\\d+|\\D+")
    override fun compare(a: String, b: String): Int {
        val ca = chunk.findAll(a.lowercase()).map { it.value }.toList()
        val cb = chunk.findAll(b.lowercase()).map { it.value }.toList()
        for (i in 0 until minOf(ca.size, cb.size)) {
            val x = ca[i]
            val y = cb[i]
            val c = if (x[0].isDigit() && y[0].isDigit()) {
                val nx = x.trimStart('0')
                val ny = y.trimStart('0')
                if (nx.length != ny.length) nx.length - ny.length else nx.compareTo(ny)
            } else x.compareTo(y)
            if (c != 0) return c
        }
        return ca.size - cb.size
    }
}
