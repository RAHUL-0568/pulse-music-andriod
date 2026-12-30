package com.pulse.music.video

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ExploreTest {
    @Test fun moodFollowsTheClock() {
        assertEquals(listOf("Chill", "Energize", "Focus", "Romance", "Chill"), listOf(4, 5, 12, 17, 22).map(::moodAt))
        assertTrue((0..23).all { moodAt(it) in moods })
    }

    @Test fun prefersIndianPlaylistsAndRotatesDaily() {
        val titles = listOf("Pump-Up Pop", "Bollywood Dance", "Cardio", "Desi Beats")
        assertEquals(listOf(1, 3, 1), (0..2).map { pickPlaylist(titles, it) })
        assertEquals(1, pickPlaylist(listOf("a", "b"), 3))
        assertNull(pickPlaylist(emptyList(), 3))
    }
}
