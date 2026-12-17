package dev.plume.home

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The carousel's geometry: panels fill their box, widths trade without changing the row, the selection is centred. */
class CarouselTest {
    private val gap = 24

    /** Narrow panels beside the wide one, from the box the sizes fill. */
    private fun side(box: Int, s: PanelSizes) = (box - s.wide) / (s.narrow + gap)

    @Test fun theSpaceDecidesCountAndSizeAndPanelsKeepTheirShapes() {
        // Box sizes measured on the emulator (Reel cards block, px): 720p, 1080p at three densities, and made-up shapes.
        for ((box, tall) in listOf(883 to 576, 1320 to 874, 1470 to 920, 1620 to 966, 2560 to 480, 3000 to 300, 600 to 1200)) {
            val s = panelSizes(box, gap, tall)
            val n = side(box, s)
            assertEquals("fills $box", box, n * (s.narrow + gap) + s.wide)
            assertTrue("fits $tall", s.height <= tall)
            assertTrue("at least three across", n >= 2)
            assertEquals("narrow shape", 0.34f, s.narrow.toFloat() / s.height, 0.01f)
            assertEquals("wide shape", 1.4f, s.wide.toFloat() / s.height, 0.03f)
            // As tall as the space allows: one more narrow panel would only make them shorter.
            if (n > 2) assertTrue("tallest for $box x $tall", panelSizes(box, gap, s.height - 1).height < s.height)
        }
    }

    @Test fun aTallBoxGetsThreeBigPanelsAndAWideOneGetsMore() {
        assertEquals(2, side(1320, panelSizes(1320, gap, 874)))
        assertTrue(side(2560, panelSizes(2560, gap, 480)) > 4)
    }

    @Test fun noHeightLimitMeansThreeAcross() {
        val s = panelSizes(1208, gap, Int.MAX_VALUE)
        assertEquals(2, side(1208, s))
        assertEquals(1208, 2 * (s.narrow + gap) + s.wide)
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
        val s = panelSizes(1208, gap, 403) // a height that gives five across
        assertEquals(4, side(1208, s))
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
