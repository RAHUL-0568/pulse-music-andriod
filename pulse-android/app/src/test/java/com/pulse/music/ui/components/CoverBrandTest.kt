package com.pulse.music.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import kotlin.math.hypot

class CoverBrandTest {
    private fun cover(x: Float, y: Float, r: Float) = { px: Int, py: Int ->
        if (hypot(px - x * 500, py - y * 500) <= r * 500) 0xFF2BBCB0.toInt() else 0xFF301040.toInt()
    }

    @Test fun findsTheLogoWhereItSits() {
        assertEquals(0.087f, logoSpot(500, 500, cover(0.087f, 0.087f, 0.040f))?.x)
        assertEquals(0.150f, logoSpot(500, 500, cover(0.150f, 0.150f, 0.064f))?.x)
        assertEquals(0.913f, logoSpot(500, 500, cover(0.913f, 0.087f, 0.040f))?.x)
    }

    @Test fun leavesPlainCoversAlone() {
        assertNull(logoSpot(500, 500) { _, _ -> 0xFF301040.toInt() })
        assertNull(logoSpot(500, 500, cover(0.5f, 0.5f, 0.1f)))
    }
}
