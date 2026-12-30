package com.pulse.music.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class NoBrandTest {
    @Test fun decodesWebCodesAndKeepsJsonValid() {
        assertEquals("{\"t\":\"Chaleya (From \\\"Jawan\\\") & Don't\"}",
            decodeEntities("{\"t\":\"Chaleya (From &quot;Jawan&quot;) &amp; Don&#039;t\"}"))
    }

    @Test fun takesTheBrandOutOfNames() {
        assertEquals("Top charts: Hindi - Top 50", "New Saavn Charts - Editorial - Hindi - Top 50".noBrand())
        assertEquals("Originals", "JioSaavn Originals".noBrand())
        assertEquals("Filmy Tadka", "Filmy Tadka".noBrand())
        assertEquals("", (null as String?).noBrand())
    }
}
