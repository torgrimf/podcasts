package app.earshot.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.QueuePlayNext
import androidx.compose.material.icons.rounded.RemoveDone
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.earshot.data.Episode
import app.earshot.data.Prefs
import app.earshot.data.Progress
import app.earshot.data.Show

@Composable
fun ShowScreen(show: Show, vm: AppViewModel, bottomInset: Dp, onBack: () -> Unit) {
    val progress by vm.progress.collectAsStateWithLifecycle()
    val newestFirst by vm.newestFirst.collectAsStateWithLifecycle()
    val player by vm.player.state.collectAsStateWithLifecycle()
    val covers by vm.customCovers.collectAsStateWithLifecycle()
    val showDates by Prefs.showDates.collectAsStateWithLifecycle()
    var menuOpen by remember { mutableStateOf(false) }
    val pickCover = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        uri?.let { vm.setCover(show, it) }
    }
    val episodes = remember(show, newestFirst) { vm.orderedEpisodes(show) }
    val listState = rememberLazyListState()
    val scrolledPastHeader by remember { derivedStateOf { listState.firstVisibleItemIndex > 0 } }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { if (scrolledPastHeader) Text(show.title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") }
                },
                actions = {
                    IconButton(onClick = { vm.toggleOrder(show) }) {
                        Icon(Icons.Rounded.SwapVert, if (show.id in newestFirst) "Sort oldest first" else "Sort newest first")
                    }
                    Box {
                        IconButton(onClick = { menuOpen = true }) { Icon(Icons.Rounded.MoreVert, "More") }
                        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                            DropdownMenuItem(
                                text = { Text("Change cover") },
                                leadingIcon = { Icon(Icons.Rounded.Image, null) },
                                onClick = {
                                    menuOpen = false
                                    pickCover.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                },
                            )
                            if (show.id in covers) {
                                DropdownMenuItem(
                                    text = { Text("Use original cover") },
                                    leadingIcon = { Icon(Icons.Rounded.Replay, null) },
                                    onClick = { menuOpen = false; vm.setCover(show, null) },
                                )
                            }
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                ),
            )
        },
    ) { pad ->
        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(
                start = 16.dp, end = 16.dp,
                top = pad.calculateTopPadding(),
                bottom = pad.calculateBottomPadding() + bottomInset + 24.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(3.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            item(key = "header") {
                Header(show, progress, onPlay = { vm.nextUp(show)?.let { vm.play(show, it) } }, isResume = vm.nextUp(show)?.let { progress[it.id]?.inProgress } == true)
            }
            itemsIndexed(episodes, key = { _, e -> e.id }) { i, ep ->
                EpisodeRow(
                    episode = ep,
                    progress = progress[ep.id],
                    isCurrent = player.mediaId == ep.id,
                    isPlaying = player.mediaId == ep.id && player.isPlaying,
                    livePosition = if (player.mediaId == ep.id && player.durationMs > 0) player.positionMs.toFloat() / player.durationMs else null,
                    first = i == 0,
                    last = i == episodes.lastIndex,
                    onPlay = { vm.play(show, ep) },
                    onPlayFromStart = { vm.play(show, ep, fromStart = true) },
                    showDate = showDates,
                    onSetPlayed = { vm.setPlayed(ep, it) },
                    onSetPlayedAbove = { vm.setPlayedAbove(show, ep, it) },
                    onPlayNext = { vm.playNext(show, ep) },
                    onAddToQueue = { vm.addToQueue(show, ep) },
                )
            }
        }
    }
}

