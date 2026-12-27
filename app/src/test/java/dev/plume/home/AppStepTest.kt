package dev.plume.home

import android.view.KeyEvent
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
}
