package dev.plume.ui

import org.junit.Assert.assertEquals
import org.junit.Test

// A row with 100 px tiles, 20 px left padding and room for 4 tiles (400 px).
class SnapScrollTest {
    private fun delta(tile: Int, at: Int) = SnapScrollView.snapDelta(20 + tile * 100, 20 + tile * 100 + 100, at, 20, 400)

    @Test
    fun visibleTileStays() = assertEquals(0, delta(tile = 3, at = 0))

    @Test
    fun nextTileLandsOnRightEdge() = assertEquals(100, delta(tile = 4, at = 0))

    @Test
    fun earlierTileLandsOnLeftEdge() = assertEquals(-100, delta(tile = 1, at = 200))

    // A held key: the glide is still at 30 px on its way to 100. Measured from the glide's end, the
    // next step is one tile more, not two.
    @Test
    fun heldKeyStepsFromGlideEnd() {
        assertEquals(100, delta(tile = 5, at = 100))
        assertEquals(170, delta(tile = 5, at = 30))
    }

    private val spans = List(9) { 20 + it * 100 to 110 + it * 100 } // 90 px tiles, 10 px gap

    @Test
    fun aRowThatFitsHidesNothing() {
        assertEquals(0 to 0, SnapScrollView.cut(spans, 0, 20, 10, 420))
        assertEquals(0 to 0, SnapScrollView.cut(spans.take(3), 0, 20, 10, 420))
    }

    @Test
    fun aCutTileIsHidden() {
        assertEquals(0 to 50, SnapScrollView.cut(spans, 0, 20, 10, 470)) // half of the fifth tile
        assertEquals(50 to 0, SnapScrollView.cut(spans, 450, 20, 10, 470)) // at the end: half of the first one on screen
    }
}
