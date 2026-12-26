package dev.plume

import android.app.Instrumentation
import android.content.Context
import android.content.Intent
import android.content.res.Resources
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.ViewTreeObserver
import android.widget.TextView
import dev.plume.cue.CueTimers
import dev.plume.home.App
import dev.plume.theme.themeSettingKey
import java.util.concurrent.atomic.AtomicInteger

/**
 * The two sample themes (board, desk: debug builds only) on a real Home, light and dark: they build, the D-pad reaches
 * every control within six presses with no dead end, and holding OK opens a menu with Plume settings. Once per theme:
 * a setting changes the layout, survives a recreate, leaves the other theme alone and resets; a plain state updates
 * text; ticks change text without a layout pass; zero, one and 25 apps; edit mode moves a custom app item; font scale
 * 1.3 and a right-to-left layout keep every control on screen; controls are labelled for TalkBack. The four shipped
 * themes have no parts. Needs an emulator, no TV. -e class dev.plume.ThemePartsCheck.
 */
class ThemePartsCheck(private val runner: Instrumentation) {
    private val context = runner.targetContext
    private val prefs = context.getSharedPreferences("home", Context.MODE_PRIVATE)
    private val appCache = MainActivity::class.java.getDeclaredField("APPS").apply { isAccessible = true }
    private lateinit var home: MainActivity

    private val packs = listOf("board", "desk")

    /** One setting: its theme, state and second value, and a number that must differ once it is set. */
    private class Setting(val pack: String, val state: String, val value: String, val probe: ThemePartsCheck.() -> Float, val differs: (Float, Float) -> Boolean)

    private val settings = listOf(
        // Board: tiles get narrower, the controls move to the end side, the names go and the banners are asked for.
        Setting("board", "tile", "compact", { appTile()?.width?.toFloat() ?: -1f }) { a, b -> b < a },
        Setting("board", "side", "end", { controlsLeftOfApps() }) { a, b -> a == 1f && b == 0f },
        Setting("board", "names", "off", { appTile()?.height?.toFloat() ?: -1f }) { a, b -> b < a },
        Setting("board", "art", "banners", { 0f }) { a, b -> a == b },
        // Desk: a smaller clock, and the clock text at the centre instead of the start.
        Setting("desk", "size", "medium", { clockText()?.textSize ?: -1f }) { a, b -> b < a },
        Setting("desk", "place", "center", { clockLeft() }) { a, b -> b > a },
    )

    fun run(test: (String, () -> Unit) -> Unit) {
        val saved = HashMap(prefs.all)
        val savedCache = appCache.get(null)
        val savedScale = shell("settings get system font_scale").trim()
        try {
            runner.runOnMainSync { appCache.set(null, fixture(12)) }
            for (mode in listOf("light", "dark")) for (pack in packs) {
                open(pack, mode)
                test("$pack/$mode builds") { builds(pack) }
                test("$pack/$mode walk") { walk(pack) }
                test("$pack/$mode holdMenu") { holdMenus() }
                if (mode == "light") {
                    for (s in settings.filter { it.pack == pack }) test("$pack/${s.state} setting") { setting(s) }
                    if (pack == "desk") {
                        test("desk/plain state updates text") { plainState() }
                        test("desk/ticks make no layout pass") { ticks() }
                        test("desk/inputs open, return and go") { inputs() }
                    } else {
                        test("board/zero one and 25 apps") { appCounts() }
                        test("board/edit mode moves an item") { editMode() }
                    }
                    test("$pack/labels") { labels() }
                    test("$pack/font scale 1.3") { fontScale(pack) }
                    test("$pack/right to left") { rightToLeft(pack) }
                }
                finish()
            }
            test("shipped themes have no parts") {
                for (pack in listOf("classic", "rail", "reel", "wall")) {
                    open(pack, "light")
                    check(main { home.parts } == null) { "$pack has parts" }
                    // The glass layer lights an activated view as focused; only a theme's own shapes may be one.
                    check(main { collect(home.window.decorView) { it.isActivated } }.isEmpty()) { "$pack has an activated view" }
                    finish()
                }
            }
        } finally {
            CueTimers.cancelTimer(context)
            if (::home.isInitialized) finish()
            shell(if (savedScale == "null" || savedScale.isEmpty()) "settings delete system font_scale" else "settings put system font_scale $savedScale")
            runner.runOnMainSync { appCache.set(null, savedCache) }
            prefs.edit().clear().apply {
                saved.forEach { (k, v) ->
                    @Suppress("UNCHECKED_CAST")
                    when (v) {
                        is Boolean -> putBoolean(k, v)
                        is Int -> putInt(k, v)
                        is Long -> putLong(k, v)
                        is Float -> putFloat(k, v)
                        is String -> putString(k, v)
                        is Set<*> -> putStringSet(k, v as Set<String>)
                    }
                }
            }.commit()
        }
    }

