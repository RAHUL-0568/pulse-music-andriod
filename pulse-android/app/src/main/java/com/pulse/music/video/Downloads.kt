package com.pulse.music.video

import android.content.Context
import android.net.Uri
import androidx.media3.common.MediaItem
import com.google.gson.Gson
import com.pulse.music.domain.Song
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

/** Songs saved for offline play, each with its official video when there is one. */
object Downloads {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val oneAtATime = Mutex()

    /** Ids waiting or downloading now. */
    val pending = MutableStateFlow<Set<String>>(emptySet())

    /** Goes up whenever the saved list changes, so screens can re-read it. */
    val changes = MutableStateFlow(0)

    private fun file(context: Context, songId: String, kind: String) =
        File(File(context.noBackupFilesDir, "downloads").apply { mkdirs() }, songId.replace(Regex("[^A-Za-z0-9]"), "_") + "_" + kind)

    private fun prefs(context: Context) = context.getSharedPreferences("pm_downloads", Context.MODE_PRIVATE)

    fun songFile(context: Context, songId: String): File? = file(context, songId, "song.m4a").takeIf { it.exists() }

    fun videoItem(context: Context, songId: String): MediaItem? {
        val video = file(context, songId, "video.mp4")
        val audio = file(context, songId, "video.m4a")
        if (!video.exists() || !audio.exists()) return null
        return MediaItem.Builder().setUri(Uri.fromFile(video)).setTag(VideoTag(Uri.fromFile(audio))).build()
    }

    fun list(context: Context): List<Song> = try {
        Gson().fromJson(prefs(context).getString("songs", "[]"), Array<Song>::class.java).toList()
            .filter { songFile(context, it.id) != null }
    } catch (e: Exception) { emptyList() }

    @Synchronized
    private fun store(context: Context, songs: List<Song>) {
        prefs(context).edit().putString("songs", Gson().toJson(songs)).commit()
        changes.update { it + 1 }
    }

    fun remove(context: Context, songId: String) {
        listOf("song.m4a", "video.mp4", "video.m4a").forEach { file(context, songId, it).delete() }
        store(context, list(context).filter { it.id != songId })
    }

    // Written under another name first, so a half download never counts as saved.
    private fun complete(to: File, write: (File) -> Unit) {
        val part = File(to.path + ".part")
        try {
            write(part)
            if (!part.renameTo(to)) throw java.io.IOException("Could not save the file")
        } finally {
            part.delete()
        }
    }

    /**
     * Saves the song, and with [withVideo] its official video too. Runs on while the app is alive.
     * [done] gets the message to show.
     */
    fun add(context: Context, song: Song, withVideo: Boolean, audioUrl: suspend () -> String, done: (String) -> Unit) {
        if (song.id in pending.value) return
        pending.update { it + song.id }
        val app = context.applicationContext
        scope.launch {
            val message = oneAtATime.withLock {
                try {
                    val url = audioUrl()
                    if (!url.startsWith("http")) throw java.io.IOException("Could not find this song")
                    complete(file(app, song.id, "song.m4a")) { YouTubeVideo.saveWhole(url, it) }
                    store(app, listOf(song) + list(app).filter { it.id != song.id })
                    if (!withVideo) "Song saved: ${song.title}" else saveVideo(app, song)
                } catch (e: Exception) {
                    e.message ?: "Download failed"
                }
            }
            pending.update { it - song.id }
            withContext(Dispatchers.Main) { done(message) }
        }
    }

    private suspend fun saveVideo(context: Context, song: Song): String = try {
        val videoId = YouTubeVideo.find(song)
        if (videoId == null) "Song saved. It has no official video."
        else {
            val formats = YouTubeVideo.streams(videoId).getJSONArray("adaptiveFormats")
            val all = (0 until formats.length()).map { formats.getJSONObject(it) }.filter { it.has("url") && it.has("contentLength") }
            val audio = all.firstOrNull { it.optInt("itag") == 140 }
            // the best H.264 picture up to 1080p
            val video = all.filter { "avc1" in it.optString("mimeType") && minOf(it.optInt("width"), it.optInt("height")) <= 1080 }
                .maxByOrNull { minOf(it.optInt("width"), it.optInt("height")) }
            if (audio == null || video == null) "Song saved. Its video cannot be downloaded."
            else {
                complete(file(context, song.id, "video.m4a")) { YouTubeVideo.saveRanges(audio.getString("url"), it, audio.getLong("contentLength")) }
                complete(file(context, song.id, "video.mp4")) { YouTubeVideo.saveRanges(video.getString("url"), it, video.getLong("contentLength")) }
                changes.update { it + 1 }
                "Song and video saved: ${song.title}"
            }
        }
    } catch (e: Exception) {
        "Song saved. The video failed: ${e.message}"
    }
}
