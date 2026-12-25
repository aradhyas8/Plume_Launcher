package dev.plume.allapps

import android.view.KeyEvent
import dev.plume.FakePrefs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RecentAppsTest {
    @Test fun onlyOpenedInstalledAppsAppearNewestFirst() {
        val opened = mapOf("old" to 10L, "new" to 30L, "removed" to 40L, "never" to 0L)
        assertEquals(listOf("new", "old"), recentApps(listOf("old", "never", "new")) { opened.getValue(it) })
    }

    @Test fun emptyHistoryHasNoApps() {
        assertEquals(emptyList<String>(), recentApps(listOf("a", "b")) { 0L })
        assertEquals(emptyList<String>(), recentApps(emptyList<String>()) { 1L })
    }

    @Test fun recentAppsCapAtTwelveAndKeepTiesStable() {
        assertEquals((20 downTo 9).toList(), recentApps((1..20).toList()) { it.toLong() })
        assertEquals(listOf("a", "b"), recentApps(listOf("a", "b")) { 10L })
    }

    @Test fun openingAnAppMovesItFirst() {
        val opened = mutableMapOf("a" to 1L, "b" to 2L)
        val installed = listOf("a", "b")
        assertEquals(listOf("b", "a"), recentApps(installed) { opened.getValue(it) })
        opened["a"] = 3L
        assertEquals(listOf("a", "b"), recentApps(installed) { opened.getValue(it) })
    }

    @Test fun aRemovedAppStaysOffTheListUntilItIsOpenedAgain() {
        val opened = mutableMapOf("a" to 10L, "b" to 20L)
        val removed = mapOf("b" to 25L)
        assertEquals(listOf("a"), recentApps(listOf("a", "b"), removed = { removed[it] ?: 0L }) { opened.getValue(it) })
        opened["b"] = 30L
        assertEquals(listOf("b", "a"), recentApps(listOf("a", "b"), removed = { removed[it] ?: 0L }) { opened.getValue(it) })
    }

    @Test fun onlyTheNewestPreviewsAreKept() {
        val times = mapOf("a" to 1L, "b" to 5L, "c" to 3L, "d" to 4L)
        assertEquals(listOf("c", "a"), overLimit(times.keys.toList(), 2) { times.getValue(it) })
        assertEquals(emptyList<String>(), overLimit(listOf("a"), 6) { 1L })
    }

    @Test fun firstPressSelectsHomeAndSecondPressSelectsRecents() {
        val home = HomePress()
        assertFalse(home.released(1_000))
        assertTrue(home.released(1_350))
        assertFalse(home.released(1_400)) // a third press starts a fresh pair
    }

    @Test fun slowPressesDoNotOpenRecents() {
        val home = HomePress()
        assertFalse(home.released(1_000))
        assertFalse(home.released(1_351))
    }

    @Test fun anotherKeyOrAHoldCancelsThePair() {
        val home = HomePress()
        home.released(1_000)
        home.reset()
        assertFalse(home.released(1_200))
    }

    @Test fun dpadBetweenHomePressesCancelsThePair() {
        val home = HomePress()
        assertFalse(home.released(1_000))
        home.interruptedBy(KeyEvent.KEYCODE_DPAD_RIGHT)
        assertFalse(home.released(1_200))
        assertTrue(home.released(1_350))

        val center = HomePress()
        assertFalse(center.released(2_000))
        center.interruptedBy(KeyEvent.KEYCODE_DPAD_CENTER)
        assertFalse(center.released(2_200))
        assertTrue(center.released(2_350))
    }

    @Test fun anEarlierEventDoesNotCountAsADoublePress() {
        val home = HomePress()
        home.released(1_000)
        assertFalse(home.released(900))
    }

    @Test fun onlyAnAppTakenOffRecentAppsClearsItsTaskOnNextLaunch() {
        assertFalse(clearTaskOnLaunch(0L, 0L))
        assertFalse(clearTaskOnLaunch(0L, 10L))
        assertTrue(clearTaskOnLaunch(20L, 10L))
        assertFalse(clearTaskOnLaunch(20L, 30L))
    }

    @Test fun clearAllForgetsEveryAppInHistoryNotJustTheVisibleTwelve() {
        val prefs = FakePrefs()
        for (i in 1..14) prefs.values["t_app$i"] = i.toLong()
        prefs.values["r_app1"] = 100L
        prefs.values["n_app1"] = 5
        clearRecentHistory(prefs, 1_000L)
        for (i in 1..14) assertEquals(1_000L, prefs.getLong("r_app$i", 0L))
        assertEquals(5, prefs.getInt("n_app1", 0))
    }
}
