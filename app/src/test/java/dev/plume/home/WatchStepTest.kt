package dev.plume.home

import android.view.KeyEvent
import org.junit.Assert.assertEquals
import org.junit.Test

/** The cards' sideways step: one place along the row, and where it stops. */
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
}
