package app.earshot.data

import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import androidx.core.content.edit
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import org.json.JSONArray
import org.json.JSONObject

/** Small app settings. */
object Prefs {
    private lateinit var prefs: SharedPreferences

    private val _newestFirst = MutableStateFlow<Set<String>>(emptySet())
    /** Show ids whose episode list is sorted newest (last file name) first. */
    val newestFirst: StateFlow<Set<String>> = _newestFirst.asStateFlow()

    const val THEME_SYSTEM = 0
    const val THEME_LIGHT = 1
    const val THEME_DARK = 2

    private val _theme = MutableStateFlow(THEME_SYSTEM)
    val theme: StateFlow<Int> = _theme.asStateFlow()

    private val _amoled = MutableStateFlow(false)
    /** Pure black backgrounds in dark mode. */
    val amoled: StateFlow<Boolean> = _amoled.asStateFlow()

    private val _skipBack = MutableStateFlow(10)
    val skipBackSeconds: StateFlow<Int> = _skipBack.asStateFlow()

    private val _skipForward = MutableStateFlow(30)
    val skipForwardSeconds: StateFlow<Int> = _skipForward.asStateFlow()

    private val _headphoneSkips = MutableStateFlow(true)
    /** Headphone next/previous (e.g. swipes) jump forward/back instead of changing episode. */
    val headphoneSkips: StateFlow<Boolean> = _headphoneSkips.asStateFlow()

    private val _useFileNames = MutableStateFlow(false)
    /** Show episodes by file name instead of the title stored in the file. */
    val useFileNames: StateFlow<Boolean> = _useFileNames.asStateFlow()

    private val _showDates = MutableStateFlow(true)
    /** Show each file's date in episode lists. */
    val showDates: StateFlow<Boolean> = _showDates.asStateFlow()

    private val _covers = MutableStateFlow<Map<String, String>>(emptyMap())
    /** Show id -> path of a cover image the user picked. */
    val customCovers: StateFlow<Map<String, String>> = _covers.asStateFlow()

    fun init(context: Context) {
        prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
        _newestFirst.value = prefs.getStringSet("newest_first", emptySet())!!.toSet()
        _theme.value = prefs.getInt("theme", THEME_SYSTEM)
        _amoled.value = prefs.getBoolean("amoled", false)
        _skipBack.value = prefs.getInt("skip_back", 10)
        _skipForward.value = prefs.getInt("skip_forward", 30)
        _headphoneSkips.value = prefs.getBoolean("headphone_skips", true)
        _useFileNames.value = prefs.getBoolean("use_file_names", false)
        _showDates.value = prefs.getBoolean("show_dates", true)
        _covers.value = runCatching {
            val o = JSONObject(prefs.getString("covers", "{}")!!)
            o.keys().asSequence().associateWith { o.getString(it) }
        }.getOrDefault(emptyMap())
    }

    fun setTheme(value: Int) { _theme.value = value; prefs.edit { putInt("theme", value) } }
    fun setAmoled(value: Boolean) { _amoled.value = value; prefs.edit { putBoolean("amoled", value) } }
    fun setSkipBack(seconds: Int) { _skipBack.value = seconds; prefs.edit { putInt("skip_back", seconds) } }
    fun setSkipForward(seconds: Int) { _skipForward.value = seconds; prefs.edit { putInt("skip_forward", seconds) } }
    fun setHeadphoneSkips(value: Boolean) { _headphoneSkips.value = value; prefs.edit { putBoolean("headphone_skips", value) } }
    fun setUseFileNames(value: Boolean) { _useFileNames.value = value; prefs.edit { putBoolean("use_file_names", value) } }
    fun setShowDates(value: Boolean) { _showDates.value = value; prefs.edit { putBoolean("show_dates", value) } }

    fun setCustomCover(showId: String, path: String?) {
        _covers.update { if (path == null) it - showId else it + (showId to path) }
        val o = JSONObject()
        _covers.value.forEach { (k, v) -> o.put(k, v) }
        prefs.edit { putString("covers", o.toString()) }
    }

    var speed: Float
        get() = prefs.getFloat("speed", 1f)
        set(value) = prefs.edit { putFloat("speed", value) }

