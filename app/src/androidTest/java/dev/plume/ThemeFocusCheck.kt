package dev.plume

import android.app.Instrumentation
import android.content.Context
import android.content.Intent
import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Rect
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.ColorDrawable
import android.os.SystemClock
import android.util.Log
import android.util.TypedValue
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.ViewTreeObserver
import android.widget.ImageView
import android.widget.TextView
import dev.plume.home.App
import dev.plume.home.Cards
import dev.plume.home.HomeBuilder
import dev.plume.home.Prog
import dev.plume.theme.ThemeFile
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.abs

/**
 * The refinements of the theme format on the debug sample Harbor (a sidebar that expands with focus, two pages that slide,
 * large layered show cards with a two-size title and the app's own icon) and on two small themes of the check's own:
 * a state that follows focus keeps its value while Settings or a hold menu is open; two nodes that hide each other on
 * focus do not loop; rebuilding the app row does not flip it; rapid keys during a page slide end where slow ones end; a
 * title is large on one line and small on two, takes no layout pass while idle and stays in its card at font scale 1.3;
 * openPower opens something from a control in a theme without a top bar; the app's own icon keeps its colours with the
 * greyscale icon style on; an idle Home draws no frame; five recreations leave one Activity; at 960 x 540 dp and at
 * 1280 x 720 dp every control is reachable, the focused view is on screen and a title never lies on the apps. Needs an
 * emulator, no TV, an English device. `-e class dev.plume.ThemeFocusCheck`; `-e only <part of a test name>` runs some
 * tests; `-e only memory -e pack <id>` prints the picture memory of a theme with six wide shows (tag ThemeFocusCheck).
 */
class ThemeFocusCheck(private val runner: Instrumentation, private val only: String? = null, private val pack: String? = null) {
    private val parts = ThemePartsCheck(runner)
    private val context = runner.targetContext
    private val prefs = context.getSharedPreferences("home", Context.MODE_PRIVATE)
    private val density = context.resources.displayMetrics.density
    private val home get() = parts.home
    private val dir = File(context.cacheDir, "harbor-fixture").apply { mkdirs() }

    /** The names of the shows put on Home, for [items]. */
    private var names = emptyList<String>()

    fun run(test: (String, () -> Unit) -> Unit) = parts.session {
        val scale = parts.shell("settings get global animator_duration_scale").trim()
        try {
            parts.shell("settings put global animator_duration_scale 1")
            parts.await("The system's animations did not turn on") { android.animation.ValueAnimator.areAnimatorsEnabled() }
            fun t(name: String, body: () -> Unit) { if (only.isNullOrBlank() || name.contains(only)) test(name, body) }
            if (only == "shots") {
                t("shots") { shots() }
                return@session
            }
            if (only == "memory") {
                t("memory") { memory() }
                return@session
            }
            t("harbor/states follow focus") { follow() }
            t("harbor/states keep their value under Settings and a hold menu") { keeps() }
            t("flip/two nodes that hide each other do not loop") { noLoop() }
            t("harbor/rebuilding the apps does not flip a state") { rebuild() }
            t("harbor/rapid keys during a page slide end where slow keys end") { rapidKeys() }
            t("harbor/title is large on one line and small on two") { title() }
            t("harbor/font scale 1.3 keeps the title in its card") { bigFont() }
            t("harbor/openPower opens something with no top bar") { power() }
            t("harbor/own icon keeps its colours in mono style") { ownIcon() }
            t("harbor/idle Home draws no frame") { open(6); idle("harbor") }
            t("harbor/recreate five times leaves one Activity") { recreateFiveTimes() }
            t("harbor/960 x 540 dp: reach, on screen, no overlap") { usable("960x540") }
            t("harbor/1280 x 720 dp: reach, on screen, no overlap") { at1280 { usable("1280x720") } }
        } finally {
            var failure: Throwable? = null
            fun step(body: () -> Unit) { try { body() } catch (e: Throwable) { if (failure == null) failure = e } }
            step { parts.close() }
            step { parts.shell(if (scale == "null" || scale.isEmpty()) "settings delete global animator_duration_scale" else "settings put global animator_duration_scale $scale") }
            step { dir.deleteRecursively() }
            failure?.let { throw it }
        }
    }

