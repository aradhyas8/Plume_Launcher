package dev.plume

import android.app.Instrumentation
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.res.Resources
import android.graphics.Color
import android.graphics.Outline
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.drawable.ColorDrawable
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.util.Log
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.GridLayout
import android.widget.HorizontalScrollView
import android.widget.ScrollView
import dev.plume.home.App
import dev.plume.home.Cards
import dev.plume.home.Prog
import dev.plume.home.fitAcross
import dev.plume.home.isBannerStyle
import dev.plume.home.shareWidth
import dev.plume.theme.ThemeFile
import dev.plume.ui.TurnRow
import dev.plume.ui.dp
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Emulator-only layout validation: every bundled theme pack (found in assets/themes) x mono and banner icons x three
 * displays, on real laid-out views, each on a fresh Home. A failure is reported as "[pack/style/display] message" and
 * leaves a screencap in /data/local/tmp/layoutfit. The display, the prefs and the app cache are put back afterwards,
 * also on failure.
 *
 * Per combination: components lie inside the screen and the content's padded box and overlap only where the theme
 * stacks them; app tiles keep the cap, height, gap and Rail's 207 dp sizes; the first and last app and card are
 * focusable, wholly on screen, inside the scroller and under no sibling with the scroller at its end; cards keep 2:1
 * and count; cards and apps fill their boxes (CardsFitCheck). A hidden cards row leaves no gap. Overflow fixtures start
 * at 24 apps / 8 cards and grow only when their scroller has no scroll range. Per pack, one density transition with the
 * last app focused keeps it focused, visible and the scroll in range.
 */
class LayoutFitCheck(private val runner: Instrumentation) {
    data class Display(val width: Int, val height: Int, val dpi: Int) {
        override fun toString() = "${width}x$height@$dpi"
    }

    companion object {
        val DISPLAYS = listOf(Display(1280, 720, 213), Display(1920, 1080, 320), Display(1920, 1080, 240))
        val STYLES = listOf("mono", "banner")
        /** Tiles across Home in Classic, for Standard, Large and Largest. */
        val ACROSS = mapOf("classic" to listOf(8, 6, 4), "square" to listOf(9, 7, 5), "round" to listOf(9, 7, 5), "wide" to listOf(6, 5, 4), "banner" to listOf(8, 6, 4))
        val CENTRED_ACROSS = mapOf("classic" to listOf(6, 4), "square" to listOf(7, 5), "round" to listOf(7, 5), "wide" to listOf(4, 3), "banner" to listOf(6, 4))
        private const val APPS = 24
        private const val APPS_GROWN = 48
        private const val CARDS = 8
        private const val SHOTS = "/data/local/tmp/layoutfit"
    }

    private val failures = ArrayList<String>()
    private var label = ""
    private val appCache = MainActivity::class.java.getDeclaredField("APPS").apply { isAccessible = true }

    private fun expectedCards(pack: String): Int? = when (pack) {
        "classic", "wall" -> 4
        "rail" -> 3
        else -> null
    }

    private fun expectedTileDp(pack: String, style: String): Pair<Int, Int>? =
        // Rail's 212 dp sidebar: 64 dp tiles in 72 dp lines, or Standard 16:9 banners (existing row size rule).
        if (pack == "rail") (if (style == "banner") 94 to 53 else 212 to 72) else null

    fun run() = onFixtures { prefs ->
        // The debug build also carries the sample themes board, desk and harbor; ThemePartsCheck and ThemeFocusCheck cover those.
        val packs = runner.targetContext.assets.list("themes").orEmpty().sorted().filter { it != "board" && it != "desk" && it != "harbor" }
        check(packs.containsAll(listOf("classic", "rail", "wall"))) { "Expected classic, rail and wall packs, found $packs" }
        for (display in DISPLAYS) {
            setDisplay(display)
            for (style in STYLES) for (pack in packs) combination(pack, style, display, prefs)
        }
        for (pack in packs) resize(pack, prefs)
    }