    // --- Start and stop ---------------------------------------------------------------------------------------

    private fun fixture(n: Int) = List(n) { App("dev.plume.test.parts$it", "Parts fixture $it", Intent(), ColorDrawable(Color.WHITE)) }

    /** A fresh Home on [pack]; settings of the sample themes are cleared first, so each run starts from the start values. */
    private fun open(pack: String, mode: String) {
        val notes = context.packageManager.getPackageInfo(context.packageName, 0).versionName
        prefs.edit().apply {
            prefs.all.keys.filter { it.startsWith("theme_set.") }.forEach { remove(it) }
            putBoolean("setup_shown", true).putString("seen_notes", notes).putBoolean("isl_access_asked", true).putBoolean("isl_tip", true)
            remove("lock_pin").remove("theme_fails").putString("theme_pack", pack).putString("theme", mode).putString("sort", "manual")
            putString("order", fixture(12).joinToString(",") { it.pkg })
        }.commit()
        home = runner.startActivitySync(Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) as MainActivity
        awaitHome()
    }

    private fun awaitHome() {
        await("Home has no focus") { home.hasWindowFocus() && home.currentFocus != null && home.parts?.controls?.isNotEmpty() != false }
        SystemClock.sleep(300)
    }

    private fun finish() {
        runner.runOnMainSync { home.activeMenu?.dismiss(); home.finish() }
        await("Home did not close") { home.isDestroyed }
    }

    /** Runs [change] (a setting recreates Home) and returns once the new Home has focus. */
    private fun recreated(change: () -> Unit) {
        val monitor = runner.addMonitor(MainActivity::class.java.name, null, false)
        try {
            runner.runOnMainSync(change)
            home = checkNotNull(monitor.waitForActivityWithTimeout(10_000) as? MainActivity) { "Home was not created again" }
        } finally {
            runner.removeMonitor(monitor)
        }
        awaitHome()
    }

    // --- Per theme and mode -----------------------------------------------------------------------------------

    private fun builds(pack: String) {
        check(home.homePack.id == pack) { "Home shows ${home.homePack.id}, not $pack: the file was refused" }
        val parts = checkNotNull(main { home.parts }) { "$pack has no parts" }
        val controls = main { parts.controls.filter { it.isShown } }
        check(controls.isNotEmpty()) { "$pack shows no control" }
        check(main { home.currentFocus } != null) { "$pack has no first focus" }
        if (pack == "desk") check(main { parts.lists.size } == 2) { "desk has ${parts.lists.size} lists, not 2" }
    }

