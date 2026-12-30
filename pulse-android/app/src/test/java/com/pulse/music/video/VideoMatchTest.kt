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

    @Test fun matchesTheSameSong() {
        org.junit.Assert.assertTrue(sameSong("Kesariya (From \"Brahmastra\")", "Arijit Singh, Pritam", "Kesariya", "Arijit Singh"))
        org.junit.Assert.assertFalse(sameSong("Hello", "Adele", "Hello", "Lionel Richie"))
        org.junit.Assert.assertFalse(sameSong("Heeriye", "Arijit Singh", "Kesariya", "Arijit Singh"))
    }
}