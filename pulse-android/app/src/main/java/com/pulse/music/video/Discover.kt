package com.pulse.music.video

import com.pulse.music.domain.Song
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject

/** YouTube Music's internal API picks what to suggest; the songs themselves still come from Pulse. */
object Discover {
    private val http = OkHttpClient()
    // OkHttp runs 5 requests to a server at once: these leave 2 free for what was just tapped
    private val slots = Semaphore(3)

    internal fun collect(o: Any?, key: String, out: MutableList<Any>) {
        if (o is JSONArray) for (i in 0 until o.length()) collect(o.opt(i), key, out)
        if (o is JSONObject) for (k in o.keys()) {
            val value = o.opt(k) ?: continue
            if (k == key) out.add(value) else collect(value, key, out)
        }
    }

    internal fun music(endpoint: String, body: JSONObject): JSONObject {
        val client = JSONObject().put("clientName", "WEB_REMIX").put("clientVersion", "1.20261220.01.00").put("hl", "en").put("gl", "IN")
        body.put("context", JSONObject().put("client", client))
        val request = Request.Builder().url("https://music.youtube.com/youtubei/v1/$endpoint?prettyPrint=false")
            .header("User-Agent", "Mozilla/5.0").header("Origin", "https://music.youtube.com")
            .post(body.toString().toRequestBody("application/json".toMediaType())).build()
        return http.newCall(request).execute().use { JSONObject(it.body!!.string()) }
    }

    private fun firstRun(text: JSONObject?) = text?.optJSONArray("runs")?.optJSONObject(0)?.optString("text").orEmpty()

    /** The "radio" YouTube Music would play after this song, as title to artist. */
    private fun radio(seed: Song): List<Pair<String, String>> = try {
        val found = mutableListOf<Any>()
        collect(music("search", JSONObject().put("query", "${seed.title} ${seed.artist}")
            .put("params", "EgWKAQIIAWoKEAoQAxAEEAkQBQ==")), "videoId", found) // songs only
        val id = found.firstOrNull() as? String
        if (id == null) emptyList() else {
            val rows = mutableListOf<Any>()
            collect(music("next", JSONObject().put("videoId", id).put("playlistId", "RDAMVM$id").put("isAudioOnly", true)),
                "playlistPanelVideoRenderer", rows)
            rows.filterIsInstance<JSONObject>()
                .map { firstRun(it.optJSONObject("title")) to firstRun(it.optJSONObject("shortBylineText")) }
                .filter { it.first.isNotEmpty() && it.second.isNotEmpty() }
        }
    } catch (e: Exception) { emptyList() }

    /** Up to 18 songs like [seeds] (the first three are used), found through [search]. */
    suspend fun suggestions(seeds: List<Song>, search: suspend (String) -> List<Song>): List<Song> = coroutineScope {
        val used = seeds.take(3)
        val radios = used.map { async(Dispatchers.IO) { radio(it) } }.awaitAll()
        // take turns between the seeds, skipping what was just played
        val wanted = (0 until (radios.maxOfOrNull { it.size } ?: 0))
            .flatMap { i -> radios.mapNotNull { it.getOrNull(i) } }
            .distinct()
            .filter { w -> used.none { sameSong(it.title, it.artist, w.first, w.second) } }
            .take(18)
        inPulse(wanted, search)
    }

    /** The same songs as Pulse has them, found through [search]; ones it lacks are left out. */
    suspend fun inPulse(wanted: List<Pair<String, String>>, search: suspend (String) -> List<Song>): List<Song> = coroutineScope {
        wanted.map { w ->
            async { slots.withPermit { search("${w.first} ${w.second}") }.firstOrNull { sameSong(w.first, w.second, it.title, it.artist) } }
        }.awaitAll().filterNotNull().distinctBy { it.id }
    }

    /** What YouTube would have completed this to: used when a search finds nothing. */
    suspend fun spelling(query: String): String? = withContext(Dispatchers.IO) {
        try {
            val url = "https://suggestqueries.google.com/complete/search?client=firefox&ds=yt&ie=utf-8&oe=utf-8&q=" +
                java.net.URLEncoder.encode(query, "UTF-8")
            val text = http.newCall(Request.Builder().url(url).build()).execute().use { it.body!!.string() }
            JSONArray(text).getJSONArray(1).optString(0).takeIf { it.isNotBlank() }
        } catch (e: Exception) { null }
    }
}