    // --- Fixture ----------------------------------------------------------------------------------------------

    private fun picture(k: Int, width: Int): File = File(dir, "p$k-$width.png").also { f ->
        if (f.isFile) return@also
        val bmp = Bitmap.createBitmap(width, width * 9 / 16, Bitmap.Config.ARGB_8888).apply {
            eraseColor(Color.rgb(60 + 30 * (k % 6), 200 - 25 * (k % 6), 90 + 20 * (k % 3)))
        }
        try {
            f.outputStream().use { check(bmp.compress(Bitmap.CompressFormat.PNG, 100, it)) { "Could not write a show picture" } }
        } finally {
            bmp.recycle()
        }
    }

    private fun open(n: Int, pack: String = "harbor", titles: List<String> = List(n) { "Harbor $it" }, width: Int = 640, pkg: (Int) -> String = { "dev.plume.test.card$it" }) {
        parts.close()
        parts.open(pack, "light")
        seed(titles, width, pkg)
    }

    /** Shows put in the way EmulatorUiCheck does it; the refresh Home starts with must land first or it would replace them. */
    private fun seed(titles: List<String>, width: Int, pkg: (Int) -> String) {
        names = titles
        parts.await("The first cards refresh did not settle") { home.homeCards.watchKey != null }
        val drained = CountDownLatch(1)
        home.io.execute { drained.countDown() }
        check(drained.await(5, TimeUnit.SECONDS)) { "The cards refresh did not drain before the shows were put in" }
        runner.runOnMainSync {
            home.homeCards.showWatchNext(Cards(emptyList(), null, List(titles.size) {
                Prog(titles[it], "Episode $it", 20 + 10 * it, "file://${picture(it, width).absolutePath}", null, pkg(it))
            }))
        }
        parts.await("The shows did not appear") { rItems().count { it.isShown } >= minOf(titles.size, 3) }
        SystemClock.sleep(1000) // the first look is at rest, whatever motion the shows came in with
    }

    // --- What is on screen ------------------------------------------------------------------------------------

    private fun <T> main(body: () -> T): T = parts.main(body)

    // Raw readers (r...) run on the main thread only; the others hop there.
    private fun rItems(): List<View> = parts.collect(home.window.decorView) { v -> names.any { it == v.contentDescription?.toString() } }
    private fun rShow(k: Int) = rItems().first { it.contentDescription?.toString() == names[k] }
    private fun rSide(id: String) = parts.card(id)
    private fun rState(name: String): String? = home.parts?.state(name)
    private fun rBoth() = "${rState("area")}/${rState("zone")}"
    private fun rApp(k: Int) = home.homeApps.host!!.getChildAt(k)
    private fun rTools(): List<View> = parts.collect(home.parts!!.lists.first { it.key == "tools" }.view) { it.isFocusable && it.isShown }
    private fun rSidebar() = (rSide("timerSide").parent as View).parent as View
    private fun rToolsPage() = home.parts!!.lists.first { it.key == "tools" }.view.parent as View
    private fun rNow() = (rToolsPage().parent as ViewGroup).getChildAt(0)
    private fun rTitle(k: Int) = parts.collect(rShow(k)) { it is TextView && it.text.toString() == names[k] }.first() as TextView

    private fun show(k: Int) = main { rShow(k) }
    private fun side(id: String) = main { rSide(id) }
    private fun app(k: Int) = main { rApp(k) }
    private fun tools(): List<View> = main { rTools() }
    private fun state(name: String): String? = main { rState(name) }
    private fun both() = main { rBoth() }

    private fun key(code: Int) = parts.key(code)

    private fun settle(ms: Long = 800) = SystemClock.sleep(ms)

