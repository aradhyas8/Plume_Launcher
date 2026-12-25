package dev.plume.setup

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class HomeWatchTest {
    private val amazon = "com.amazon.tv.launcher"
    private val amazonHome = "com.amazon.tv.launcher.ui.HomeActivity_vNext"
    private val starter = "com.amazon.firehomestarter"
    private val gtv = "com.google.android.apps.tv.launcherx"
    private val gtvHome = "$gtv.home.HomeActivity"
    private val gtvKids = "$gtv.home.VanillaModeHomeActivity"
    private val atv = "com.google.android.tvlauncher"
    private val atvHome = "$atv.MainActivity"
    private val oldFire = "com.amazon.firelauncher"
    private fun watch(fire: Boolean = true, homes: Set<String> = setOf(gtvHome, gtvKids)) =
        HomeWatch(fire) { mapOf(gtv to homes, atv to setOf(atvHome)) }

    @Test fun amazonHomeFromAnAppJumpsAtOnce() {
        val w = watch()
        assertNull(w.opened("com.netflix.ninja", "Player", 1_000))
        assertEquals(0L, w.opened(amazon, amazonHome, 2_000))
    }

    @Test fun onePressJumpsOnce() {
        val w = watch()
        assertEquals(0L, w.opened(amazon, amazonHome, 1_000))
        assertEquals(HomeWatch.KEEP, w.opened(amazon, amazonHome, 1_200))
        assertEquals(0L, w.opened(amazon, amazonHome, 2_000))
    }

    // #299: after a wake, Android can report the launcher's bare frame just after its home screen (seen in a log).
    @Test fun amazonFrameAfterItsHomeKeepsTheJump() {
        val w = watch()
        assertEquals(0L, w.opened(amazon, amazonHome, 1_000))
        assertEquals(HomeWatch.KEEP, w.opened(amazon, "android.widget.FrameLayout", 1_001))
        assertEquals(HomeWatch.KEEP, w.opened(amazon, amazonHome, 1_101))
        assertNull(w.opened("com.netflix.ninja", "android.widget.FrameLayout", 1_200)) // an app that opens still drops it
    }

    // Another window of the same press must not drop the jump that waits for Settings to go away.
    @Test fun aSecondHomeWindowOfThePressKeepsTheWaitingJump() {
        val w = watch()
        w.opened("com.amazon.tv.settings.v2", "Settings", 1_000)
        assertEquals(HomeWatch.SETTINGS_WAIT_MS, w.opened(amazon, amazonHome, 2_000))
        assertEquals(HomeWatch.KEEP, w.opened(amazon, "$amazon.ui.HomeActivity", 2_100))
    }

    @Test fun theStarterOfTheAmazonHomeIsNotAHomeWindow() {
        val w = watch()
        assertNull(w.opened("com.netflix.ninja", "Player", 1_000))
        assertNull(w.opened(starter, "$starter.HomeStarterActivity", 2_000))
        assertEquals(0L, w.opened(amazon, amazonHome, 2_050))
    }

    @Test fun otherAmazonLauncherScreensAreLeftAlone() {
        assertNull(watch().opened(amazon, "com.amazon.tv.launcher.ui.QuickSettingsActivity", 1_000))
    }

    @Test fun everyHomeActivityOfTheAmazonLauncherCounts() {
        assertEquals(0L, watch().opened(amazon, "$amazon.ui.HomeActivity", 1_000))
        assertEquals(0L, watch().opened(amazon, "$amazon.ui.HomeActivity_v2", 1_000))
    }

    @Test fun waitsWhenSettingsMayFollow() {
        val w = watch()
        w.opened("com.amazon.tv.settings.v2", "Settings", 1_000)
        assertEquals(HomeWatch.SETTINGS_WAIT_MS, w.opened(amazon, amazonHome, 2_000))
        w.jumped()
        w.opened("dev.plume", "dev.plume.MainActivity", 3_000)
        assertEquals(HomeWatch.SETTINGS_WAIT_MS, w.opened(amazon, amazonHome, 4_000))
    }

    // Issue 227: a slow Fire TV shows Amazon's home for over a second before the Settings that Plume opened.
    @Test fun aLaunchFromPlumeWaitsForItsWindow() {
        val w = watch()
        w.opened("dev.plume", "dev.plume.MainActivity", 1_000)
        w.launched(1_100)
        assertEquals(HomeWatch.LAUNCH_WAIT_MS - 100, w.opened(amazon, amazonHome, 1_200))
        assertEquals(HomeWatch.KEEP, w.opened(amazon, "$amazon.ui.HomeActivity", 2_000))
        assertNull(w.opened("com.amazon.tv.settings.v2", "Settings", 2_600)) // the waiting jump is dropped
    }

    @Test fun aLaunchThatOpensNothingStillGoesHome() {
        val w = watch()
        w.launched(1_000)
        assertEquals(HomeWatch.LAUNCH_WAIT_MS - 500, w.opened(amazon, amazonHome, 1_500)) // the jump fires when the wait ends
    }

    @Test fun anOldLaunchDoesNotDelayHome() {
        val w = watch()
        w.launched(1_000)
        assertNull(w.opened("com.netflix.ninja", "Player", 1_400))
        assertEquals(0L, w.opened(amazon, amazonHome, 2_000))
        w.launched(3_000)
        assertEquals(0L, w.opened(amazon, amazonHome, 3_000 + HomeWatch.LAUNCH_WAIT_MS + 1))
    }

    @Test fun aLaunchIsIgnoredOffFireTv() {
        val w = watch(fire = false)
        w.launched(1_000)
        assertEquals(0L, w.opened(gtv, gtvHome, 1_200))
    }

    @Test fun theWaitIsOnlyForFireTv() {
        val w = watch(fire = false)
        w.opened("dev.plume", "dev.plume.MainActivity", 1_000)
        assertEquals(0L, w.opened(gtv, gtvHome, 2_000))
        w.opened("dev.plume", "dev.plume.MainActivity", 3_000)
        assertEquals(0L, w.opened(amazon, amazonHome, 4_000))
    }

    @Test fun olderFireLauncher() {
        assertEquals(0L, watch().opened(oldFire, "$oldFire.Launcher", 1_000))
    }

    @Test fun googleTvHomeJumpsAtOnce() {
        val w = watch(fire = false)
        w.opened("dev.plume", "dev.plume.MainActivity", 2_000)
        assertEquals(0L, w.opened(gtv, gtvHome, 3_000))
        assertEquals(0L, w.opened(gtv, gtvKids, 4_000))
    }

    @Test fun shieldHomeJumpsAtOnce() {
        val w = watch(fire = false)
        assertEquals(0L, w.opened(atv, atvHome, 1_000))
    }

    @Test fun otherAndroidTvLauncherWindowsAreLeftAlone() {
        val w = watch(fire = false)
        assertNull(w.opened(atv, "$atv.settings.SettingsActivity", 1_000))
        assertNull(w.opened(atv, gtvHome, 2_000))
        assertNull(w.opened(gtv, atvHome, 3_000))
        assertNull(w.opened(atv, null, 4_000))
    }

    @Test fun withoutAListAndroidTvWindowsAreLeftAlone() {
        assertNull(HomeWatch(false) { emptyMap() }.opened(atv, atvHome, 1_000))
    }

    // #150: the Google TV launcher also draws notices and sign-in screens, and Plume took each for the home screen.
    @Test fun otherGoogleTvLauncherWindowsAreLeftAlone() {
        val w = watch(fire = false)
        for ((i, cls) in listOf(
            "$gtv.networkreauth.NetworkReauthActivity",
            "$gtv.dashboard.DashboardActivity",
            "$gtv.gemini.chat.ChatActivity",
            "android.widget.FrameLayout", // a notice drawn by the launcher
        ).withIndex()) assertNull(cls, w.opened(gtv, cls, 1_000L + i * 1_000))
    }

    // The system gave no list: keep the rule that was there before, so Home on Google TV still works.
    @Test fun withoutAListTheGoogleTvLauncherCountsExceptItsDashboard() {
        val w = watch(fire = false, homes = emptySet())
        assertEquals(0L, w.opened(gtv, gtvHome, 1_000))
        assertNull(w.opened(gtv, "$gtv.dashboard.DashboardActivity", 3_000))
    }

    @Test fun aWindowWithoutAClassIsLeftAlone() {
        assertNull(watch().opened(gtv, null, 1_000))
        assertNull(watch().opened(amazon, null, 1_000))
    }

    @Test fun aLauncherThatIsNotInTheListIsLeftAlone() {
        assertNull(watch().opened("com.spocky.projengmenu", "com.spocky.projengmenu.ui.home.MainActivity", 1_000))
    }

    private fun entry(pkg: String, cls: String, target: String? = null) = HomeEntry(pkg, cls, target)

    @Test fun stockHomesAreWhatEachLauncherDeclaresForHome() {
        val found = listOf(
            entry(gtv, gtvHome),
            entry(gtv, gtvKids),
            entry(atv, atvHome),
            entry(amazon, amazonHome),
            entry("dev.plume", "dev.plume.MainActivity"),
        )
        assertEquals(mapOf(gtv to setOf(gtvHome, gtvKids), atv to setOf(atvHome)), stockHomes(found))
    }

    @Test fun anAliasCountsUnderItsOwnNameAndItsRealClass() {
        for (pkg in listOf(gtv, atv)) {
            val alias = "$pkg.HomeAlias"
            val real = "$pkg.home.RealHome"
            val found = listOf(entry(pkg, alias, target = real))
            val homes = stockHomes(found)
            assertEquals(mapOf(pkg to setOf(alias, real)), homes)
            val w = HomeWatch(false) { homes }
            assertEquals(0L, w.opened(pkg, alias, 1_000))
            assertEquals(0L, w.opened(pkg, real, 2_000))
        }
    }

    @Test fun noGoogleLauncherGivesAnEmptyMap() {
        assertEquals(emptyMap<String, Set<String>>(), stockHomes(listOf(entry(amazon, amazonHome))))
    }

    // A second Home window must leave the jump waiting when Home is pressed from Plume.
    @Test fun moreWindowsOfTheSamePressKeepTheWaitingJump() {
        val w = watch()
        w.opened("dev.plume", "dev.plume.MainActivity", 1_000)
        assertEquals(HomeWatch.SETTINGS_WAIT_MS, w.opened(amazon, amazonHome, 2_000))
        assertEquals(HomeWatch.KEEP, w.opened(amazon, amazonHome, 2_100))
        assertEquals(HomeWatch.KEEP, w.opened("com.android.systemui", "Panel", 2_200))
        assertEquals(HomeWatch.KEEP, w.opened("dev.plume", "dev.plume.MainActivity", 2_300))
    }

    @Test fun anotherAppOpeningDropsTheWaitingJump() { // Settings on top of Amazon's home
        val w = watch()
        w.opened("dev.plume", "dev.plume.MainActivity", 1_000)
        assertEquals(HomeWatch.SETTINGS_WAIT_MS, w.opened(amazon, amazonHome, 2_000))
        assertNull(w.opened("com.amazon.tv.settings.v2", "Settings", 2_200))
    }

    @Test fun waitingJumpSurvivesTheGapUntilItRuns() {
        val w = watch()
        w.opened("dev.plume", "dev.plume.MainActivity", 1_000)
        assertEquals(HomeWatch.SETTINGS_WAIT_MS, w.opened(amazon, amazonHome, 2_000))
        assertEquals(HomeWatch.KEEP, w.opened(amazon, amazonHome, 2_000 + HomeWatch.SETTINGS_WAIT_MS))
        assertEquals(HomeWatch.KEEP, w.opened(amazon, amazonHome, 2_575))
        w.jumped()
        assertEquals(HomeWatch.SETTINGS_WAIT_MS, w.opened(amazon, amazonHome, 3_000))
    }

    @Test fun anotherAmazonLauncherScreenDropsTheWaitingJump() {
        val w = watch()
        w.opened("dev.plume", "dev.plume.MainActivity", 1_000)
        assertEquals(HomeWatch.SETTINGS_WAIT_MS, w.opened(amazon, amazonHome, 2_000))
        assertNull(w.opened(amazon, "com.amazon.tv.launcher.ui.QuickSettingsActivity", 2_200))
    }

    @Test fun androidWindowDoesNotDropTheWaitingJump() {
        val w = watch()
        w.opened("dev.plume", "dev.plume.MainActivity", 1_000)
        assertEquals(HomeWatch.SETTINGS_WAIT_MS, w.opened(amazon, amazonHome, 2_000))
        assertEquals(HomeWatch.KEEP, w.opened("android", "Dialog", 2_200))
        assertEquals(HomeWatch.KEEP, w.opened(amazon, amazonHome, 2_300))
    }

    @Test fun xiaomiHomeJumpsAtOnce() {
        val w = watch(fire = false)
        val xiaomi = "com.mitv.tvhome"
        w.opened("dev.plume", "dev.plume.MainActivity", 1_000)
        assertEquals(0L, w.opened(xiaomi, "com.mitv.tvhome.MainActivityUserMode", 2_000))
        assertEquals(HomeWatch.KEEP, w.opened(xiaomi, "com.mitv.tvhome.MainActivityUserMode", 2_100)) // sent twice per press
        assertNull(w.opened(xiaomi, "com.mitv.tvhome.SomeOtherActivity", 3_000))
    }
}
