package dev.plume.home

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The carousel's geometry: panels fill their box, widths trade without changing the row, the selection is centred. */
class CarouselTest {
    private val gap = 24

    @Test fun fourNarrowAndOneWidePanelFillTheBoxExactly() {
        for (box in listOf(800, 1208, 1760)) {
            val s = panelSizes(box, gap, 10_000)
            assertEquals(box, 4 * (s.narrow + gap) + s.wide)
            assertTrue(s.wide > s.height && s.narrow < s.height)
        }
    }

    @Test fun aWideBoxCapsTheHeightAndGivesTheWidePanelTheRest() {
        val s = panelSizes(2560, gap, 480)
        assertEquals(480, s.height)
        assertEquals(2560, 4 * (s.narrow + gap) + s.wide)
    }

    @Test fun movingTheSelectionTradesWidthBetweenTwoPanelsOnly() {
        val s = panelSizes(1208, gap, 10_000)
        for (at in listOf(0f, 0.3f, 1.5f, 2.99f, 3f)) {
            val widths = (0 until 8).map { panelWidth(it, at, s) }
            assertEquals(s.wide + 7 * s.narrow, widths.sum())
        }
        assertEquals(s.wide, panelWidth(2, 2f, s))
        assertEquals(s.narrow, panelWidth(3, 2f, s))
    }

    @Test fun theSelectionIsCentredExceptAtTheRowsEnds() {
        val s = panelSizes(1208, gap, 10_000)
        assertEquals(0, carouselScroll(0f, 12, s, gap, 1208))
        assertEquals(0, carouselScroll(2f, 12, s, gap, 1208)) // the third panel already sits in the middle
        assertEquals(s.narrow + gap, carouselScroll(3f, 12, s, gap, 1208))
        assertEquals(7 * (s.narrow + gap), carouselScroll(11f, 12, s, gap, 1208)) // last: the row's end at the edge
        assertEquals(0, carouselScroll(3f, 4, s, gap, 1208)) // fits: never scrolls
    }

    @Test fun textStaysHiddenUntilThePanelIsHalfOpen() {
        assertEquals(0f, textAlpha(-0.2f), 0f)
        assertEquals(0f, textAlpha(0.5f), 0f)
        assertEquals(0.5f, textAlpha(0.75f), 1e-6f)
        assertEquals(1f, textAlpha(1f), 0f)
        assertEquals(1f, textAlpha(1.3f), 0f)
    }

    @Test fun theIndicatorSpreadsALongListOverFiveDots() {
        assertEquals(2f, dotSpot(2f, 4), 0f)
        assertEquals(0f, dotSpot(0f, 20), 0f)
        assertEquals(4f, dotSpot(19f, 20), 0f)
    }
}
