package dev.plume.home

import android.view.KeyEvent
import dev.plume.ui.rowOffset
import org.junit.Assert.assertEquals
import org.junit.Test

/** The pure half of the apps' axis: the flat index a D-pad key moves to, and where it stops. */
class AppStepTest {
    @Test fun aRowStepsOneAndStopsAtBothEnds() {
        assertEquals(3, appStep(2, KeyEvent.KEYCODE_DPAD_RIGHT, 8, Items.ROW))
        assertEquals(-1, appStep(7, KeyEvent.KEYCODE_DPAD_RIGHT, 8, Items.ROW))
        assertEquals(4, appStep(5, KeyEvent.KEYCODE_DPAD_LEFT, 8, Items.ROW))
        assertEquals(-1, appStep(0, KeyEvent.KEYCODE_DPAD_LEFT, 8, Items.ROW))
    }

    @Test fun aRowLeavesUpAndDownToTheGroupAboveAndBelow() {
        assertEquals(-1, appStep(3, KeyEvent.KEYCODE_DPAD_UP, 8, Items.ROW))
        assertEquals(-1, appStep(3, KeyEvent.KEYCODE_DPAD_DOWN, 8, Items.ROW))
    }

    @Test fun aRowStopsAtItsLastTileWhateverThePerRow() {
        assertEquals(-1, appStep(3, KeyEvent.KEYCODE_DPAD_RIGHT, 4, Items.ROW, perRow = 8))
        assertEquals(-1, appStep(7, KeyEvent.KEYCODE_DPAD_RIGHT, 8, Items.ROW, perRow = 4))
    }

    @Test fun aHeldAppMovesOnlyInsideItsOwnGroup() {
        val ids = listOf("watch", "watch", null, "kids", "kids")
        assertEquals(1, groupStep(0, KeyEvent.KEYCODE_DPAD_RIGHT, ids))
        assertEquals(0, groupStep(1, KeyEvent.KEYCODE_DPAD_LEFT, ids))
        assertEquals(-1, groupStep(1, KeyEvent.KEYCODE_DPAD_RIGHT, ids))
        assertEquals(-1, groupStep(2, KeyEvent.KEYCODE_DPAD_LEFT, ids))
        assertEquals(-1, groupStep(2, KeyEvent.KEYCODE_DPAD_RIGHT, ids))
        assertEquals(-1, groupStep(3, KeyEvent.KEYCODE_DPAD_LEFT, ids))
        assertEquals(4, groupStep(3, KeyEvent.KEYCODE_DPAD_RIGHT, ids))
        assertEquals(-1, groupStep(4, KeyEvent.KEYCODE_DPAD_RIGHT, ids))
        assertEquals(-1, groupStep(0, KeyEvent.KEYCODE_DPAD_UP, ids))
        assertEquals(-1, groupStep(9, KeyEvent.KEYCODE_DPAD_RIGHT, ids))
    }

    @Test fun aColumnStepsUpAndDownAndStopsAtBothEnds() {
        assertEquals(2, appStep(1, KeyEvent.KEYCODE_DPAD_DOWN, 4, Items.COLUMN))
        assertEquals(1, appStep(2, KeyEvent.KEYCODE_DPAD_UP, 4, Items.COLUMN))
        assertEquals(-1, appStep(3, KeyEvent.KEYCODE_DPAD_DOWN, 4, Items.COLUMN))
        assertEquals(-1, appStep(0, KeyEvent.KEYCODE_DPAD_UP, 4, Items.COLUMN))
    }

    @Test fun aColumnIgnoresLeftAndRight() {
        assertEquals(-1, appStep(1, KeyEvent.KEYCODE_DPAD_LEFT, 4, Items.COLUMN))
        assertEquals(-1, appStep(1, KeyEvent.KEYCODE_DPAD_RIGHT, 4, Items.COLUMN))
    }

    @Test fun aGridStepsOneCellSidewaysAndStopsAtARowEdge() {
        // Seven tiles, three across:  0 1 2 / 3 4 5 / 6
        assertEquals(1, appStep(0, KeyEvent.KEYCODE_DPAD_RIGHT, 7, Items.GRID, perRow = 3))
        assertEquals(2, appStep(1, KeyEvent.KEYCODE_DPAD_RIGHT, 7, Items.GRID, perRow = 3))
        assertEquals(-1, appStep(2, KeyEvent.KEYCODE_DPAD_RIGHT, 7, Items.GRID, perRow = 3))
        assertEquals(-1, appStep(5, KeyEvent.KEYCODE_DPAD_RIGHT, 7, Items.GRID, perRow = 3))
        assertEquals(-1, appStep(6, KeyEvent.KEYCODE_DPAD_RIGHT, 7, Items.GRID, perRow = 3))
        assertEquals(3, appStep(4, KeyEvent.KEYCODE_DPAD_LEFT, 7, Items.GRID, perRow = 3))
        assertEquals(-1, appStep(3, KeyEvent.KEYCODE_DPAD_LEFT, 7, Items.GRID, perRow = 3))
    }

