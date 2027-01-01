package dev.plume.setup

import org.junit.Assert.assertEquals
import org.junit.Test

class SetupCommandsTest {
    @Test fun restrictedSettingsAppopsAllowsTheSwitch() {
        assertEquals("adb shell appops set dev.plume ACCESS_RESTRICTED_SETTINGS allow", appopsRestricted("dev.plume"))
    }

    @Test fun writeSecureGrantMatchesPermission() {
        assertEquals("adb shell pm grant dev.plume android.permission.WRITE_SECURE_SETTINGS", grantWriteSecure("dev.plume"))
    }

    @Test fun setupLinesListAppopsThenGrant() {
        assertEquals(
            listOf(
                "adb shell appops set dev.plume ACCESS_RESTRICTED_SETTINGS allow",
                "adb shell pm grant dev.plume android.permission.WRITE_SECURE_SETTINGS",
            ),
            setupAdbLines("dev.plume"),
        )
    }
}
