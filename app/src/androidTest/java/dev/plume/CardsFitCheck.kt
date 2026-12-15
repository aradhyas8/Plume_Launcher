package dev.plume

import android.app.Instrumentation
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.util.Log
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import dev.plume.home.App
import dev.plume.home.Cards
import dev.plume.home.Prog
import dev.plume.ui.dp
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

/**
 * Emulator-only: how many watch-next cards fit across the cards scroller per pack, and that the cards and the app tiles
 * fill their box exactly (rounding leftovers spread, never into capped tiles), at rest and scrolled to the end. Logs tag
 * "CardsFit". Reads widths of the real laid-out views; Wall's cards are hidden until Down, so Wall is revealed with a
 * real Down from the last app tile, the same way EmulatorUiCheck does it.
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
        // Enough apps and cards to scroll past the box in every pack.
        runner.runOnMainSync {
            live.apps = List(24) { App("dev.plume.test.fit$it", "Fit fixture $it", Intent(), ColorDrawable(Color.WHITE)) }
            live.homeApps.renderApps()
        }
        runner.waitForIdleSync()
        checkFill(live, pack, "apps rest", failures)
        runner.runOnMainSync {
            live.homeCards.showWatchNext(Cards(emptyList(), null, List(8) {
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
        val cardWidth = snap.widths.min() // the first cards of a run may carry a leftover pixel
        val across = (snap.inner + snap.gap) / (cardWidth + snap.gap)
        Log.i("CardsFit", "pack=$pack inner=${snap.inner} density=$density gap=${snap.gap} " +
            "cardWidths=${snap.widths} across=$across")
        // The counts are the 960 dp design's; a wider screen in dp (1080p at 240 dpi is 1280 dp) fits more.
        val expected = if (pack == "rail") 3 else 4
        if (live.resources.configuration.screenWidthDp == 960 && across != expected) failures += "$pack across=$across expected $expected"
        if (snap.widths.max() - snap.widths.min() > 1) failures += "$pack card widths differ by more than 1 px ${snap.widths}"
        if (snap.widths.min() < 180 * density) failures += "$pack card width ${snap.widths.min()} < 180dp (${180 * density}px)"
        checkFill(live, pack, "cards rest", failures)
        // Scrolled to the end: the last card and the last app tile land flush with the box, still no partial item.
        for (what in listOf("cards", "apps")) {
            scrollToEnd(live, pack, what)
            checkFill(live, pack, "$what end", failures)
        }
    }

    /**
     * Focuses the last [what] item (a card's frame, or an app tile) and waits, bounded, until it holds focus and its
     * scroller sits still at the end of its range. Cards build ahead as focus moves, so it follows any that appear.
     */
    private fun scrollToEnd(live: MainActivity, pack: String, what: String) {
        fun host() = (if (what == "cards") live.homeCards.host else live.homeApps.host)!!
        fun scroll() = (if (what == "cards") live.homeCards.scroll else live.layout.appScroll)!!
        fun last(): View = host().let { h -> h.getChildAt(h.childCount - 1).let { if (what == "cards") (it as ViewGroup).getChildAt(0) else it } }
        fun atEnd(): Boolean {
            val s = scroll()
            val child = (s as ViewGroup).getChildAt(0)
            return if (s is android.widget.HorizontalScrollView) s.scrollX == maxOf(0, child.width - (s.width - s.paddingLeft - s.paddingRight))
            else s.scrollY == maxOf(0, child.height - (s.height - s.paddingTop - s.paddingBottom))
        }
        val expected = if (what == "cards") 8 else 24
        var target: View? = null
        var lastScroll = -1
        var refused = false
        await("$pack: the last $what item did not take focus with its scroller still at the end") {
            val h = host()
            val end = last()
            if (target !== end) { // first pass, or cards built ahead since: focus the new last one
                target = end
                if (!end.requestFocus()) { refused = true; return@await true }
            }
            val s = scroll()
            val pos = s.scrollX + s.scrollY
            val settled = live.currentFocus === end && atEnd() && pos == lastScroll
            lastScroll = pos
            settled && h.childCount == expected
        }
        check(!refused) { "CardsFit $pack: the last $what item refused focus" }
    }

    /**
     * The cards and the app tiles fill their box exactly: [across] items and their gaps are the box, so no item is cut at
     * its edge, at rest or scrolled; items in a run differ by at most a pixel; a capped column or grid tile is the cap.
     */
    private fun checkFill(live: MainActivity, pack: String, state: String, failures: MutableList<String>) = runner.runOnMainSync {
        val gap = live.dp(live.look.space.gridGap)
        fun rowFill(name: String, scroll: View?, items: List<View>, across: Int, horizontal: Boolean) {
            if (scroll == null || items.isEmpty() || !scroll.isShown) return
            val inner = scroll.width - scroll.paddingLeft - scroll.paddingRight
            val widths = items.map { it.width }
            val run = widths.take(across)
            val cell = (inner - gap * (across - 1)) / across
            val log = "$pack $state $name inner=$inner across=$across widths=${widths.take(across + 1)}"
            Log.i("CardsFit", log)
            if (run.size == across && cell < (live.homeApps.maxItem().takeIf { name == "apps" && !horizontal } ?: Int.MAX_VALUE)) {
                if (run.sum() + gap * (across - 1) != inner) failures += "$log: a run is ${run.sum() + gap * (across - 1)}, not the box"
            }
            if (name == "apps" && !horizontal && cell >= live.homeApps.maxItem()) {
                if (widths.any { it != live.homeApps.maxItem() }) failures += "$log: capped tiles are not the cap ${live.homeApps.maxItem()}"
            }
            if (widths.max() - widths.min() > 1) failures += "$log: widths differ by more than 1 px"
            if (!horizontal) return
            // No item cut where the row is drawn (its bounds: the padded area plus the side bleed, never more than a gap):
            // each item lies wholly inside or wholly outside them. The bleed is where the old sliver of a next tile showed.
            val from = scroll.scrollX
            val to = from + scroll.width
            for ((i, v) in items.withIndex()) {
                var left = 0
                var p: View = v
                while (p !== scroll) { left += p.left; p = p.parent as View }
                val right = left + v.width
                if (left < to && right > to || left < from && right > from) failures += "$log: item $i [$left,$right] cut by the box [$from,$to]"
            }
        }
        val apps = live.homeApps
        val appTiles = apps.host?.let { h -> (0 until h.childCount).map { h.getChildAt(it) } } ?: emptyList()
        val row = live.layout.appScroll is android.widget.HorizontalScrollView
        rowFill("apps", live.layout.appScroll, appTiles, if (row) apps.rowTiles() else apps.columns, row)
        val cards = live.homeCards.host?.let { h -> (0 until h.childCount).map { h.getChildAt(it) } } ?: emptyList()
        val across = if (cards.isEmpty()) 0 else {
            val inner = live.homeCards.scroll!!.let { it.width - it.paddingLeft - it.paddingRight }
            (inner + gap) / (cards.minOf { it.width } + gap)
        }
        if (cards.isNotEmpty()) rowFill("cards", live.homeCards.scroll, cards, across, true)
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