    /**
     * From the first focus, real keys: every shown view that takes focus is a state; Left/Right/Up/Down from each one
     * (put there directly) make a graph. Every control and every list's first item is within six presses, and no
     * focusable view is a dead end (a key that leaves it, whichever).
     */
    private fun walk(pack: String) {
        val first = checkNotNull(main { home.currentFocus }) { "$pack has no first focus" }
        val dist = HashMap<View, Int>().apply { put(first, 0) }
        val queue = ArrayDeque(listOf(first))
        val dead = ArrayList<String>()
        while (queue.isNotEmpty()) {
            val v = queue.removeFirst()
            var moved = false
            for (code in listOf(KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN)) {
                focus(v)
                key(code)
                val next = main { home.currentFocus } ?: continue
                if (next === v) continue
                moved = true
                if (next !in dist) { dist[next] = dist.getValue(v) + 1; queue += next }
            }
            if (!moved) dead += name(v)
        }
        check(dead.isEmpty()) { "$pack: no key leaves $dead" }
        val must = main { home.parts!!.controls.filter { it.isShown } + home.parts!!.lists.mapNotNull { it.first() } }
        val far = must.filter { (dist[it] ?: Int.MAX_VALUE) > 6 }
        check(far.isEmpty()) { "$pack: not reached within six presses: ${far.map { name(it) + "=" + dist[it] }} (reached ${dist.size})" }
    }

    /** Hold OK on a control, a list item and an app (as far as the theme has them): a menu with Plume settings; Back returns. */
    private fun holdMenus() {
        val targets = main {
            val parts = home.parts!!
            listOfNotNull(
                parts.controls.firstOrNull { it.isShown },
                parts.lists.firstNotNullOfOrNull { it.first()?.takeIf { v -> v.isShown } },
                home.homeApps.first()?.takeIf { it.isShown },
            )
        }
        check(targets.isNotEmpty()) { "nothing to hold OK on" }
        val title = context.getString(R.string.plume_settings)
        for (v in targets) {
            focus(v)
            hold()
            await("No hold menu on ${name(v)}") { home.activeMenu?.contentView?.hasWindowFocus() == true }
            check(main { texts(home.activeMenu!!.contentView).any { it.contains(title) } }) { "The menu on ${name(v)} has no Plume settings" }
            key(KeyEvent.KEYCODE_BACK)
            await("Back did not return to ${name(v)}") { home.activeMenu == null && home.hasWindowFocus() && v.isFocused }
        }
    }

    // --- Once per theme ---------------------------------------------------------------------------------------

    /**
     * Sets the setting, as a user does: the value is stored under the theme's own key, Home is created again with the
     * layout changed, it stays after another recreate, the other theme starts at its start values, and putting the
     * first value back gives the first layout.
     */
    private fun setting(s: Setting) {
        val key = themeSettingKey(s.pack, s.state)
        val start = main { home.parts!!.state(s.state) }
        val before = s.probe(this)
        recreated { home.parts!!.setState(s.state, s.value) }
        check(prefs.getString(key, null) == s.value) { "${s.state}: stored ${prefs.getString(key, null)}, not ${s.value}" }
        check(main { home.parts!!.state(s.state) } == s.value) { "${s.state}: Home reads ${home.parts!!.state(s.state)}" }
        val after = s.probe(this)
        check(s.differs(before, after)) { "${s.state}=${s.value} did not change the layout ($before to $after)" }
        recreated { home.recreate() }
        check(s.differs(before, s.probe(this))) { "${s.state}=${s.value} is gone after a recreate" }
        // The other theme keeps its own values.
        val other = packs.first { it != s.pack }
        check(prefs.all.keys.none { it.startsWith("theme_set.$other.") }) { "${s.state} wrote a key for $other" }
        prefs.edit().putString("theme_pack", other).commit()
        recreated { home.recreate() }
        check(main { home.parts!!.pack.states.all { st -> home.parts!!.state(st.name) == st.values.first() } }) { "$other did not start at its start values" }
        prefs.edit().putString("theme_pack", s.pack).commit()
        recreated { home.recreate() }
        check(main { home.parts!!.state(s.state) } == s.value) { "${s.state} was not kept for ${s.pack} while $other ran" }
        recreated { home.parts!!.setState(s.state, start!!) }
        check(s.probe(this) == before) { "${s.state}: back at $start the layout is ${s.probe(this)}, not $before" }
    }

