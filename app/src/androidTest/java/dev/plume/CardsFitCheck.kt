package dev.plume

import android.app.Instrumentation
import android.content.Context
import android.content.Intent
import android.util.Log
import android.view.KeyEvent
import dev.plume.home.Cards
import dev.plume.home.Prog
import dev.plume.ui.dp
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

/**
 * Emulator-only: how many watch-next cards fit across the cards scroller per pack. Logs tag "CardsFit".
 * Reads widths of the real laid-out card columns; Wall's cards are hidden until Down, so Wall is revealed
 * with a real Down from the last app tile, the same way EmulatorUiCheck does it.
 */
class CardsFitCheck(private val runner: Instrumentation) {
    private class Snap(val inner: Int, val gap: Int, val widths: List<Int>)

    fun run() = with(runner) {
        val prefs = targetContext.getSharedPreferences("home", Context.MODE_PRIVATE)
        val saved = listOf("theme", "setup_shown", "top_bar", "order", "sort", "theme_pack", "theme_fails",
            "reopen_settings", "reopen_settings_at").associateWith { prefs.all[it] }
        val failures = ArrayList<String>()
        try {
            for (pack in listOf("classic", "rail", "wall")) {
                prefs.edit().putString("theme", "light").putBoolean("setup_shown", true)
                    .putString("theme_pack", pack).commit()
                val activity = startActivitySync(Intent(targetContext, MainActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) as MainActivity
                try {
                    measure(activity, pack, failures)
                } finally {
                    runOnMainSync { if (!activity.isDestroyed) activity.finish() }
                    waitForIdleSync()
                }
            }
        } finally {
            prefs.edit().apply {
                saved.forEach { (key, value) ->
                    when (value) {
                        is Boolean -> putBoolean(key, value)
                        is String -> putString(key, value)
                        is Int -> putInt(key, value)
                        is Long -> putLong(key, value)
                        else -> remove(key)
                    }
                }
            }.commit()
        }
        check(failures.isEmpty()) { failures.joinToString("; ") }
    }

    private fun measure(live: MainActivity, pack: String, failures: MutableList<String>) {
        val density = live.resources.displayMetrics.density
        awaitValue("$pack: apps did not load") { onMain { live.homeApps.host?.childCount?.takeIf { it > 0 } } }
        // Wait for the onResume cards refresh to land before seeding, as EmulatorUiCheck does.
        await("$pack: initial cards refresh did not settle") { live.homeCards.watchKey != null }
        val drained = CountDownLatch(1)
        live.io.execute { drained.countDown() }
        check(drained.await(5, TimeUnit.SECONDS)) { "$pack: onResume cards refresh did not drain" }
        runner.runOnMainSync {
            live.homeCards.showWatchNext(Cards(emptyList(), null, List(4) {
                Prog("Fixture $it", "", 50, null, null, "dev.plume.test.card$it")
            }))
        }
        if (pack == "wall") {
            val tile = onMain { live.homeApps.host?.let { it.getChildAt(it.childCount - 1) } }
            checkNotNull(tile) { "$pack: no app tile to reveal cards from" }
            runner.runOnMainSync { check(tile.requestFocus()) { "$pack: last tile did not take focus" } }
            runner.waitForIdleSync()
            runner.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_DOWN)
            runner.waitForIdleSync()
            await("$pack: cards did not show after Down") { live.homeCards.scroll?.isShown == true }
        }
        val snap = awaitValue("$pack: cards did not lay out with 4 columns") {
            onMain { snapshot(live) }
        }
        val cardWidth = snap.widths[0]
        val across = (snap.inner + snap.gap) / (cardWidth + snap.gap)
        Log.i("CardsFit", "pack=$pack inner=${snap.inner} density=$density gap=${snap.gap} " +
            "cardWidths=${snap.widths} across=$across")
        val expected = if (pack == "rail") 3 else 4
        if (across != expected) failures += "$pack across=$across expected $expected"
        if (snap.widths.any { it != cardWidth }) failures += "$pack card widths differ ${snap.widths}"
        if (cardWidth < 180 * density) failures += "$pack card width $cardWidth < 180dp (${180 * density}px)"
    }

    /** Null until the cards scroller is shown with four laid-out, non-zero-width columns. */
    private fun snapshot(live: MainActivity): Snap? {
        val scroll = live.homeCards.scroll ?: return null
        val host = live.homeCards.host ?: return null
        if (host.childCount < 4 || scroll.width == 0) return null
        val widths = (0 until host.childCount).map { host.getChildAt(it).width }
        if (widths.any { it == 0 }) return null
        return Snap(scroll.width - scroll.paddingLeft - scroll.paddingRight, live.dp(live.look.space.gridGap), widths)
    }

    private fun <T> onMain(block: () -> T): T {
        val ref = AtomicReference<T>()
        runner.runOnMainSync { ref.set(block()) }
        return ref.get()
    }

    private fun await(message: String, condition: () -> Boolean) {
        awaitValue(message) { if (onMain(condition)) true else null }
    }

    private fun <T : Any> awaitValue(message: String, read: () -> T?): T {
        val until = android.os.SystemClock.uptimeMillis() + 15_000
        while (true) {
            read()?.let { return it }
            check(android.os.SystemClock.uptimeMillis() < until) { "CardsFit $message" }
            android.os.SystemClock.sleep(50)
        }
    }
}
