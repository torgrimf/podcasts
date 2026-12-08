package app.earshot.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.carousel.HorizontalMultiBrowseCarousel
import androidx.compose.material3.carousel.rememberCarouselState
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.earshot.data.Episode
import app.earshot.data.Folder
import app.earshot.data.Progress
import app.earshot.data.ScanState
import app.earshot.data.Show

@Composable
fun LibraryScreen(
    vm: AppViewModel,
    bottomInset: Dp,
    onOpenShow: (Show) -> Unit,
    onAddFolder: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val shows by vm.shows.collectAsStateWithLifecycle()
    val folders by vm.folders.collectAsStateWithLifecycle()
    val scan by vm.scan.collectAsStateWithLifecycle()
    val progress by vm.progress.collectAsStateWithLifecycle()
    var foldersOpen by remember { mutableStateOf(false) }
    val scroll = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()

    Scaffold(
        modifier = Modifier.nestedScroll(scroll.nestedScrollConnection),
        topBar = {
            LargeTopAppBar(
                title = { Text("Podcasts", fontWeight = FontWeight.Bold) },
                actions = {
                    if (folders.isNotEmpty()) {
                        IconButton(onClick = { vm.rescan() }, enabled = scan == null) {
                            Icon(Icons.Rounded.Refresh, "Rescan folders")
                        }
                        IconButton(onClick = { foldersOpen = true }) {
                            Icon(Icons.Rounded.FolderOpen, "Folders")
                        }
                    }
                    IconButton(onClick = onOpenSettings) {
                        Icon(Icons.Rounded.Settings, "Settings")
                    }
                },
                scrollBehavior = scroll,
            )
        },
    ) { pad ->
        when {
            folders.isEmpty() -> EmptyState(pad, onAddFolder)
            shows.isEmpty() && scan != null -> Scanning(pad, scan!!)
            shows.isEmpty() -> NothingFound(pad, onAddFolder)
            else -> LazyVerticalGrid(
                columns = GridCells.Adaptive(150.dp),
                contentPadding = PaddingValues(
                    start = 16.dp, end = 16.dp,
                    top = pad.calculateTopPadding() + 4.dp,
                    bottom = pad.calculateBottomPadding() + bottomInset + 24.dp,
                ),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                scan?.let { s -> fullWidth("scan") { ScanBanner(s) } }
                continueListening(shows, progress, vm)
                fullWidth("shows-title") { SectionTitle("Shows") }
                items(shows, key = { it.id }) { show ->
                    ShowTile(show, progress, onClick = { onOpenShow(show) })
                }
            }
        }
    }

    if (foldersOpen) {
        FoldersSheet(
            folders = folders,
            onDismiss = { foldersOpen = false },
            onAdd = onAddFolder,
            onRemove = vm::removeFolder,
        )
    }
}

private fun LazyGridScope.fullWidth(key: String, content: @Composable () -> Unit) =
    item(key = key, span = { GridItemSpan(maxLineSpan) }) { content() }

private fun LazyGridScope.continueListening(shows: List<Show>, progress: Map<String, Progress>, vm: AppViewModel) {
    val items = shows.flatMap { s -> s.episodes.map { s to it } }
        .filter { (_, e) -> progress[e.id]?.inProgress == true }
        .sortedByDescending { (_, e) -> progress[e.id]!!.updatedAt }
        .take(10)
    if (items.isEmpty()) return
    fullWidth("continue-title") { SectionTitle("Continue listening") }
    fullWidth("continue") {
        val state = rememberCarouselState { items.size }
        HorizontalMultiBrowseCarousel(
            state = state,
            preferredItemWidth = 200.dp,
            itemSpacing = 8.dp,
            modifier = Modifier.fillMaxWidth().height(220.dp),
        ) { i ->
            val (show, ep) = items[i]
            ContinueCard(
                show, ep, progress[ep.id],
                Modifier
                    .maskClip(MaterialTheme.shapes.extraLarge)
                    .clickable { vm.play(show, ep) },
            )
        }
    }
}

