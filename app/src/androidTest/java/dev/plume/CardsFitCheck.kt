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
import dev.plume.home.REF_ROW_DP
import dev.plume.home.isBannerStyle
import dev.plume.ui.dp
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.abs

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
                    measure(activity, pack, if (pack == "rail") 3 else 4, failures)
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

    /**
     * Checks the live Home's cards and app tiles; [label] labels every message (LayoutFitCheck passes
     * "[pack/style/display]"). [expectedAcross]: the cards a 960 dp wide screen fits in this pack, or null where none.
     * [prepared]: the live Home already holds [appsCount] laid-out fixture apps (LayoutFitCheck seeded them).
     */
    internal fun measure(
        live: MainActivity,
        label: String,
        expectedAcross: Int?,
        failures: MutableList<String>,
        prepared: Boolean = false,
        appsCount: Int = 24,
    ) {
        val density = live.resources.displayMetrics.density
        if (!prepared) {
            awaitValue("$label: apps did not load") { onMain { live.homeApps.host?.childCount?.takeIf { it > 0 } } }
            // Wait for the onResume cards refresh to land before seeding, as EmulatorUiCheck does.
            await("$label: initial cards refresh did not settle") { live.homeCards.watchKey != null }
            val drained = CountDownLatch(1)
            live.io.execute { drained.countDown() }
            check(drained.await(5, TimeUnit.SECONDS)) { "$label: onResume cards refresh did not drain" }
        }
        var apps = appsCount
        if (!prepared) seedApps(live, apps)
        var appRange = onMain { scrollRange(live.layout.appScroll) }
        if (appRange == 0 && apps < 48) {
            apps = 48
            seedApps(live, apps)
            appRange = onMain { scrollRange(live.layout.appScroll) }
        }
        check(appRange > 0) { "$label: apps scroller has no scroll range with $apps apps" }
        runner.runOnMainSync { live.layout.appScroll?.scrollTo(0, 0) }
        runner.waitForIdleSync()
        checkFill(live, label, "apps rest", failures)

        var cards = 8
        showCards(live, label, cards)
        var cardRange = onMain { scrollRange(live.homeCards.scroll) }
        if (cardRange == 0) {
            cards = 16
            showCards(live, label, cards)
            cardRange = onMain { scrollRange(live.homeCards.scroll) }
        }
        check(cardRange > 0) { "$label: cards scroller has no scroll range with $cards cards" }
        val snap = awaitValue("$label: cards did not lay out with 4 columns") {
            onMain { snapshot(live) }
        }
        val cardWidth = snap.widths.min() // the first cards of a run may carry a leftover pixel
        val across = (snap.inner + snap.gap) / (cardWidth + snap.gap)
        Log.i("CardsFit", "pack=$label inner=${snap.inner} density=$density gap=${snap.gap} " +
            "cardWidths=${snap.widths} across=$across")
        // The counts are the 960 dp design's; a wider screen in dp (1080p at 240 dpi is 1280 dp) fits more.
        // 1280x720 at 213 dpi is 961 dp wide.
        if (onMain { live.homeCards.view is dev.plume.home.Carousel }) {
            // Carousel: one wide panel, the rest equally narrow; four narrow and the wide one fill the box (checkFill).
            if (snap.widths.count { it == snap.widths.max() } != 1 || snap.widths.filter { it != snap.widths.max() }.distinct().size != 1)
                failures += "$label carousel wants one wide panel and equal narrow ones ${snap.widths}"
        } else {
            if (expectedAcross != null && abs(live.resources.configuration.screenWidthDp - 960) <= 1 && across != expectedAcross)
                failures += "$label across=$across expected $expectedAcross"
            if (snap.widths.max() - snap.widths.min() > 1) failures += "$label card widths differ by more than 1 px ${snap.widths}"
            if (snap.widths.min() < 180 * density) failures += "$label card width ${snap.widths.min()} < 180dp (${180 * density}px)"
        }
        checkFill(live, label, "cards rest", failures)
        // Scrolled to the end: the last card and the last app tile land flush with the box, still no partial item.
        for (what in listOf("cards", "apps")) {
            scrollToEnd(live, label, what, if (what == "cards") cards else apps)
            checkFill(live, label, "$what end", failures)
        }
    }

    private fun seedApps(live: MainActivity, apps: Int) {
        runner.runOnMainSync {
            live.apps = List(apps) { App("dev.plume.test.fit$it", "Fit fixture $it", Intent(), ColorDrawable(Color.WHITE)) }
            live.homeApps.renderApps()
            live.layout.appScroll?.scrollTo(0, 0)
        }
        runner.waitForIdleSync()
        await("$apps fixture apps did not lay out") {
            val h = live.homeApps.host
            h != null && h.childCount == apps && !h.isLayoutRequested && h.getChildAt(0).width > 0
        }
    }

    /** Shows [cards] fixture cards, reveals a hidden row (Wall) with Down, and waits for the first batch to lay out. */
    private fun showCards(live: MainActivity, label: String, cards: Int) {
        runner.runOnMainSync {
            live.homeCards.showWatchNext(Cards(emptyList(), null, List(cards) {
                Prog("Fixture $it", "", 50, null, null, "dev.plume.test.card$it")
            }))
        }
        runner.waitForIdleSync()
        if (onMain { live.homeCards.rowShow() == "down" }) {
            val tile = onMain { live.homeApps.host?.let { it.getChildAt(it.childCount - 1) } }
            checkNotNull(tile) { "$label: no app tile to reveal cards from" }
            runner.runOnMainSync { check(tile.requestFocus()) { "$label: last tile did not take focus" } }
            runner.waitForIdleSync()
            runner.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_DOWN)
            runner.waitForIdleSync()
            await("$label: cards did not show after Down") { live.homeCards.scroll?.isShown == true }
        }
        await("$label: cards did not build") {
            val host = live.homeCards.host
            val scroll = live.homeCards.scroll
            host != null && scroll != null && scroll.isShown && host.childCount >= minOf(cards, 8) && scroll.width > 0
        }
        if (cards > 8) {
            runner.runOnMainSync { live.homeCards.addCardsTo(cards - 1) }
            runner.waitForIdleSync()
            await("$label: cards did not build to $cards") {
                val host = live.homeCards.host
                host != null && !host.isLayoutRequested && host.childCount == cards &&
                    (0 until host.childCount).all { host.getChildAt(it).width > 0 && host.getChildAt(it).height > 0 }
            }
        }
    }

    private fun scrollRange(scroll: View?): Int {
        scroll ?: return 0
        val inner = (scroll as? ViewGroup)?.getChildAt(0) ?: return 0
        return if (scroll is android.widget.HorizontalScrollView)
            maxOf(0, inner.width - (scroll.width - scroll.paddingLeft - scroll.paddingRight))
        else maxOf(0, inner.height - (scroll.height - scroll.paddingTop - scroll.paddingBottom))
    }

    /**
     * Focuses the last [what] item (a card's frame, or an app tile) and waits, bounded, until it holds focus and its
     * scroller sits still at the end of its range. Cards build ahead as focus moves, so it follows any that appear.
     */
    private fun scrollToEnd(live: MainActivity, pack: String, what: String, expected: Int) {
        fun host() = (if (what == "cards") live.homeCards.host else live.homeApps.host)!!
        fun scroll() = (if (what == "cards") live.homeCards.scroll else live.layout.appScroll)!!
        fun last(): View = host().let { h -> h.getChildAt(h.childCount - 1).let { if (what == "cards") (it as ViewGroup).getChildAt(0) else it } }
        fun atEnd(): Boolean {
            val s = scroll()
            val child = (s as ViewGroup).getChildAt(0)
            return if (s is android.widget.HorizontalScrollView) s.scrollX == maxOf(0, child.width - (s.width - s.paddingLeft - s.paddingRight))
            else s.scrollY == maxOf(0, child.height - (s.height - s.paddingTop - s.paddingBottom))
        }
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
        val carousel = live.homeCards.view is dev.plume.home.Carousel
        fun rowFill(name: String, scroll: View?, items: List<View>, across: Int, horizontal: Boolean) {
            if (scroll == null || items.isEmpty() || !scroll.isShown) return
            val inner = scroll.width - scroll.paddingLeft - scroll.paddingRight
            val widths = items.map { it.width }
            if (name == "cards" && carousel) {
                // One wide panel and at least two narrow ones fill the box exactly; no panel is cut (checked below).
                val narrow = widths.min()
                val side = (inner - widths.max()) / (narrow + gap)
                if (side < 2 || (items.size > side && side * (narrow + gap) + widths.max() != inner))
                    failures += "$pack $state carousel inner=$inner widths=$widths: one wide and $side narrow do not fill the box"
            }
            val run = widths.take(across)
            val cell = (inner - gap * (across - 1)) / across
            val log = "$pack $state $name inner=$inner across=$across widths=${widths.take(across + 1)}"
            Log.i("CardsFit", log)
            // An icon column fills its box: its cap is the box, not maxItem.
            val cap = maxOf(live.homeApps.maxItem(), live.homeApps.itemWidth(0))
            val bannerColumn = name == "apps" && !horizontal &&
                live.homeApps.iconColumn() && isBannerStyle(live.homeApps.iconStyle())
            if (!(name == "cards" && carousel) && run.size == across && cell < (cap.takeIf { name == "apps" && !horizontal } ?: Int.MAX_VALUE)) {
                if (run.sum() + gap * (across - 1) != inner) failures += "$log: a run is ${run.sum() + gap * (across - 1)}, not the box"
            }
            if (name == "apps" && !horizontal && (bannerColumn || cell >= cap)) {
                val selected = if (bannerColumn) {
                    val tiles = live.homeApps.rowTiles()
                    minOf(inner, (live.dp(REF_ROW_DP) - gap * (tiles - 1)) / tiles)
                } else cap
                if (widths.any { it != selected })
                    failures += "$log: " + if (bannerColumn) "banner width is not selected size $selected" else "capped tiles are not the cap $cap"
            }
            if (!(name == "cards" && carousel) && widths.max() - widths.min() > 1) failures += "$log: widths differ by more than 1 px"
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