    /** Runs [body] and then puts back the display, the prefs and the app cache; fails with everything [fail] collected. */
    private fun onFixtures(body: (SharedPreferences) -> Unit) = with(runner) {
        ParcelFileDescriptor.AutoCloseInputStream(uiAutomation.executeShellCommand(
            "pm grant ${targetContext.packageName} android.permission.READ_TV_LISTINGS")).use { it.readBytes() }
        val prefs = targetContext.getSharedPreferences("home", Context.MODE_PRIVATE)
        val saved = prefs.all.toMap()
        val savedCache = appCache.get(null)
        val savedSize = shell("wm size").lines().firstOrNull { it.startsWith("Override size:") }?.substringAfter(":")?.trim()
        val savedDensity = shell("wm density").lines().firstOrNull { it.startsWith("Override density:") }?.substringAfter(":")?.trim()
        shell("rm -rf $SHOTS")
        shell("mkdir -p $SHOTS")
        val began = SystemClock.uptimeMillis()
        try {
            body(prefs)
        } finally {
            runOnMainSync { appCache.set(null, savedCache) }
            shell(if (savedSize != null) "wm size $savedSize" else "wm size reset")
            shell(if (savedDensity != null) "wm density $savedDensity" else "wm density reset")
            prefs.edit().clear().apply {
                saved.forEach { (key, value) ->
                    @Suppress("UNCHECKED_CAST")
                    when (value) {
                        is Boolean -> putBoolean(key, value)
                        is String -> putString(key, value)
                        is Int -> putInt(key, value)
                        is Long -> putLong(key, value)
                        is Float -> putFloat(key, value)
                        is Set<*> -> putStringSet(key, value as Set<String>)
                    }
                }
            }.commit()
        }
        Log.i("LayoutFit", "done in ${(SystemClock.uptimeMillis() - began) / 1000} s, ${failures.size} failures")
        check(failures.isEmpty()) { "LayoutFit ${failures.size} failures:\n" + failures.joinToString("\n") }
    }