@Composable
private fun ContinueCard(show: Show, episode: Episode, progress: Progress?, modifier: Modifier) {
    Box(modifier.fillMaxSize()) {
        Artwork(show.artPath, show.title, RoundedCornerShape(0.dp), Modifier.fillMaxSize())
        Box(
            Modifier
                .fillMaxSize()
                .background(Brush.verticalGradient(0.35f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.85f)))
        )
        Column(Modifier.align(Alignment.BottomStart).padding(14.dp)) {
            Text(
                episode.title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = Color.White,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (progress != null && progress.durationMs > 0) {
                Text(
                    "${formatDuration(progress.durationMs - progress.positionMs)} left",
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White.copy(alpha = 0.8f),
                    maxLines = 1,
                )
                Spacer(Modifier.height(8.dp))
                LinearProgressIndicator(
                    progress = { progress.fraction },
                    color = Color.White,
                    trackColor = Color.White.copy(alpha = 0.3f),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

@Composable
private fun ShowTile(show: Show, progress: Map<String, Progress>, onClick: () -> Unit) {
    val unplayed = show.episodes.count { progress[it.id]?.played != true }
    Column(
        Modifier
            .clip(RoundedCornerShape(28.dp))
            .clickable(onClick = onClick)
            .padding(4.dp)
    ) {
        Artwork(show.artPath, show.title, RoundedCornerShape(28.dp), Modifier.fillMaxWidth().aspectRatio(1f))
        Spacer(Modifier.height(10.dp))
        Text(
            show.title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 4.dp),
        )
        Text(
            buildString {
                append(if (show.episodes.size == 1) "1 episode" else "${show.episodes.size} episodes")
                if (unplayed in 1 until show.episodes.size) append(" · $unplayed unplayed")
                if (unplayed == 0) append(" · all played")
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 4.dp),
        )
    }
}

@Composable
private fun ScanBanner(scan: ScanState) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(MaterialTheme.colorScheme.secondaryContainer)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LoadingIndicator(Modifier.size(36.dp), color = MaterialTheme.colorScheme.onSecondaryContainer)
        Spacer(Modifier.size(10.dp))
        Text(
            if (scan.total > 0) "Scanning ${scan.done} of ${scan.total} files…" else "Looking for audio…",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSecondaryContainer,
        )
    }
}

@Composable
private fun CenteredColumn(pad: PaddingValues, content: @Composable () -> Unit) {
    Column(
        Modifier.fillMaxSize().padding(pad).padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) { content() }
}

@Composable
private fun EmptyState(pad: PaddingValues, onAddFolder: () -> Unit) = CenteredColumn(pad) {
    Box(
        Modifier
            .size(180.dp)
            .clip(MaterialShapes.Cookie9Sided.toShape())
            .background(MaterialTheme.colorScheme.primaryContainer),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            Icons.Rounded.Folder, null,
            tint = MaterialTheme.colorScheme.onPrimaryContainer,
            modifier = Modifier.size(72.dp),
        )
    }
    Spacer(Modifier.height(28.dp))
    Text("Your podcasts, your files", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
    Spacer(Modifier.height(8.dp))
    Text(
        "Pick a folder with your audio files. Each subfolder becomes a show.",
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
    )
    Spacer(Modifier.height(28.dp))
    Button(
        onClick = onAddFolder,
        modifier = Modifier.height(56.dp),
    ) {
        Icon(Icons.Rounded.CreateNewFolder, null)
        Spacer(Modifier.size(10.dp))
        Text("Choose folder", style = MaterialTheme.typography.titleMedium)
    }
}

@Composable
private fun Scanning(pad: PaddingValues, scan: ScanState) = CenteredColumn(pad) {
    LoadingIndicator(Modifier.size(96.dp))
    Spacer(Modifier.height(20.dp))
    Text(
        if (scan.total > 0) "Reading ${scan.done} of ${scan.total} files" else "Looking for audio…",
        style = MaterialTheme.typography.titleMedium,
    )
}

@Composable
private fun NothingFound(pad: PaddingValues, onAddFolder: () -> Unit) = CenteredColumn(pad) {
    Text("No audio files found", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
    Spacer(Modifier.height(8.dp))
    Text(
        "Try another folder, or tap the folder button to manage them.",
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
    )
    Spacer(Modifier.height(24.dp))
    ExtendedFloatingActionButton(
        onClick = onAddFolder,
        icon = { Icon(Icons.Rounded.CreateNewFolder, null) },
        text = { Text("Add folder") },
    )
}

@Composable
private fun FoldersSheet(
    folders: List<Folder>,
    onDismiss: () -> Unit,
    onAdd: () -> Unit,
    onRemove: (Folder) -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.padding(horizontal = 16.dp).navigationBarsPadding().padding(bottom = 16.dp)) {
            Text(
                "Folders",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(start = 8.dp, bottom = 4.dp),
            )
            Text(
                "Every folder inside these that holds audio files shows up as a show.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 8.dp, bottom = 16.dp),
            )
            folders.forEachIndexed { i, f ->
                val top = if (i == 0) 24.dp else 6.dp
                val bottom = if (i == folders.lastIndex) 24.dp else 6.dp
                ListItem(
                    headlineContent = { Text(f.name, fontWeight = FontWeight.Medium) },
                    leadingContent = { Icon(Icons.Rounded.Folder, null, tint = MaterialTheme.colorScheme.primary) },
                    trailingContent = {
                        IconButton(onClick = { onRemove(f) }) { Icon(Icons.Rounded.Delete, "Remove ${f.name}") }
                    },
                    colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
                    modifier = Modifier.padding(vertical = 1.dp).clip(RoundedCornerShape(top, top, bottom, bottom)),
                )
            }
            Spacer(Modifier.height(16.dp))
            Button(
                onClick = onAdd,
                modifier = Modifier.fillMaxWidth().height(56.dp),
            ) {
                Icon(Icons.Rounded.CreateNewFolder, null)
                Spacer(Modifier.size(10.dp))
                Text("Add folder", style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}
