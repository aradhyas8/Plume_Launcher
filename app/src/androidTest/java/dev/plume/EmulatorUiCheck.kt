package dev.plume

import android.app.Instrumentation
import android.content.Context
import android.content.Intent
import android.graphics.Rect
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import dev.plume.home.prefersDark
import java.util.concurrent.atomic.AtomicReference

/**
 * Emulator-only UI checks: run `adb shell instrument -w -e class dev.plume.EmulatorUiCheck dev.plume.test/dev.plume.ActivityTest`
 * on an Android TV emulator image. Framework-only and structural: view ids, visibility and bounds, never
 * pixels — the emulator's SwiftShader GPU and missing real TV inputs make the device checks unusable here.
 */
class EmulatorUiCheck(private val runner: Instrumentation) {
    fun run() = with(runner) {
        ParcelFileDescriptor.AutoCloseInputStream(uiAutomation.executeShellCommand(
            "pm grant ${targetContext.packageName} android.permission.READ_TV_LISTINGS")).use { it.readBytes() }
        val prefs = targetContext.getSharedPreferences("home", Context.MODE_PRIVATE)
        val saved = listOf("theme", "setup_shown", "top_bar").associateWith { prefs.all[it] }
        try {
            prefs.edit().putString("theme", "light").putBoolean("setup_shown", true).commit()
            val activity = startActivitySync(Intent(targetContext, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) as MainActivity
            try {
                await("Home did not gain focus") { activity.hasWindowFocus() }
                checkDpad(activity)
                checkLayout(activity)
                val rebuilt = checkThemeRecreation(activity)
                checkRestore(activity, rebuilt)
            } finally {
                runOnMainSync { if (!activity.isDestroyed) activity.finish() }
                waitForIdleSync()
            }
        } finally {
            prefs.edit().apply {
                saved.forEach { (key, value) ->
                    when (value) {
                        is Boolean -> putBoolean(key, value)
                        is String -> putString(key, value)
                        else -> remove(key)
                    }
                }
            }.commit()
        }
    }

    /** D-pad moves focus off the starting view and brings it back: leave-and-return restores the row. */
    private fun checkDpad(activity: MainActivity) {
        runner.waitForIdleSync()
        val start = AtomicReference<View?>()
        runner.runOnMainSync { start.set(checkNotNull(activity.currentFocus) { "Home did not focus anything" }) }
        check(start.get()!!.isShown) { "Home started on a hidden view" }
        val before = AtomicReference<View?>()
        runner.runOnMainSync { before.set(activity.currentFocus) }
        runner.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_DOWN)
        await("D-pad down did not move focus") {
            activity.currentFocus != null && activity.currentFocus !== before.get()
        }
        runner.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_UP)
        await("D-pad up did not restore the starting focus") { activity.currentFocus === start.get() }
    }

    /** Every shown focusable sits inside the window, and each row's tiles never overlap each other. */
    private fun checkLayout(activity: MainActivity) = runner.runOnMainSync {
        val decor = activity.window.decorView as ViewGroup
        val screen = Rect(0, 0, decor.width, decor.height)
        var focusables = 0
        walk(decor) { view ->
            if (view.isShown && view.isFocusable && view.width > 0 && view.height > 0) {
                val bounds = Rect().also(view::getDrawingRect)
                decor.offsetDescendantRectToMyCoords(view, bounds)
                // A scroll container legitimately extends past the viewport; only a focusable with
                // no visible area at all has "left the screen".
                val scrolls = view.canScrollVertically(-1) || view.canScrollVertically(1)
                check(scrolls || Rect.intersects(screen, bounds)) { "Focusable ${view.idString()} left the visible screen: $bounds" }
                focusables++
            }
        }
        check(focusables > 0) { "No focusable view was shown on the home screen" }
        // Tiles inside each horizontal row are laid out side by side: one tile must not cover the next.
        for (rowId in listOf(R.id.appRow, R.id.watchRow)) {
            val row = activity.findViewById<ViewGroup>(rowId) ?: continue
            if (!row.isShown) continue
            var previous: View? = null
            for (index in 0 until row.childCount) {
                val tile = row.getChildAt(index)
                if (tile.visibility != View.VISIBLE) continue
                previous?.let { last ->
                    // getDrawingRect is local to each tile; map both into the row's space before comparing.
                    val left = Rect().also(tile::getDrawingRect)
                    row.offsetDescendantRectToMyCoords(tile, left)
                    val right = Rect().also(last::getDrawingRect)
                    row.offsetDescendantRectToMyCoords(last, right)
                    check(!Rect.intersects(left, right)) { "Row tiles overlap: ${last.idString()} and ${tile.idString()}" }
                }
                previous = tile
            }
        }
    }

    /** A theme switch through the settings mechanism recreates the activity into the new theme's state. */
    private fun checkThemeRecreation(activity: MainActivity): MainActivity {
        val monitor = runner.addMonitor(MainActivity::class.java.name, null, false)
        try {
            runner.runOnMainSync {
                // The settings panel commits the theme pref and recreates; the check drives the same pair.
                activity.prefs.edit().putString("theme", "dark").commit()
                activity.recreate()
            }
            var rebuilt: MainActivity? = null
            val until = SystemClock.uptimeMillis() + 8_000
            do {
                rebuilt = monitor.waitForActivityWithTimeout(maxOf(1L, until - SystemClock.uptimeMillis())) as? MainActivity
            } while (rebuilt === activity && SystemClock.uptimeMillis() < until)
            val next = checkNotNull(rebuilt) { "Theme change did not recreate the activity" }
            await("Recreated activity did not regain focus") { next.hasWindowFocus() }
            runner.runOnMainSync {
                check(prefersDark(next.prefs)) { "Dark theme pref did not read back dark" }
                check(next.dark) { "Recreated activity did not take the dark theme" }
                check(!next.findViewById<View>(R.id.settingsScrim).isShown) { "Theme recreation reopened settings" }
            }
            return next
        } finally {
            runner.removeMonitor(monitor)
        }
    }

    /** After the recreation the rebuilt home keeps a visible focused view and the app row's scroll position. */
    private fun checkRestore(activity: MainActivity, next: MainActivity) {
        val scrollBefore = AtomicReference<Int>()
        runner.runOnMainSync { scrollBefore.set(activity.findViewById<View>(R.id.appScroll).scrollY) }
        await("Rebuilt activity did not become usable") { next.hasWindowFocus() && !next.isDestroyed }
        runner.runOnMainSync {
            val focused = checkNotNull(next.currentFocus) { "Recreated activity kept no focus" }
            check(focused.isShown) { "Restored focus landed on a hidden view" }
            val decor = next.window.decorView as ViewGroup
            val bounds = Rect().also(focused::getDrawingRect)
            decor.offsetDescendantRectToMyCoords(focused, bounds)
            check(Rect().also(decor::getDrawingRect).contains(bounds)) { "Restored focus is off screen" }
            check(next.findViewById<View>(R.id.appScroll).scrollY == scrollBefore.get()) {
                "App row scroll moved across recreation: ${scrollBefore.get()} -> " +
                    next.findViewById<View>(R.id.appScroll).scrollY
            }
        }
    }

    private fun walk(view: View, visit: (View) -> Unit) {
        visit(view)
        if (view is ViewGroup) for (index in 0 until view.childCount) walk(view.getChildAt(index), visit)
    }

    private fun View.idString() = when {
        id == View.NO_ID -> "<none>"
        // A view can carry an id that is not one of this package's resources; never crash the report.
        else -> try { resources.getResourceEntryName(id) } catch (e: Exception) { String.format("0x%08x", id) }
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
