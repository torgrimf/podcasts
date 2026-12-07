package app.earshot.ui

import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Podcasts
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.DateFormat
import java.util.Date
import kotlin.math.abs

private object ArtCache {
    private val cache = LruCache<String, ImageBitmap>(48)
    fun peek(path: String?): ImageBitmap? = path?.let { cache.get(it) }
    fun load(path: String): ImageBitmap? = cache.get(path)
        ?: BitmapFactory.decodeFile(path)?.asImageBitmap()?.also { cache.put(path, it) }
}

private val placeholderShapes = listOf(
    MaterialShapes.Cookie9Sided,
    MaterialShapes.Clover4Leaf,
    MaterialShapes.Sunny,
    MaterialShapes.Cookie6Sided,
    MaterialShapes.SoftBurst,
    MaterialShapes.Flower,
    MaterialShapes.Pentagon,
)

/** Artwork from [path], or a colourful expressive shape when there is none. */
@Composable
fun Artwork(path: String?, seed: String, shape: Shape, modifier: Modifier = Modifier) {
    val bitmap by produceState(ArtCache.peek(path), path) {
        if (path != null && value == null) value = withContext(Dispatchers.IO) { ArtCache.load(path) }
    }
    val (bg, fg) = seededColors(seed)
    Box(modifier.clip(shape).background(bg), contentAlignment = Alignment.Center) {
        val b = bitmap
        if (b != null) {
            Image(b, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        } else {
            val shapeIdx = abs(seed.hashCode() / 7) % placeholderShapes.size
            Box(
                Modifier
                    .fillMaxSize(0.62f)
                    .clip(placeholderShapes[shapeIdx].toShape())
                    .background(fg),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Rounded.Podcasts, null, tint = bg, modifier = Modifier.fillMaxSize(0.45f))
            }
        }
    }
}

@Composable
fun seededColors(seed: String): Pair<Color, Color> {
    val c = MaterialTheme.colorScheme
    val pairs = listOf(
        c.primaryContainer to c.primary,
        c.secondaryContainer to c.secondary,
        c.tertiaryContainer to c.tertiary,
    )
    return pairs[abs(seed.hashCode()) % pairs.size]
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        style = MaterialTheme.typography.titleLarge,
        fontWeight = FontWeight.SemiBold,
        modifier = modifier.fillMaxWidth().padding(top = 8.dp, bottom = 4.dp),
    )
}

fun formatTime(ms: Long): String {
    val s = (ms / 1000).coerceAtLeast(0)
    val h = s / 3600
    val m = (s % 3600) / 60
    val sec = s % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, sec) else "%d:%02d".format(m, sec)
}

fun formatDuration(ms: Long): String {
    val min = ((ms + 30_000) / 60_000).coerceAtLeast(if (ms > 0) 1 else 0)
    return if (min >= 60) "${min / 60} h ${min % 60} min".replace(" 0 min", "") else "$min min"
}

fun formatDate(epochMs: Long): String =
    if (epochMs <= 0) "" else DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(epochMs))
