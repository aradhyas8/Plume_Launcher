package dev.plume.home

import org.junit.Assert.assertEquals
import org.junit.Test

/** Hold-menu width and beside placement: content size, the anchor's minimum, RTL and the window's edges. */
class HoldMenuGeometryTest {
    private val min = 360

    @Test fun smallAnchorKeepsItsWidthAsTheMinimum() {
        assertEquals(200, menuWidth(120, 200, min, 800))
        assertEquals(250, menuWidth(250, 200, min, 800))
        assertEquals(360, menuWidth(500, 200, min, 800))
    }

    @Test fun wideAnchorSetsTheMenuWidth() {
        assertEquals(400, menuWidth(120, 400, min, 800))
        assertEquals(400, menuWidth(500, 400, min, 800))
        assertEquals(400, menuWidth(700, 400, min, 800))
    }

    @Test fun menuWidthStaysInsideTheScreenLimit() {
        assertEquals(300, menuWidth(700, 200, min, 300))
    }

    private fun beside(left: Int, top: Int, width: Int, height: Int, h: Int = 260, rtl: Boolean = false) =
        menuBeside(left, top, width, height, w = 240, h = h, windowW = 960, windowH = 540, side = 48, edge = 27, gap = 24, rtl = rtl)

    @Test fun besideASmallItemItIsCentredAboveIt() {
        assertEquals(288 to 122, beside(344, 406, 128, 97))
        assertEquals("kept off the window's edges", 48 to 122, beside(48, 406, 128, 97))
        assertEquals(672 to 122, beside(784, 406, 128, 97))
    }

    @Test fun withNoRoomAboveItStandsAtTheItemsSide() {
        assertEquals(500 to 150, beside(348, 150, 128, 97))
        assertEquals("no room at the right", 520 to 150, beside(784, 150, 128, 97))
        assertEquals("kept off the window's bottom", 113, beside(348, 400, 128, 97, h = 400).second)
    }

    @Test fun inRightToLeftItPrefersTheOtherSide() {
        assertEquals("kept off the window's other edge", 672 to 122, beside(784, 406, 128, 97, rtl = true))
        assertEquals(220 to 150, beside(484, 150, 128, 97, rtl = true))
        assertEquals("no room on that side", 200 to 150, beside(48, 150, 128, 97, rtl = true))
        assertEquals(148 to 316, beside(412, 242, 500, 210, h = 136, rtl = true))
    }

    @Test fun besideAWideItemItEndsWhereTheItemEnds() {
        assertEquals(572 to 316, beside(48, 242, 500, 210, h = 136))
    }

    @Test fun anItemAsWideAsTheWindowHasItUnderIt() {
        assertEquals(360 to 284, beside(0, 70, 960, 190, h = 136))
        assertEquals("or over it", 360 to 240, beside(0, 400, 960, 100, h = 136))
        assertEquals("or at its foot", 360 to 316, beside(0, 70, 960, 382, h = 136))
        assertEquals("in either direction", 360 to 284, beside(0, 70, 960, 190, h = 136, rtl = true))
    }

    @Test fun anAnchorClippedByTheLeftEdgeUsesNoSideThatCrossesIt() {
        assertEquals("in left-to-right", 48 to 150, beside(-100, 150, 120, 97))
        assertEquals("in right-to-left", 48 to 150, beside(-100, 150, 120, 97, rtl = true))
    }

    @Test fun anAnchorClippedByTheRightEdgeUsesNoSideThatCrossesIt() {
        assertEquals("in left-to-right", 672 to 150, beside(950, 150, 200, 97))
        assertEquals("in right-to-left", 672 to 150, beside(950, 150, 200, 97, rtl = true))
    }

    @Test fun anAnchorClippedByTheTopOrBottomKeepsTheMenuInside() {
        assertEquals("below the top edge", 500 to 27, beside(348, -40, 128, 97))
        assertEquals("mirrored", 84 to 27, beside(348, -40, 128, 97, rtl = true))
        assertEquals("above the bottom edge", 292 to 216, beside(348, 500, 128, 97))
        assertEquals("mirrored", 292 to 216, beside(348, 500, 128, 97, rtl = true))
        assertEquals("below the bottom edge", 292 to 253, beside(348, 600, 128, 97))
    }

    @Test fun aMenuThatWouldEndBelowTheWindowStaysAboveOrAtTheBottom() {
        assertEquals("side clears the bottom edge", 500 to 113, beside(348, 400, 128, 97, h = 400))
        assertEquals("in right-to-left", 84 to 113, beside(348, 400, 128, 97, h = 400, rtl = true))
        assertEquals("no room below goes above", 430 to 76, beside(300, 400, 500, 97, h = 300))
        assertEquals("in right-to-left", 430 to 76, beside(300, 400, 500, 97, h = 300, rtl = true))
    }

    @Test fun whenNeitherSideFitsTheMenuStandsUnderOrAtTheItem() {
        assertEquals("under it", 430 to 221, beside(300, 100, 500, 97))
        assertEquals("in right-to-left", 430 to 221, beside(300, 100, 500, 97, rtl = true))
        assertEquals("or at its foot", 430 to 27, beside(300, 150, 500, 97))
        assertEquals("in right-to-left", 430 to 27, beside(300, 150, 500, 97, rtl = true))
    }
}
