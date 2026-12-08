package app.earshot.data

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest

data class ScanState(val done: Int, val total: Int)

/**
 * The library is built from folders the user picks. Every folder (at any depth) that
 * directly contains audio files becomes a show, and each audio file an episode.
 */
object LibraryRepo {
    private const val TAG = "LibraryRepo"
    private val AUDIO_EXT = setOf("mp3", "m4a", "m4b", "aac", "ogg", "oga", "opus", "flac", "wav", "mka", "weba", "3gp", "amr")
    private val IMAGE_EXT = setOf("jpg", "jpeg", "png", "webp")
    private val COVER_NAMES = listOf("cover", "folder", "artwork", "poster", "album", "front")

    private lateinit var app: Context
    private val mutex = Mutex()
    private var loaded = false

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    /** Shows as found on disk. */
    private val _scanned = MutableStateFlow<List<Show>>(emptyList())

    /** Shows with the user's choices applied: picked covers, and file names as titles. */
    val shows: StateFlow<List<Show>> =
        combine(_scanned, Prefs.customCovers, Prefs.useFileNames) { list, covers, useFileNames ->
            list.map { s ->
                val cover = covers[s.id]?.takeIf { File(it).exists() }
                val episodes = if (useFileNames) {
                    s.episodes.map { it.copy(title = it.fileName.substringBeforeLast('.')) }
                } else s.episodes
                s.copy(artPath = cover ?: s.artPath, episodes = episodes)
            }
        }.stateIn(scope, SharingStarted.Eagerly, emptyList())

    private val _folders = MutableStateFlow<List<Folder>>(emptyList())
    val folders: StateFlow<List<Folder>> = _folders.asStateFlow()

    private val _scan = MutableStateFlow<ScanState?>(null)
    /** Non-null while a scan runs. */
    val scan: StateFlow<ScanState?> = _scan.asStateFlow()

    private val libraryFile get() = File(app.filesDir, "library.json")
    private val metaFile get() = File(app.filesDir, "meta.json")
    private val artDir get() = File(app.filesDir, "art").apply { mkdirs() }

    fun init(context: Context) {
        app = context.applicationContext
        _folders.value = Prefs.folders
    }

    /** Loads the cached library from disk, so the app opens instantly. */
    suspend fun loadCache() = withContext(Dispatchers.IO) {
        if (loaded) return@withContext
        loaded = true
        if (_scanned.value.isEmpty()) runCatching { _scanned.value = readLibrary(JSONArray(libraryFile.readText())) }
    }

