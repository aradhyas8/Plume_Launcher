package dev.plume.home

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LauncherAppsTest {
    @Test fun tvEntriesTakePrecedenceAndPhoneOnlyAppsRemain() {
        val tv = listOf("both" to "tv", "tv-only" to "tv")
        val other = listOf("both" to "phone", "phone-only" to "phone")
        assertEquals(tv + ("phone-only" to "phone"), preferTvApps(tv, other) { it.first })
    }

    @Test fun onlyTvMakerPhoneAppsAreExtra() {
        assertFalse(isExtraApp(tvEntry = true, systemApp = true)) // Netflix, YouTube shipped with the TV
        assertFalse(isExtraApp(tvEntry = false, systemApp = false)) // a phone app the user installed
        assertTrue(isExtraApp(tvEntry = false, systemApp = true))
        assertFalse(isExtraApp(tvEntry = false, systemApp = true, browser = true)) // Silk is a TV browser
    }

    @Test fun tvShellScreensAreNotApps() {
        assertTrue(isTvShell("com.android.tv.settings", systemApp = true, homeApp = false))
        assertTrue(isTvShell("com.amazon.tv.settings.v2", systemApp = true, homeApp = true))
        assertTrue(isTvShell("com.amazon.tv.quicksettings", systemApp = true, homeApp = false))
        assertTrue(isTvShell("com.amazon.tv.quicksettings.ui", systemApp = true, homeApp = false))
        assertTrue(isTvShell("com.amazon.tv.launcher", systemApp = true, homeApp = true))
        assertTrue(isTvShell("com.example.other.home", systemApp = true, homeApp = true))
        assertFalse(isTvShell("com.amazon.cloud9", systemApp = true, homeApp = false))
        assertFalse(isTvShell("com.netflix.ninja", systemApp = true, homeApp = false))
        assertFalse(isTvShell("com.example.user.launcher", systemApp = false, homeApp = true))
    }

    @Test fun extraAppsStartOutOfTheRow() {
        assertFalse(inRow("x", emptySet(), extra = true))
        assertTrue(inRow("x", setOf("x"), extra = true))
        assertTrue(inRow("y", emptySet()))
    }
}
