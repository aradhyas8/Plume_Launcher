package dev.plume.home

import org.junit.Assert.assertEquals
import org.junit.Test

/** A column or grid tile's width: the box's share per column, capped at a Largest-size tile (207 dp at gap 12). */
class ItemWidthTest {
    private val railMax = (REF_ROW_DP - 12 * (LARGEST_TILES - 1)) / LARGEST_TILES // 207
    private val wallMax = (REF_ROW_DP - 14 * (LARGEST_TILES - 1)) / LARGEST_TILES // 205

    @Test fun aWideSingleColumnStopsAtTheMax() {
        assertEquals(207, railMax)
        assertEquals(207, itemWidth(300, 1, 12, railMax)) // Rail's sidebar: was the full 300
        assertEquals(207, itemWidth(600, 1, 12, railMax))
    }

    @Test fun aNarrowColumnTakesItsBox() {
        assertEquals(120, itemWidth(120, 1, 12, railMax))
        assertEquals(1, itemWidth(0, 1, 12, railMax))
    }

    @Test fun aGridUnderTheMaxKeepsItsCells() {
        assertEquals(135, itemWidth(880, 6, 14, wallMax)) // Wall: unchanged
        assertEquals(188, itemWidth(1200, 6, 14, wallMax)) // Wall at 1280 dp (240 dpi): unchanged
    }

    @Test fun aCappedGridKeepsTheMaxAndLeavesTheSpareSpace() {
        assertEquals(207, itemWidth(800, 2, 12, railMax)) // cell 394
        assertEquals(207, itemWidth(880, 3, 12, railMax)) // cell 285
        assertEquals(207, itemWidth(207 * 2 + 12, 2, 12, railMax)) // exactly two max tiles
    }
}
