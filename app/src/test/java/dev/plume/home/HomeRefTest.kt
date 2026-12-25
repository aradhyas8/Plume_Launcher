package dev.plume.home

import org.junit.Assert.assertEquals
import org.junit.Test

class HomeRefTest {
    @Test fun horizontalLayoutKeepsOnlyTheHorizontalScroll() {
        assertEquals(800 to 0, restoredScroll(800, 300, horizontal = true))
    }

    @Test fun verticalLayoutKeepsOnlyTheVerticalScroll() {
        assertEquals(0 to 300, restoredScroll(800, 300, horizontal = false))
    }

    @Test fun negativeScrollIsDropped() {
        assertEquals(0 to 0, restoredScroll(-5, -1, horizontal = true))
        assertEquals(0 to 0, restoredScroll(-5, -1, horizontal = false))
    }
}