    suspend fun addFolder(uri: Uri) {
        runCatching {
            app.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val name = withContext(Dispatchers.IO) { displayName(uri) } ?: "Folder"
        if (_folders.value.none { it.uri == uri.toString() }) {
            _folders.value = _folders.value + Folder(uri.toString(), name)
            Prefs.folders = _folders.value
        }
        rescan()
    }

    suspend fun removeFolder(folder: Folder) {
        _folders.value = _folders.value.filterNot { it.uri == folder.uri }
        Prefs.folders = _folders.value
        runCatching {
            app.contentResolver.releasePersistableUriPermission(Uri.parse(folder.uri), Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        rescan()
    }

    suspend fun rescan() {
        if (mutex.isLocked) return
        mutex.withLock {
            withContext(Dispatchers.IO) {
                _scan.value = ScanState(0, 0)
                try {
                    val shows = scanAll()
                    _scanned.value = shows
                    libraryFile.writeText(writeLibrary(shows).toString())
                } catch (e: Exception) {
                    Log.e(TAG, "scan failed", e)
                } finally {
                    _scan.value = null
                }
            }
        }
    }

    /** Uses the image at [uri] as the cover for [showId]; null goes back to the one from the folder. */
    suspend fun setCustomCover(showId: String, uri: Uri?) = withContext(Dispatchers.IO) {
        val old = Prefs.customCovers.value[showId]
        if (uri == null) {
            Prefs.setCustomCover(showId, null)
        } else {
            val bytes = runCatching { app.contentResolver.openInputStream(uri)?.use { it.readBytes() } }.getOrNull()
                ?: return@withContext
            val bmp = decodeScaled(bytes, 1024) ?: return@withContext
            val file = File(artDir, "custom-${sha1(showId)}-${System.currentTimeMillis()}.jpg")
            runCatching { file.outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 90, it) } }
                .onFailure { return@withContext }
            Prefs.setCustomCover(showId, file.path)
        }
        old?.let { File(it).delete() }
    }

    // ---- scanning ----

    private class Child(val docId: String, val name: String, val mime: String, val modified: Long, val size: Long) {
        val ext = name.substringAfterLast('.', "").lowercase()
        val isDir = mime == Document.MIME_TYPE_DIR
        val isAudio = !isDir && (mime.startsWith("audio/") || mime == "application/ogg" || ext in AUDIO_EXT)
        val isImage = !isDir && (mime.startsWith("image/") || ext in IMAGE_EXT)
    }

    private class PendingShow(val tree: Uri, val docId: String, val name: String, val audio: List<Child>, val cover: Child?)

    private fun scanAll(): List<Show> {
        val pending = mutableListOf<PendingShow>()
        for (folder in _folders.value) {
            val tree = Uri.parse(folder.uri)
            try {
                val rootId = DocumentsContract.getTreeDocumentId(tree)
                walk(tree, rootId, folder.name, 0, pending)
            } catch (e: Exception) {
                Log.w(TAG, "cannot read ${folder.name}", e)
            }
        }

        val cache = readMetaCache()
        val total = pending.sumOf { it.audio.size }
        var done = 0
        _scan.value = ScanState(0, total)

        val shows = pending.map { p ->
            val showId = DocumentsContract.buildDocumentUriUsingTree(p.tree, p.docId).toString()
            val episodes = p.audio.map { c ->
                val uri = DocumentsContract.buildDocumentUriUsingTree(p.tree, c.docId)
                val key = "$uri|${c.modified}|${c.size}"
                val m = cache.optJSONObject(key) ?: readMeta(uri).also { cache.put(key, it) }
                done++
                if (done % 5 == 0 || done == total) _scan.value = ScanState(done, total)
                Episode(
                    id = uri.toString(),
                    showId = showId,
                    title = m.optString("t").ifBlank { c.name.substringBeforeLast('.') },
                    fileName = c.name,
                    durationMs = m.optLong("d"),
                    modified = c.modified,
                )
            }.sortedWith { a, b -> NaturalOrder.compare(a.fileName, b.fileName) }
            Show(showId, p.name, artFor(p, showId), episodes)
        }.sortedWith { a, b -> NaturalOrder.compare(a.title, b.title) }

        runCatching { metaFile.writeText(cache.toString()) }
        return shows
    }

    private fun walk(tree: Uri, docId: String, name: String, depth: Int, out: MutableList<PendingShow>) {
        if (depth > 8) return
        val kids = children(tree, docId).filterNot { it.name.startsWith(".") }
        val audio = kids.filter { it.isAudio }
        if (audio.isNotEmpty()) {
            val images = kids.filter { it.isImage }
            val cover = COVER_NAMES.firstNotNullOfOrNull { n ->
                images.firstOrNull { it.name.substringBeforeLast('.').equals(n, ignoreCase = true) }
            } ?: images.firstOrNull()
            out += PendingShow(tree, docId, name, audio, cover)
        }
        kids.filter { it.isDir }.forEach { walk(tree, it.docId, it.name, depth + 1, out) }
    }

    private fun children(tree: Uri, docId: String): List<Child> {
        val uri = DocumentsContract.buildChildDocumentsUriUsingTree(tree, docId)
        val cols = arrayOf(
            Document.COLUMN_DOCUMENT_ID, Document.COLUMN_DISPLAY_NAME, Document.COLUMN_MIME_TYPE,
            Document.COLUMN_LAST_MODIFIED, Document.COLUMN_SIZE,
        )
        val out = mutableListOf<Child>()
        app.contentResolver.query(uri, cols, null, null, null)?.use { c ->
            while (c.moveToNext()) {
                out += Child(
                    docId = c.getString(0),
                    name = c.getString(1) ?: "",
                    mime = c.getString(2) ?: "",
                    modified = if (c.isNull(3)) 0 else c.getLong(3),
                    size = if (c.isNull(4)) 0 else c.getLong(4),
                )
            }
        }
        return out
    }

    private fun displayName(tree: Uri): String? = runCatching {
        val doc = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
        app.contentResolver.query(doc, arrayOf(Document.COLUMN_DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }
    }.getOrNull()

    private fun readMeta(uri: Uri): JSONObject {
        val o = JSONObject()
        val r = MediaMetadataRetriever()
        try {
            r.setDataSource(app, uri)
            r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)?.trim()?.takeIf { it.isNotEmpty() }?.let { o.put("t", it) }
            o.put("d", r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L)
        } catch (e: Exception) {
            Log.w(TAG, "no metadata for $uri", e)
        } finally {
            runCatching { r.release() }
        }
        return o
    }

    // ---- artwork ----

    private fun artFor(p: PendingShow, showId: String): String? {
        val cover = p.cover
        if (cover != null) {
            val uri = DocumentsContract.buildDocumentUriUsingTree(p.tree, cover.docId)
            saveArt("$showId|${cover.docId}|${cover.modified}") {
                app.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            }?.let { return it }
        }
        // Fall back to the picture embedded in one of the first few files.
        for (c in p.audio.sortedWith { a, b -> NaturalOrder.compare(a.name, b.name) }.take(3)) {
            val uri = DocumentsContract.buildDocumentUriUsingTree(p.tree, c.docId)
            saveArt("$showId|${c.docId}|${c.modified}|embedded") {
                val r = MediaMetadataRetriever()
                try {
                    r.setDataSource(app, uri)
                    r.embeddedPicture
                } catch (e: Exception) {
                    null
                } finally {
                    runCatching { r.release() }
                }
            }?.let { return it }
        }
        return null
    }

    private val missing = mutableSetOf<String>()

    /** Downscales an image to at most 720px and stores it as a JPEG. Returns its path. */
    private fun saveArt(key: String, bytes: () -> ByteArray?): String? {
        val name = sha1(key)
        val file = File(artDir, "$name.jpg")
        if (file.exists()) return file.path
        if (name in missing) return null
        val data = runCatching { bytes() }.getOrNull()
        val bmp = data?.let { decodeScaled(it, 720) }
        if (bmp == null) {
            missing += name
            return null
        }
        return runCatching {
            file.outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 88, it) }
            file.path
        }.getOrNull()
    }

    private fun decodeScaled(data: ByteArray, max: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(data, 0, data.size, bounds)
        if (bounds.outWidth <= 0) return null
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= max && bounds.outHeight / (sample * 2) >= max) sample *= 2
        val bmp = BitmapFactory.decodeByteArray(data, 0, data.size, BitmapFactory.Options().apply { inSampleSize = sample })
            ?: return null
        val scale = max.toFloat() / maxOf(bmp.width, bmp.height)
        return if (scale < 1f) Bitmap.createScaledBitmap(bmp, (bmp.width * scale).toInt(), (bmp.height * scale).toInt(), true) else bmp
    }

    private fun sha1(s: String) = MessageDigest.getInstance("SHA-1").digest(s.toByteArray()).joinToString("") { "%02x".format(it) }

    // ---- persistence ----

    private fun readMetaCache(): JSONObject = runCatching { JSONObject(metaFile.readText()) }.getOrElse { JSONObject() }

    private fun writeLibrary(shows: List<Show>): JSONArray {
        val arr = JSONArray()
        for (s in shows) {
            val eps = JSONArray()
            s.episodes.forEach { e ->
                eps.put(
                    JSONObject().put("id", e.id).put("title", e.title).put("file", e.fileName)
                        .put("dur", e.durationMs).put("mod", e.modified)
                )
            }
            arr.put(JSONObject().put("id", s.id).put("title", s.title).put("art", s.artPath ?: "").put("eps", eps))
        }
        return arr
    }

    private fun readLibrary(arr: JSONArray): List<Show> = List(arr.length()) { i ->
        val o = arr.getJSONObject(i)
        val id = o.getString("id")
        val eps = o.getJSONArray("eps")
        Show(
            id = id,
            title = o.getString("title"),
            artPath = o.optString("art").takeIf { it.isNotEmpty() && File(it).exists() },
            episodes = List(eps.length()) { j ->
                val e = eps.getJSONObject(j)
                Episode(e.getString("id"), id, e.getString("title"), e.getString("file"), e.getLong("dur"), e.getLong("mod"))
            },
        )
    }
}
