package com.pulse.music.video

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class VideoMatchTest {
    private val results = listOf(
        Candidate("fan", "Kesariya | Arijit Singh", "Some Fan", false, 268),
        Candidate("lyric", "Kesariya (Lyrics) Arijit Singh", "7clouds", true, 266),
        Candidate("short", "Kesariya - Arijit Singh", "Sony Music India", true, 42),
        Candidate("good", "Kesariya - Film Version | Arijit Singh", "Sony Music India", true, 262),
    )

    @Test fun picksTheOfficialVideo() =
        assertEquals("good", pickVideo(results, "Kesariya (From \"Brahmastra\")", "Arijit Singh, Pritam", 268))

    @Test fun rejectsOtherSongsAndSingers() {
        assertNull(pickVideo(results, "Heeriye", "Arijit Singh", 199))
        val adele = listOf(Candidate("x", "Hello - Official Video", "Adele", true, 367))
        assertNull(pickVideo(adele, "Hello", "Lionel Richie", 250))
        assertEquals("x", pickVideo(adele, "Hello", "Adele", 295))
        assertNull(pickVideo(emptyList(), "Hello", "Adele", 0))
    }

    @Test fun takesTheSingersOwnLyricVideoWhenThereIsNoOther() {
        val own = listOf(
            Candidate("acoustic", "Guroor (Acoustic)", "Bharat Chauhan", true, 233),
            Candidate("audio", "Bharat Chauhan - Guroor (Official Audio)", "Bharat Chauhan", true, 338),
            Candidate("lyric", "Bharat Chauhan - Guroor (Official Lyric Video)", "Bharat Chauhan", true, 338),
        )
        assertEquals("lyric", pickVideo(own, "Guroor", "Bharat Chauhan", 337))
        assertNull(pickVideo(own.dropLast(1), "Guroor", "Bharat Chauhan", 337))
    }

    @Test fun backgroundLookupsLeaveRoomForTaps() {
        var running = 0
        var most = 0
        kotlinx.coroutines.runBlocking {
            Discover.inPulse(List(18) { "Song $it" to "Singer" }) {
                most = maxOf(most, ++running)
                kotlinx.coroutines.delay(5)
                running--
                emptyList()
            }
        }
        assertEquals(3, most)
    }

    @Test fun picksThePictureStream() {
        fun stream(codec: String, size: String, url: String) = "#EXT-X-STREAM-INF:CODECS=\"$codec\",RESOLUTION=$size,AUDIO=\"234\"\n$url"
        val manifest = listOf(
            stream("avc1.4D401F,mp4a.40.2", "1280x720", "https://v/720"),
            stream("avc1.640028,mp4a.40.2", "1920x1080", "https://v/1080"),
            stream("vp09.00.50.08,mp4a.40.2", "3840x2160", "https://v/2160"),
        ).joinToString("\n")
        assertEquals("https://v/1080", pickPicture(manifest, 1080))
        assertEquals("https://v/720", pickPicture(manifest, 720))
        assertNull(pickPicture(manifest, 360))
    }

    @Test fun matchesTheSameSong() {
        org.junit.Assert.assertTrue(sameSong("Kesariya (From \"Brahmastra\")", "Arijit Singh, Pritam", "Kesariya", "Arijit Singh"))
        org.junit.Assert.assertFalse(sameSong("Hello", "Adele", "Hello", "Lionel Richie"))
        org.junit.Assert.assertFalse(sameSong("Heeriye", "Arijit Singh", "Kesariya", "Arijit Singh"))
    }
}