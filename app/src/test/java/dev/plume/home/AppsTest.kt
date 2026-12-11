package dev.plume.home

import dev.plume.FakePrefs
import org.junit.Assert.assertEquals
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
}
