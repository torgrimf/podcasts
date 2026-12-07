package app.earshot.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Forward30
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.earshot.playback.PlayerState
import app.earshot.playback.Sleep
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

private val bouncy = spring<Float>(dampingRatio = 0.55f, stiffness = 380f)

@Composable
fun MiniPlayer(state: PlayerState, onExpand: () -> Unit, onPlayPause: () -> Unit, modifier: Modifier = Modifier) {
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
                Artwork(state.artworkUri?.path, state.artist, RoundedCornerShape(18.dp), Modifier.size(54.dp))
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        state.title,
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
            LinearWavyProgressIndicator(
                progress = { fraction },
                amplitude = { if (state.isPlaying) 1f else 0f },
                modifier = Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, bottom = 10.dp),
            )
        }
    }
}

@Composable
fun FullPlayer(state: PlayerState, vm: AppViewModel, onCollapse: () -> Unit) {
    BackHandler(onBack = onCollapse)
    var drag by remember { mutableFloatStateOf(0f) }
    val dismissPx = with(LocalDensity.current) { 140.dp.toPx() }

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
                state.artworkUri?.path, state.artist, RoundedCornerShape(44.dp),
                Modifier
                    .widthIn(max = 420.dp)
                    .fillMaxWidth()
                    .aspectRatio(1f)
                    .graphicsLayer { scaleX = artScale; scaleY = artScale },
            )
            Spacer(Modifier.weight(1f))

            Text(
                state.title,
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
                ) { Icon(Icons.Rounded.Replay10, "Back 10 seconds", Modifier.size(30.dp)) }
                PlayButton(state, onClick = vm.player::playPause)
                FilledTonalIconButton(
                    onClick = vm.player::seekForward,
                    shape = RoundedCornerShape(28.dp),
                    modifier = Modifier.size(width = 76.dp, height = 64.dp),
                ) { Icon(Icons.Rounded.Forward30, "Forward 30 seconds", Modifier.size(30.dp)) }
            }

            Spacer(Modifier.height(24.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                SpeedButton(state.speed, vm::setSpeed)
                SleepButton()
            }
            Spacer(Modifier.height(12.dp))
        }
    }
}

/** The big play button: a cookie shape that slowly turns while audio plays. */
@Composable
private fun PlayButton(state: PlayerState, onClick: () -> Unit) {
    val rotation = remember { Animatable(0f) }
    LaunchedEffect(state.isPlaying) {
        while (state.isPlaying) {
            rotation.animateTo(rotation.value + 360f, tween(14_000, easing = LinearEasing))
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
    val amplitude by animateFloatAsState(if (state.isPlaying && dragging == null) 1f else 0f, label = "wave")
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
                LinearWavyProgressIndicator(
                    progress = { fraction },
                    amplitude = { amplitude },
                    modifier = Modifier.fillMaxWidth(),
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

private val speeds = listOf(0.8f, 1f, 1.1f, 1.2f, 1.3f, 1.5f, 1.75f, 2f, 2.5f)

private fun speedLabel(s: Float) = (if (s % 1f == 0f) "%.1f" else "%s").format(s) + "×"

@Composable
private fun SpeedButton(speed: Float, onSpeed: (Float) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        FilledTonalButton(onClick = { open = true }) {
            Icon(Icons.Rounded.Speed, null, Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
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
    val endsAt by Sleep.endsAt.collectAsStateWithLifecycle()
    var open by remember { mutableStateOf(false) }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(endsAt) {
        while (endsAt != null && endsAt != Sleep.END_OF_EPISODE) {
            now = System.currentTimeMillis()
            delay(1_000)
        }
    }
    val label = when (val e = endsAt) {
        null -> "Sleep"
        Sleep.END_OF_EPISODE -> "End of episode"
        else -> formatTime(e - now)
    }
    Box {
        FilledTonalButton(onClick = { open = true }) {
            Icon(Icons.Rounded.Bedtime, null, Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
            Text(label)
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            if (endsAt != null) {
                DropdownMenuItem(text = { Text("Turn off") }, onClick = { open = false; Sleep.cancel() })
            }
            listOf(5, 15, 30, 45, 60).forEach { m ->
                DropdownMenuItem(text = { Text("$m minutes") }, onClick = { open = false; Sleep.start(m) })
            }
            DropdownMenuItem(text = { Text("End of episode") }, onClick = { open = false; Sleep.endOfEpisode() })
        }
    }
}
