package app.earshot.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.earshot.data.Episode
import app.earshot.data.Folder
import app.earshot.data.LibraryRepo
import app.earshot.data.Prefs
import app.earshot.data.ProgressStore
import app.earshot.data.Show
import app.earshot.data.toMediaItem
import app.earshot.playback.PlayerConnection
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class AppViewModel(app: Application) : AndroidViewModel(app) {
    val shows = LibraryRepo.shows
    val folders = LibraryRepo.folders
    val scan = LibraryRepo.scan
    val progress = ProgressStore.state
    val newestFirst = Prefs.newestFirst
    val player = PlayerConnection(app, viewModelScope)

    /** Episode id -> (show, episode), for finding what's playing. */
    val index = shows.map { list ->
        buildMap { list.forEach { s -> s.episodes.forEach { e -> put(e.id, s to e) } } }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())

    init {
        viewModelScope.launch {
            LibraryRepo.loadCache()
            LibraryRepo.rescan()
        }
    }

    fun addFolder(uri: Uri) = viewModelScope.launch { LibraryRepo.addFolder(uri) }
    fun removeFolder(folder: Folder) = viewModelScope.launch { LibraryRepo.removeFolder(folder) }
    fun rescan() = viewModelScope.launch { LibraryRepo.rescan() }

    fun orderedEpisodes(show: Show): List<Episode> =
        if (show.id in newestFirst.value) show.episodes.reversed() else show.episodes

    fun toggleOrder(show: Show) = Prefs.toggleNewestFirst(show.id)

    /**
     * Plays [episode] from where you left off, then carries on with the unfinished episodes
     * that follow it in the show's current order.
     */
    fun play(show: Show, episode: Episode, fromStart: Boolean = false) {
        val state = player.state.value
        if (!fromStart && state.mediaId == episode.id) {
            player.playPause()
            return
        }
        val ordered = orderedEpisodes(show)
        val idx = ordered.indexOfFirst { it.id == episode.id }
        val rest = ordered.drop(idx + 1).filter { ProgressStore[it.id]?.played != true }
        val start = if (fromStart) 0L else ProgressStore.resumePosition(episode.id)
        player.play((listOf(episode) + rest).map { it.toMediaItem(show) }, start)
    }

    /** The episode to pick up for a show: the one in progress, else the next unplayed one. */
    fun nextUp(show: Show): Episode? {
        val p = progress.value
        val ordered = orderedEpisodes(show)
        return ordered.filter { p[it.id]?.inProgress == true }.maxByOrNull { p[it.id]!!.updatedAt }
            ?: ordered.firstOrNull { p[it.id]?.played != true }
            ?: ordered.firstOrNull()
    }

    fun setPlayed(episode: Episode, played: Boolean) = ProgressStore.setPlayed(episode.id, played)

    fun setSpeed(speed: Float) {
        Prefs.speed = speed
        player.setSpeed(speed)
    }

    override fun onCleared() {
        player.release()
    }
}
