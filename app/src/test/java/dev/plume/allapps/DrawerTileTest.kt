package dev.plume.allapps

import org.junit.Assert.assertEquals
import org.junit.Test

class DrawerTileTest {
    @Test fun aFixedItemWidthStaysWhenColumnsAreSet() {
        // box 881, 3 columns, gap 12: cells are 286, 286, 285.
        assertEquals(100 to 186, drawerTile(881, 3, 12, 100, 0))
        assertEquals(100 to 186, drawerTile(881, 3, 12, 100, 1))
        assertEquals(100 to 185, drawerTile(881, 3, 12, 100, 2))
    }

    @Test fun withoutAFixedWidthTheTileFillsItsCell() {
        assertEquals(286 to 0, drawerTile(881, 3, 12, null, 0))
        assertEquals(285 to 0, drawerTile(881, 3, 12, null, 2))
    }

    @Test fun aFixedWidthWiderThanTheCellLeavesNoSpareWidth() {
        assertEquals(400 to 0, drawerTile(881, 3, 12, 400, 0))
    }
}
