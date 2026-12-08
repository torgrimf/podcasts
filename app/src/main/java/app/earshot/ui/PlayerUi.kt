package app.earshot.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.earshot.data.Prefs
import app.earshot.playback.Playback
import app.earshot.playback.PlayerState
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin

private val bouncy = spring<Float>(dampingRatio = 0.55f, stiffness = 380f)

/** How far the wave travels: wavelengths per second. */
private const val WAVE_SPEED = 0.3f

/** Seconds for one full turn of the play button. */
private const val PLAY_BUTTON_TURN_MS = 40_000

/**
 * A progress line that's wavy while playing and flattens out when paused. Drawn here
 * (rather than the stock wavy indicator) so it always settles flat on pause.
 */
@Composable
fun WavyBar(
    fraction: Float,
    playing: Boolean,
    modifier: Modifier = Modifier,
    height: Dp = 12.dp,
    stroke: Dp = 4.dp,
    wavelength: Dp = 40.dp,
    color: Color = MaterialTheme.colorScheme.primary,
    trackColor: Color = MaterialTheme.colorScheme.secondaryContainer,
) {
    val amplitude by animateFloatAsState(if (playing) 1f else 0f, tween(500), label = "amplitude")
    var phase by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(playing) {
        if (!playing) return@LaunchedEffect
        var last = withFrameNanos { it }
        while (true) {
            withFrameNanos { now ->
                phase = (phase + (now - last) / 1_000_000_000f * WAVE_SPEED) % 1f
                last = now
            }
        }
    }

    Canvas(modifier.fillMaxWidth().height(height)) {
        val sw = stroke.toPx()
        val cy = size.height / 2
        val w = size.width
        val gap = 4.dp.toPx()
        val wl = wavelength.toPx()
        val maxAmp = (size.height - sw) / 2
        val amp = maxAmp * amplitude
        val x = w * fraction.coerceIn(0f, 1f)

        // Played part
        val start = sw / 2
        val end = (x - sw / 2).coerceAtMost(w - sw / 2)
        if (end > start) {
            val path = Path()
            var px = start
            path.moveTo(px, cy + amp * sin(2 * PI * (px / wl - phase)).toFloat())
            while (px < end) {
                px = (px + 2f).coerceAtMost(end)
                path.lineTo(px, cy + amp * sin(2 * PI * (px / wl - phase)).toFloat())
            }
            drawPath(path, color, style = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }

        // Remaining part, with a dot at the end
        val trackStart = (x + gap + sw / 2).coerceAtLeast(sw / 2)
        val trackEnd = w - sw / 2
        if (trackStart < trackEnd) {
            drawLine(trackColor, Offset(trackStart, cy), Offset(trackEnd, cy), sw, StrokeCap.Round)
            drawCircle(color, radius = sw / 2, center = Offset(trackEnd, cy))
        }
    }
}

@Composable
fun MiniPlayer(
    state: PlayerState,
    title: String,
    artPath: String?,
    onExpand: () -> Unit,
    onPlayPause: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onExpand,
        shape = RoundedCornerShape(32.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
        shadowElevation = 8.dp,
        modifier = modifier
            .navigationBarsPadding()
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .fillMaxWidth(),
    ) {
        Column {
            Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                Artwork(artPath, state.artist, RoundedCornerShape(18.dp), Modifier.size(54.dp))
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        state.artist,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(Modifier.width(8.dp))
                FilledIconButton(
                    onClick = onPlayPause,
                    shape = RoundedCornerShape(if (state.isPlaying) 16.dp else 27.dp),
                    modifier = Modifier.size(54.dp),
                ) {
                    Icon(if (state.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, if (state.isPlaying) "Pause" else "Play")
                }
            }
            val fraction = if (state.durationMs > 0) state.positionMs.toFloat() / state.durationMs else 0f
            WavyBar(
                fraction = fraction,
                playing = state.isPlaying,
                height = 10.dp,
                stroke = 3.dp,
                modifier = Modifier.padding(start = 20.dp, end = 20.dp, bottom = 10.dp),
            )
        }
    }
}

@Composable
fun FullPlayer(state: PlayerState, title: String, artPath: String?, vm: AppViewModel, onCollapse: () -> Unit) {
    BackHandler(onBack = onCollapse)
    var drag by remember { mutableFloatStateOf(0f) }
    var queueOpen by remember { mutableStateOf(false) }
    val dismissPx = with(LocalDensity.current) { 140.dp.toPx() }
    val back by Prefs.skipBackSeconds.collectAsStateWithLifecycle()
    val forward by Prefs.skipForwardSeconds.collectAsStateWithLifecycle()

    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier
            .fillMaxSize()
            .offset { IntOffset(0, drag.roundToInt()) }
            .pointerInput(Unit) {
                detectVerticalDragGestures(
                    onDragEnd = { if (drag > dismissPx) onCollapse(); drag = 0f },
                    onDragCancel = { drag = 0f },
                ) { _, dy -> drag = (drag + dy).coerceAtLeast(0f) }
            },
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 24.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onCollapse) { Icon(Icons.Rounded.KeyboardArrowDown, "Minimise player") }
                Text(
                    "Now playing",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.size(48.dp))
            }

            Spacer(Modifier.weight(1f))
            val artScale by animateFloatAsState(if (state.isPlaying) 1f else 0.86f, bouncy, label = "art")
            Artwork(
                artPath, state.artist, RoundedCornerShape(44.dp),
                Modifier
                    .widthIn(max = 420.dp)
                    .fillMaxWidth()
                    .aspectRatio(1f)
                    .graphicsLayer { scaleX = artScale; scaleY = artScale },
            )
            Spacer(Modifier.weight(1f))

            Text(
                title,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                modifier = Modifier.fillMaxWidth().basicMarquee(),
            )
            Spacer(Modifier.height(4.dp))
            Text(
                state.artist,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(20.dp))
            SeekBar(state, onSeek = vm.player::seekTo)
            Spacer(Modifier.height(12.dp))

            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FilledTonalIconButton(
                    onClick = vm.player::seekBack,
                    shape = RoundedCornerShape(28.dp),
                    modifier = Modifier.size(width = 76.dp, height = 64.dp),
                ) { SkipIcon(back, forward = false) }
                PlayButton(state, onClick = vm.player::playPause)
                FilledTonalIconButton(
                    onClick = vm.player::seekForward,
                    shape = RoundedCornerShape(28.dp),
                    modifier = Modifier.size(width = 76.dp, height = 64.dp),
                ) { SkipIcon(forward, forward = true) }
            }

            Spacer(Modifier.height(24.dp))
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SpeedButton(state.speed, vm::setSpeed)
                SleepButton()
                FilledTonalIconButton(onClick = { queueOpen = true }) {
                    Icon(Icons.AutoMirrored.Rounded.QueueMusic, "Queue")
                }
                FilledTonalIconButton(onClick = vm::next, enabled = vm.hasNext()) {
                    Icon(Icons.Rounded.SkipNext, "Next episode")
                }
            }
            Spacer(Modifier.height(12.dp))
        }
    }

    if (queueOpen) QueueSheet(state, vm, onDismiss = { queueOpen = false })
}

