package dev.plume

import android.app.Instrumentation
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.os.SystemClock
import android.view.View
import dev.plume.home.App
import dev.plume.home.BLEED_SIDE
import dev.plume.home.BLEED_TOP
import dev.plume.home.CLASSIC_RISE
import dev.plume.home.focusGrow
import dev.plume.home.focusRise
import dev.plume.home.homeFallback
import dev.plume.ui.dp
import kotlin.math.abs

/**
 * Cold-start focus: Android gives the default focus to the top bar, which sits inside content, so
 * the apps row's first fill must still take focus for the first tile. Forces focus onto Wi-Fi,
 * empties the row, seeds a fixture and renders it, then expects the first tile to hold focus.
 */
class ColdStartFocusCheck(private val runner: Instrumentation) {
    fun run() = with(runner) {
        val activity = startActivitySync(Intent(targetContext, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) as MainActivity
        val cache = MainActivity::class.java.getDeclaredField("APPS").apply { isAccessible = true }
        val oldCache = cache.get(null)
        val oldApps = activity.apps
        try {
            await("Cold start: Home did not gain window focus") { activity.hasWindowFocus() }
            val fixture = List(12) { index ->
                App("dev.plume.test.cold$index", "Cold fixture $index", Intent(), ColorDrawable(Color.WHITE))
            }
            runOnMainSync {
                val host = checkNotNull(activity.homeApps.host) { "Cold start: apps host missing" }
                host.removeAllViews()
                val wifi = checkNotNull(activity.findViewById<View>(R.id.wifi)) { "Cold start: Wi-Fi icon missing" }
                check(wifi.requestFocus()) { "Cold start: Wi-Fi icon did not take focus" }
                check(activity.currentFocus === wifi) { "Cold start: Wi-Fi icon does not hold focus before first fill" }
                cache.set(null, fixture)
                activity.apps = fixture
                activity.homeApps.renderApps()
            }
            await("Cold start: first fill did not focus the first app tile") {
                activity.currentFocus === homeFallback(
                    activity.homeApps.first(), activity.homeApps, activity.homeCards, activity.homeTop)
            }
            await("Cold start: first tile did not apply focus scale and rise") {
                val first = activity.homeApps.first()
                if (activity.currentFocus !== first || first == null || first.width <= 0 || first.height <= 0) return@await false
                val grow = focusGrow(activity.look.focus.lift, activity.dp(activity.look.space.gridGap).toFloat(),
                    first.width.toFloat(), activity.dp(BLEED_SIDE).toFloat())
                val rise = -focusRise(first.height.toFloat(), grow, activity.dp(CLASSIC_RISE).toFloat(),
                    activity.look.focus.rise, activity.dp(BLEED_TOP).toFloat())
                abs(first.scaleX - grow) < 0.01f && abs(first.scaleY - grow) < 0.01f &&
                    abs(first.translationY - rise) < 0.5f
            }
        } finally {
            runOnMainSync {
                cache.set(null, oldCache)
                activity.takeIf { !it.isDestroyed }?.let {
                    it.apps = oldApps
                    it.homeApps.renderApps()
                }
            }
            runOnMainSync { activity.takeIf { !it.isDestroyed }?.finish() }
            waitForIdleSync()
        }
    }

    private fun await(message: String, condition: () -> Boolean) {
        val until = SystemClock.uptimeMillis() + 5_000
        do {
            var done = false
            runner.runOnMainSync { done = condition() }
            if (done) return
            SystemClock.sleep(50)
        } while (SystemClock.uptimeMillis() < until)
        error(message)
    }
}
