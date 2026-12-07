package app.earshot

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.earshot.ui.AppViewModel
import app.earshot.ui.EarshotTheme
import app.earshot.ui.FullPlayer
import app.earshot.ui.LibraryScreen
import app.earshot.ui.MiniPlayer
import app.earshot.ui.ShowScreen

class MainActivity : ComponentActivity() {
    private val vm: AppViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            EarshotTheme {
                Surface(color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxSize()) {
                    App(vm)
                }
            }
        }
    }
}

@androidx.compose.runtime.Composable
private fun App(vm: AppViewModel) {
    val shows by vm.shows.collectAsStateWithLifecycle()
    val player by vm.player.state.collectAsStateWithLifecycle()
    var openShowId by rememberSaveable { mutableStateOf<String?>(null) }
    var expanded by rememberSaveable { mutableStateOf(false) }
    val hasMedia = player.mediaId != null
    val bottomInset = if (hasMedia) 96.dp else 0.dp

    val pickFolder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        uri?.let(vm::addFolder)
    }

    val openShow = shows.firstOrNull { it.id == openShowId }
    BackHandler(enabled = openShow != null && !expanded) { openShowId = null }

    Box(Modifier.fillMaxSize()) {
        AnimatedContent(
            targetState = openShow,
            transitionSpec = {
                if (targetState != null) {
                    (slideInHorizontally { it / 4 } + fadeIn()) togetherWith (slideOutHorizontally { -it / 8 } + fadeOut())
                } else {
                    (slideInHorizontally { -it / 8 } + fadeIn()) togetherWith (slideOutHorizontally { it / 4 } + fadeOut())
                }
            },
            contentKey = { it?.id },
            label = "screens",
        ) { show ->
            if (show == null) {
                LibraryScreen(
                    vm = vm,
                    bottomInset = bottomInset,
                    onOpenShow = { openShowId = it.id },
                    onAddFolder = { pickFolder.launch(null) },
                )
            } else {
                ShowScreen(show, vm, bottomInset, onBack = { openShowId = null })
            }
        }

        AnimatedVisibility(
            visible = hasMedia && !expanded,
            enter = slideInVertically { it } + fadeIn(),
            exit = slideOutVertically { it } + fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter),
        ) {
            MiniPlayer(player, onExpand = { expanded = true }, onPlayPause = vm.player::playPause)
        }

        AnimatedVisibility(
            visible = hasMedia && expanded,
            enter = slideInVertically { it },
            exit = slideOutVertically { it },
        ) {
            FullPlayer(player, vm, onCollapse = { expanded = false })
        }
    }
}