/** A circular arrow with the number of seconds inside, for any skip length. */
@Composable
private fun SkipIcon(seconds: Int, forward: Boolean) {
    Box(Modifier.size(36.dp), contentAlignment = Alignment.Center) {
        Icon(
            Icons.Rounded.Replay,
            contentDescription = if (forward) "Forward $seconds seconds" else "Back $seconds seconds",
            modifier = Modifier.fillMaxSize().graphicsLayer { if (forward) scaleX = -1f },
        )
        Text(
            "$seconds",
            fontSize = if (seconds >= 10) 10.sp else 11.sp,
            fontWeight = FontWeight.Bold,
            color = LocalContentColor.current,
            modifier = Modifier.padding(top = 3.dp),
        )
    }
}

/** The big play button: the same cookie shape as the app icon, slowly turning while audio plays. */
@Composable
private fun PlayButton(state: PlayerState, onClick: () -> Unit) {
    val rotation = remember { Animatable(0f) }
    LaunchedEffect(state.isPlaying) {
        while (state.isPlaying) {
            rotation.animateTo(rotation.value + 360f, tween(PLAY_BUTTON_TURN_MS, easing = LinearEasing))
        }
    }
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.88f else 1f, bouncy, label = "press")
    val color = MaterialTheme.colorScheme.primary
    val onColor = MaterialTheme.colorScheme.onPrimary

    Box(
        Modifier
            .size(112.dp)
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .clickable(interactionSource = interaction, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer { rotationZ = rotation.value }
                .clip(MaterialShapes.Cookie9Sided.toShape())
                .background(color)
        )
        if (state.buffering) {
            LoadingIndicator(color = onColor, modifier = Modifier.size(52.dp))
        } else {
            Icon(
                if (state.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                contentDescription = if (state.isPlaying) "Pause" else "Play",
                tint = onColor,
                modifier = Modifier.size(48.dp),
            )
        }
    }
}

