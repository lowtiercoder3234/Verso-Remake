package com.music.bitchord.download

import android.content.ContentUris
import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.util.Log
import android.widget.Toast
import androidx.core.net.toUri
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.settings.DownloadStorage
import com.music.bitchord.data.spotify.LocalPlaylistStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Where downloads live, and getting them back.
 *
 *  - [move] carries the downloads already on the device over to a newly
 *    chosen [DownloadStorage].
 *  - [adoptFromMusic] re-links files left in `Music/Verso` to the songs the app
 *    knows, so that after a reinstall they read as downloads rather than as
 *    local music.
 */
object DownloadLocations {

    private const val TAG = "Verso"

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val moving = AtomicBoolean(false)

    // ---- Changing where downloads are kept ----------------------------------

    fun moveAsync(context: Context, mode: DownloadStorage) {
        val app = context.applicationContext
        scope.launch {
            val changed = move(app, mode)
            if (changed > 0) toast(app, "Moved $changed downloads")
        }
    }

    /**
     * Brings every recorded download into line with [mode] and returns how many
     * files were copied or moved.
     *
     * A file is copied first, the record is pointed at the copy, and only then
     * is the old one deleted — so a failure part-way leaves a download in one
     * place or the other, never in neither. Offline packages and formats the
     * shared Music folder refuses (WebM) stay where they are.
     */
    suspend fun move(context: Context, mode: DownloadStorage): Int = withContext(Dispatchers.IO) {
        if (!moving.compareAndSet(false, true)) return@withContext 0
        try {
            var changed = 0
            Downloads.saved.value.values.toSet().forEach { recorded ->
                val uri = recorded.toUri()
                if (uri.scheme == "file" && uri.path?.contains("/offline-hls/") == true) return@forEach
                val name = DownloadStore.displayName(context, uri) ?: return@forEach
                val mime = DownloadStore.mimeTypeFor(name)
                val isPrivate = DownloadStore.isPrivate(context, uri)
                when (mode) {
                    DownloadStorage.EXTERNAL -> if (isPrivate && mime != null) {
                        val copy = DownloadStore.copyTo(context, uri, name, mime, shared = true)
                        if (copy != null) {
                            Downloads.repoint(recorded, copy.toString())
                            DownloadStore.delete(context, uri)
                            changed++
                        }
                    }
                    DownloadStorage.INTERNAL -> if (!isPrivate) {
                        val copy = DownloadStore.copyTo(
                            context, uri, name, mime ?: "application/octet-stream", shared = false,
                        )
                        if (copy != null) {
                            Downloads.repoint(recorded, copy.toString())
                            DownloadStore.delete(context, uri)
                            changed++
                        }
                    }
                    DownloadStorage.BOTH -> if (isPrivate) {
                        if (mime != null && DownloadStore.existing(context, name, shared = true) == null &&
                            DownloadStore.mirrorToShared(context, uri)
                        ) changed++
                    } else {
                        // The record belongs in private storage in this mode; the
                        // shared file stays as the second copy.
                        val copy = DownloadStore.copyTo(
                            context, uri, name, mime ?: "application/octet-stream", shared = false,
                        )
                        if (copy != null) {
                            Downloads.repoint(recorded, copy.toString())
                            changed++
                        }
                    }
                }
            }
            changed
        } finally {
            moving.set(false)
        }
    }

    // ---- Getting downloads back after a reinstall ---------------------------

    fun scanAsync(context: Context) {
        val app = context.applicationContext
        scope.launch {
            val found = adoptFromMusic(app)
            toast(app, if (found > 0) "Found $found downloads in Music/Verso" else "No new downloads found in Music/Verso")
        }
    }

    /**
     * Records the files in `Music/Verso` as downloads of the songs in the
     * on-device playlists, and returns how many were.
     *
     * The app's record of what it downloaded dies with an uninstall, but the
     * files do not; they are matched back by file name (artist and title, as
     * [DownloadStore.fileNameFor] writes them) or, failing that, by the title
     * and artist tags. A file is only taken when exactly one known song fits,
     * and a song already recorded is left alone.
     *
     * Reading files a previous install made needs the same audio permission as
     * the Local music page; without it the query simply finds nothing.
     */
    suspend fun adoptFromMusic(context: Context): Int = withContext(Dispatchers.IO) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return@withContext 0
        val recorded = Downloads.saved.value
        val claimed = recorded.values.toSet()
        val candidates = LocalPlaylistStore.playlists.value
            .flatMap { it.songs }
            .distinctBy { it.videoId }
            .filter { it.videoId !in recorded }
        if (candidates.isEmpty()) return@withContext 0

        val byStem = HashMap<String, Song?>()
        val byTags = HashMap<String, Song?>()
        candidates.forEach { song ->
            val stem = DownloadStore.fileNameFor(song, "m4a").removeSuffix(".m4a")
            // A key two different songs share is poisoned: null says "ambiguous".
            byStem[normal(stem)] = if (byStem.containsKey(normal(stem))) null else song
            val tagKey = normal(song.artist) + "|" + normal(song.title)
            byTags[tagKey] = if (byTags.containsKey(tagKey)) null else song
        }

        var adopted = 0
        val taken = HashSet<String>()
        runCatching {
            context.contentResolver.query(
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                arrayOf(
                    MediaStore.MediaColumns._ID,
                    MediaStore.MediaColumns.DISPLAY_NAME,
                    MediaStore.Audio.Media.TITLE,
                    MediaStore.Audio.Media.ARTIST,
                ),
                "${MediaStore.MediaColumns.RELATIVE_PATH} LIKE ?",
                arrayOf("%${DownloadStore.FOLDER}%"),
                null,
            )?.use { cursor ->
                while (cursor.moveToNext()) {
                    val uri = ContentUris.withAppendedId(
                        MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                        cursor.getLong(0),
                    )
                    if (uri.toString() in claimed) continue
                    val file = cursor.getString(1).orEmpty()
                    val stem = file.substringBeforeLast('.').replace(Regex("""\s\(\d+\)$"""), "")
                    val tags = normal(cursor.getString(3).orEmpty()) + "|" + normal(cursor.getString(2).orEmpty())
                    val song = byStem[normal(stem)] ?: byTags[tags] ?: continue
                    if (!taken.add(song.videoId)) continue
                    Downloads.adoptExisting(song, uri)
                    adopted++
                }
            }
        }.onFailure { Log.w(TAG, "scan of Music/${DownloadStore.FOLDER} failed: ${it.message}") }
        adopted
    }

    private fun normal(text: String): String = text.lowercase().filter { it.isLetterOrDigit() }

    private fun toast(context: Context, message: String) {
        Handler(Looper.getMainLooper()).post {
            Toast.makeText(context, message, Toast.LENGTH_LONG).show()
        }
    }
}
