package com.pulse.music.video

import kotlin.math.abs

/** One search result. [seconds] is 0 when YouTube gave no length. */
data class Candidate(val id: String, val title: String, val channel: String, val verified: Boolean, val seconds: Int)

private val banned = listOf("lyric", "lyrics", "lyrical", "audio", "cover", "remix", "slowed", "reverb", "lofi", "live", "jukebox",
    "teaser", "trailer", "promo", "karaoke", "reaction", "instrumental", "shorts", "status")

// Lower case words only, padded with spaces, so " live " does not match "alive".
private fun words(s: String) = s.lowercase().split(Regex("[\\s.,:;!?'\"|\\-_()\\[\\]{}/&+#]+"))
    .filter { it.isNotEmpty() }.joinToString(" ", " ", " ")

// "Kesariya (From \"Brahmastra\")" -> "Kesariya"
private fun core(s: String, stops: String): String {
    val i = s.indexOfFirst { it in stops }
    return if (i > 0) s.substring(0, i) else s
}

/** The official music video of this song, or null when no result is safe enough to call it that. */
fun pickVideo(results: List<Candidate>, title: String, artist: String, seconds: Int): String? {
    val song = words(core(title, "([-|"))
    val singer = words(core(artist, ",&|("))
    if (song.length < 3) return null
    return results.firstOrNull { v ->
        val name = words(v.title)
        // only verified channels: labels and the artists themselves
        v.verified && song in name &&
            banned.none { " $it " in name && " $it " !in words(title) } &&
            v.seconds >= 90 && (seconds <= 0 || abs(v.seconds - seconds) <= 120) &&
            // another singer's song with the same name must not get through
            ((singer.length > 2 && (singer in name || singer in words(v.channel))) || (seconds > 0 && abs(v.seconds - seconds) <= 10))
    }?.id
}

/** YouTube Music and the song list word things differently: same title, and the same first singer when both name one. */
fun sameSong(title: String, artist: String, otherTitle: String, otherArtist: String): Boolean {
    val name = words(core(title, "([-|"))
    if (name.length < 3 || name != words(core(otherTitle, "([-|"))) return false
    val one = words(core(artist, ",&|("))
    val two = words(core(otherArtist, ",&|("))
    return one.length < 3 || two.length < 3 || one in words(otherArtist) || two in words(artist)
}