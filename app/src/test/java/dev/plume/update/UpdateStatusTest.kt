package dev.plume.update

import dev.plume.MainActivity
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateStatusTest {
    private val action = MainActivity.UPDATE_STATUS
    private val token = "6f1d7c2a-52c2-4d6f-9b1e-8a7f4e9c3d21"

    @Test fun acceptsTheStatusFromOurPendingIntent() {
        assertTrue(isOurUpdateStatus(action, token, token))
    }

    @Test fun rejectsAnIntentWithAnotherAction() {
        assertFalse(isOurUpdateStatus("android.intent.action.VIEW", token, token))
        assertFalse(isOurUpdateStatus(null, token, token))
    }

    @Test fun rejectsAMissingOrWrongToken() {
        assertFalse(isOurUpdateStatus(action, null, token))
        assertFalse(isOurUpdateStatus(action, "", token))
        assertFalse(isOurUpdateStatus(action, "another-token", token))
    }

    @Test fun rejectsAStatusWhenNoUpdateIsWaiting() {
        assertFalse(isOurUpdateStatus(action, token, null))
        assertFalse(isOurUpdateStatus(action, "", ""))
        assertFalse(isOurUpdateStatus(action, token, ""))
    }
}
