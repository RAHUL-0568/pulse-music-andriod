package com.pulse.music.video

import com.pulse.music.domain.Song
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException

/** Uses YouTube's internal API (not official): if videos stop loading, look here first. */
object YouTubeVideo {
    const val USER_AGENT = "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/17.0 Safari/605.1.15"
    private const val CHUNK = 4L * 1024 * 1024
    // IPv4 first: YouTube answers "confirm you're not a bot" to the player request over IPv6.
    private val http = OkHttpClient.Builder().dns(object : okhttp3.Dns {
        override fun lookup(hostname: String) = okhttp3.Dns.SYSTEM.lookup(hostname).sortedBy { it !is java.net.Inet4Address }
    }).build()
    private var visitor: String? = null

    private fun call(request: Request.Builder): String =
        http.newCall(request.header("User-Agent", USER_AGENT).build()).execute().use {
            if (!it.isSuccessful) throw IOException("YouTube answered with error ${it.code} for ${it.request.url.encodedPath.take(30)}")
            it.body!!.string()
        }

    private fun post(endpoint: String, body: JSONObject, visitorId: String? = null): JSONObject {
        val request = Request.Builder().url("https://www.youtube.com/youtubei/v1/$endpoint?prettyPrint=false")
            .post(body.toString().toRequestBody("application/json".toMediaType()))
        if (visitorId != null) request.header("X-Goog-Visitor-Id", visitorId)
        return JSONObject(call(request))
    }

    private fun renderers(o: Any?, out: MutableList<JSONObject>) {
        if (o is JSONArray) for (i in 0 until o.length()) renderers(o.opt(i), out)
        if (o is JSONObject) for (key in o.keys()) {
            val value = o.opt(key)
            if (key == "videoRenderer" && value is JSONObject) out.add(value) else renderers(value, out)
        }
    }

    private fun text(o: JSONObject?): String =
        o?.optJSONArray("runs")?.optJSONObject(0)?.optString("text") ?: o?.optString("simpleText").orEmpty()

    suspend fun find(song: Song): String? = withContext(Dispatchers.IO) {
        val client = JSONObject().put("clientName", "WEB").put("clientVersion", "2.20261220.01.00").put("hl", "en").put("gl", "IN")
        val json = post("search", JSONObject().put("context", JSONObject().put("client", client))
            .put("query", "${song.title} ${song.artist} official video").put("params", "EgIQAQ=="))
        val found = mutableListOf<JSONObject>()
        renderers(json, found) // arrays keep YouTube's ranking
        val candidates = found.map { v ->
            val length = text(v.optJSONObject("lengthText")).split(":").fold(0) { total, part -> total * 60 + (part.toIntOrNull() ?: 0) }
            Candidate(v.optString("videoId"), text(v.optJSONObject("title")), text(v.optJSONObject("ownerText")), v.has("ownerBadges"), length)
        }
        pickVideo(candidates, song.title, song.artist, ((song.durationMs ?: 0) / 1000).toInt())
    }

    /** The visionOS client still returns a plain HLS manifest and direct file links. */
    suspend fun streams(videoId: String): JSONObject = withContext(Dispatchers.IO) {
        val id = visitor ?: Regex("\"visitorData\":\"([^\"]+)\"")
            .find(call(Request.Builder().url("https://www.youtube.com/")))?.groupValues?.get(1)
            ?: throw IOException("Could not reach YouTube")
        visitor = id
        val client = JSONObject().put("clientName", "VISIONOS").put("clientVersion", "1.02").put("deviceMake", "Apple")
            .put("deviceModel", "RealityDevice17,1").put("osName", "visionOS").put("osVersion", "26.5.23O471")
            .put("userAgent", USER_AGENT).put("visitorData", id).put("hl", "en").put("gl", "IN")
        val json = post("player", JSONObject().put("context", JSONObject().put("client", client)).put("videoId", videoId), id)
        json.optJSONObject("streamingData") ?: run {
            visitor = null // a stale id gets the bot check
            throw IOException(json.optJSONObject("playabilityStatus")?.optString("reason") ?: "No stream for this video")
        }
    }

    /** The video's picture without its sound, as an HLS playlist. */
    suspend fun picture(videoId: String, maxSide: Int): String? = withContext(Dispatchers.IO) {
        pickPicture(call(Request.Builder().url(streams(videoId).getString("hlsManifestUrl"))), maxSide)
    }

    // ---- Saving to disk -----------------------------------------------------

    /** A whole file in one request (the song servers allow that). */
    fun saveWhole(url: String, to: File) {
        http.newCall(Request.Builder().url(url).header("User-Agent", USER_AGENT).build()).execute().use {
            if (!it.isSuccessful) throw IOException("The download failed with error ${it.code}")
            to.outputStream().use { out -> it.body!!.byteStream().copyTo(out) }
        }
    }

    // One 4 MB range at a time: YouTube refuses a request for the whole file.
    fun saveRanges(url: String, to: File, size: Long) {
        var at = 0L
        to.outputStream().use { out ->
            while (at < size) {
                val request = Request.Builder().url(url).header("User-Agent", USER_AGENT)
                    .header("Range", "bytes=$at-${minOf(size, at + CHUNK) - 1}").build()
                val part = http.newCall(request).execute().use {
                    if (it.code != 206) throw IOException("YouTube answered with error ${it.code} at byte $at of the file")
                    it.body!!.bytes()
                }
                if (part.isEmpty()) throw IOException("The download stopped early")
                out.write(part)
                at += part.size
            }
        }
    }
}