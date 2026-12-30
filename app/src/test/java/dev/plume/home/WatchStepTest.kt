package dev.plume.home

import android.view.KeyEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The cards' step: one place along their axis, and where it stops. */
class WatchStepTest {
    @Test fun aCardStepsOneAlongTheRow() {
        assertEquals(3, watchStep(4, KeyEvent.KEYCODE_DPAD_LEFT, 8))
        assertEquals(5, watchStep(4, KeyEvent.KEYCODE_DPAD_RIGHT, 8))
    }

    @Test fun theRowsEndsDoNotStepOnEitherKey() {
        assertEquals(-1, watchStep(0, KeyEvent.KEYCODE_DPAD_LEFT, 8))
        assertEquals(-1, watchStep(7, KeyEvent.KEYCODE_DPAD_RIGHT, 8))
        // A row of one: both ways are its ends.
        assertEquals(-1, watchStep(0, KeyEvent.KEYCODE_DPAD_LEFT, 1))
        assertEquals(-1, watchStep(0, KeyEvent.KEYCODE_DPAD_RIGHT, 1))
    }

    @Test fun horizontalLayersLoopAndSkipHiddenCards() {
        assertEquals(0, watchStep(2, KeyEvent.KEYCODE_DPAD_RIGHT, 3, loop = true))
        assertEquals(3, watchStep(1, KeyEvent.KEYCODE_DPAD_RIGHT, 4, shown = { it != 2 }))
        assertEquals(-1, watchStep(2, KeyEvent.KEYCODE_DPAD_RIGHT, 4, shown = { it == 2 }))
    }

    @Test fun aKeyThatIsNotLeftOrRightDoesNotMove() {
        assertEquals(-1, watchStep(4, KeyEvent.KEYCODE_DPAD_UP, 8))
        assertEquals(-1, watchStep(4, KeyEvent.KEYCODE_DPAD_DOWN, 8))
        assertEquals(-1, watchStep(4, KeyEvent.KEYCODE_DPAD_CENTER, 8))
    }

    @Test fun anIndexOutsideTheRowDoesNotMove() {
        assertEquals(-1, watchStep(-1, KeyEvent.KEYCODE_DPAD_RIGHT, 8))
        assertEquals(-1, watchStep(8, KeyEvent.KEYCODE_DPAD_RIGHT, 8))
        assertEquals(-1, watchStep(0, KeyEvent.KEYCODE_DPAD_RIGHT, 0))
    }

    @Test fun aVerticalCardStepsWithDownAndUp() {
        assertEquals(5, watchStep(4, KeyEvent.KEYCODE_DPAD_DOWN, 8, vertical = true))
        assertEquals(-1, watchStep(7, KeyEvent.KEYCODE_DPAD_DOWN, 8, vertical = true))
        assertEquals(0, watchStep(7, KeyEvent.KEYCODE_DPAD_DOWN, 8, vertical = true, loop = true))
        assertEquals(3, watchStep(4, KeyEvent.KEYCODE_DPAD_UP, 8, vertical = true))
        assertEquals(-1, watchStep(0, KeyEvent.KEYCODE_DPAD_UP, 8, vertical = true))
        // Up leaves upward even in a loop, so it can reach the title or the row above.
        assertEquals(-1, watchStep(0, KeyEvent.KEYCODE_DPAD_UP, 8, vertical = true, loop = true))
    }

    @Test fun aVerticalCardSkipsHiddenCards() {
        assertEquals(2, watchStep(0, KeyEvent.KEYCODE_DPAD_DOWN, 4, vertical = true, shown = { it != 1 }))
        assertEquals(1, watchStep(3, KeyEvent.KEYCODE_DPAD_UP, 4, vertical = true, shown = { it != 2 }))
        assertEquals(0, watchStep(3, KeyEvent.KEYCODE_DPAD_DOWN, 4, vertical = true, loop = true, shown = { it != 1 }))
    }

    @Test fun aVerticalCardLeavesLeftAndRightToTheBoxes() {
        assertEquals(-1, watchStep(4, KeyEvent.KEYCODE_DPAD_LEFT, 8, vertical = true))
        assertEquals(-1, watchStep(4, KeyEvent.KEYCODE_DPAD_RIGHT, 8, vertical = true))
    }

    @Test fun verticalLayersYieldToConventionalAxes() {
        assertTrue(usesVerticalCards("vertical", ShowRows.MIXED, "always"))
        assertTrue(usesVerticalCards("vertical", ShowRows.BY_TITLE, "never"))
        assertFalse(usesVerticalCards("vertical", ShowRows.PER_CHANNEL, "always"))
        assertFalse(usesVerticalCards("vertical", ShowRows.MIXED, "down"))
        assertFalse(usesVerticalCards("horizontal", ShowRows.MIXED, "always"))
        assertFalse(usesVerticalCards(null, ShowRows.MIXED, "always"))
    }
}
