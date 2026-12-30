package com.pulse.music.video

import org.json.JSONObject

/** The mood shown first changes with the phone's clock. */
fun moodAt(hour: Int) = when (hour) {
    in 5..11 -> "Energize"
    in 12..16 -> "Focus"
    in 17..21 -> "Romance"
    else -> "Chill"
}

val moods = listOf("Energize", "Feel good", "Focus", "Commute", "Romance", "Chill", "Sleep")

/** Indian playlists first, and a different one of them each day. */
fun pickPlaylist(titles: List<String>, day: Int): Int? {
    val indian = titles.indices.filter { Regex("bollywood|hindi|indian|desi", RegexOption.IGNORE_CASE).containsMatchIn(titles[it]) }
    val from = indian.ifEmpty { titles.indices.toList() }
    return if (from.isEmpty()) null else from[day % from.size]
}

/** YouTube Music's home lists, as title to artist. YouTube changes them; an empty list means "show nothing". */
object Explore {
    private data class Card(val title: String, val subtitle: String, val id: String, val params: String)

    private fun all(json: Any, key: String) =
        mutableListOf<Any>().also { Discover.collect(json, key, it) }.filterIsInstance<JSONObject>()

    private fun text(o: JSONObject?): String {
        val runs = o?.optJSONArray("runs") ?: return ""
        return (0 until runs.length()).joinToString("") { runs.getJSONObject(it).optString("text") }
    }

    private fun browse(id: String, params: String = ""): JSONObject =
        Discover.music("browse", JSONObject().put("browseId", id).apply { if (params.isNotEmpty()) put("params", params) })

    private fun cards(json: JSONObject) = all(json, "musicTwoRowItemRenderer").map {
        val to = it.optJSONObject("navigationEndpoint")?.optJSONObject("browseEndpoint")
        Card(text(it.optJSONObject("title")), text(it.optJSONObject("subtitle")), to?.optString("browseId").orEmpty(), "")
    }

    /** The songs of a playlist. */
    private fun tracks(playlistId: String): List<Pair<String, String>> =
        all(browse(playlistId), "musicResponsiveListItemRenderer").mapNotNull { row ->
            val columns = row.optJSONArray("flexColumns") ?: return@mapNotNull null
            fun column(i: Int) = text(columns.optJSONObject(i)
                ?.optJSONObject("musicResponsiveListItemFlexColumnRenderer")?.optJSONObject("text"))
            (column(0) to column(1)).takeIf { it.first.isNotEmpty() && it.second.isNotEmpty() }
        }

    private fun safely(block: () -> List<Pair<String, String>>) = try { block() } catch (e: Exception) { emptyList() }

    private fun chart(vararg words: String) = safely {
        val found = cards(browse("FEmusic_charts")).firstOrNull { c -> c.id.startsWith("VL") && words.all { it in c.title } }
        found?.let { tracks(it.id) }.orEmpty()
    }

    fun trending() = chart("Trending")

    fun hindiChart() = chart("Weekly", "Hindi")

    fun newSingles() = safely {
        cards(browse("FEmusic_new_releases")).filter { it.subtitle.startsWith("Single") }
            .map { it.title to it.subtitle.substringAfter("\u2022").trim() }
    }

    fun mood(name: String, day: Int) = safely {
        val button = all(browse("FEmusic_moods_and_genres"), "musicNavigationButtonRenderer")
            .firstOrNull { text(it.optJSONObject("buttonText")) == name }
        val to = button?.optJSONObject("clickCommand")?.optJSONObject("browseEndpoint")
        if (to == null) emptyList() else {
            val lists = cards(browse(to.optString("browseId"), to.optString("params"))).filter { it.id.startsWith("VL") }
            pickPlaylist(lists.map { it.title }, day)?.let { tracks(lists[it].id) }.orEmpty()
        }
    }
}