    /** One pack x style x display on a fresh Home. A failure is recorded with a screencap and the next one runs. */
    private fun combination(pack: String, style: String, display: Display, prefs: SharedPreferences) {
        label = "$pack/$style/$display"
        val before = failures.size
        var live: MainActivity? = null
        try {
            live = start(pack, style, prefs)
            val d = live.resources.displayMetrics
            Log.i("LayoutFit", "[$label] window ${live.window.decorView.width}x${live.window.decorView.height} density ${d.density}")
            checkHiddenRow(live, "no cards")
            val apps = ensureApps(live)
            checkComponents(live, "rest")
            // Atlas has paged custom tiles and layered posters (covered by ThemeMotionCheck),
            // not the scrolling tiles and 2:1 poster strip measured below.
            if (onMain { live.homeApps.host is TurnRow }) {
                focusApp(live, 0, "first tile")
                checkPage(live, 0)
                runner.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_DOWN)
                checkPage(live, live.homeApps.columns)
                focusApp(live, apps - 1, "last tile")
                checkPage(live, apps - 1)
                if (style == "mono") checkAllApps(live)
                return
            }
            checkTiles(live, "rest")
            checkFocusEnds(live, apps)
            CardsFitCheck(runner).measure(live, "[$label]", expectedCards(pack), failures, apps)
            checkComponents(live, "cards shown")
            checkCards(live)
            if (style == "mono") checkAllApps(live)
        } catch (e: Throwable) {
            fail("aborted: ${e.message}")
        } finally {
            if (failures.size > before) screencap()
            live?.let { l ->
                runner.runOnMainSync { if (!l.isDestroyed) l.finish() }
                runner.waitForIdleSync()
            }
        }
    }

    /**
     * Classic's promise in each Home layout: as many whole tiles as the layout has room for, never a cut one, clear of
     * the clock and the shows, with few apps, one more than fit, and many. Every layout meets two or three tiles, and the
     * sizes and spacings in turn; [every] is all of them (about 20 minutes, run it by hand after a change of the tile sizes).
     */
    fun classicLayouts(every: Boolean = false) = onFixtures { prefs ->
        setDisplay(DISPLAYS[1])
        val sizes = listOf("standard", "large", "largest")
        val spacings = listOf("normal", "tight", "airy")
        for ((l, layout) in listOf("classic", "two", "showsFirst", "split", "wallpaper", "appsOnly", "centred").withIndex())
            for ((t, tile) in ACROSS.keys.withIndex()) for ((i, size) in sizes.withIndex()) for ((s, spacing) in spacings.withIndex()) {
                if (!every && ((l + t) % 2 != 0 || i != (l + t) % 3 || s != (l + t + t / 3) % 3)) continue
                val room = if (layout == "centred" || layout == "appsOnly") minOf(i, 1) else i // no room for Largest there
                val across = (if (layout == "centred") CENTRED_ACROSS else ACROSS).getValue(tile)[room]
                val rows = if (layout == "appsOnly" || layout == "two" && (i == 0 || i == 1 && tile == "banner")) 2 else 1
                classicLayout(layout, tile, size, spacing, across, rows, prefs)
            }
    }

    private fun classicLayout(layout: String, tile: String, size: String, spacing: String, across: Int, rows: Int, prefs: SharedPreferences) {
        label = "$layout/$tile/$size/$spacing"
        val before = failures.size
        var live: MainActivity? = null
        try {
            val set = mapOf("layout" to (if (layout == "two") "classic" else layout), "rows" to (if (layout == "two") "two" else "one"),
                "shape" to (if (tile == "banner") "classic" else tile), "spacing" to spacing)
            prefs.edit().putString("row_size", size).apply { set.forEach { (k, v) -> putString("theme_set.classic.$k", v) } }.commit()
            live = start("classic", if (tile == "banner") "banner" else "mono", prefs)
            val home = live
            // Wallpaper keeps its shows below the screen until Down.
            if (layout != "wallpaper") runner.runOnMainSync {
                home.homeCards.showWatchNext(Cards(emptyList(), null, List(CARDS) { Prog("Fixture $it", "", 50, null, null, "dev.plume.test.card$it") }))
            }
            for (count in listOfNotNull(3.takeIf { layout == "centred" }, across * rows + 1, APPS)) {
                seedApps(home, count)
                focusApp(home, 0, "first of $count")
                settled(home, "first of $count")
                checkComponents(home, "$count apps")
                checkWindow(home, "$count apps", minOf(count, across * rows), centred = layout == "centred" && count <= across)
                focusApp(home, count - 1, "app $count")
                val r = settled(home, "app $count")
                runner.runOnMainSync { checkFocused(home, "app $count", r, checkNotNull(home.layout.appScroll)) }
                if (rows == 1) checkWindow(home, "app $count focused", minOf(count, across), centred = false)
            }
        } catch (e: Throwable) {
            fail("aborted: ${e.message}")
        } finally {
            if (failures.size > before) screencap()
            live?.let { l ->
                runner.runOnMainSync { if (!l.isDestroyed) l.finish() }
                runner.waitForIdleSync()
            }
        }
    }

    /** [whole] tiles are in the apps box, all the same width, none is cut by its edge, and in the middle when [centred]. */
    private fun checkWindow(live: MainActivity, state: String, whole: Int, centred: Boolean) = runner.runOnMainSync {
        val scroll = checkNotNull(live.layout.appScroll) { "no app scroller" }
        val host = checkNotNull(live.homeApps.host) { "no apps host" }
        // Laid-out places: the focused tile is drawn larger than its place.
        val x = drawn(host).let { it.left to it.top }
        val tiles = (0 until host.childCount).map { host.getChildAt(it) }.map { Rect(x.first + it.left, x.second + it.top, x.first + it.right, x.second + it.bottom) }
        val box = box(scroll)
        val near = Rect(box).apply { inset(-2, -2) }
        val inside = tiles.filter { near.contains(it) }
        val cut = tiles.filter { Rect.intersects(it, box) && !near.contains(it) }
        if (inside.size != whole) fail("$state: expected $whole whole tiles, actual ${inside.size} in $box, first ${tiles.first()}")
        if (cut.isNotEmpty()) fail("$state: a tile is cut: $cut in $box")
        if (tiles.maxOf { it.width() } - tiles.minOf { it.width() } > 1) fail("$state: tile widths differ: ${tiles.map { it.width() }.distinct()}")
        val middle = (tiles.first().left + tiles.last().right) / 2
        if (centred && abs(middle - live.window.decorView.width / 2) > 2) fail("$state: expected the row in the middle, actual $middle")
    }

    // --- Setup -------------------------------------------------------------------------------------------------

    private fun shell(command: String): String =
        ParcelFileDescriptor.AutoCloseInputStream(runner.uiAutomation.executeShellCommand(command)).use { String(it.readBytes()) }

    private fun setDisplay(display: Display) {
        shell("wm size ${display.width}x${display.height}")
        shell("wm density ${display.dpi}")
        // The app process hears of the change asynchronously; a Home started before it would be recreated at once.
        awaitValue("display $display did not apply") {
            Resources.getSystem().displayMetrics.let {
                it.densityDpi == display.dpi && maxOf(it.widthPixels, it.heightPixels) == display.width
            }.takeIf { it }
        }
    }

    private fun start(pack: String, style: String, prefs: SharedPreferences): MainActivity {
        prefs.edit().putString("theme", "light").putBoolean("setup_shown", true).putBoolean("tip_move", true)
            .putString("seen_notes", runner.targetContext.packageManager.getPackageInfo(runner.targetContext.packageName, 0).versionName)
            .putString("theme_pack", pack).putString("icon_style", style).remove("theme_fails").commit()
        // Recreation and the first fill read the app cache: the fixture is what Home builds from the start.
        runner.runOnMainSync { appCache.set(null, fixtureApps(APPS)) }
        // Not startActivitySync: it waits without a bound, and a singleTask Home left alive would never start anew.
        val monitor = runner.addMonitor(MainActivity::class.java.name, null, false)
        val live = try {
            runner.targetContext.startActivity(Intent(runner.targetContext, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            checkNotNull(monitor.waitForActivityWithTimeout(10_000) as? MainActivity) { "Home did not start" }
        } finally {
            runner.removeMonitor(monitor)
        }
        await("Home did not gain focus") { live.hasWindowFocus() }
        awaitValue("apps did not load") { onMain { live.homeApps.host?.childCount?.takeIf { it > 0 } } }
        await("initial cards refresh did not settle") { live.layout.watchScroll == null || live.homeCards.watchKey != null }
        val drained = CountDownLatch(1)
        live.io.execute { drained.countDown() }
        check(drained.await(5, TimeUnit.SECONDS)) { "onResume cards refresh did not drain" }
        runner.waitForIdleSync()
        return live
    }

    private fun fixtureApps(n: Int) = List(n) { App("dev.plume.test.layout$it", "Layout fixture $it", Intent(), ColorDrawable(Color.WHITE)) }

    private fun seedApps(live: MainActivity, count: Int) {
        runner.runOnMainSync {
            val apps = fixtureApps(count)
            appCache.set(null, apps)
            live.apps = apps
            live.homeApps.renderApps()
            live.layout.appScroll?.scrollTo(0, 0)
        }
        runner.waitForIdleSync()
        await("$count fixture apps did not lay out") {
            val h = live.homeApps.host
            h != null && h.childCount == count && !h.isLayoutRequested && h.getChildAt(0).width > 0
        }
    }

    /** Starts at 24 apps; if that does not overflow the apps scroller, grows once to 48 and requires scroll range. */
    private fun ensureApps(live: MainActivity): Int {
        var apps = APPS
        if (onMain { live.homeApps.host?.childCount } != apps) seedApps(live, apps)
        if (onMain { live.homeApps.host is TurnRow }) {
            check(live.homeApps.columns in 1 until apps) { "Expected multiple pages with $apps apps" }
            return apps
        }
        if (onMain { scrollRange(live.layout.appScroll) } == 0) {
            apps = APPS_GROWN
            seedApps(live, apps)
        }
        val range = onMain { scrollRange(live.layout.appScroll) }
        check(range > 0) { "apps scroller has no scroll range with $apps apps" }
        return apps
    }

    private fun scrollRange(scroll: View?): Int {
        scroll ?: return 0
        val inner = (scroll as? ViewGroup)?.getChildAt(0) ?: return 0
        return if (scroll is HorizontalScrollView)
            maxOf(0, inner.width - (scroll.width - scroll.paddingLeft - scroll.paddingRight))
        else maxOf(0, inner.height - (scroll.height - scroll.paddingTop - scroll.paddingBottom))
    }

    /** Paged rows translate inside a fixed box. Their scroller has no scroll range. */
    private fun checkPage(live: MainActivity, index: Int) {
        await("Page did not turn to app $index") {
            live.homeApps.host?.indexOfChild(live.currentFocus) == index && live.homeApps.page == index / live.homeApps.columns
        }
        val r = settled(live, "paged app $index")
        runner.runOnMainSync {
            val scroll = checkNotNull(live.layout.appScroll)
            check(drawn(scroll).contains(r)) { "Paged app $index outside row: $r" }
            checkFocused(live, "paged app $index", r, scroll)
        }
    }

    private fun focusApp(live: MainActivity, index: Int, what: String) {
        val host = checkNotNull(onMain { live.homeApps.host }) { "$what: no apps host" }
        runner.runOnMainSync {
            check(index in 0 until host.childCount) { "$what: app tile $index out of 0..${host.childCount - 1}" }
            check(host.getChildAt(index).requestFocus()) { "$what: app tile $index refused focus" }
        }
        runner.waitForIdleSync()
        await("$what: focus did not land on app tile $index") {
            live.homeApps.host?.indexOfChild(live.currentFocus) == index
        }
    }

    // --- Geometry helpers ----------------------------------------------------------------------------------------

    /** Window rect of a view as drawn: every matrix (scale, translation) up the tree, and the scroll offsets. */
    private fun drawn(v: View): Rect {
        val f = RectF(0f, 0f, v.width.toFloat(), v.height.toFloat())
        var c = v
        while (true) {
            c.matrix.mapRect(f)
            f.offset(c.left.toFloat(), c.top.toFloat())
            val p = c.parent as? View ?: break
            f.offset(-p.scrollX.toFloat(), -p.scrollY.toFloat())
            c = p
        }
        return Rect(f.left.roundToInt(), f.top.roundToInt(), f.right.roundToInt(), f.bottom.roundToInt())
    }

    /** A component's own box: a scroller's padding is focus bleed, not its items' space. */
    private fun box(v: View): Rect = drawn(v).apply {
        if (v is ScrollView || v is HorizontalScrollView) set(left + v.paddingLeft, top + v.paddingTop, right - v.paddingRight, bottom - v.paddingBottom)
    }

    /** The vertical apps scroller's clip (its outline), in window coordinates. */
    private fun clip(scroll: View): Rect {
        val o = Outline()
        scroll.outlineProvider.getOutline(scroll, o)
        val r = Rect()
        check(o.getRect(r)) { "apps clip is not a rect" }
        val at = IntArray(2)
        scroll.getLocationInWindow(at)
        r.offset(at[0], at[1])
        return r
    }

    private fun overlap(a: Rect, b: Rect) = a.left < b.right && b.left < a.right && a.top < b.bottom && b.top < a.bottom

    private fun components(live: MainActivity): Map<String, View> = linkedMapOf(
        "clock" to live.layout.clock.column,
        "topBar" to live.homeTop.bar,
        "apps" to live.layout.appScroll,
        "cards" to live.layout.watchScroll,
        "cue" to live.findViewById<View>(R.id.cue),
    ).mapNotNull { (name, v) -> if (v != null && v.isShown && v.width > 0 && v.height > 0) name to v else null }.toMap()

    /** The theme put [a] and [b] in one stack (their nearest shared container is a FrameLayout, not a scroller). */
    private fun stacked(a: View, b: View): Boolean {
        val up = generateSequence(a) { it.parent as? View }.toSet()
        var p: View? = b
        while (p != null && p !in up) p = p.parent as? View
        return p is FrameLayout && p !is ScrollView && p !is HorizontalScrollView
    }

    private fun fail(message: String) {
        val line = "[$label] $message"
        failures += line
        Log.e("LayoutFit", line)
    }

    private fun screencap() {
        shell("screencap -p $SHOTS/${label.replace('/', '-')}.png")
    }

    // --- Checks -------------------------------------------------------------------------------------------------

    /** Components inside the screen and the content's padded box; overlapping only where the theme stacks them. */
    private fun checkComponents(live: MainActivity, state: String) = runner.runOnMainSync {
        val decor = live.window.decorView
        val screen = Rect(0, 0, decor.width, decor.height)
        val content = checkNotNull(live.layout.content) { "no content view" }
        val inner = drawn(content).apply { set(left + content.paddingLeft, top + content.paddingTop, right - content.paddingRight, bottom - content.paddingBottom) }
        val comps = components(live)
        val boxes = comps.mapValues { box(it.value) }
        Log.i("LayoutFit", "[$label] $state components $boxes content $inner")
        for ((name, r) in boxes) {
            if (!screen.contains(r)) fail("$state $name: expected inside screen $screen, actual $r")
            else if (!inner.contains(r)) fail("$state $name: expected inside content box $inner, actual $r")
        }
        val names = boxes.keys.toList()
        for (i in names.indices) for (j in i + 1 until names.size) {
            val (a, b) = names[i] to names[j]
            if (overlap(boxes.getValue(a), boxes.getValue(b)) && !stacked(comps.getValue(a), comps.getValue(b)))
                fail("$state $a ${boxes[a]} overlaps $b ${boxes[b]}: expected apart (not stacked by the theme)")
        }
    }

    /** App tile sizes, proportions and spacing; Rail's 207 dp sizes and any capped width. */
    private fun checkTiles(live: MainActivity, state: String) = runner.runOnMainSync {
        val apps = live.homeApps
        val host = checkNotNull(apps.host) { "no apps host" }
        val tiles = (0 until host.childCount).map { host.getChildAt(it) }
        if (tiles.isEmpty()) return@runOnMainSync fail("$state apps: no tiles")
        val row = live.layout.appScroll is HorizontalScrollView
        val across = if (row) tiles.size else apps.columns
        val gap = live.dp(live.look.space.gridGap)
        val density = live.resources.displayMetrics.density
        val style = apps.iconStyle()
        val baseW = if (row) apps.rowTileWidth() else apps.itemWidth(apps.columns - 1) // the last column takes no leftover
        val lines = apps.iconRows()
        val expectH = if (isBannerStyle(style)) baseW * 9 / 16 else if (lines) live.dp(72) else (live.dp(76) * apps.rowScale()).toInt()
        // An icon-size column's lines and banners fill its box; its lines sit ICON_ROW_GAP apart.
        val cap = if (row) apps.maxItem() else maxOf(apps.maxItem(), apps.itemWidth(0))
        val lineGap = apps.itemGap()
        fun pos(v: View) = "${v.left},${v.top} ${v.width}x${v.height}"
        Log.i("LayoutFit", "[$label] $state tiles ${tiles.size} across=$across gap=$gap max=${apps.maxItem()} first=${pos(tiles[0])}")
        tiles.forEachIndexed { i, t ->
            if (!row && t.width > cap) fail("$state apps tile $i: expected width <= cap $cap, actual ${pos(t)}")
            if (abs(t.height - expectH) > 1) fail("$state apps tile $i: expected height $expectH ($style from base width $baseW), actual ${pos(t)}")
            val col = i % across
            if (col > 0) {
                val prev = tiles[i - 1]
                if (t.left - prev.right != gap || t.top != prev.top) fail("$state apps tile $i: expected one gap $gap right of tile ${i - 1} ${pos(prev)}, actual ${pos(t)}")
            } else if (i >= across) {
                val above = tiles[i - across]
                if (t.top - above.bottom != lineGap || t.left != above.left) fail("$state apps tile $i: expected one gap $lineGap under tile ${i - across} ${pos(above)}, actual ${pos(t)}")
            }
        }
        expectedTileDp(live.homePack.id, style)?.let { (w, h) ->
            val t = tiles[0]
            if (abs(t.width / density - w) > 1 || abs(t.height / density - h) > 1)
                fail("$state apps tile: expected ${w}x$h dp, actual ${"%.1f".format(t.width / density)}x${"%.1f".format(t.height / density)} dp")
        }
    }

    /** Direct focus checks on the first and last app tile: settled, on screen, inside the clip, under no sibling, at the end. */
    private fun checkFocusEnds(live: MainActivity, apps: Int) {
        val scroll = checkNotNull(onMain { live.layout.appScroll }) { "no app scroller" }
        check(onMain { scrollRange(scroll) } > 0) { "apps scroller has no scroll range with $apps apps" }
        focusApp(live, 0, "first tile")
        var r = settled(live, "first tile")
        runner.runOnMainSync {
            if (canScrollAwayFrom(scroll, end = false))
                fail("first tile: expected the scroller at its start, actual ${scroll.scrollX},${scroll.scrollY}")
            checkFocused(live, "first tile", r, scroll)
        }
        focusApp(live, apps - 1, "last tile")
        r = settled(live, "last tile")
        runner.runOnMainSync {
            if (canScrollAwayFrom(scroll, end = true))
                fail("last tile: expected the scroller at its end, actual ${scroll.scrollX},${scroll.scrollY}")
            checkFocused(live, "last tile", r, scroll)
        }
    }

    /** True when [scroll] can still move away from the [end] (or start) — a failure at the expected end. */
    private fun canScrollAwayFrom(scroll: View, end: Boolean): Boolean {
        val dir = if (end) 1 else -1
        return if (scroll is HorizontalScrollView) scroll.canScrollHorizontally(dir) else scroll.canScrollVertically(dir)
    }

    /** Focused cards: at least 8, 2:1 art, and the first and last card settled whole at the scroller's ends. */
    private fun checkCards(live: MainActivity) {
        val frames = onMain {
            live.homeCards.host?.let { h -> (0 until h.childCount).map { (h.getChildAt(it) as ViewGroup).getChildAt(0) } }
        }.orEmpty()
        if (frames.size < CARDS) return fail("cards: expected at least $CARDS cards, actual ${frames.size}")
        runner.runOnMainSync {
            val base = frames.minOf { it.width }
            val carousel = live.homeCards.view is dev.plume.home.Carousel // panels share one height; only the cards row is 2:1
            frames.forEachIndexed { i, f ->
                val want = if (carousel) frames[0].height else base / 2
                if (f.height != want) fail("cards card $i: expected height $want, actual ${f.width}x${f.height}")
            }
        }
        val scroll = checkNotNull(onMain { live.homeCards.scroll }) { "no cards scroller" }
        for (end in listOf(frames.size - 1, 0)) {
            val atEnd = end == frames.size - 1
            runner.runOnMainSync { check(frames[end].requestFocus()) { "card $end refused focus" } }
            runner.waitForIdleSync()
            await("card $end focus did not land") { live.currentFocus === frames[end] }
            val r = settled(live, "card $end")
            runner.runOnMainSync {
                if (canScrollAwayFrom(scroll, atEnd))
                    fail("card $end: expected the cards scroller at its ${if (atEnd) "end" else "start"}, actual ${scroll.scrollX}")
                checkFocused(live, "card $end", r, scroll)
            }
        }
    }

    /** All apps columns, tile widths and gaps match the measured overlay box and the theme grid gap. */
    private fun checkAllApps(live: MainActivity) {
        runner.runOnMainSync { live.openAllApps() }
        await("All apps did not open") {
            live.findViewById<View>(R.id.allApps).isShown && live.findViewById<GridLayout>(R.id.allAppsGrid).childCount > 0
        }
        runner.waitForIdleSync()
        runner.runOnMainSync {
            val all = live.findViewById<View>(R.id.allApps)
            val grid = live.findViewById<GridLayout>(R.id.allAppsGrid)
            val box = all.width - all.paddingLeft - all.paddingRight
            val gap = live.dp(live.look.space.gridGap)
            val columns = fitAcross(box, live.dp(130), gap, ThemeFile.MAX_COLUMNS)
            if (grid.columnCount != columns) fail("All apps columns: expected $columns, actual ${grid.columnCount}")
            if (grid.width != box) fail("All apps grid width: expected $box, actual ${grid.width}")
            for (i in 0 until minOf(grid.childCount, columns)) {
                val lp = grid.getChildAt(i).layoutParams as GridLayout.LayoutParams
                val wantWidth = shareWidth(box, columns, gap, i)
                if (lp.width != wantWidth) fail("All apps tile $i width: expected $wantWidth, actual ${lp.width}")
                val wantEnd = if (i < columns - 1) gap else 0
                if (lp.rightMargin != wantEnd) fail("All apps tile $i end margin: expected $wantEnd, actual ${lp.rightMargin}")
            }
        }
    }

    /** Waits until the focused view's drawn rect stops moving (focus grow and smooth scroll done). */
    private fun settled(live: MainActivity, what: String): Rect {
        var last: Rect? = null
        var still = 0
        var result = Rect()
        await("$what did not settle") {
            val f = live.currentFocus ?: return@await false
            val now = drawn(f)
            still = if (now == last) still + 1 else 0
            last = now; result = now
            still >= 3
        }
        return result
    }

    /** The focused view (drawn [r]) is wholly on screen, inside its scroller's clip, and under no other component. */
    private fun checkFocused(live: MainActivity, what: String, r: Rect, scroll: View) {
        val decor = live.window.decorView
        if (!Rect(0, 0, decor.width, decor.height).contains(r)) fail("$what focused: expected on screen, actual $r")
        val c = if (scroll is ScrollView) clip(scroll) else drawn(scroll)
        val inside = if (scroll is ScrollView) c.contains(r) else r.left >= c.left && r.right <= c.right
        if (!inside) fail("$what focused: expected inside its scroller ${if (scroll is ScrollView) "clip" else "box"} $c, actual $r")
        for ((name, v) in components(live)) {
            if (v === scroll || v === scroll.parent || stacked(v, scroll)) continue
            if (overlap(r, box(v))) fail("$what focused: expected under no other component, actual $r over $name ${box(v)}")
        }
    }

    /**
     * An empty cards row: where the row is hidden (GONE) in a column, the column's other children take its place, so
     * the last child still there ends at the column's inner end. A held row (INVISIBLE) keeps its space by design.
     */
    private fun checkHiddenRow(live: MainActivity, state: String) = runner.runOnMainSync {
        val cards = live.layout.watchScroll ?: return@runOnMainSync
        if (cards.visibility != View.GONE) return@runOnMainSync
        var child: View = cards
        while (child.parent is ViewGroup && (child.parent as ViewGroup).childCount == 1) child = child.parent as View // its block
        val column = child.parent as? android.widget.LinearLayout ?: return@runOnMainSync
        if (column.orientation != android.widget.LinearLayout.VERTICAL) return@runOnMainSync
        val kids = (0 until column.childCount).map { column.getChildAt(it) }
        if (kids.none { (it.layoutParams as android.widget.LinearLayout.LayoutParams).weight > 0 && it.visibility != View.GONE }) return@runOnMainSync
        val lastKid = kids.lastOrNull { it.visibility != View.GONE } ?: return@runOnMainSync
        val end = lastKid.bottom + (lastKid.layoutParams as ViewGroup.MarginLayoutParams).bottomMargin
        if (abs(end - (column.height - column.paddingBottom)) > 1)
            fail("$state hidden cards: expected the column's last child to end at ${column.height - column.paddingBottom}, actual $end (a gap is left)")
    }

    /**
     * One bounded density transition per pack with the last app focused: the recreated Home focuses the same app,
     * wholly on screen, inside its clip, and the scroll is within range.
     */
    private fun resize(pack: String, prefs: SharedPreferences) {
        setDisplay(DISPLAYS[1])
        label = "$pack/mono/restore"
        val before = failures.size
        var live: MainActivity? = null
        try {
            val started = start(pack, "mono", prefs)
            live = started
            val apps = ensureApps(started)
            focusApp(started, apps - 1, "restore last tile")
            settled(started, "restore last tile")
            val tag = onMain { started.homeApps.host!!.getChildAt(apps - 1).tag as String }
            // Same size: one density change recreates Home once.
            val target = DISPLAYS[2]
            val monitor = runner.addMonitor(MainActivity::class.java.name, null, false)
            try {
                shell("wm density ${target.dpi}")
                val until = SystemClock.uptimeMillis() + 15_000
                var fresh: MainActivity? = null
                while (fresh == null) {
                    check(SystemClock.uptimeMillis() < until) { "Home was not recreated at $target" }
                    (monitor.waitForActivityWithTimeout(200) as? MainActivity)?.let { if (it !== started) fresh = it }
                }
                live = fresh
            } finally {
                runner.removeMonitor(monitor)
            }
            val next = checkNotNull(live)
            await("recreated Home was not ready at $target") {
                !next.isDestroyed && next.hasWindowFocus() && next.window.decorView.width == target.width &&
                    next.resources.configuration.densityDpi == target.dpi
            }
            try {
                await("recreated Home did not refocus app $tag") { next.currentFocus?.tag == tag }
            } catch (e: IllegalStateException) {
                val f = onMain { next.currentFocus }
                error("recreated Home did not refocus app $tag: focus is ${f?.javaClass?.simpleName} tag=${f?.tag} index=${onMain { next.homeApps.host?.indexOfChild(f) }}")
            }
            if (onMain { next.homeApps.host is TurnRow }) return checkPage(next, apps - 1)
            val r = settled(next, "restored tile")
            runner.runOnMainSync {
                val scroll = checkNotNull(next.layout.appScroll) { "no app scroller after restore" }
                val max = scrollRange(scroll)
                val pos = scroll.scrollX + scroll.scrollY
                if (pos !in 1..max) fail("restore scroll: expected restored scroll in 1..$max, actual $pos")
                checkFocused(next, "restored tile", r, scroll)
            }
        } catch (e: Throwable) {
            fail("aborted: ${e.message}")
        } finally {
            if (failures.size > before) screencap()
            live?.let { l ->
                runner.runOnMainSync { if (!l.isDestroyed) l.finish() }
                runner.waitForIdleSync()
            }
        }
    }

    // --- Waits ---------------------------------------------------------------------------------------------------

    private fun <T> onMain(block: () -> T): T {
        val ref = AtomicReference<T>()
        runner.runOnMainSync { ref.set(block()) }
        return ref.get()
    }

    private fun await(message: String, condition: () -> Boolean) {
        awaitValue(message) { if (onMain(condition)) true else null }
    }

    private fun <T : Any> awaitValue(message: String, read: () -> T?): T {
        val until = SystemClock.uptimeMillis() + 10_000
        while (true) {
            read()?.let { return it }
            check(SystemClock.uptimeMillis() < until) { message }
            SystemClock.sleep(50)
        }
    }
}