    private fun expect(area: String, zone: String, what: String) =
        parts.await("$what: area and zone are ${state("area")} and ${state("zone")}, not $area and $zone") { home.parts!!.state("area") == area && home.parts!!.state("zone") == zone }

    private fun focusName() = main { home.currentFocus?.let { parts.name(it) } }

    /** What [read] shows on each frame and at each focus change while [during] runs. */
    private fun <T> traced(read: () -> T, during: () -> Unit): List<T> {
        val seen = ArrayList<T>()
        val decor = main { home.window.decorView }
        val draw = ViewTreeObserver.OnPreDrawListener { runCatching { read() }.getOrNull()?.let { seen += it }; true }
        val focus = ViewTreeObserver.OnGlobalFocusChangeListener { _, _ -> runCatching { read() }.getOrNull()?.let { seen += it } }
        main { decor.viewTreeObserver.addOnPreDrawListener(draw); decor.viewTreeObserver.addOnGlobalFocusChangeListener(focus) }
        try {
            during()
        } finally {
            main { decor.viewTreeObserver.removeOnPreDrawListener(draw); decor.viewTreeObserver.removeOnGlobalFocusChangeListener(focus) }
        }
        return seen.toList()
    }

    private fun changes(seen: List<String>) = seen.zipWithNext().count { (a, b) -> a != b }

    private fun drawsIn(ms: Long): Int {
        val n = AtomicInteger()
        val decor = main { home.window.decorView }
        val listener = ViewTreeObserver.OnPreDrawListener { n.incrementAndGet(); true }
        main { decor.viewTreeObserver.addOnPreDrawListener(listener) }
        try {
            SystemClock.sleep(ms)
        } finally {
            main { decor.viewTreeObserver.removeOnPreDrawListener(listener) }
        }
        return n.get()
    }

    /** Nothing moves, so nothing draws. The clock may tick once in a window: three tries. */
    private fun idle(what: String) {
        var draws = -1
        repeat(3) {
            SystemClock.sleep(800)
            draws = drawsIn(1500)
            if (draws == 0) return
        }
        error("$what draws $draws frames in 1.5 s with nothing moving")
    }

    // --- States that follow focus -----------------------------------------------------------------------------

    private fun follow() {
        open(6)
        check(both() == "content/cards") { "Harbor starts at ${both()}, not content/cards" }
        parts.focus(side("timerSide"))
        expect("sidebar", "cards", "focus on a sidebar control")
        settle()
        check(main { abs(rSidebar().translationX) } < 1f) { "the sidebar is not open at the end: x ${main { rSidebar().translationX }}" }
        parts.focus(app(0))
        expect("content", "apps", "focus on an app")
        settle()
        check(main { rSidebar().translationX } <= -140 * density) { "the sidebar did not close: x ${main { rSidebar().translationX / density }} dp" }
        parts.focus(show(0))
        expect("content", "cards", "focus on a show")
        parts.focus(tools().first())
        expect("content", "tools", "focus on a tool")
        settle()
        check(main { abs(rToolsPage().translationX) < 1f && rToolsPage().alpha >= 0.98f }) { "the tools page is not in at the end" }
        check(main { rNow().translationX <= -960 * density + 1 }) { "the shows page did not slide out: ${main { rNow().translationX / density }} dp" }
        // The sidebar takes area only: the page stays where it was.
        parts.focus(side("powerSide"))
        expect("sidebar", "tools", "focus on the sidebar after the tools")
        settle()
        check(main { rToolsPage().translationX.let { abs(it) < 1f } }) { "the tools page left when focus went to the sidebar" }
        parts.focus(show(1))
        expect("content", "cards", "focus back on a show")
        settle()
        check(main { rToolsPage().translationX >= 960 * density - 1 && abs(rNow().translationX) < 1f }) { "the pages did not slide back" }
    }

