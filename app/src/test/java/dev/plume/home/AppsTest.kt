package dev.plume.home

import android.content.Intent
import dev.plume.FakePrefs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppsTest {
    /** (package, label) pairs: App itself needs an Intent and a Drawable, which a JVM test cannot make. */
    private fun sort(list: List<Pair<String, String>>, prefs: FakePrefs) = sortApps(list, prefs, { it.first }, { it.second }).map { it.first }

    private val apps = listOf("b.app" to "beta", "com.netflix.ninja" to "Netflix", "a.app" to "Alpha", "com.google.android.youtube.tv" to "YouTube")

    @Test fun byDefaultStreamingAppsComeFirstThenAToZ() {
        assertEquals(listOf("com.netflix.ninja", "com.google.android.youtube.tv", "a.app", "b.app"), sort(apps, FakePrefs()))
    }

    @Test fun theSavedOrderComesFirstAndTheRestFollowByDefault() {
        val prefs = FakePrefs().apply { values["order"] = "b.app,a.app" }
        assertEquals(listOf("b.app", "a.app", "com.netflix.ninja", "com.google.android.youtube.tv"), sort(apps, prefs))
    }

    @Test fun anInputJustPinnedGoesFirstAndAnOrderedOneKeepsItsPlace() {
        val list = apps + ("hdmi:new" to "HDMI 2") + ("hdmi:old" to "PlayStation 5")
        val prefs = FakePrefs().apply { values["order"] = "a.app,hdmi:old" }
        assertEquals(listOf("hdmi:new", "a.app", "hdmi:old", "com.netflix.ninja", "com.google.android.youtube.tv", "b.app"), sort(list, prefs))
    }

    @Test fun byUsageTheMostOpenedComeFirstAndTiesFallBackToTheDefault() {
        val prefs = FakePrefs().apply {
            values["sort"] = "usage"
            values["order"] = "a.app" // ignored by usage
            values["n_b.app"] = 5
            values["n_a.app"] = 2
        }
        assertEquals(listOf("b.app", "a.app", "com.netflix.ninja", "com.google.android.youtube.tv"), sort(apps, prefs))
    }

    @Test fun allAppsSortAlphabeticallyIgnoringCase() {
        val list = listOf("z.app" to "zeta", "b.app" to "Beta", "m.app" to "MAC", "a.app" to "alpha")
        assertEquals(listOf("a.app", "b.app", "m.app", "z.app"), sortAllApps(list) { it.second }.map { it.first })
    }

    @Test fun allAppsSortingLeavesHomeManualAndUsageOrdersAlone() {
        val manual = FakePrefs().apply { values["order"] = "b.app,a.app"; values["sort"] = "manual" }
        val usage = FakePrefs().apply { values["sort"] = "usage"; values["n_b.app"] = 5; values["n_a.app"] = 2 }
        sortAllApps(apps) { it.second }
        assertEquals(listOf("b.app", "a.app", "com.netflix.ninja", "com.google.android.youtube.tv"), sort(apps, manual))
        assertEquals(listOf("b.app", "a.app", "com.netflix.ninja", "com.google.android.youtube.tv"), sort(apps, usage))
        assertEquals("b.app,a.app", manual.getString("order", null))
        assertEquals("manual", manual.getString("sort", null))
        assertEquals("usage", usage.getString("sort", null))
    }
}

/** Which package broadcasts rebuild the app list: a component toggle in an unlisted, unlaunchable package does not. */
class ChangesAppListTest {
    private val changed = Intent.ACTION_PACKAGE_CHANGED

    @Test fun aToggleInAnUnlistedPackageWithNoLauncherEntryIsIgnored() {
        assertFalse(changesAppList(changed, "com.google.android.gms", known = false, loading = false) { false })
    }

    @Test fun aToggleInAListedOrLaunchablePackageCounts() {
        assertTrue(changesAppList(changed, "com.example.tv", known = true, loading = false) { error("not queried") })
        assertTrue(changesAppList(changed, "com.example.tv", known = false, loading = false) { true })
        assertTrue(changesAppList(changed, null, known = false, loading = false) { false })
    }

    @Test fun aToggleWhileALoadIsInFlightCounts() {
        // The load may already hold the package, which Home does not list yet: it must be redone.
        assertTrue(changesAppList(changed, "com.example.tv", known = false, loading = true) { false })
    }

    @Test fun installUpdateAndRemovalAlwaysCount() {
        for (action in listOf(Intent.ACTION_PACKAGE_ADDED, Intent.ACTION_PACKAGE_REMOVED))
            assertTrue(changesAppList(action, "com.google.android.gms", known = false, loading = false) { false })
    }
}
