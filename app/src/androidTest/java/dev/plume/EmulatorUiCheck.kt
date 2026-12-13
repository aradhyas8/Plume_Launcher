package dev.plume

import android.app.Instrumentation
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Rect
import android.graphics.drawable.ColorDrawable
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.util.Log
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.GridLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import dev.plume.home.App
import dev.plume.home.AppRow
import dev.plume.home.CardSource
import dev.plume.home.HomeBuilder
import dev.plume.home.WatchRow
import dev.plume.home.editable
import dev.plume.home.findComponent
import dev.plume.home.prefersDark
import dev.plume.home.swapChildren
import dev.plume.home.value
import dev.plume.settings.closeLauncherSettings
import dev.plume.theme.Component
import dev.plume.theme.Prop
import dev.plume.theme.ThemeFile
import dev.plume.theme.Vocab
import dev.plume.ui.CrossfadeLabel
import dev.plume.ui.dp
import java.lang.ref.WeakReference
import java.util.concurrent.atomic.AtomicReference

/**
 * Emulator-only UI checks: run `adb shell instrument -w -e class dev.plume.EmulatorUiCheck dev.plume.test/dev.plume.ActivityTest`
 * on an Android TV emulator image. Framework-only and structural: view ids, visibility and bounds, never
 * pixels — the emulator's SwiftShader GPU and missing real TV inputs make the device checks unusable here.
 */