    @Test fun aGridKeepsItsColumnAndClampsAtTheLastRow() {
        assertEquals(4, appStep(1, KeyEvent.KEYCODE_DPAD_DOWN, 7, Items.GRID, perRow = 3))
        assertEquals(5, appStep(2, KeyEvent.KEYCODE_DPAD_DOWN, 7, Items.GRID, perRow = 3))
        assertEquals("a shorter last row: its last tile", 6, appStep(4, KeyEvent.KEYCODE_DPAD_DOWN, 7, Items.GRID, perRow = 3))
        assertEquals("in the last row", -1, appStep(6, KeyEvent.KEYCODE_DPAD_DOWN, 7, Items.GRID, perRow = 3))
        assertEquals("a held app among 8 kept of 12: the last kept one", 7, appStep(5, KeyEvent.KEYCODE_DPAD_DOWN, 8, Items.GRID, perRow = 6))
        assertEquals("ten across", 11, appStep(9, KeyEvent.KEYCODE_DPAD_DOWN, 12, Items.GRID, perRow = 10))
        assertEquals(3, appStep(6, KeyEvent.KEYCODE_DPAD_UP, 7, Items.GRID, perRow = 3))
        assertEquals(1, appStep(4, KeyEvent.KEYCODE_DPAD_UP, 7, Items.GRID, perRow = 3))
        assertEquals(-1, appStep(1, KeyEvent.KEYCODE_DPAD_UP, 7, Items.GRID, perRow = 3))
    }

    @Test fun aGridWithAFullLastRowStillNeverWraps() {
        // Six tiles, three across:  0 1 2 / 3 4 5
        assertEquals(-1, appStep(2, KeyEvent.KEYCODE_DPAD_RIGHT, 6, Items.GRID, perRow = 3))
        assertEquals(-1, appStep(5, KeyEvent.KEYCODE_DPAD_RIGHT, 6, Items.GRID, perRow = 3))
        assertEquals(-1, appStep(4, KeyEvent.KEYCODE_DPAD_DOWN, 6, Items.GRID, perRow = 3))
        assertEquals(1, appStep(4, KeyEvent.KEYCODE_DPAD_UP, 6, Items.GRID, perRow = 3))
    }

    @Test fun aPerRowBelowOneStillStepsOneTile() {
        assertEquals(2, appStep(1, KeyEvent.KEYCODE_DPAD_DOWN, 4, Items.GRID, perRow = 0))
        assertEquals(-1, appStep(1, KeyEvent.KEYCODE_DPAD_LEFT, 4, Items.GRID, perRow = 0))
    }

    @Test fun anIndexOutsideTheAppsDoesNotMove() {
        assertEquals(-1, appStep(-1, KeyEvent.KEYCODE_DPAD_RIGHT, 8, Items.ROW))
        assertEquals(-1, appStep(0, KeyEvent.KEYCODE_DPAD_RIGHT, 0, Items.ROW))
        assertEquals(-1, appStep(8, KeyEvent.KEYCODE_DPAD_RIGHT, 8, Items.ROW))
    }

    @Test fun aKeyThatIsNotAnArrowDoesNotMove() {
        assertEquals(-1, appStep(2, KeyEvent.KEYCODE_DPAD_CENTER, 8, Items.ROW))
    }

    @Test fun theHintNamesTheKeysThatMoveAnApp() {
        assertEquals("◀ ▶", moveArrows(8, Items.ROW, 1))
        assertEquals("▲ ▼", moveArrows(8, Items.COLUMN, 1))
        assertEquals("◀ ▶ ▲ ▼", moveArrows(7, Items.GRID, 6))
        assertEquals("One line of a grid: Up and Down do nothing", "◀ ▶", moveArrows(4, Items.GRID, 6))
        assertEquals("One across is a column", "▲ ▼", moveArrows(4, Items.GRID, 1))
        assertEquals("One app", "▲ ▼", moveArrows(1, Items.COLUMN, 1))
    }

    private fun paged(at: Int, key: Int, count: Int = 10) = appStep(at, key, count, Items.ROW, perRow = 4, paged = true)

    @Test fun aPagedRowRunsOnThroughItsRows() {
        // Ten tiles, four across:  0 1 2 3 / 4 5 6 7 / 8 9
        assertEquals(4, paged(3, KeyEvent.KEYCODE_DPAD_RIGHT))
        assertEquals(3, paged(4, KeyEvent.KEYCODE_DPAD_LEFT))
        assertEquals(-1, paged(9, KeyEvent.KEYCODE_DPAD_RIGHT))
        assertEquals(-1, paged(0, KeyEvent.KEYCODE_DPAD_LEFT))
    }