@Composable
private fun SeekBar(state: PlayerState, onSeek: (Long) -> Unit) {
    var dragging by remember { mutableStateOf<Float?>(null) }
    val duration = state.durationMs
    val fraction = dragging ?: if (duration > 0) (state.positionMs.toFloat() / duration).coerceIn(0f, 1f) else 0f
    val thumbColor = MaterialTheme.colorScheme.primary

    Column(Modifier.fillMaxWidth()) {
        val sliderState = remember { SliderState() }
        SideEffect { sliderState.value = fraction }
        Slider(
            state = sliderState,
            onValueChange = { dragging = it },
            onValueChangeFinished = {
                dragging?.let { onSeek((it * duration).toLong()) }
                dragging = null
            },
            enabled = duration > 0,
            thumb = {
                Box(Modifier.size(width = 6.dp, height = 30.dp).background(thumbColor, CircleShape))
            },
            track = {
                WavyBar(
                    fraction = fraction,
                    playing = state.isPlaying && dragging == null,
                    height = 16.dp,
                    stroke = 5.dp,
                )
            },
        )
        val shown = dragging?.let { (it * duration).toLong() } ?: state.positionMs
        Row(Modifier.fillMaxWidth()) {
            Text(formatTime(shown), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.weight(1f))
            Text(
                if (duration > 0) "-" + formatTime(duration - shown) else "",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun QueueSheet(state: PlayerState, vm: AppViewModel, onDismiss: () -> Unit) {
    val index by vm.index.collectAsStateWithLifecycle()
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Text(
            "Queue",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(start = 24.dp, bottom = 12.dp),
        )
        val upcoming = state.queue.withIndex().drop(state.index)
        LazyColumn(
            Modifier.padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            items(upcoming, key = { (i, q) -> "$i:${q.id}" }) { (i, q) ->
                val current = i == state.index
                val first = i == state.index
                val last = i == state.queue.lastIndex
                val top = if (first) 24.dp else 6.dp
                val bottom = if (last) 24.dp else 6.dp
                val art = index[q.id]?.first?.artPath ?: q.artworkUri?.path
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(top, top, bottom, bottom))
                        .background(
                            if (current) MaterialTheme.colorScheme.secondaryContainer
                            else MaterialTheme.colorScheme.surfaceContainerHigh
                        )
                        .clickable(enabled = !current) { vm.jumpTo(i) }
                        .padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Artwork(art, q.artist, RoundedCornerShape(14.dp), Modifier.size(48.dp))
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            index[q.id]?.second?.title ?: q.title,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = if (current) FontWeight.Bold else FontWeight.Medium,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            if (current) "Now playing" else q.artist,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (current) {
                        Icon(
                            Icons.Rounded.GraphicEq, null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(horizontal = 12.dp),
                        )
                    } else {
                        IconButton(onClick = { vm.removeFromQueue(i) }) {
                            Icon(Icons.Rounded.Close, "Remove from queue")
                        }
                    }
                }
            }
        }
        if (upcoming.size <= 1) {
            Text(
                "Nothing else queued. Long-press an episode to play it next or add it to the queue.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(24.dp).alpha(0.9f),
            )
        }
        Spacer(Modifier.navigationBarsPadding().height(16.dp))
    }
}

private val speeds = listOf(0.8f, 1f, 1.1f, 1.2f, 1.3f, 1.5f, 1.75f, 2f, 2.5f)

private fun speedLabel(s: Float) = (if (s % 1f == 0f) "%.1f" else "%s").format(s) + "×"

@Composable
private fun SpeedButton(speed: Float, onSpeed: (Float) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        FilledTonalButton(onClick = { open = true }) {
            Text(speedLabel(speed))
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            speeds.forEach { s ->
                DropdownMenuItem(
                    text = { Text(speedLabel(s), fontWeight = if (s == speed) FontWeight.Bold else FontWeight.Normal) },
                    onClick = { open = false; onSpeed(s) },
                )
            }
        }
    }
}

@Composable
private fun SleepButton() {
    val endsAt by Playback.sleepEndsAt.collectAsStateWithLifecycle()
    var open by remember { mutableStateOf(false) }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(endsAt) {
        while (endsAt != null && endsAt != Playback.END_OF_EPISODE) {
            now = System.currentTimeMillis()
            delay(1_000)
        }
    }
    val label = when (val e = endsAt) {
        null -> null
        Playback.END_OF_EPISODE -> "End"
        else -> formatTime(e - now)
    }
    Box {
        if (label == null) {
            FilledTonalIconButton(onClick = { open = true }) {
                Icon(Icons.Rounded.Bedtime, "Sleep timer")
            }
        } else {
            FilledTonalButton(onClick = { open = true }) {
                Icon(Icons.Rounded.Bedtime, "Sleep timer", Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(label)
            }
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            if (endsAt != null) {
                DropdownMenuItem(text = { Text("Turn off") }, onClick = { open = false; Playback.cancelSleep() })
            }
            listOf(5, 15, 30, 45, 60).forEach { m ->
                DropdownMenuItem(text = { Text("$m minutes") }, onClick = { open = false; Playback.sleepIn(m) })
            }
            DropdownMenuItem(text = { Text("End of episode") }, onClick = { open = false; Playback.sleepAtEndOfEpisode() })
        }
    }
}