class EmulatorUiCheck(private val runner: Instrumentation) {
    /** Separate parse/build timings (ms) from the last run, surfaced in the instrumentation stream. */
    var timings: String = ""
    fun run() = with(runner) {
        ParcelFileDescriptor.AutoCloseInputStream(uiAutomation.executeShellCommand(
            "pm grant ${targetContext.packageName} android.permission.READ_TV_LISTINGS")).use { it.readBytes() }
        val prefs = targetContext.getSharedPreferences("home", Context.MODE_PRIVATE)
        val saved = listOf("theme", "setup_shown", "top_bar", "order", "sort", "theme_pack", "theme_fails",
            "reopen_settings", "reopen_settings_at").associateWith { prefs.all[it] }
        var live: MainActivity? = null
        try {
            prefs.edit().putString("theme", "light").putBoolean("setup_shown", true).commit()
            val activity = startActivitySync(Intent(targetContext, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) as MainActivity
            live = activity
            try {
                await("Home did not gain focus") { activity.hasWindowFocus() }
                checkDpad(activity)
                checkLayout(activity)
                checkHomeBuilder(activity)
                val rebuilt = checkThemeRecreation(activity)
                live = rebuilt
                checkRestore(rebuilt)
                live = checkThemeSwitching(live!!)
                live = checkRecreationRetention(live!!)
                live = checkRecreationRetention(live!!)
                // These checks edit the live Home, so run them after the recreation assertions.
                checkReorderConsistency(live!!)
                checkGridPacks(live!!)
            } finally {
                runOnMainSync { live?.takeIf { !it.isDestroyed }?.finish() }
                waitForIdleSync()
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

    /** A theme switch through the settings mechanism preserves a non-zero apps offset through recreation. */
    private fun checkThemeRecreation(activity: MainActivity): MainActivity {
        // A TV emulator can have fewer launchable apps than fit in the row. Seed the app cache used
        // by recreation so both Activities build the same scrollable row through renderApps().
        val cache = MainActivity::class.java.getDeclaredField("APPS").apply { isAccessible = true }
        val oldCache = cache.get(null)
        val oldApps = activity.apps
        val fixture = List(12) { index ->
            App("dev.plume.test.scroll$index", "Scroll fixture $index", Intent(), ColorDrawable(Color.WHITE))
        }
        val monitor = runner.addMonitor(MainActivity::class.java.name, null, false)
        var rebuilt: MainActivity? = null
        var scrollBefore = 0
        try {
            runner.runOnMainSync {
                cache.set(null, fixture)
                activity.apps = fixture
                activity.homeApps.renderApps()
            }
            await("Fixture apps did not fill a scrollable row") {
                activity.layout.appScroll?.canScrollHorizontally(1) == true
            }
            runner.runOnMainSync {
                // Focus stays outside the scroller so focusing a tile cannot restore its offset for us.
                check(activity.homeTop.first()?.requestFocus() == true) { "Top bar did not take focus" }
                val scroll = activity.layout.appScroll as HorizontalScrollView
                scroll.scrollTo(activity.dp(100), 0)
                scrollBefore = scroll.scrollX
                check(scrollBefore > 0) { "Apps row did not scroll before recreation" }
                // The settings panel commits the theme pref and recreates; the check drives the same pair.
                activity.prefs.edit().putString("theme", "dark").commit()
                activity.recreate()
            }
            val until = SystemClock.uptimeMillis() + 8_000
            do {
                rebuilt = monitor.waitForActivityWithTimeout(maxOf(1L, until - SystemClock.uptimeMillis())) as? MainActivity
            } while (rebuilt === activity && SystemClock.uptimeMillis() < until)
            val next = checkNotNull(rebuilt) { "Theme change did not recreate the activity" }
            await("Recreated activity did not regain focus") { next.hasWindowFocus() }
            await("App row did not restore its horizontal offset of $scrollBefore") {
                next.layout.appScroll?.scrollX == scrollBefore
            }
            runner.runOnMainSync {
                check(prefersDark(next.prefs)) { "Dark theme pref did not read back dark" }
                check(next.dark) { "Recreated activity did not take the dark theme" }
                check(!next.findViewById<View>(R.id.settingsScrim).isShown) { "Theme recreation reopened settings" }
            }
            return next
        } finally {
            runner.removeMonitor(monitor)
            runner.runOnMainSync {
                cache.set(null, oldCache)
                (rebuilt ?: activity).takeIf { !it.isDestroyed }?.let {
                    it.apps = oldApps
                    it.homeApps.renderApps()
                }
            }
        }
    }

    /** After the recreation the rebuilt home keeps a visible focused view. */
    private fun checkRestore(next: MainActivity) {
        await("Rebuilt activity did not become usable") { next.hasWindowFocus() && !next.isDestroyed }
        runner.runOnMainSync {
            val focused = checkNotNull(next.currentFocus) { "Recreated activity kept no focus" }
            check(focused.isShown) { "Restored focus landed on a hidden view" }
            val decor = next.window.decorView as ViewGroup
            val bounds = Rect().also(focused::getDrawingRect)
            decor.offsetDescendantRectToMyCoords(focused, bounds)
            check(Rect().also(decor::getDrawingRect).contains(bounds)) { "Restored focus is off screen" }
        }
    }

    /**
     * T4b (plan §4.8, §5): switching packs recreates into the new layout — classic (horizontal apps
     * scroller) to rail/wall (vertical scroller, the saved-state cast case of §2.6) and back — keeping
     * the focused tile, reopening Settings on the Theme pack row, and dropping to Classic after repeated
     * build deaths. Skipped until the rail/wall packs ship (T5a); switch times are logged, not asserted
     * (the §5 limits are physical-TV measures). Ten switches against those limits ran for T4b locally.
     */
    private fun checkThemeSwitching(start: MainActivity): MainActivity {
        val bundled = runner.targetContext.assets.list("themes")?.toList().orEmpty()
        if (!bundled.containsAll(listOf("rail", "wall"))) {
            Log.i("ThemeSwitchCheck", "Skipped: bundled packs $bundled (rail/wall land in T5a)")
            return start
        }
        var live = start
        val switchMs = ArrayList<Long>()
        fun switchTo(pack: String, reopenPackRow: Boolean = false, fails: Int? = null): MainActivity {
            val monitor = runner.addMonitor(MainActivity::class.java.name, null, false)
            val began = SystemClock.uptimeMillis()
            try {
                runner.runOnMainSync {
                    live.prefs.edit().putString("theme_pack", pack).apply {
                        if (fails != null) putInt("theme_fails", fails)
                        if (reopenPackRow) putBoolean("reopen_settings", true)
                            .putInt("reopen_settings_at", R.string.theme_pack)
                    }.commit()
                    live.recreate()
                }
                var next: MainActivity? = null
                val until = SystemClock.uptimeMillis() + 10_000
                do {
                    next = monitor.waitForActivityWithTimeout(maxOf(1L, until - SystemClock.uptimeMillis())) as? MainActivity
                } while (next === live && SystemClock.uptimeMillis() < until)
                val rebuilt = checkNotNull(next) { "Switch to $pack did not recreate the activity" }
                await("Switched activity ($pack) did not regain focus") { rebuilt.hasWindowFocus() && !rebuilt.isDestroyed }
                switchMs += SystemClock.uptimeMillis() - began
                live = rebuilt
                return rebuilt
            } finally {
                runner.removeMonitor(monitor)
            }
        }

        val tileTag = AtomicReference<String?>()
        runner.runOnMainSync {
            val host = checkNotNull(live.homeApps.host) { "Apps host missing before theme switch" }
            check(host.childCount > 0) { "No app tiles before theme switch" }
            val tile = host.getChildAt(minOf(2, host.childCount - 1))
            tile.requestFocus()
            tileTag.set(tile.tag as? String)
            live.layout.appScroll?.scrollTo(120, 0) // a scrolled horizontal row going in
        }
        check(tileTag.get() != null) { "Focused tile has no tag to restore by" }
        await("Tile did not take focus before switch") { live.currentFocus?.tag == tileTag.get() }
        runner.runOnMainSync { live.prefs.edit().putString("sort", "usage").commit() } // a user pref switches must not touch

        switchTo("rail")
        check(live.homePack.id == "rail") { "Expected rail pack, home is ${live.homePack.id}" }
        check(live.layout.appScroll is ScrollView && live.layout.appScroll !is HorizontalScrollView) {
            "Rail apps scroller is not vertical: ${live.layout.appScroll}"
        }
        await("Rail did not restore the focused tile") { live.currentFocus?.tag == tileTag.get() }
        await("Crash-guard count did not clear after the first draw") { live.prefs.getInt("theme_fails", -1) == 0 }

        switchTo("wall", reopenPackRow = true)
        check(live.homePack.id == "wall") { "Expected wall pack, home is ${live.homePack.id}" }
        check(live.layout.appScroll is ScrollView && live.layout.appScroll !is HorizontalScrollView) {
            "Wall apps scroller is not vertical: ${live.layout.appScroll}"
        }
        await("Settings did not reopen after switch to wall") {
            live.findViewById<View>(R.id.settingsScrim).isShown
        }
        runner.runOnMainSync {
            val row = live.settingsList.indexOfChild(live.currentFocus)
            check(row == 1) { "Settings reopened on row $row, expected Theme pack row 1" }
            live.closeLauncherSettings()
        }
        await("Closing settings did not restore the focused tile") { live.currentFocus?.tag == tileTag.get() }

        switchTo("classic")
        check(live.homePack.id == "classic") { "Expected classic pack, home is ${live.homePack.id}" }
        check(live.layout.appScroll is HorizontalScrollView) {
            "Classic apps scroller is not horizontal: ${live.layout.appScroll}"
        }
        await("Classic did not restore the focused tile") { live.currentFocus?.tag == tileTag.get() }

        // §5's ten switches: seven more alternating rail/classic, focus restored every time.
        repeat(7) { step ->
            val pack = if (step % 2 == 0) "rail" else "classic"
            switchTo(pack)
            check(live.homePack.id == pack) { "Switch ${step + 4} landed on ${live.homePack.id}, expected $pack" }
            await("Switch ${step + 4} ($pack) did not restore the focused tile") {
                live.currentFocus?.tag == tileTag.get()
            }
        }

        // Crash guard (§4.8): two deaths during a rail build store Classic and clear the count.
        switchTo("rail", fails = 2)
        check(live.homePack.id == "classic") { "Guard kept ${live.homePack.id} at fails=2, expected classic" }
        runner.runOnMainSync {
            check(live.prefs.getString("theme_pack", null) == "classic") { "Guard did not store classic" }
            check(live.prefs.getInt("theme_fails", -1) == 0) { "Guard did not clear theme_fails" }
            check(live.prefs.getString("sort", null) == "usage") { "Switching changed a user preference" }
        }
        Log.i("ThemeSwitchCheck", "switchMs=$switchMs")
        timings += " themeSwitchMs=$switchMs"
        return live
    }

    /**
     * T4a (plan §5): ten recreations must release every old Activity and its tree. Each old instance and a
     * deep view of it (the apps scroller, whose parent chain reaches the Activity context) are held only
     * weakly here; after a forced collection in this debuggable process they must be gone. The first
     * predecessor is the instance the caller still holds, so it is logged but not asserted. Switch times,
     * PSS and thread counts are logged (the §5 limits are TV measures; the emulator only proves release).
     * T4a: this caught the framework's sessions-listener wrapper keeping one destroyed screen (orphaned on
     * a failed binder add); the fix lives in CueView, which now registers from the application context
     * with a listener that reaches the screen only weakly. Two rounds, since the orphaning was intermittent.
     */
    private fun checkRecreationRetention(start: MainActivity): MainActivity {
        fun pssKb(): Int {
            val info = android.os.Debug.MemoryInfo()
            android.os.Debug.getMemoryInfo(info)
            return info.totalPss
        }

        val dead = ArrayList<Pair<WeakReference<MainActivity>, WeakReference<View>>>()
        val switchMs = ArrayList<Long>()
        val threadsBefore = Thread.getAllStackTraces().size
        val pssBefore = pssKb()
        var live = start
        repeat(10) {
            val probe = AtomicReference<View?>()
            runner.runOnMainSync { probe.set(live.findViewById<View>(R.id.appScroll)) }
            dead += WeakReference(live) to WeakReference(probe.get())
            probe.set(null)
            val monitor = runner.addMonitor(MainActivity::class.java.name, null, false)
            val began = SystemClock.uptimeMillis()
            try {
                runner.runOnMainSync { live.recreate() }
                var next: MainActivity? = null
                val until = SystemClock.uptimeMillis() + 10_000
                do {
                    next = monitor.waitForActivityWithTimeout(maxOf(1L, until - SystemClock.uptimeMillis())) as? MainActivity
                } while (next === live && SystemClock.uptimeMillis() < until)
                live = checkNotNull(next) { "Recreation ${dead.size} did not produce a new activity" }
                await("Recreated activity ${dead.size} did not regain focus") { live.hasWindowFocus() && !live.isDestroyed }
                switchMs += SystemClock.uptimeMillis() - began
            } finally {
                runner.removeMonitor(monitor)
            }
        }
        runner.waitForIdleSync()
        fun retainedNow() = dead.mapIndexedNotNull { index, pair ->
            if (pair.first.get() != null || pair.second.get() != null) {
                "$index(activity=${pair.first.get() != null},view=${pair.second.get() != null})"
            } else null
        }

        val until = SystemClock.uptimeMillis() + 20_000
        val started = SystemClock.uptimeMillis()
        val timeline = ArrayList<String>()
        var tries = 0
        while (SystemClock.uptimeMillis() < until) {
            tries++
            System.gc()
            System.runFinalization()
            System.gc()
            val retained = retainedNow().drop(if (dead.isEmpty()) 0 else 1)
            if (retained.isEmpty()) break
            if (tries % 50 == 1) timeline += "${(SystemClock.uptimeMillis() - started) / 1000}s:$retained"
            // Allocation pressure, so a heap that is only waiting for its next trigger still collects.
            val pressure = ArrayList<ByteArray>()
            repeat(8) { pressure += ByteArray(1024 * 1024) }
            check(pressure.size == 8) { "pressure" }
            SystemClock.sleep(100)
        }
        val retained = retainedNow()
        // A thread still running a destroyed screen's work (a blocked fetch, say) holds that screen through
        // its task; name the plume frames of every live thread so the holder can be seen, not guessed.
        val plumeThreads = if (retained.size > 1) Thread.getAllStackTraces().mapNotNull { (thread, stack) ->
            val plume = stack.filter { it.className.startsWith("dev.plume") }.take(3)
            if (plume.isEmpty()) null else "${thread.name}@${thread.state}: " + plume.joinToString(" <- ")
        } else emptyList()
        val summary = "retention tries=$tries retained=[$retained] callerHeld=${dead[0].first.get() != null} " +
            "timeline=$timeline plumeThreads=$plumeThreads " +
            "pssKb=$pssBefore->${pssKb()} threads=$threadsBefore->${Thread.getAllStackTraces().size} switchMs=$switchMs"
        Log.i("RetentionCheck", summary)
        timings += " $summary"
        // Index 0 is still held by the caller's local, so only the instances made inside this loop are asserted.
        check(dead.drop(1).all { it.first.get() == null && it.second.get() == null }) {
            "Old activities or views retained after recreate + forced GC: $summary"
        }
        return live
    }

    /**
     * T2b.2: the built home carries the ids and LayoutParams the rows cast to, gravity lands on the
     * cross axis only (LinearLayout ignores main-axis gravity), and parse+build stays in budget.
     */
    private fun checkHomeBuilder(activity: MainActivity) = runner.runOnMainSync {
        val dp = { v: Int -> activity.dp(v) }
        val content = checkNotNull(activity.findViewById<ViewGroup>(R.id.content)) { "Built content missing" }
        check(content.paddingLeft == dp(48) && content.paddingTop == dp(27)
            && content.paddingRight == dp(48) && content.paddingBottom == dp(32)) {
            "Content padding not the classic 48/27/48/32dp: ${content.paddingLeft}/${content.paddingTop}/${content.paddingRight}/${content.paddingBottom}"
        }
        val appScroll = checkNotNull(activity.findViewById<View>(R.id.appScroll)) { "appScroll missing" }
        val scrollLp = appScroll.layoutParams as LinearLayout.LayoutParams
        check(scrollLp.marginStart == dp(-16) && scrollLp.topMargin == dp(-24)
            && scrollLp.marginEnd == dp(-16) && scrollLp.bottomMargin == dp(-24)) {
            "appScroll margins changed: start=${scrollLp.marginStart} top=${scrollLp.topMargin} end=${scrollLp.marginEnd} bottom=${scrollLp.bottomMargin}"
        }
        check(!(appScroll.parent as ViewGroup).clipChildren) { "apps block clips the scroller bleed" }
        check((appScroll as ViewGroup).getChildAt(0).layoutParams is FrameLayout.LayoutParams) {
            "alignRow wrapper LP is not FrameLayout: ${appScroll.getChildAt(0).layoutParams}"
        }
        val watchScroll = checkNotNull(activity.findViewById<View>(R.id.watchScroll)) { "watchScroll missing" }
        val watchLp = watchScroll.layoutParams as LinearLayout.LayoutParams
        check(watchLp.marginStart == dp(-16) && watchLp.topMargin == dp(-8)
            && watchLp.marginEnd == dp(-16) && watchLp.bottomMargin == dp(-24)) {
            "watchScroll margins changed: start=${watchLp.marginStart} top=${watchLp.topMargin} end=${watchLp.marginEnd} bottom=${watchLp.bottomMargin}"
        }
        check(!(watchScroll.parent as ViewGroup).clipChildren) { "cards block clips the scroller bleed" }
        val watchTitle = checkNotNull(activity.findViewById<View>(R.id.watchTitle)) { "watchTitle missing" }
        check(watchTitle.layoutParams is LinearLayout.LayoutParams && watchTitle.alpha == 0.7f) {
            "watchTitle lp/alpha changed: ${watchTitle.layoutParams}/${watchTitle.alpha}"
        }
        val topBar = checkNotNull(activity.findViewById<View>(R.id.wifi)?.parent as? ViewGroup) { "topBar missing" }
        check(!topBar.clipChildren) { "topBar wrapper clips the focused icon's scale" }
        val cue = checkNotNull(activity.findViewById<View>(R.id.cue)) { "cue missing" }
        check(cue.parent is FrameLayout) { "cue parent is not a stack: ${cue.parent}" }
        val cueGravity = (cue.layoutParams as FrameLayout.LayoutParams).gravity
        check(cueGravity and Gravity.TOP != 0 && cueGravity and Gravity.CENTER_HORIZONTAL != 0) {
            "cue gravity not top|center_horizontal: $cueGravity"
        }
        val clock = checkNotNull(activity.findViewById<View>(R.id.clock)) { "clock missing" }
        val clockLp = (clock.parent as View).layoutParams as LinearLayout.LayoutParams
        check(clockLp.weight == 1f && clockLp.width == 0) { "clock weight/width: ${clockLp.weight}/${clockLp.width}" }
        val spacer = content.getChildAt(1)
        val spacerLp = spacer.layoutParams as LinearLayout.LayoutParams
        check(spacer !is ViewGroup && spacerLp.weight == 1f) { "spacer weight changed: ${spacerLp.weight}" }

        val row = LinearLayout(activity).apply { orientation = LinearLayout.HORIZONTAL }
        val cross = View(activity).apply { layoutParams = LinearLayout.LayoutParams(10, 10).apply { gravity = Gravity.BOTTOM } }
        val mainAxis = View(activity).apply { layoutParams = LinearLayout.LayoutParams(10, 10).apply { gravity = Gravity.END } }
        row.addView(cross); row.addView(mainAxis)
        val spec = View.MeasureSpec.makeMeasureSpec(dp(100), View.MeasureSpec.EXACTLY)
        row.measure(spec, spec); row.layout(0, 0, row.measuredWidth, row.measuredHeight)
        check(cross.bottom == row.height) { "Cross-axis gravity ignored: bottom=${cross.bottom}/${row.height}" }
        check(mainAxis.left == cross.right) { "Main-axis gravity moved a row child: left=${mainAxis.left}" }

        val vocab = Vocab(
            topBarKeys = setOf("wifi", "sources", "apps", "system", "plume", "timer", "power", "recents", "screensaver"),
            rowSizes = setOf("standard", "large", "largest"), rowAligns = setOf("left", "centre", "right"),
            clockSizes = setOf(38, 48, 60), clockFaces = setOf("light", "bold", "serif"),
            cardsRows = setOf("mixed", "title", "stack"), names = setOf("focus", "always", "never"))
        val bytes = activity.assets.open("themes/classic/theme.json").use { it.readBytes() }
        val parseMs = (1..5).map {
            val t0 = SystemClock.uptimeMillis()
            ThemeFile.parse(bytes, "classic", vocab)
            SystemClock.uptimeMillis() - t0
        }
        val pack = ThemeFile.parse(bytes, "classic", vocab)
        val buildMs = (1..5).map {
            val t0 = SystemClock.uptimeMillis()
            HomeBuilder.buildHome(activity, pack)
            SystemClock.uptimeMillis() - t0
        }
        timings = "parseMs=$parseMs buildMs=$buildMs"
        Log.i("HomeBuilderCheck", timings)
        check(parseMs.all { it <= 10 }) { "Parse exceeded 10 ms: $parseMs" }
        check(buildMs.all { it < 1000 }) { "Build blew the sanity budget: $buildMs" }
    }

    /**
     * T3: column/grid apps items build their vertical containers, a locked theme default beats the stored
     * pref (and hides the setting), an unlocked theme value is the default, and a non-adjacent grid swap
     * keeps child order (the saved order) and visual reading order identical.
     */
    private fun checkGridPacks(activity: MainActivity) = runner.runOnMainSync {
        val vocab = Vocab(
            topBarKeys = setOf("wifi", "sources", "apps", "system", "plume", "timer", "power", "recents", "screensaver"),
            rowSizes = setOf("standard", "large", "largest"), rowAligns = setOf("left", "centre", "right"),
            clockSizes = setOf(38, 48, 60), clockFaces = setOf("light", "bold", "serif"),
            cardsRows = setOf("mixed", "title", "stack"), names = setOf("focus", "always", "never"))
        fun pack(json: String) = ThemeFile.parse(json.toByteArray(), "classic", vocab)

        val grid = pack("""{"schema":1,"id":"classic","name":"T","style":{"type":{"dateSize":20}},
            "layout":{"type":"column","children":[
              {"component":"clock","size":60,"face":"serif","lock":["face"]},
              {"component":"topBar","order":["wifi","apps","system","plume","timer","recents"]},
              {"component":"apps","items":"grid","columns":3,"width":320,"height":200},
              {"component":"cards","width":"fill","title":false,"rows":"title","lock":["rows"]}]}}""")
        check(grid.style.type.dateSize == 20) { "Style block did not reach the ui types: ${grid.style}" }
        val clock = checkNotNull(grid.layout.findComponent(Component.CLOCK)) { "Grid pack lost its clock" }
        check(Prop.CLOCK_FACE.value(clock, "light") == "serif") { "Locked face did not beat the stored pref" }
        check(!Prop.CLOCK_FACE.editable(clock)) { "Locked face stayed editable" }
        check(Prop.CLOCK_SIZE.value(clock, null) == "60") { "Theme clock size was not the default" }
        val gridHome = HomeBuilder.buildHome(activity, grid)
        val gridRow = checkNotNull(gridHome.findViewById<View>(R.id.appRow)) { "Grid apps row missing" }
        check(gridRow is GridLayout && gridRow.columnCount == 3) { "Grid items did not build a 3-column grid: $gridRow" }
        val gridScroll = gridHome.findViewById<View>(R.id.appScroll)
        check(gridScroll is ScrollView) { "Grid apps did not build a vertical scroller" }
        val homePackField = MainActivity::class.java.getDeclaredField("homePack").apply { isAccessible = true }
        val savedPack = homePackField.get(activity)
        homePackField.set(activity, grid)
        try {
            val apps = AppRow(activity, gridRow, gridScroll)
            val initialWidth = apps.rowTileWidth(3)
            repeat(3) { index ->
                gridRow.addView(View(activity), GridLayout.LayoutParams(GridLayout.spec(0), GridLayout.spec(index)).apply {
                    width = initialWidth
                    height = 20
                })
            }
            val width = activity.window.decorView.width
            val height = activity.window.decorView.height
            gridHome.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY))
            gridHome.layout(0, 0, width, height)
            val measuredWidth = apps.rowTileWidth(3)
            check(measuredWidth > 0 && measuredWidth != initialWidth && (0 until gridRow.childCount).all {
                gridRow.getChildAt(it).layoutParams.width == measuredWidth
            }) { "Grid tiles did not resize from $initialWidth to $measuredWidth after viewport layout" }

            val title = gridHome.findViewById<CrossfadeLabel>(R.id.watchTitle)
            val cardsScroll = gridHome.findViewById<View>(R.id.watchScroll).apply { visibility = View.VISIBLE }
            val cards = WatchRow(activity, gridHome.findViewById(R.id.watchRow), title, cardsScroll)
            cards.showTitle()
            check(title.visibility == View.GONE) { "Pack did not hide the cards heading" }
            cards.cardSources = listOf(CardSource("first", "First"), CardSource("second", "Second"))
            cards.cardCurrent = cards.cardSources.first()
            cards.showTitle()
            check(title.visibility == View.VISIBLE && title.isFocusable) { "Hidden heading also hid the source selector" }

            val savedOrder = activity.prefs.getString("top_bar", null)
            activity.prefs.edit().remove("top_bar").apply()
            try {
                activity.homeTop.startTopEdit(checkNotNull(activity.homeTop.first()))
                check(activity.homeTop.editing) { "Top-bar editor did not open" }
                activity.homeTop.endTopEdit()
                check(!activity.prefs.contains("top_bar")) { "Opening the editor saved a top-bar override" }
            } finally {
                activity.homeTop.endTopEdit()
                activity.prefs.edit().putString("top_bar", savedOrder).apply()
            }
        } finally {
            homePackField.set(activity, savedPack)
        }

        val column = pack("""{"schema":1,"id":"classic","name":"T",
            "layout":{"type":"column","children":[
              {"component":"apps","items":"column","width":"fill","height":300},
              {"component":"cards","width":"fill"}]}}""")
        val columnHome = HomeBuilder.buildHome(activity, column)
        val columnRow = checkNotNull(columnHome.findViewById<View>(R.id.appRow)) { "Column apps row missing" }
        check(columnRow is GridLayout && columnRow.columnCount == 1) { "Column items did not build a 1-column grid: $columnRow" }
        check(columnHome.findViewById<View>(R.id.appScroll) is ScrollView) { "Column apps did not build a vertical scroller" }

        // The swap behind a grabbed tile move, non-adjacent: indices 1 and 4 of a 3-column grid.
        val tiles = (0 until 6).map { i ->
            View(activity).apply {
                tag = i.toString()
                layoutParams = GridLayout.LayoutParams(GridLayout.spec(i / 3), GridLayout.spec(i % 3))
                    .apply { width = 10; height = 10 }
            }
        }
        val gridLayout = GridLayout(activity).apply { columnCount = 3; tiles.forEach { addView(it) } }
        swapChildren(gridLayout, 1, 4)
        val childOrder = (0 until gridLayout.childCount).map { gridLayout.getChildAt(it).tag }
        check(childOrder == listOf("0", "4", "2", "3", "1", "5")) { "Swap changed child order wrongly: $childOrder" }
        val spec = View.MeasureSpec.makeMeasureSpec(30, View.MeasureSpec.EXACTLY)
        gridLayout.measure(spec, spec); gridLayout.layout(0, 0, 30, 20)
        val visual = (0 until gridLayout.childCount).map { gridLayout.getChildAt(it) }
            .sortedWith(compareBy<View> { it.top }.thenBy { it.left }).map { it.tag }
        check(visual == childOrder) { "Visual order $visual differs from saved/child order $childOrder after swap" }
    }

    /** Live row reorder: after grabbed moves and endEdit, the saved order, child order and left-to-right bounds agree. */
    private fun checkReorderConsistency(activity: MainActivity) = runner.runOnMainSync {
        val apps = activity.homeApps
        if (apps.appTileCount() < 3) {
            Log.i("ReorderCheck", "Skipped: only ${apps.appTileCount()} app tiles")
            return@runOnMainSync
        }
        val row = checkNotNull(apps.host) { "App row host missing" }
        val first = checkNotNull(apps.first()) { "App row has no first tile" }
        fun move(keyCode: Int) = apps.editKey(KeyEvent(KeyEvent.ACTION_DOWN, keyCode), confirm = false)
        apps.startEdit(first)
        try {
            move(KeyEvent.KEYCODE_DPAD_RIGHT)
            move(KeyEvent.KEYCODE_DPAD_RIGHT)
            check(row.getChildAt(2) === first) { "Grabbed tile did not land two places right" }
            apps.endEdit()
            val childOrder = (0 until row.childCount).map { row.getChildAt(it).tag as String }
            val saved = activity.prefs.getString("order", "")!!.split(",").filter { it.isNotEmpty() }
            check(saved == childOrder + saved.filter { it !in childOrder }) { "Saved order $saved differs from child order $childOrder" }
            val decor = activity.window.decorView
            val wSpec = View.MeasureSpec.makeMeasureSpec(decor.width, View.MeasureSpec.EXACTLY)
            val hSpec = View.MeasureSpec.makeMeasureSpec(decor.height, View.MeasureSpec.EXACTLY)
            decor.measure(wSpec, hSpec); decor.layout(0, 0, decor.width, decor.height)
            var previousRight = -1
            for (index in 0 until row.childCount) {
                val tile = row.getChildAt(index)
                check(tile.left >= previousRight) { "Visual order broke at child $index: left=${tile.left} after $previousRight" }
                previousRight = tile.right
            }
            val firstLp = row.getChildAt(0).layoutParams
            check(firstLp is LinearLayout.LayoutParams && firstLp.marginStart == 0) { "First tile kept a leading margin: $firstLp" }
        } finally {
            // Put the tile and the saved order back, so the recreation checks after this one see the row they expect.
            apps.startEdit(first)
            move(KeyEvent.KEYCODE_DPAD_LEFT)
            move(KeyEvent.KEYCODE_DPAD_LEFT)
            check(row.getChildAt(0) === first) { "Grabbed tile did not land back first" }
            apps.endEdit()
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