    @Test fun aPagedRowTurnsWithUpAndDownAndLeavesAtItsFirstAndLastRow() {
        assertEquals(5, paged(1, KeyEvent.KEYCODE_DPAD_DOWN))
        assertEquals("a shorter row: its last tile", 9, paged(7, KeyEvent.KEYCODE_DPAD_DOWN))
        assertEquals(-1, paged(8, KeyEvent.KEYCODE_DPAD_DOWN))
        assertEquals(1, paged(5, KeyEvent.KEYCODE_DPAD_UP))
        assertEquals(-1, paged(2, KeyEvent.KEYCODE_DPAD_UP))
        assertEquals("a full last row", -1, paged(5, KeyEvent.KEYCODE_DPAD_DOWN, count = 8))
    }

    @Test fun theHintOfAPagedRowNamesUpAndDownOnlyWithMoreRows() {
        assertEquals("◀ ▶ ▲ ▼", moveArrows(10, Items.ROW, 4, paged = true))
        assertEquals("◀ ▶", moveArrows(4, Items.ROW, 4, paged = true))
    }

    @Test fun aPagedRowMovesToTheNearestColumnInAShortRow() {
        // Eleven tiles, eight across:  0 1 2 3 4 5 6 7 / 8 9 10
        fun down(at: Int, align: String) = appStep(at, KeyEvent.KEYCODE_DPAD_DOWN, 11, Items.ROW, perRow = 8, paged = true, align = align, total = 11)
        fun up(at: Int, align: String) = appStep(at, KeyEvent.KEYCODE_DPAD_UP, 11, Items.ROW, perRow = 8, paged = true, align = align, total = 11)
        assertEquals("left", 10, down(6, "left"))
        assertEquals("left", 9, down(1, "left"))
        assertEquals("centre, 3: half cells 6 - 5 = 1, lower column 0", 8, down(3, "centre"))
        assertEquals(9, down(4, "centre"))
        assertEquals(10, down(5, "centre"))
        assertEquals("right", 10, down(7, "right"))
        assertEquals("right", 8, down(0, "right"))
        for ((align, expected) in listOf("left" to listOf(0, 1, 2), "centre" to listOf(2, 3, 4), "right" to listOf(5, 6, 7))) {
            assertEquals("up, $align", expected, (8..10).map { up(it, align) })
        }
    }

    @Test fun oneAppAloneInTheLastRowStaysCentredOrAtTheEnd() {
        // Nine tiles, eight across:  0 1 2 3 4 5 6 7 / 8
        fun down(at: Int, align: String) = appStep(at, KeyEvent.KEYCODE_DPAD_DOWN, 9, Items.ROW, perRow = 8, paged = true, align = align, total = 9)
        fun up(at: Int, align: String) = appStep(at, KeyEvent.KEYCODE_DPAD_UP, 9, Items.ROW, perRow = 8, paged = true, align = align, total = 9)
        for (align in listOf("left", "centre", "right")) {
            for (at in 0..7) assertEquals("down, $align, $at", 8, down(at, align))
            assertEquals("up, $align", mapOf("left" to 0, "centre" to 3, "right" to 7)[align], up(8, align))
        }
    }

    @Test fun aTieGoesToTheLowerColumn() {
        // Fifteen tiles, eight across:  0..7 / 8..14 (seven in the last row, centred).
        // Column 4's centre falls halfway between columns 3 and 4 of the shorter row.
        assertEquals(11, appStep(4, KeyEvent.KEYCODE_DPAD_DOWN, 15, Items.ROW, perRow = 8, paged = true, align = "centre", total = 15))
        assertEquals(10, appStep(3, KeyEvent.KEYCODE_DPAD_DOWN, 15, Items.ROW, perRow = 8, paged = true, align = "centre", total = 15))
    }

    @Test fun aPagedStepNeverPassesTheReachableCount() {
        // Nine may be reached of eleven drawn: the nearest tile seen is 10, the key stops at 8.
        assertEquals(8, appStep(7, KeyEvent.KEYCODE_DPAD_DOWN, 9, Items.ROW, perRow = 8, paged = true, align = "right", total = 11))
        assertEquals(8, appStep(6, KeyEvent.KEYCODE_DPAD_DOWN, 9, Items.ROW, perRow = 8, paged = true, align = "left", total = 11))
    }

    @Test fun aTurnRowStandsAtItsStartMiddleOrEnd() {
        assertEquals(0, rowOffset(100, 40, "left"))
        assertEquals(30, rowOffset(100, 40, "centre"))
        assertEquals(60, rowOffset(100, 40, "right"))
        assertEquals(30, rowOffset(101, 40, "centre"))
        assertEquals(0, rowOffset(40, 40, "right"))
        assertEquals(0, rowOffset(100, 40, "somewhere"))
    }

    @Test fun anAppRowLimitCapsTheDrawnApps() {
        assertEquals(12, visibleAppCount(12, 8, null))
        assertEquals(8, visibleAppCount(12, 8, 1))
        assertEquals(12, visibleAppCount(12, 8, 2))
        assertEquals(5, visibleAppCount(5, 8, 4))
        assertEquals(4, visibleAppCount(5, 0, 4))
        assertEquals(5, visibleAppCount(5, 0, null))
    }
}