    private fun keeps() {
        open(6)
        // A hold menu on a sidebar control, on an app and on a show: the state is the same while it is open and after Back.
        for ((what, view) in listOf("a sidebar control" to side("timerSide"), "an app" to app(0), "a show" to show(0))) {
            parts.focus(view)
            settle(500)
            val before = both()
            parts.hold()
            parts.await("No hold menu on $what") { home.activeMenu?.contentView?.hasWindowFocus() == true }
            settle(500)
            check(both() == before) { "the hold menu on $what changed $before to ${both()}" }
            key(KeyEvent.KEYCODE_BACK)
            parts.await("Back did not close the hold menu on $what") { home.activeMenu == null && home.hasWindowFocus() }
            settle(500)
            check(both() == before) { "Back from the hold menu on $what changed $before to ${both()}" }
        }
        // Plume settings, opened from a control and from an app.
        for ((what, view) in listOf("a sidebar control" to side("plumeSide"), "an app" to app(1))) {
            parts.focus(view)
            settle(500)
            val before = both()
            if (what == "an app") {
                parts.hold()
                parts.await("No hold menu") { home.activeMenu?.contentView?.hasWindowFocus() == true }
                main {
                    var v: View? = parts.findText(home.activeMenu!!.contentView, context.getString(R.string.plume_settings))
                    while (v != null && !v.isClickable) v = v.parent as? View
                    checkNotNull(v) { "the hold menu has no clickable Plume settings" }.performClick()
                }
            } else key(KeyEvent.KEYCODE_DPAD_CENTER)
            parts.await("Settings did not open from $what") { home.settingsScrim.isShown }
            settle(600)
            check(both() == before) { "Settings changed $before to ${both()}" }
            repeat(4) { if (main { home.settingsScrim.isShown }) key(KeyEvent.KEYCODE_BACK) }
            parts.await("Back did not close the settings") { !home.settingsScrim.isShown && home.hasWindowFocus() }
            settle(600)
            check(both() == before) { "closing Settings changed $before to ${both()}" }
        }
    }

    /** A theme whose two controls each hide themselves when the state names them: the state follows focus, so a hidden focused node would loop. */
    private fun noLoop() {
        val json = """{"schema":1,"id":"flip","name":"Flip","states":{"which":{"values":["a","b"],"focus":true}},
            "layout":{"type":"row","gap":16,"children":[
            {"type":"stack","id":"a","width":200,"height":80,"action":"openAllApps","label":"A","when":[{"if":{"which":"a"},"set":{"visible":false}}],
              "children":[{"type":"text","text":"A","size":20}]},
            {"type":"stack","id":"b","width":200,"height":80,"action":"openTimer","label":"B","when":[{"if":{"which":"b"},"set":{"visible":false}}],
              "children":[{"type":"text","text":"B","size":20}]}]}}"""
        open(3)
        withTheme("flip", json) { p ->
            val a = main { p.controls.first { it.contentDescription == "A" } }
            val b = main { p.controls.first { it.contentDescription == "B" } }
            parts.await("A control did not show") { a.isShown || b.isShown }
            val seen = traced({ p.state("which") ?: "-" }) {
                parts.focus(main { listOf(a, b).first { it.isShown } })
                repeat(3) {
                    for (code in listOf(KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_DPAD_LEFT)) runner.sendKeyDownUpSync(code)
                }
                runner.waitForIdleSync()
                SystemClock.sleep(1200)
            }
            check(changes(seen) <= 8) { "the state changed ${changes(seen)} times for six keys: $seen" }
            val focused = main { home.currentFocus }
            check(focused != null && main { focused.isShown }) { "focus is on a hidden or missing view after the keys" }
            val later = traced({ p.state("which") ?: "-" }) { SystemClock.sleep(800) }
            check(changes(later) == 0) { "the state still changes after the last key: $later" }
            check(drawsIn(500) <= 1) { "frames are still drawn after the last key" }
        }
    }