    /** Desk's note: OK on it shows the next state's text, with no new Home. */
    private fun plainState() {
        val card = card("noteCard")
        val before = main { texts(card) }
        val same = home
        key(KeyEvent.KEYCODE_DPAD_CENTER, on = card)
        await("The note did not change") { texts(card) != before && home.parts!!.state("note") == "net" }
        check(home === same) { "A plain state made a new Home" }
        main { home.parts!!.setState("note", "day") }
        await("The note did not come back") { texts(card) == before }
    }

    /** A running timer's second changes text in the timer card with no layout pass; so does a refresh that changes nothing. */
    private fun ticks() {
        val card = card("timerCard")
        val clock = Regex("""\d+:\d{2}(:\d{2})?""")
        fun left() = texts(card).firstOrNull { clock.matches(it) } // on the main thread only
        try {
            CueTimers.startTimer(context, 90_000)
            await("The time left did not show") { left() != null }
            SystemClock.sleep(300)
            val first = main { left() }
            val passes = layoutPasses { await("The time left did not change") { left() != first } }
            check(passes == 0) { "A timer tick made $passes layout passes" }
            // The minute tick cannot be waited for; a refresh of the clock, weather and network is the same call.
            val refresh = layoutPasses { main { home.parts!!.changed("clock", "weather", "network") }; SystemClock.sleep(300) }
            check(refresh == 0) { "A refresh that changed nothing made $refresh layout passes" }
        } finally {
            CueTimers.cancelTimer(context)
        }
    }