@Composable
private fun Header(show: Show, progress: Map<String, Progress>, onPlay: () -> Unit, isResume: Boolean) {
    val totalMs = show.episodes.sumOf { it.durationMs }
    val unplayed = show.episodes.count { progress[it.id]?.played != true }
    Column(
        Modifier.fillMaxWidth().padding(bottom = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Artwork(show.artPath, show.title, RoundedCornerShape(40.dp), Modifier.size(232.dp))
        Spacer(Modifier.height(20.dp))
        Text(
            show.title,
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            buildString {
                append(if (show.episodes.size == 1) "1 episode" else "${show.episodes.size} episodes")
                if (totalMs > 0) append(" · ${formatDuration(totalMs)}")
                if (unplayed in 1 until show.episodes.size) append(" · $unplayed unplayed")
            },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(20.dp))
        Button(onClick = onPlay, modifier = Modifier.height(56.dp)) {
            Icon(Icons.Rounded.PlayArrow, null)
            Spacer(Modifier.width(8.dp))
            Text(if (isResume) "Resume" else "Play", style = MaterialTheme.typography.titleMedium)
        }
    }
}

@Composable
private fun EpisodeRow(
    episode: Episode,
    progress: Progress?,
    isCurrent: Boolean,
    isPlaying: Boolean,
    livePosition: Float?,
    first: Boolean,
    last: Boolean,
    onPlay: () -> Unit,
    onPlayFromStart: () -> Unit,
    showDate: Boolean,
    onSetPlayed: (Boolean) -> Unit,
    onSetPlayedAbove: (Boolean) -> Unit,
    onPlayNext: () -> Unit,
    onAddToQueue: () -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    val top = if (first) 28.dp else 6.dp
    val bottom = if (last) 28.dp else 6.dp
    val played = progress?.played == true
    val container = if (isCurrent) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainer
    val duration = episode.durationMs.takeIf { it > 0 } ?: progress?.durationMs ?: 0L

    Box {
        Row(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(top, top, bottom, bottom))
                .background(container)
                .combinedClickable(onClick = onPlay, onLongClick = { menu = true })
                .padding(start = 18.dp, end = 12.dp, top = 14.dp, bottom = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f).alpha(if (played && !isCurrent) 0.55f else 1f)) {
                Text(
                    episode.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    listOfNotNull(
                        formatDate(episode.modified).takeIf { showDate && it.isNotEmpty() },
                        when {
                            played -> "Played"
                            progress?.inProgress == true && duration > 0 ->
                                "${formatDuration(duration - progress.positionMs)} left"
                            duration > 0 -> formatDuration(duration)
                            else -> null
                        },
                    ).joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                val fraction = livePosition ?: progress?.takeIf { it.inProgress }?.fraction
                if (fraction != null) {
                    Spacer(Modifier.height(10.dp))
                    if (isCurrent) {
                        WavyBar(
                            fraction = fraction,
                            playing = isPlaying,
                            height = 10.dp,
                            stroke = 3.dp,
                            modifier = Modifier.fillMaxWidth(0.7f),
                        )
                    } else {
                        LinearProgressIndicator(progress = { fraction }, modifier = Modifier.fillMaxWidth(0.7f))
                    }
                }
            }
            Spacer(Modifier.width(12.dp))
            FilledTonalIconButton(
                onClick = onPlay,
                modifier = Modifier.size(52.dp),
                colors = if (isCurrent) IconButtonDefaults.filledIconButtonColors() else IconButtonDefaults.filledTonalIconButtonColors(),
            ) {
                Icon(
                    when {
                        isPlaying -> Icons.Rounded.Pause
                        played && !isCurrent -> Icons.Rounded.Check
                        else -> Icons.Rounded.PlayArrow
                    },
                    contentDescription = if (isPlaying) "Pause" else "Play",
                )
            }
        }
        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
            if (!isCurrent) {
                DropdownMenuItem(
                    text = { Text("Play next") },
                    leadingIcon = { Icon(Icons.Rounded.QueuePlayNext, null) },
                    onClick = { menu = false; onPlayNext() },
                )
                DropdownMenuItem(
                    text = { Text("Add to queue") },
                    leadingIcon = { Icon(Icons.AutoMirrored.Rounded.PlaylistAdd, null) },
                    onClick = { menu = false; onAddToQueue() },
                )
                HorizontalDivider()
            }
            DropdownMenuItem(
                text = { Text(if (played) "Mark as unplayed" else "Mark as played") },
                leadingIcon = { Icon(Icons.Rounded.Check, null) },
                onClick = { menu = false; onSetPlayed(!played) },
            )
            if (!first) {
                DropdownMenuItem(
                    text = { Text("Mark all above as played") },
                    leadingIcon = { Icon(Icons.Rounded.DoneAll, null) },
                    onClick = { menu = false; onSetPlayedAbove(true) },
                )
                DropdownMenuItem(
                    text = { Text("Mark all above as unplayed") },
                    leadingIcon = { Icon(Icons.Rounded.RemoveDone, null) },
                    onClick = { menu = false; onSetPlayedAbove(false) },
                )
            }
            HorizontalDivider()
            DropdownMenuItem(
                text = { Text("Play from beginning") },
                leadingIcon = { Icon(Icons.Rounded.Replay, null) },
                onClick = { menu = false; onPlayFromStart() },
            )
        }
    }
}