    /** Runs [body] with a theme of the check's own built into Home's content, as hiddenItems does. */
    private fun withTheme(id: String, json: String, body: (dev.plume.home.Parts) -> Unit) {
        val pack = ThemeFile.parse(json.toByteArray(), id, main { home.themeVocab() })
        val content = main { home.findViewById<ViewGroup>(android.R.id.content) }
        val realParts = main { home.parts }
        val parts2 = main { dev.plume.home.Parts(home, pack) }
        var built: View? = null
        try {
            main {
                parts.setParts(parts2)
                built = HomeBuilder.buildHome(home, pack, parts2).also {
                    it.id = View.NO_ID // Home's own tree has this id
                    content.addView(it, ViewGroup.LayoutParams(1200, 500))
                }
                parts2.start()
            }
            body(parts2)
        } finally {
            main {
                parts.setParts(realParts)
                parts2.stop()
                built?.let { content.removeView(it) }
            }
            main { home.homeApps.first()?.requestFocus() }
        }
    }

    /** The app row is built again with focus on an app, on a sidebar control and on a show: not one change of state. */
    private fun rebuild() {
        open(6)
        for ((what, view) in listOf("an app" to app(2), "a sidebar control" to side("networkSide"), "a show" to show(0))) {
            parts.focus(view)
            settle(600)
            val before = both()
            val seen = traced({ rBoth() }) {
                repeat(3) {
                    runner.runOnMainSync {
                        val apps = List(12) { App("dev.plume.test.parts$it", "Parts fixture $it", Intent(), ColorDrawable(Color.WHITE)) }
                        home.apps = apps
                        home.homeApps.renderApps()
                    }
                    SystemClock.sleep(400)
                }
            }
            check(seen.isNotEmpty()) { "nothing was observed while the apps were built again" }
            check(changes(seen) == 0 && seen.all { it == before }) { "building the apps again with focus on $what changed $before: ${seen.distinct()}" }
        }
    }

    // --- Pages ------------------------------------------------------------------------------------------------

    private data class End(val focus: String?, val state: String, val toolsX: Float, val nowX: Float)

    /** From the last app, the keys [codes], [pause] ms apart (0: as fast as the injector sends them), and where it all ends. */
    private fun ends(codes: List<Int>, pause: Long): End {
        open(6)
        parts.focus(app(11))
        expect("content", "apps", "last app")
        settle()
        for (c in codes) {
            runner.sendKeyDownUpSync(c)
            if (pause > 0) { runner.waitForIdleSync(); SystemClock.sleep(pause) }
        }
        runner.waitForIdleSync()
        settle(1500)
        return End(focusName(), both(), main { rToolsPage().translationX / density }, main { rNow().translationX / density })
    }

    private fun rapidKeys() {
        val codes = listOf(KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT,
            KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_RIGHT)
        val slow = ends(codes, 900)
        check(slow.state.endsWith("/tools") || slow.state.endsWith("/apps") || slow.state.endsWith("/cards")) { "unexpected end of the slow keys: $slow" }
        val fast = ends(codes, 0)
        check(fast == slow) { "rapid keys ended at $fast, the slow keys at $slow" }
        val short = listOf(KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_LEFT)
        check(ends(short, 0) == ends(short, 900)) { "rapid and slow keys end apart on the short run" }
    }

    // --- The title --------------------------------------------------------------------------------------------