    /** Three inputs show; OK opens the second and coming back puts focus on it; when all go, focus moves to a control.
     * They open Android's settings: an emulator has no player for a real HDMI port. */
    private fun inputs() {
        fun show(n: Int) = main {
            home.sources = List(n) { App("input.parts$it", "HDMI ${it + 1}", Intent(android.provider.Settings.ACTION_SETTINGS), ColorDrawable(Color.WHITE)) }
            home.parts!!.lists.forEach { it.render() }
            home.parts!!.changed("inputs")
        }
        val list = main { home.parts!!.lists.first { it.key == "inputList" } }
        show(3)
        await("The inputs did not show") { list.count == 3 && list.view.isShown && list.first()!!.width > 0 }
        val second = main { (list.first()!!.parent as ViewGroup).getChildAt(1) }
        key(KeyEvent.KEYCODE_DPAD_CENTER, on = second)
        await("OK did not open the input") { !home.hasWindowFocus() }
        SystemClock.sleep(2500) // Android TV settings crashes when it is closed while it still loads
        // Home pressed there, as onNewIntent gets it, then the screen in front closes (the emulator's Home key opens its own launcher).
        runner.runOnMainSync {
            home.homeApps.first()?.requestFocus() ?: home.parts!!.controls.first().requestFocus()
            runner.callActivityOnNewIntent(home, Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME))
        }
        shell("input keyevent BACK")
        await("Home did not come back on the input") { home.hasWindowFocus() && list.viewFor("input.parts1")?.isFocused == true }
        show(0)
        await("Focus was lost with the last input") { !list.view.isShown && home.currentFocus in home.parts!!.controls }
    }

    /** Zero, one and 25 apps: the controls stay reachable, the last app takes focus and ends on screen. */
    private fun appCounts() {
        for (n in listOf(0, 1, 25)) {
            runner.runOnMainSync { val apps = fixture(n); appCache.set(null, apps); home.apps = apps; home.homeApps.renderApps() }
            await("$n apps did not show") {
                val h = home.homeApps.host
                (h?.childCount ?: 0) == n && (n == 0 || h!!.getChildAt(0).isLaidOut)
            }
            runner.waitForIdleSync()
            val control = main { home.parts!!.controls.first { it.isShown } }
            focus(control)
            if (n > 0) {
                val last = main { home.homeApps.host!!.getChildAt(n - 1) }
                focus(last)
                check(main { insideScreen(last) }) { "$n apps: the last app is off screen" }
            }
        }
    }

    /** Hold OK on an app item, pick Move, Right moves it one place, Back ends the edit. */
    private fun editMode() {
        runner.runOnMainSync { val apps = fixture(12); appCache.set(null, apps); home.apps = apps; home.homeApps.renderApps() }
        await("12 apps did not show") { home.homeApps.host?.childCount == 12 }
        val tile = main { home.homeApps.host!!.getChildAt(2) }
        focus(tile)
        hold()
        await("No menu on the app item") { home.activeMenu != null }
        val move = context.getString(R.string.move)
        main {
            val row = findText(home.activeMenu!!.contentView, move) ?: error("The app menu has no Move")
            var v: View? = row
            while (v != null && !v.isClickable) v = v.parent as? View
            checkNotNull(v) { "The Move row cannot be pressed" }.performClick()
        }
        await("Move did not pick the item up") { home.activeMenu == null && home.homeApps.grabbed === tile }
        val at = main { home.homeApps.host!!.indexOfChild(tile) }
        key(KeyEvent.KEYCODE_DPAD_RIGHT)
        await("The item did not move one place") { home.homeApps.host!!.indexOfChild(tile) == at + 1 }
        key(KeyEvent.KEYCODE_BACK)
        await("Back did not end the edit") { !home.homeApps.editing }
    }

    /** Every control and list item has a spoken name, and no control holds another focusable view. */
    private fun labels() {
        main {
            val parts = home.parts!!
            val items = parts.lists.flatMap { list -> collect(list.view) { it.getTag(R.id.themePart) is String } }
            for (v in parts.controls.filter { it.isShown } + items) {
                check(!v.contentDescription.isNullOrBlank()) { "${name(v)} has no label for TalkBack" }
                check(collect(v) { it !== v && it.isFocusable }.isEmpty()) { "${name(v)} holds another focusable view" }
            }
        }
    }

    /** Font scale 1.3 on a fresh Home: every control stays on screen. */
    private fun fontScale(pack: String) {
        finish()
        shell("settings put system font_scale 1.3")
        await("The font scale did not apply") { Resources.getSystem().configuration.fontScale >= 1.29f }
        try {
            open(pack, "light")
            check(main { home.parts!!.controls.filter { it.isShown }.all { insideScreen(it) } }) { "$pack at 1.3: a control leaves the screen: ${offscreen()}" }
            finish()
        } finally {
            shell("settings put system font_scale 1.0")
            await("The font scale did not come back") { Resources.getSystem().configuration.fontScale <= 1.01f }
        }
    }

    /** The whole layout mirrored: the controls are still on screen and the first focus is still there. */
    private fun rightToLeft(pack: String) {
        open(pack, "light")
        runner.runOnMainSync {
            home.window.decorView.layoutDirection = View.LAYOUT_DIRECTION_RTL
            home.window.decorView.requestLayout()
        }
        runner.waitForIdleSync()
        SystemClock.sleep(300)
        check(main { home.parts!!.controls.filter { it.isShown }.all { insideScreen(it) } }) { "Right to left: a control leaves the screen: ${offscreen()}" }
        check(main { home.currentFocus } != null) { "Right to left: no focus" }
    }

    // --- Probes -----------------------------------------------------------------------------------------------

    private fun appTile(): View? = main { home.homeApps.host?.takeIf { it.childCount > 0 }?.getChildAt(0) }

    /** 1 when Board's control column lies before the apps in the reading direction (Left in LTR), else 0. */
    private fun controlsLeftOfApps(): Float = main {
        val control = card("allAppsControl")
        val apps = home.homeApps.host!!
        if (centreX(control) < centreX(apps)) 1f else 0f
    }

    /** The biggest text on Home: Desk's clock. */
    private fun clockText(): TextView? = main {
        collect(home.window.decorView) { it is TextView && it.isShown }.map { it as TextView }.maxByOrNull { it.textSize }
    }

    /** Where the clock's first glyph starts, in the window. */
    private fun clockLeft(): Float {
        val t = clockText() ?: return -1f
        return main {
            val at = IntArray(2)
            t.getLocationInWindow(at)
            at[0] + t.totalPaddingLeft + (t.layout?.getLineLeft(0) ?: 0f)
        }
    }

    private fun centreX(v: View): Float = IntArray(2).also { v.getLocationInWindow(it) }.let { it[0] + v.width / 2f }

    private fun insideScreen(v: View): Boolean {
        val at = IntArray(2)
        v.getLocationInWindow(at)
        val decor = home.window.decorView
        return at[0] >= -2 && at[1] >= -2 && at[0] + v.width <= decor.width + 2 && at[1] + v.height <= decor.height + 2
    }

    private fun offscreen() = main { home.parts!!.controls.filter { it.isShown && !insideScreen(it) }.map { name(it) } }

    private fun card(id: String): View = home.parts!!.controls.first { it.getTag(R.id.themePart) == id }

    private fun name(v: View): String = v.contentDescription?.toString() ?: (v.getTag(R.id.themePart) as? String) ?: v.javaClass.simpleName

    /** Every view under [root] (and [root]) that [match]es. Main thread. */
    private fun collect(root: View, match: (View) -> Boolean): List<View> {
        val out = ArrayList<View>()
        fun walk(v: View) {
            if (match(v)) out += v
            (v as? ViewGroup)?.let { g -> for (i in 0 until g.childCount) walk(g.getChildAt(i)) }
        }
        walk(root)
        return out
    }

    /** The texts shown under [root]. Main thread. */
    private fun texts(root: View): List<String> =
        collect(root) { it is TextView && it.isShown && it.text.isNotBlank() }.map { (it as TextView).text.toString() }

    private fun findText(root: View, text: String): View? = collect(root) { it is TextView && it.text.toString() == text }.firstOrNull()

    private fun layoutPasses(during: () -> Unit): Int {
        val n = AtomicInteger()
        val listener = ViewTreeObserver.OnGlobalLayoutListener { n.incrementAndGet() }
        runner.runOnMainSync { home.window.decorView.viewTreeObserver.addOnGlobalLayoutListener(listener) }
        try {
            during()
        } finally {
            runner.runOnMainSync { home.window.decorView.viewTreeObserver.removeOnGlobalLayoutListener(listener) }
        }
        return n.get()
    }

    // --- Keys and waiting -------------------------------------------------------------------------------------

    private fun shell(command: String): String =
        ParcelFileDescriptor.AutoCloseInputStream(runner.uiAutomation.executeShellCommand(command)).use { String(it.readBytes()) }

    private fun focus(v: View) {
        main { v.requestFocus() }
        await("${name(v)} did not take focus") { v.isFocused }
        SystemClock.sleep(120)
    }

    /** Puts [on] in focus first when given. */
    private fun key(code: Int, on: View? = null) {
        on?.let { focus(it) }
        runner.sendKeyDownUpSync(code)
        runner.waitForIdleSync()
    }

    /** OK held: down, a key repeat, up, like a remote that repeats. */
    private fun hold() {
        val t = SystemClock.uptimeMillis()
        runner.sendKeySync(KeyEvent(t, t, KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_CENTER, 0))
        runner.sendKeySync(KeyEvent(t, SystemClock.uptimeMillis(), KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_CENTER, 1))
        runner.sendKeySync(KeyEvent(t, SystemClock.uptimeMillis(), KeyEvent.ACTION_UP, KeyEvent.KEYCODE_DPAD_CENTER, 0))
        runner.waitForIdleSync()
    }

    private fun <T> main(body: () -> T): T {
        var out: Result<T>? = null
        runner.runOnMainSync { out = runCatching(body) }
        return out!!.getOrThrow()
    }

    private fun await(what: String, condition: () -> Boolean) {
        val until = SystemClock.uptimeMillis() + 8_000
        while (!main(condition)) {
            check(SystemClock.uptimeMillis() < until) { what }
            SystemClock.sleep(30)
        }
    }
}
