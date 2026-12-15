package dev.plume.home

import org.junit.Assert.assertEquals
import org.junit.Test

/** How many Continue-watching cards fit a box: as many as fit at the minimum width, never more than four, never zero. */
class FitAcrossTest {
    @Test fun classicAndWallShowFourAcross() {
        assertEquals(4, fitAcross(864, 180, 16, 4))
        assertEquals(4, fitAcross(880, 180, 14, 4))
    }

    @Test fun aNarrowRailColumnShowsFewerBiggerCards() {
        assertEquals(3, fitAcross(604, 180, 12, 4))
    }

    @Test fun aBoxTooNarrowForTwoStillShowsOne() {
        assertEquals(1, fitAcross(300, 180, 12, 4))
        assertEquals(1, fitAcross(0, 180, 12, 4))
    }

    @Test fun aWideBoxIsCappedAtMax() {
        assertEquals(4, fitAcross(5000, 180, 16, 4))
    }
}