    private fun sp(v: Float) = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, v, context.resources.displayMetrics)

    private fun titleView(k: Int): TextView = main { rTitle(k) }

    private val shortName = "Quiet Dawn"
    private val longName = "The Long Voyage Home of the Harbor Master and His Crew"

    private fun title() {
        open(2, titles = listOf(shortName, longName))
        for (k in 0..1) {
            parts.focus(show(k))
            settle()
        }
        parts.focus(show(0))
        settle()
        val one = titleView(0)
        main {
            check(one.lineCount == 1 && abs(one.textSize - sp(28f)) <= 1f) { "a short title has ${one.lineCount} lines at ${one.textSize / density} dp, not 1 line at 28" }
        }
        parts.focus(show(1))
        settle()
        val two = titleView(1)
        main {
            check(two.lineCount == 2 && abs(two.textSize - sp(20f)) <= 1f) { "a long title has ${two.lineCount} lines at ${two.textSize / density} dp, not 2 lines at 20" }
        }
        var passes = -1
        repeat(3) { if (passes != 0) passes = parts.layoutPasses { SystemClock.sleep(1500) } }
        check(passes == 0) { "$passes layout passes in 1.5 s while Home is idle" }
    }

    /** The box of [v] inside [root] by layout alone, as the item lays it out. Main thread. */
    private fun within(v: View, root: View): Rect {
        var x = 0
        var y = 0
        var p: View = v
        while (p !== root) {
            x += p.left
            y += p.top
            p = p.parent as View
        }
        return Rect(x, y, x + v.width, y + v.height)
    }

    private fun bigFont() {
        parts.close()
        parts.shell("settings put system font_scale 1.3")
        parts.await("The font scale did not apply") { Resources.getSystem().configuration.fontScale >= 1.29f }
        try {
            open(2, titles = listOf(shortName, longName))
            for (k in 0..1) {
                parts.focus(show(k))
                settle()
                main {
                    val card = rShow(k)
                    val title = rTitle(k)
                    val box = within(title, card)
                    check(box.left >= 0 && box.top >= 0 && box.right <= card.width && box.bottom <= card.height) { "the title of show $k is $box, outside its card ${card.width}x${card.height}" }
                    val layout = checkNotNull(title.layout) { "the title of show $k has no layout" }
                    check(layout.lineCount <= 2 && (0 until layout.lineCount).all { layout.getEllipsisCount(it) == 0 }) { "the title of show $k is cut: ${layout.lineCount} lines" }
                    check(title.height >= layout.height) { "the title of show $k is ${title.height} px high for text ${layout.height} px high" }
                }
            }
        } finally {
            parts.close()
            parts.shell("settings put system font_scale 1.0")
            parts.await("The font scale did not come back") { Resources.getSystem().configuration.fontScale <= 1.01f }
        }
    }

    // --- Power, icons -----------------------------------------------------------------------------------------
    /**
     * Harbor has no top bar. With the Home button service off, OK on its power control opens a hold menu with "Turn on the
     * Home button" on that control, and nothing else; Back closes it and focus is on the control again.
     */
    private fun power() {
        open(3)
        check(dev.plume.HomeOverride.running == null) { "the Home button service is on; the offer cannot be checked" }
        val control = side("powerSide")
        parts.focus(control)
        key(KeyEvent.KEYCODE_DPAD_CENTER)
        val offer = context.getString(R.string.power_needs_home)
        parts.await("OK on the power control opened no menu with \"$offer\"") { home.activeMenu?.contentView?.let { parts.findText(it, offer) } != null }
        val menu = main { home.activeMenu!! }
        val box = Rect()
        val at = Rect()
        main {
            menu.contentView.getGlobalVisibleRect(box)
            control.getGlobalVisibleRect(at)
            check(parts.texts(menu.contentView).size == 1) { "the menu has more than the offer: ${parts.texts(menu.contentView)}" }
        }
        check(abs(box.centerX() - at.centerX()) <= 400 * density) { "the menu $box is not near the pressed control $at" }
        key(KeyEvent.KEYCODE_BACK)
        parts.await("Back did not close the offer and return to the power control") { home.activeMenu == null && home.hasWindowFocus() && control.isFocused }
    }



    private fun render(v: ImageView): Bitmap = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888).also { v.draw(Canvas(it)) }

    /** The card's own icon is red; the greyscale icon style turns the apps grey and must leave this one alone. */
    private fun ownIcon() {
        val saved = prefs.getString("icon_style", null)
        try {
            prefs.edit().putString("icon_style", "mono").commit()
            parts.close()
            parts.open("harbor", "light")
            runner.runOnMainSync {
                home.apps = List(12) { App("dev.plume.test.parts$it", "Parts fixture $it", Intent(), ColorDrawable(Color.RED)) }
                home.homeApps.renderApps()
            }
            parts.await("The apps did not render in mono") { home.homeApps.iconStyle() == "mono" && (home.homeApps.host?.childCount ?: 0) == 12 }
            seed(List(3) { "Harbor $it" }, 640) { "dev.plume.test.parts$it" }
            parts.focus(show(0))
            settle()
            val icon = main { parts.collect(rShow(0)) { it is ImageView && it.width == (36 * density).toInt() && it.drawable != null }.firstOrNull() as? ImageView }
            checkNotNull(icon) { "the card has no 36 dp icon" }
            main {
                check(icon.colorFilter == null && icon.imageTintList == null) { "the own icon has a colour filter in mono style" }
                val c = render(icon).getPixel(icon.width / 2, icon.height / 2)
                check(Color.red(c) > 200 && Color.green(c) < 60 && Color.blue(c) < 60) { "the own icon is #${Integer.toHexString(c)}, not red" }
            }
        } finally {
            prefs.edit().apply { if (saved == null) remove("icon_style") else putString("icon_style", saved) }.commit()
        }
    }

    // --- Recreate, sizes --------------------------------------------------------------------------------------

    private fun activities(): Int {
        var n = -1
        repeat(4) {
            System.gc()
            SystemClock.sleep(400)
            n = Regex("""Activities:\s*(\d+)""").find(parts.shell("dumpsys meminfo ${context.packageName}"))?.groupValues?.get(1)?.toInt() ?: -1
            if (n == 1) return n
        }
        return n
    }

    private fun recreateFiveTimes() {
        open(4)
        repeat(5) { parts.recreated { home.recreate() } }
        val n = activities()
        check(n == 1) { "$n Activities after five recreations, not 1" }
        seed(List(4) { "Harbor $it" }, 640) { "dev.plume.test.card$it" }
        idle("harbor after five recreations")
    }

    /** The screen is 1920 x 1080 px; density 240 makes it 1280 x 720 dp. Always put back with `wm density reset`. */
    private fun at1280(body: () -> Unit) {
        parts.close()
        try {
            parts.shell("wm density 240")
            parts.await("The display did not change") { Resources.getSystem().displayMetrics.densityDpi == 240 }
            body()
        } finally {
            parts.close()
            parts.shell("wm density reset")
            parts.await("The display did not come back") { Resources.getSystem().displayMetrics.densityDpi != 240 }
        }
    }

    private fun onScreen(v: View): Boolean {
        val at = IntArray(2)
        v.getLocationInWindow(at)
        val decor = home.window.decorView
        return at[0] >= -2 && at[1] >= -2 && at[0] + v.width <= decor.width + 2 && at[1] + v.height <= decor.height + 2
    }

    /** Every control of Harbor is reached by keys, none is a dead end, each is on screen with focus, and the title keeps off the apps. */
    private fun usable(size: String) {
        open(6)
        val dp = main { home.window.decorView.width / context.resources.displayMetrics.density }
        check(abs(dp - size.substringBefore('x').toInt()) <= 2f) { "the screen is $dp dp wide, not $size" }
        val first = checkNotNull(main { home.currentFocus }) { "Harbor has no first focus" }
        val dist = HashMap<View, Int>().apply { put(first, 0) }
        val queue = ArrayDeque(listOf(first))
        val dead = ArrayList<String>()
        val off = ArrayList<String>()
        while (queue.isNotEmpty()) {
            val v = queue.removeFirst()
            parts.focus(v)
            settle(450)
            if (!main { v.isFocused && onScreen(v) }) off += "${parts.name(v)} at ${main { IntArray(2).also { v.getLocationInWindow(it) }.toList() }} focused=${main { v.isFocused }} sidebarX=${main { rSidebar().translationX }} state=${both()}"
            var moved = false
            for (code in listOf(KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN)) {
                parts.focus(v)
                settle(450)
                key(code)
                settle(150)
                val next = main { home.currentFocus } ?: continue
                if (next === v) continue
                moved = true
                if (next !in dist) { dist[next] = dist.getValue(v) + 1; queue += next }
            }
            if (!moved) dead += parts.name(v)
        }
        check(dead.isEmpty()) { "$size: no key leaves $dead" }
        check(off.isEmpty()) { "$size: focused views not on screen: $off" }
        val must = listOf("allAppsSide", "timerSide", "networkSide", "plumeSide", "powerSide").map { side(it) } + tools() + app(0) + show(0)
        val missing = must.filter { it !in dist }
        check(missing.isEmpty()) { "$size: not reached by keys: ${missing.map { parts.name(it) }} (reached ${dist.size})" }
        parts.focus(show(0))
        settle()
        val box = Rect()
        val title = titleView(0)
        main { title.getGlobalVisibleRect(box) }
        val appsBox = Rect()
        val row = main { home.homeApps.host!! }
        main { row.getGlobalVisibleRect(appsBox) }
        check(!Rect.intersects(box, appsBox)) { "$size: the title $box lies on the apps $appsBox" }
    }

    // --- Screenshots (for looking at, not a check) ------------------------------------------------------------

    /** `-e only shots`: Harbor in light and dark, at the current density, to cacheDir/shots; the caller pulls them. */
    private fun shots() {
        val out = File(context.cacheDir, "shots").apply { deleteRecursively(); mkdirs() }
        val tag = "${(context.resources.displayMetrics.widthPixels / density).toInt()}"
        for (mode in listOf("light", "dark")) {
            parts.close()
            parts.open("harbor", mode)
            seed(listOf(shortName, longName, "Harbor 2", "Harbor 3", "Harbor 4", "Harbor 5"), 640) { "dev.plume.test.card$it" }
            fun snap(name: String) {
                SystemClock.sleep(1000)
                val bmp = checkNotNull(runner.uiAutomation.takeScreenshot()) { "no screenshot" }
                File(out, "harbor-$tag-$mode-$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
            }
            parts.focus(show(0)); snap("1-cards-short")
            parts.focus(show(1)); snap("2-cards-long")
            parts.focus(side("timerSide")); snap("3-sidebar-open")
            parts.focus(app(0)); snap("4-apps")
            parts.focus(tools().first()); snap("5-tools-page")
        }
    }

    // --- Picture memory ---------------------------------------------------------------------------------------

    /** Six wide shows of 1920 x 1080 pictures on the theme [pack]; PSS, Graphics, Native Heap and the cached pictures go to the log. */
    private fun memory() {
        val id = pack ?: "harbor"
        open(6, id, width = 1920)
        parts.focus(show(0))
        repeat(6) { key(KeyEvent.KEYCODE_DPAD_RIGHT); settle(700) }
        settle(2500)
        repeat(2) { System.gc(); SystemClock.sleep(500) }
        val info = parts.shell("dumpsys meminfo ${context.packageName}")
        fun number(label: String) = Regex("""$label:?\s+(\d+)""").find(info)?.groupValues?.get(1)
        val cached = main { home.parts?.cachedPictureBytes }
        val drawn = main {
            val seen = HashSet<Bitmap>()
            parts.collect(home.window.decorView) { it is ImageView }.forEach { v -> ((v as ImageView).drawable as? BitmapDrawable)?.bitmap?.let { seen += it } }
            seen.sumOf { it.allocationByteCount.toLong() }
        }
        Log.i("ThemeFocusCheck", "MEMORY pack=$id pssTotalKb=${number("TOTAL PSS") ?: number("TOTAL")} graphicsKb=${number("Graphics")} nativeHeapKb=${number("Native Heap")} " +
            "cachedPictureBytes=$cached drawnBitmapBytes=$drawn")
        Log.i("ThemeFocusCheck", "MEMINFO\n$info")
    }
}