    var folders: List<Folder>
        get() {
            val arr = JSONArray(prefs.getString("folders", "[]"))
            return List(arr.length()) {
                val o = arr.getJSONObject(it)
                Folder(o.getString("uri"), o.getString("name"))
            }
        }
        set(value) {
            val arr = JSONArray()
            value.forEach { arr.put(JSONObject().put("uri", it.uri).put("name", it.name)) }
            prefs.edit { putString("folders", arr.toString()) }
        }

    fun toggleNewestFirst(showId: String) {
        _newestFirst.update { if (showId in it) it - showId else it + showId }
        prefs.edit { putStringSet("newest_first", _newestFirst.value) }
    }
}

/** Remembers where you are in every episode, and which ones you've finished. */
object ProgressStore {
    private lateinit var prefs: SharedPreferences
    private lateinit var meta: SharedPreferences

    private val _state = MutableStateFlow<Map<String, Progress>>(emptyMap())
    val state: StateFlow<Map<String, Progress>> = _state.asStateFlow()

    fun init(context: Context) {
        prefs = context.getSharedPreferences("progress", Context.MODE_PRIVATE)
        meta = context.getSharedPreferences("playback", Context.MODE_PRIVATE)
        _state.value = prefs.all.mapNotNull { (k, v) -> (v as? String)?.let(::parse)?.let { k to it } }.toMap()
    }

    operator fun get(id: String): Progress? = _state.value[id]

    /** Where to start [id] from: its saved position, or the beginning if it was finished. */
    fun resumePosition(id: String): Long = get(id)?.takeIf { !it.played }?.positionMs ?: 0L

    fun savePosition(id: String, positionMs: Long, durationMs: Long) {
        val old = get(id)
        val dur = if (durationMs > 0) durationMs else old?.durationMs ?: 0L
        val finished = dur > 0 && dur - positionMs < 5_000
        put(id, Progress(if (finished) 0 else positionMs, dur, finished || (old?.played == true && positionMs < 1_000), now()))
    }

    fun setPlayed(id: String, played: Boolean) {
        val old = get(id)
        put(id, Progress(0, old?.durationMs ?: 0L, played, now()))
    }

    /**
     * Marks several episodes at once. Marking as unplayed only touches finished episodes,
     * so ones you're partway through keep their place.
     */
    fun setPlayed(ids: Collection<String>, played: Boolean) {
        val t = now()
        val changes = ids.mapNotNull { id ->
            val old = get(id)
            when {
                played -> id to Progress(0, old?.durationMs ?: 0L, true, t)
                old?.played == true -> id to Progress(0, old.durationMs, false, t)
                else -> null
            }
        }.toMap()
        if (changes.isEmpty()) return
        _state.update { it + changes }
        prefs.edit { changes.forEach { (id, p) -> putString(id, encode(p)) } }
    }

    private fun put(id: String, p: Progress) {
        _state.update { it + (id to p) }
        prefs.edit { putString(id, encode(p)) }
    }

    private fun encode(p: Progress) = "${p.positionMs}|${p.durationMs}|${if (p.played) 1 else 0}|${p.updatedAt}"

    private fun parse(s: String): Progress? = runCatching {
        val (a, b, c, d) = s.split('|')
        Progress(a.toLong(), b.toLong(), c == "1", d.toLong())
    }.getOrNull()

    private fun now() = System.currentTimeMillis()

    /** The last thing played, so the system can offer to resume it (e.g. from the lock screen or Bluetooth). */
    fun setLastPlayed(item: MediaItem) {
        val m = item.mediaMetadata
        val o = JSONObject()
            .put("id", item.mediaId)
            .put("title", m.title?.toString() ?: "")
            .put("artist", m.artist?.toString() ?: "")
            .put("art", m.artworkUri?.toString() ?: "")
        meta.edit { putString("last", o.toString()) }
    }

    fun lastPlayed(): MediaItem? {
        val o = meta.getString("last", null)?.let { runCatching { JSONObject(it) }.getOrNull() } ?: return null
        val id = o.getString("id")
        return MediaItem.Builder()
            .setMediaId(id)
            .setUri(Uri.parse(id))
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(o.optString("title"))
                    .setArtist(o.optString("artist"))
                    .setAlbumTitle(o.optString("artist"))
                    .setArtworkUri(o.optString("art").takeIf { it.isNotEmpty() }?.let(Uri::parse))
                    .setIsPlayable(true)
                    .setIsBrowsable(false)
                    .build()
            )
            .build()
    }
}
