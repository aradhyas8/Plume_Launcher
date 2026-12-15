package dev.plume.home

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** A column or grid tile's width: the box's share per column, capped at a Largest-size tile (207 dp at gap 12); [shareWidth] runs fill their box exactly. */
class ItemWidthTest {
    private val railMax = (REF_ROW_DP - 12 * (LARGEST_TILES - 1)) / LARGEST_TILES // 207
    private val wallMax = (REF_ROW_DP - 14 * (LARGEST_TILES - 1)) / LARGEST_TILES // 205

    @Test fun aWideSingleColumnStopsAtTheMax() {
        assertEquals(207, railMax)
        assertEquals(207, itemWidth(300, 1, 12, railMax, 0)) // Rail's sidebar: was the full 300
        assertEquals(207, itemWidth(600, 1, 12, railMax, 0))
    }

    @Test fun aNarrowColumnTakesItsBox() {
        assertEquals(120, itemWidth(120, 1, 12, railMax, 0))
        assertEquals(1, itemWidth(0, 1, 12, railMax, 0))
    }

    @Test fun aGridUnderTheMaxKeepsItsCells() {
        assertEquals(135, itemWidth(880, 6, 14, wallMax, 0)) // Wall: unchanged
        // Wall at 1280 dp (240 dpi): cells 188 with 2 px left over, one each to the first two columns.
        assertEquals(listOf(189, 189, 188, 188, 188, 188), List(6) { itemWidth(1200, 6, 14, wallMax, it) })
    }

    @Test fun aCappedGridKeepsTheMaxAndLeavesTheSpareSpace() {
        assertEquals(207, itemWidth(800, 2, 12, railMax, 0)) // cell 394
        assertEquals(207, itemWidth(880, 3, 12, railMax, 0)) // cell 285
        assertEquals(207, itemWidth(207 * 2 + 12, 2, 12, railMax, 0)) // exactly two max tiles
    }

    @Test fun aCappedTileNeverTakesALeftoverPixel() {
        // Cell 207 with 1 px left over: still the cap for every column, the spare pixel stays after the tiles.
        assertEquals(listOf(207, 207), List(2) { itemWidth(207 * 2 + 12 + 1, 2, 12, railMax, it) })
        // Cell 206 with 1 px left over: under the cap, so the first column takes it and reaches the cap, never past.
        assertEquals(listOf(207, 206), List(2) { itemWidth(206 * 2 + 12 + 1, 2, 12, railMax, it) })
    }

    @Test fun aOnePixelResizeIsSeenEvenWhenTheFirstTileKeepsItsWidth() {
        val at883 = List(8) { shareWidth(883, 8, 12, it) }
        val at884 = List(8) { shareWidth(884, 8, 12, it) }
        val at885 = List(8) { shareWidth(885, 8, 12, it) }
        assertEquals(listOf(100, 100, 100, 100, 100, 100, 100, 99), at883)
        assertEquals(List(8) { 100 }, at884)
        assertEquals(at883[0], at884[0]) // a first-tile check sees no change either way
        // 883 to 884 and back: the base (the last tile, which takes no leftover pixel) changes, so the row rebuilds.
        assertTrue(rowNeedsRebuild(at883[7], at884[7]))
        assertTrue(rowNeedsRebuild(at884[7], at883[7]))
        // 884 to 885: the same base, only a leftover pixel moves, so the tiles are resized in place.
        assertEquals(listOf(101, 100, 100, 100, 100, 100, 100, 100), at885)
        assertFalse(rowNeedsRebuild(at884[7], at885[7]))
    }

    @Test fun aRunOfSharesFillsTheBoxExactly() {
        for (box in 100..2000) for (across in 1..8) for (gap in listOf(0, 12, 32)) {
            if (box - gap * (across - 1) < across) continue
            val widths = List(across * 3) { shareWidth(box, across, gap, it) }
            // Any run of `across` items and their gaps is the box, whichever item it starts at: aligning one edge aligns them all.
            for (start in 0..across * 2) assertEquals(box, widths.subList(start, start + across).sum() + gap * (across - 1))
            assertTrue(widths.max() - widths.min() <= 1) // never more than a pixel apart
        }
        assertEquals(listOf(190, 189, 189), List(3) { shareWidth(592, 3, 12, it) }) // Rail cards: was 3 x 189, a 1 dp sliver of the 4th
    }
}
