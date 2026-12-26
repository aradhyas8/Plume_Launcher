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

    @Test fun theStartGetsTheFirstFocusOnceItIsThere() {
        assertEquals(StartStep.WAIT, startStep("shows", there = false, keyed = false))
        assertEquals(StartStep.GO, startStep("shows", there = true, keyed = false))
    }

    @Test fun aKeyOrAThemeWithoutAStartKeepsTheUsualOrder() {
        assertEquals(StartStep.USUAL, startStep("shows", there = true, keyed = true))
        assertEquals(StartStep.USUAL, startStep(null, there = true, keyed = false))
    }
}
