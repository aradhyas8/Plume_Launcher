package dev.plume

import android.app.Instrumentation
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Outline
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.ColorDrawable
import android.os.Looper
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.util.Log
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.ViewTreeObserver
import android.widget.FrameLayout
import android.widget.GridLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import dev.plume.cue.CueTimers
import dev.plume.home.App
import dev.plume.home.AppRow
import dev.plume.settings.premiumTitle
import dev.plume.settings.themesPage
import dev.plume.theme.themePacks
import dev.plume.home.BLEED_SIDE
import dev.plume.home.BLEED_TOP
import dev.plume.home.CLASSIC_RISE
import dev.plume.home.CardSource
import dev.plume.home.Cards
import dev.plume.home.HomeBuilder
import dev.plume.home.Prog
import dev.plume.home.WatchRow
import dev.plume.home.cardKey
import dev.plume.home.editable
import dev.plume.home.findComponent
import dev.plume.home.focusGrow
import dev.plume.home.focusRise
import dev.plume.home.homeFallback
import dev.plume.home.homeViewFor
import dev.plume.home.prefersDark
import dev.plume.home.swapChildren
import dev.plume.home.value
import dev.plume.settings.closeLauncherSettings
import dev.plume.settings.renderSettings
import dev.plume.theme.Component
import dev.plume.theme.Prop
import dev.plume.theme.ThemeFile
import dev.plume.theme.Vocab
import dev.plume.ui.CrossfadeLabel
import dev.plume.ui.dp
import dev.plume.wallpaper.loadWallpaper
import java.io.File
import java.lang.ref.WeakReference
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.abs
import kotlin.math.roundToInt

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
        var first: WeakReference<MainActivity>? = null
        // The first activity stays only in this helper's frame: after it returns, run() holds it
        // solely through first, since a debuggable process keeps a method's locals alive to its end.
        fun startAndRecreate(): MainActivity {
            val activity = runner.startActivitySync(Intent(runner.targetContext, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) as MainActivity
            live = activity
            first = WeakReference(activity)
            await("Home did not gain focus") { activity.hasWindowFocus() }
            checkDpad(activity)
            checkLayout(activity)
            checkHomeBuilder(activity)
            // The first screen must fill the app cache itself, or the retention check below proves nothing.
            await("Home did not load its apps") {
                MainActivity::class.java.getDeclaredField("APPS").apply { isAccessible = true }.get(null) != null
            }
            val rebuilt = checkThemeRecreation(activity)
            live = rebuilt
            checkRestore(rebuilt)
            return rebuilt
        }
        try {
            prefs.edit().putString("theme", "light").putBoolean("setup_shown", true).commit()
            try {
                ColdStartFocusCheck(runner).run()
                live = startAndRecreate()
                live = checkThemeSwitching(live!!)
                live = checkRecreationRetention(live!!)
                live = checkRecreationRetention(live!!)
                live = checkFocusListenerReleased(live!!)
                val firstRef = checkNotNull(first) { "First activity was not captured" }
                var tries = 0
                val until = SystemClock.uptimeMillis() + 20_000
                while (SystemClock.uptimeMillis() < until) {
                    tries++
                    System.gc()
                    System.runFinalization()
                    System.gc()
                    if (firstRef.get() == null) break
                    val pressure = ArrayList<ByteArray>()
                    repeat(8) { pressure += ByteArray(1024 * 1024) }
                    check(pressure.size == 8) { "pressure" }
                    SystemClock.sleep(100)
                }
                val retained = firstRef.get() != null
                Log.i("RetentionCheck", "first activity retained=$retained tries=$tries")
                check(!retained) { "First activity retained after recreate + forced GC: tries=$tries" }
                // These checks edit the live Home, so run them after the recreation assertions.
                checkReorderConsistency(live!!)
                checkGridPacks(live!!)
                checkAppsReloadKeepsFocus(live!!)
                checkInputEventsReload(live!!)
                checkSettingsPages(live!!)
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

    /**
     * D-pad moves focus off the starting view and brings it back: leave-and-return restores the row.
     * A cold start now lands on the first app tile, and Down from a tile has no destination while the
     * cards row is empty (this emulator publishes no programmes), so a tile start leaves upward to
     * the top bar instead; any other start leaves downward as before.
     */
    private fun checkDpad(activity: MainActivity) {
        runner.waitForIdleSync()
        val start = AtomicReference<View?>()
        val inApps = AtomicReference(false)
        runner.runOnMainSync {
            val focused = checkNotNull(activity.currentFocus) { "Home did not focus anything" }
            start.set(focused)
            inApps.set(focused.parent === activity.homeApps.host)
        }
        check(start.get()!!.isShown) { "Home started on a hidden view" }
        val leave = if (inApps.get()) KeyEvent.KEYCODE_DPAD_UP else KeyEvent.KEYCODE_DPAD_DOWN
        val back = if (inApps.get()) KeyEvent.KEYCODE_DPAD_DOWN else KeyEvent.KEYCODE_DPAD_UP
        val before = AtomicReference<View?>()
        runner.runOnMainSync { before.set(activity.currentFocus) }
        runner.sendKeyDownUpSync(leave)
        await("D-pad ${KeyEvent.keyCodeToString(leave)} did not move focus") {
            activity.currentFocus != null && activity.currentFocus !== before.get()
        }
        runner.sendKeyDownUpSync(back)
        await("D-pad ${KeyEvent.keyCodeToString(back)} did not restore the starting focus") {
            activity.currentFocus === start.get()
        }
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
        val wallpaperDir = checkNotNull(activity.getExternalFilesDir("wallpapers")) { "Wallpaper dir missing" }
        val wallpaperFile = File(wallpaperDir, "ThemeRecreation ${SystemClock.uptimeMillis()}.png")
        val oldWpDark = activity.prefs.getString("wp_dark", null)
        val oldWpLight = activity.prefs.getString("wp_light", null)
        try {
            val seed = Bitmap.createBitmap(320, 180, Bitmap.Config.ARGB_8888)
            try {
                seed.eraseColor(Color.RED)
                wallpaperFile.outputStream().use {
                    check(seed.compress(Bitmap.CompressFormat.PNG, 100, it)) { "Seeded wallpaper did not write" }
                }
            } finally {
                seed.recycle()
            }
            val wallpaperChoice = "file:${wallpaperFile.name}"
            val beforeWallpaper = AtomicReference<android.graphics.drawable.Drawable?>()
            runner.runOnMainSync {
                beforeWallpaper.set(activity.findViewById<ImageView>(R.id.wallpaper).drawable)
                activity.prefs.edit().putString("wp_dark", wallpaperChoice)
                    .putString("wp_light", wallpaperChoice).commit()
                activity.loadWallpaper()
            }
            await("Seeded wallpaper did not load before recreation") {
                val drawable = activity.findViewById<ImageView>(R.id.wallpaper).drawable
                drawable is BitmapDrawable && drawable !== beforeWallpaper.get()
            }
            runner.runOnMainSync {
                cache.set(null, fixture)
                activity.apps = fixture
                activity.homeApps.renderApps()
            }
            // canScrollHorizontally reads laid-out geometry, so it can pass on the pre-fixture row
            // before the layout renderApps requested runs; settle that layout before scrolling.
            await("Fixture apps did not fill a scrollable row") {
                val scroll = activity.layout.appScroll
                scroll != null && !scroll.isLayoutRequested && scroll.canScrollHorizontally(1)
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
            runner.runOnMainSync {
                check(next.findViewById<ImageView>(R.id.wallpaper).drawable != null) {
                    "Wallpaper was not set before the first frame after recreation"
                }
            }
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
            try {
                runner.removeMonitor(monitor)
                runner.runOnMainSync {
                    cache.set(null, oldCache)
                    activity.prefs.edit().apply {
                        if (oldWpDark == null) remove("wp_dark") else putString("wp_dark", oldWpDark)
                        if (oldWpLight == null) remove("wp_light") else putString("wp_light", oldWpLight)
                    }.commit()
                    (rebuilt ?: activity).takeIf { !it.isDestroyed }?.let {
                        it.apps = oldApps
                        it.homeApps.renderApps()
                    }
                }
            } finally {
                wallpaperFile.delete()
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
     * the focused tile, reopening Settings on the Themes row, and dropping to Classic after repeated
     * build deaths. Skipped until the rail/wall packs ship (T5a); switch times are logged, not asserted
     * (the §5 limits are physical-TV measures). Ten switches against those limits ran for T4b locally.
     * One switch (classic to rail) goes through the real Themes page — open Settings, Style, the Themes row,
     * move, OK — and must persist theme_pack to disk before recreating, so a commit() turned apply()
     * (or a dropped picker step) fails here instead of passing on cached prefs. The page's Back, its
     * reach and OK on the theme in use are checked on the way.
     * After every pack the actual current focus must equal homeFallback(the saved tile); focus is
     * never forced to prove it.
     */
    private fun checkThemeSwitching(start: MainActivity): MainActivity {
        val bundled = runner.targetContext.assets.list("themes")?.toList().orEmpty()
        if (!bundled.containsAll(listOf("rail", "wall"))) {
            Log.i("ThemeSwitchCheck", "Skipped: bundled packs $bundled (rail/wall land in T5a)")
            return start
        }
        var live = start
        val switchMs = ArrayList<Long>()
        fun switchTo(pack: String, reopenPackRow: Boolean = false, fails: Int? = null,
                     restored: (MainActivity) -> Boolean): MainActivity {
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
                // The switch time ends when the intended focus target is restored, not at window focus.
                // On timeout, name the rebuilt activity's state in the failure (read-only): which step
                // lost — scrim never shown, row focus elsewhere, or home restore diverted — was invisible.
                try {
                    await("Switch to $pack did not restore its intended focus") { restored(rebuilt) }
                } catch (failure: IllegalStateException) {
                    val snapshot = AtomicReference("n/a")
                    try {
                        runner.runOnMainSync {
                            snapshot.set(runCatching {
                                val focus = rebuilt.currentFocus
                                var row: View? = focus
                                while (row != null && row.parent !== rebuilt.settingsList) {
                                    row = row.parent as? View
                                }
                                val title = row?.let { r ->
                                    var text: String? = null
                                    walk(r) { v -> if (text == null) text = (v as? TextView)?.text?.toString() }
                                    text
                                }
                                val focusDesc = focus?.let {
                                    "${it.javaClass.name} id=${it.idString()} tag=${it.tag}" +
                                        if (row != null) " title=$title" else ""
                                } ?: "null"
                                "settingsScrimShown=${rebuilt.settingsScrim.isShown} " +
                                    "settingsListChildren=${rebuilt.settingsList.childCount} " +
                                    "focusIndex=${rebuilt.settingsList.indexOfChild(focus)} rowIndex=${rebuilt.settingsList.indexOfChild(row)} focus=$focusDesc " +
                                    "hasWindowFocus=${rebuilt.hasWindowFocus()} isDestroyed=${rebuilt.isDestroyed} " +
                                    "pendingHomeRef=${rebuilt.pendingHomeRef} panelFrom=${rebuilt.panelFrom?.let { "${it.javaClass.name} id=${it.idString()} tag=${it.tag}" }}"
                            }.getOrDefault("n/a"))
                        }
                    } catch (ignored: Exception) {
                        // Keep "n/a": the diagnostic must never mask the original failure.
                    }
                    Log.i("SwitchCheck", "Switch to $pack: ${snapshot.get()}")
                    throw IllegalStateException("${failure.message} [${snapshot.get()}]", failure)
                }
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

        // The first TextView inside a settings row is its title (rows are built title-first).
        fun rowTitle(v: View?): String? {
            if (v == null) return null
            var title: String? = null
            walk(v) { if (title == null) title = (it as? TextView)?.text?.toString() }
            return title
        }
        // The settingsList child whose row carries a TextView with exactly [text]. Main thread only.
        fun rowWithText(text: String): View? {
            val list = live.settingsList
            for (index in 0 until list.childCount) {
                val child = list.getChildAt(index)
                var found = false
                walk(child) { if ((it as? TextView)?.text?.toString() == text) found = true }
                if (found) return child
            }
            return null
        }
        // Actual focus must be where a restore lands: homeFallback of the saved tile, never forced.
        fun awaitHomeFallbackFocus(message: String) {
            await(message) {
                val expected = live.homeFallback(live.homeViewFor(tileTag.get()!!))
                live.currentFocus != null && live.currentFocus === expected
            }
        }
        // theme_pack as written on disk, bypassing the in-memory SharedPreferences map entirely.
        fun readDiskThemePack(): String? {
            val xml = File(runner.targetContext.dataDir, "shared_prefs/home.xml").readText()
            return Regex("""<string name="theme_pack">([^<]*)</string>""").find(xml)?.groupValues?.get(1)
        }
        // The Themes page is its own window: read its pictures and focus from the open dialog (main thread).
        // await() runs its condition on the main thread already.
        fun onMain(block: () -> Unit) = if (Looper.myLooper() === Looper.getMainLooper()) block() else runner.runOnMainSync(block)
        fun galleryPictures(): List<View> {
            val found = ArrayList<View>()
            onMain {
                (themesPage?.window?.decorView as? ViewGroup)?.let { root ->
                    walk(root) { if (it is ImageView && it.isFocusable && it.contentDescription != null) found += it }
                }
            }
            return found
        }
        fun focusedTheme(): String? {
            var name: String? = null
            onMain { name = themesPage?.currentFocus?.contentDescription?.toString() }
            return name
        }
        fun premiumButton(): View? {
            var found: View? = null
            onMain {
                (themesPage?.window?.decorView as? ViewGroup)?.let { root ->
                    walk(root) { if (found == null && it.isFocusable && it.contentDescription?.toString() == premiumTitle(live)) found = it }
                }
            }
            return found
        }
        // The Themes row in Style, with focus on it (the page's Back must land here).
        fun openThemesRow() {
            runner.runOnMainSync { live.findViewById<View>(R.id.launcherSettings).performClick() }
            await("Settings did not open for the picker") { live.findViewById<View>(R.id.settingsScrim).isShown }
            val styleRow = AtomicReference<View?>()
            runner.runOnMainSync {
                val row = checkNotNull(rowWithText(live.getString(R.string.section_style))) {
                    "Style section row not found in Settings"
                }
                styleRow.set(row)
                check(row.requestFocus()) { "Style section row did not take focus" }
            }
            await("Style section row did not take focus") { live.currentFocus === styleRow.get() }
            runner.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_CENTER)
            await("Style section did not open") {
                live.findViewById<TextView>(R.id.settingsTitle).text.toString() ==
                    live.getString(R.string.section_style)
            }
            await("Theme row did not take focus in Style") { rowTitle(live.currentFocus) == live.getString(R.string.theme) }
            runner.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_DOWN)
            await("Themes row did not take focus") { rowTitle(live.currentFocus) == live.getString(R.string.themes) }
        }
        fun awaitThemesClosed() {
            await("Previous Themes page did not finish closing") { themesPage == null && live.hasWindowFocus() }
        }
        fun openPage(inUse: String) {
            awaitThemesClosed()
            runner.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_CENTER)
            await("Themes page did not open with focus on $inUse (focus is ${focusedTheme()})") {
                // A picture is focused before its window gets the keys: one sent in between goes to Home and is lost.
                focusedTheme() == inUse && themesPage?.window?.decorView?.hasWindowFocus() == true
            }
        }
        fun awaitThemesRowFocus(why: String) {
            await("$why: focus is not on the Themes row") {
                themesPage == null && live.hasWindowFocus() &&
                    rowTitle(live.currentFocus) == live.getString(R.string.themes)
            }
        }
        // The real picker path: Settings -> Style -> Themes row -> OK -> move to a theme -> OK. The pref is read from
        // disk in the change listener, which runs inside the click before Home changes: commit() has written the file by
        // then and apply() has only queued the write, so a commit-to-apply mutation fails the disk assert.
        fun switchViaPicker(expectedPack: String): MainActivity {
            val ids = runner.targetContext.assets.list("themes")?.toList().orEmpty()
            val names = themePacks(ids, live.themeVocab()) { id ->
                runner.targetContext.assets.open("themes/$id/theme.json").use { it.readBytes() }
            }.filter { it.valid }.associate { it.id to it.name }
            val inUse = checkNotNull(names[live.homePack.id])
            val target = checkNotNull(names[expectedPack])
            check(live.homePack.id != expectedPack) { "Picker test needs another theme than $expectedPack" }
            openThemesRow()
            // Back closes the page, changes nothing, and focus is on the Themes row again.
            openPage(inUse)
            check(galleryPictures().size == names.size) { "Page lists ${galleryPictures().size} themes, expected ${names.size}" }
            check(galleryPictures().count { it.isSelected } == 1 && galleryPictures().single { it.isSelected }.contentDescription.toString() == inUse) {
                "Exactly the theme in use ($inUse) must read as selected"
            }
            runner.sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
            awaitThemesRowFocus("Back from the Themes page")
            check(!live.isDestroyed && live.prefs.getString("theme_pack", null) == live.homePack.id) { "Back changed the theme" }
            // Every theme is reachable, and focus cannot leave the page past either end.
            openPage(inUse)
            val seen = linkedSetOf(inUse)
            repeat(names.size + 1) {
                runner.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_RIGHT)
                SystemClock.sleep(250)
                seen += checkNotNull(focusedTheme()) { "Focus left the Themes page on Right" }
            }
            // Debug builds list the sample themes too: with more than four there is a second row, one Down away.
            val more = (names.size - 1) / 4
            repeat(more) {
                for (code in listOf(KeyEvent.KEYCODE_DPAD_DOWN) + List(3) { KeyEvent.KEYCODE_DPAD_LEFT } + List(3) { KeyEvent.KEYCODE_DPAD_RIGHT }) {
                    runner.sendKeyDownUpSync(code)
                    SystemClock.sleep(250)
                    seen += checkNotNull(focusedTheme()) { "Focus left the Themes page in the second row" }
                }
            }
            repeat(more) { runner.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_UP); SystemClock.sleep(250) }
            check(seen == names.values.toSet()) { "Right and Down reached $seen, expected ${names.values}" }
            repeat(names.size + 1) {
                runner.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_LEFT)
                SystemClock.sleep(250)
                checkNotNull(focusedTheme()) { "Focus left the Themes page on Left" }
            }
            // In a debug build the heading ends with Premium: Up from the first row reaches it, Down returns to a theme.
            val premium = premiumButton()
            if (premium != null) {
                runner.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_UP)
                SystemClock.sleep(250)
                await("Up from the first row did not reach Premium") { themesPage?.currentFocus === premium }
                runner.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_DOWN)
                SystemClock.sleep(250)
                await("Down from Premium did not return to a theme") { themesPage?.currentFocus != null && themesPage?.currentFocus !== premium }
            } else {
                runner.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_UP)
                SystemClock.sleep(250)
                checkNotNull(focusedTheme()) { "Focus left the Themes page on Up" }
                runner.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_DOWN)
                SystemClock.sleep(250)
            }
            runner.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_DOWN)
            SystemClock.sleep(250)
            runner.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_UP) // back in the first row
            SystemClock.sleep(250)
            checkNotNull(focusedTheme()) { "Focus left the Themes page on Up or Down" }
            // OK on the theme in use only closes the page: the screen is not recreated.
            val before = live
            repeat(names.size) { if (focusedTheme() != inUse) runner.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_RIGHT).also { SystemClock.sleep(250) } }
            check(focusedTheme() == inUse) { "Could not return to $inUse, focus is ${focusedTheme()}" }
            runner.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_CENTER)
            awaitThemesRowFocus("OK on the theme in use")
            SystemClock.sleep(1500)
            check(live === before && !before.isDestroyed && before.prefs.getString("theme_pack", null) == before.homePack.id) {
                "OK on the theme in use recreated the screen or changed the pref"
            }
            // Now pick another one.
            openPage(inUse)
            val began = SystemClock.uptimeMillis()
            val diskPack = AtomicReference<String?>()
            val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
                if (key == "theme_pack") diskPack.set(readDiskThemePack())
            }
            runner.runOnMainSync { live.prefs.registerOnSharedPreferenceChangeListener(listener) }
            try {
                // Classic is first. The target can be on a later row when debug samples are installed.
                val index = galleryPictures().indexOfFirst { it.contentDescription.toString() == target }
                check(index >= 0) { "No picture for $target" }
                repeat(index / 4) { runner.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_DOWN); SystemClock.sleep(250) }
                repeat(index % 4) { runner.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_RIGHT); SystemClock.sleep(250) }
                check(focusedTheme() == target) { "Could not reach $target, focus is ${focusedTheme()}" }
                runner.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_CENTER)
                await("Picker switch to $expectedPack did not show it on the same screen") {
                    live.homePack.id == expectedPack && live.hasWindowFocus() && !live.settingsScrim.isShown && live.currentFocus != null
                }
                check(diskPack.get() == expectedPack) {
                    "Picker did not persist theme_pack=$expectedPack to disk prefs before changing Home (read ${diskPack.get()})"
                }
                check(live === before && !before.isDestroyed && !before.isChangingConfigurations) { "Picker switch to $expectedPack made a new Activity" }
                switchMs += SystemClock.uptimeMillis() - began
                return live
            } finally {
                runner.runOnMainSync { before.prefs.unregisterOnSharedPreferenceChangeListener(listener) }
            }
        }

        switchTo("rail", restored = { it.currentFocus?.tag == tileTag.get() })
        check(live.homePack.id == "rail") { "Expected rail pack, home is ${live.homePack.id}" }
        check(live.layout.appScroll is ScrollView && live.layout.appScroll !is HorizontalScrollView) {
            "Rail apps scroller is not vertical: ${live.layout.appScroll}"
        }
        await("Rail did not restore the focused tile") { live.currentFocus?.tag == tileTag.get() }
        awaitHomeFallbackFocus("Rail focus is not homeFallback(saved tile)")
        awaitTileFocusLift(live, "Rail switch")
        await("Crash-guard count did not clear after the first draw") { live.prefs.getInt("theme_fails", -1) == 0 }
        checkPackNav(live, "rail")
        checkScrollEdge(live, "rail", tileTag.get())
        checkBarCueEntry(live, "rail")

        switchTo("wall", reopenPackRow = true, restored = {
            it.findViewById<View>(R.id.settingsScrim).isShown && it.settingsList.indexOfChild(it.currentFocus) == 1
        })
        check(live.homePack.id == "wall") { "Expected wall pack, home is ${live.homePack.id}" }
        check(live.layout.appScroll is ScrollView && live.layout.appScroll !is HorizontalScrollView) {
            "Wall apps scroller is not vertical: ${live.layout.appScroll}"
        }
        await("Settings did not reopen after switch to wall") {
            live.findViewById<View>(R.id.settingsScrim).isShown
        }
        runner.runOnMainSync {
            val row = live.settingsList.indexOfChild(live.currentFocus)
            check(row == 1) { "Settings reopened on row $row, expected Themes row 1" }
            live.closeLauncherSettings()
            check(live.settingsList.childCount == 0) { "Closed settings kept ${live.settingsList.childCount} rows" }
        }
        await("Closing settings did not restore the focused tile") { live.currentFocus?.tag == tileTag.get() }
        awaitHomeFallbackFocus("Wall focus is not homeFallback(saved tile)")
        checkPackNav(live, "wall")
        checkScrollEdge(live, "wall", tileTag.get())
        checkBarCueEntry(live, "wall")

        switchTo("classic", restored = { it.currentFocus?.tag == tileTag.get() })
        check(live.homePack.id == "classic") { "Expected classic pack, home is ${live.homePack.id}" }
        check(live.layout.appScroll is HorizontalScrollView) {
            "Classic apps scroller is not horizontal: ${live.layout.appScroll}"
        }
        await("Classic did not restore the focused tile") { live.currentFocus?.tag == tileTag.get() }
        awaitHomeFallbackFocus("Classic focus is not homeFallback(saved tile)")
        checkBarCueEntry(live, "classic")

        // The real Themes page, classic to rail: disk prefs must already hold rail before the screen is recreated,
        // a fresh prefs read and the rebuilt homePack must agree, and the user lands on Home, not in Settings.
        switchViaPicker("rail")
        check(live.homePack.id == "rail") { "Picker landed on ${live.homePack.id}, expected rail" }
        runner.runOnMainSync {
            val fresh = runner.targetContext.getSharedPreferences("home", Context.MODE_PRIVATE)
                .getString("theme_pack", null)
            check(fresh == "rail") { "Fresh prefs read theme_pack=$fresh after picker, expected rail" }
        }
        check(live.layout.appScroll is ScrollView && live.layout.appScroll !is HorizontalScrollView) {
            "Picker rail apps scroller is not vertical: ${live.layout.appScroll}"
        }
        check(!live.findViewById<View>(R.id.settingsScrim).isShown) { "Picker switch reopened Settings, it must show Home" }
        await("Picker switch did not restore the focused tile") { live.currentFocus?.tag == tileTag.get() }
        awaitHomeFallbackFocus("Picker rail focus is not homeFallback(saved tile)")

        // §5's ten switches: seven more alternating classic/rail, focus restored every time.
        repeat(7) { step ->
            val pack = if (step % 2 == 0) "classic" else "rail"
            switchTo(pack, restored = { it.currentFocus?.tag == tileTag.get() })
            check(live.homePack.id == pack) { "Switch ${step + 5} landed on ${live.homePack.id}, expected $pack" }
            await("Switch ${step + 5} ($pack) did not restore the focused tile") {
                live.currentFocus?.tag == tileTag.get()
            }
            awaitHomeFallbackFocus("Switch ${step + 5} ($pack) focus is not homeFallback(saved tile)")
        }

        // Crash guard (§4.8): two deaths during a rail build store Classic and clear the count.
        switchTo("rail", fails = 2, restored = { it.currentFocus != null && it.currentFocus!!.isShown })
        check(live.homePack.id == "classic") { "Guard kept ${live.homePack.id} at fails=2, expected classic" }
        runner.runOnMainSync {
            check(live.prefs.getString("theme_pack", null) == "classic") { "Guard did not store classic" }
            check(live.prefs.getInt("theme_fails", -1) == 0) { "Guard did not clear theme_fails" }
            check(live.prefs.getString("sort", null) == "usage") { "Switching changed a user preference" }
        }
        Log.i("ThemeSwitchCheck", "switchMs=$switchMs")
        // Advisory only (plan §5 testing policy): the 500 ms limit is a release-build measure on the TV.
        // Each switch must still complete: the recreate wait (10 s) and await (5 s) above stay blocking.
        timings += " themeSwitchMs=$switchMs"
        return live
    }

    /**
     * Deliberate real-world update coverage, kept separate from the functional checks: a package
     * broadcast sets appsDirty and posts refreshIfDirty -> refreshApps(), whose guarded ui.post rebuilds
     * the apps row (renderApps removeAllViews) and refocuses the same tag. Drive refreshApps() directly
     * on the main thread -- the narrowest production entry that runs that real reload -- while focus is
     * on the 2nd tile, and require the recorded View to be replaced by a same-tag tile in the live host.
     */
    private fun checkAppsReloadKeepsFocus(activity: MainActivity) {
        val tagRef = AtomicReference<String?>()
        val tileRef = AtomicReference<View?>()
        runner.runOnMainSync {
            val host = checkNotNull(activity.homeApps.host) { "Apps reload check: apps host missing" }
            check(host.childCount >= 2) {
                "Apps reload check: need at least 2 app tiles, have ${host.childCount}"
            }
            val tile = host.getChildAt(1)
            check(tile.requestFocus()) { "Apps reload check: 2nd tile did not take focus" }
            tileRef.set(tile)
            tagRef.set(tile.tag as? String)
        }
        check(tagRef.get() != null) { "Apps reload check: 2nd tile has no tag" }
        await("Apps reload check: 2nd tile did not take focus") {
            val focus = activity.currentFocus
            focus != null && focus.tag == tagRef.get() && focus.parent === activity.homeApps.host
        }
        // Re-record the live same-tag tile in the same main block that triggers the reload, so the
        // recorded View is the one alive at trigger time even if a rebuild landed during the await.
        runner.runOnMainSync {
            val host = checkNotNull(activity.homeApps.host) { "Apps reload check: apps host missing" }
            val tile = checkNotNull(
                (0 until host.childCount).map { host.getChildAt(it) }.firstOrNull { it.tag == tagRef.get() }
            ) { "Apps reload check: focused tile left the live row before the reload" }
            tileRef.set(tile)
            activity.refreshApps()
        }
        val recorded = tileRef.get()!!
        await("Apps reload check: reload did not rebuild the row and refocus the same tile") {
            val focus = activity.currentFocus
            !recorded.isAttachedToWindow && focus != null && focus.tag == tagRef.get() &&
                focus.parent === activity.homeApps.host
        }
        awaitTileFocusLift(activity, "Apps reload")
    }

    /**
     * TV input events only mark the apps list out of date. Home behind (paused for real): no load starts and the list
     * is dirty; back in front, onResume runs exactly one load and focus stays on its tile. Home in front: a burst of
     * events runs one load, after the delay. Old code loaded on every event (appGeneration moved at once).
     */
    private fun checkInputEventsReload(activity: MainActivity) {
        val tagRef = AtomicReference<String?>()
        val genRef = AtomicReference(0)
        fun burst() = runner.runOnMainSync {
            activity.inputCallback.onInputAdded("check")
            activity.inputCallback.onInputStateChanged("check", 1)
            activity.inputCallback.onInputRemoved("check")
        }
        fun settledOnTile(what: String) = await("Input events check: $what did not keep focus on its tile") {
            val focus = activity.currentFocus
            activity.appsApplied == activity.appGeneration && focus != null && focus.tag == tagRef.get() &&
                focus.parent === activity.homeApps.host
        }
        runner.runOnMainSync {
            val host = checkNotNull(activity.homeApps.host) { "Input events check: apps host missing" }
            check(host.childCount >= 2) { "Input events check: need at least 2 app tiles, have ${host.childCount}" }
            check(host.getChildAt(1).requestFocus()) { "Input events check: 2nd tile did not take focus" }
            tagRef.set(host.getChildAt(1).tag as? String)
        }
        check(tagRef.get() != null) { "Input events check: 2nd tile has no tag" }
        settledOnTile("the 2nd tile")
        // Home behind.
        runner.runOnMainSync {
            check(!activity.appsDirty) { "Input events check: the list was dirty before any event" }
            genRef.set(activity.appGeneration)
            runner.callActivityOnPause(activity)
        }
        burst()
        SystemClock.sleep(700) // longer than the 300 ms delay of a reload that must not happen
        runner.runOnMainSync {
            check(activity.appGeneration == genRef.get()) { "Input events check: an event loaded the apps while Home was behind" }
            check(activity.appsDirty) { "Input events check: events did not mark the list out of date" }
            val saved = android.os.Bundle()
            runner.callActivityOnSaveInstanceState(activity, saved)
            check(saved.getBoolean("apps_dirty")) { "Input events check: a recreate would forget the events" }
            runner.callActivityOnResume(activity)
        }
        await("Input events check: Home did not load once on return") { activity.appGeneration == genRef.get() + 1 }
        settledOnTile("the return to Home")
        SystemClock.sleep(700)
        runner.runOnMainSync {
            check(activity.appGeneration == genRef.get() + 1) { "Input events check: more than one load after the return" }
            check(!activity.appsDirty) { "Input events check: the list is still dirty after the return" }
        }
        // Home in front: a burst gives one load, after the delay.
        burst()
        runner.runOnMainSync {
            check(activity.appGeneration == genRef.get() + 1) { "Input events check: an event loaded the apps at once" }
        }
        await("Input events check: the burst did not load the apps") { activity.appGeneration == genRef.get() + 2 }
        settledOnTile("the burst")
        SystemClock.sleep(700)
        runner.runOnMainSync {
            check(activity.appGeneration == genRef.get() + 2) { "Input events check: the burst loaded more than once" }
        }
    }

    /**
     * The Channels count is asked of the TV provider only for the page that shows it. The Shows row's page must have it
     * however it opens, and the other pages must still open without it. (It does not measure the work saved.)
     */
    private fun checkSettingsPages(live: MainActivity) {
        runner.runOnMainSync { live.findViewById<View>(R.id.launcherSettings).performClick() }
        await("Settings did not open for the pages check") { live.findViewById<View>(R.id.settingsScrim).isShown }
        // Every text on the page, in order; the Channels row carries its title and then its count.
        fun texts(): List<String> {
            val found = ArrayList<String>()
            walk(live.settingsList) { (it as? TextView)?.text?.toString()?.let(found::add) }
            return found
        }
        fun title() = live.findViewById<TextView>(R.id.settingsTitle).text.toString()
        val channels = live.getString(R.string.cw_channels)
        val count = Regex(Regex.escape(live.getString(R.string.n_on, 7)).replace("7", "\\E\\d+\\Q"))
        try {
            for (at in listOf(R.string.row_name, R.string.cw_channels)) {
                runner.runOnMainSync { live.renderSettings(at) }
                await("Settings page for ${live.getString(at)} did not open the Shows row page") { title() == live.getString(R.string.bottom_row) }
                var page = emptyList<String>()
                runner.runOnMainSync { page = texts() }
                val row = page.indexOf(channels)
                check(row >= 0) { "Shows row page has no Channels row: $page" }
                // Watch Next is on from the start, so a 0 means that the count was not asked.
                check(page.getOrNull(row + 1)?.let { count.matches(it) && !it.startsWith("0 ") } == true) { "Channels row has no count: ${page.drop(row)}" }
            }
            for ((at, section) in listOf(0 to R.string.plume_settings, R.string.screensaver to R.string.section_screensaver)) {
                runner.runOnMainSync { live.renderSettings(at) }
                await("Settings did not open ${live.getString(section)}") { title() == live.getString(section) }
            }
        } finally {
            runner.runOnMainSync { live.closeLauncherSettings() }
            await("Settings did not close after the pages check") { !live.findViewById<View>(R.id.settingsScrim).isShown }
        }
    }

    /** The focused app tile (or app line) has its final focus scale and rise once laid out. */
    private fun awaitTileFocusLift(activity: MainActivity, what: String) {
        await("$what: focused tile did not apply focus scale and rise") {
            val v = activity.currentFocus
            if (v == null || v.parent !== activity.homeApps.host || v.width <= 0 || v.height <= 0) return@await false
            val grow = focusGrow(activity.look.focus.lift, activity.dp(activity.look.space.gridGap).toFloat(),
                v.width.toFloat(), activity.dp(BLEED_SIDE).toFloat())
            val rise = -focusRise(v.height.toFloat(), grow, activity.dp(CLASSIC_RISE).toFloat(),
                activity.look.focus.rise, activity.dp(BLEED_TOP).toFloat())
            abs(v.scaleX - grow) < 0.01f && abs(v.scaleY - grow) < 0.01f && abs(v.translationY - rise) < 0.5f
        }
    }

    /**
     * Pack navigation (§4.5, §4.7 rule 1): no dead D-pad key from any shown focusable view in the apps,
     * cards or top-bar components, every component reachable from every other within 6 keys from its
     * first focusable, Wall's show:"down" cards reveal on Down from the grid's last row and hide on Up,
     * and a long OK on a tile opens the hold menu whose last item is Plume settings. Cards are seeded
     * below (this emulator publishes none), so every component must have a focusable view. Focus is put back on the
     * tile that had it on entry, so the next pack switch saves and restores that tile.
     */
    private fun checkPackNav(live: MainActivity, pack: String) {
        val names = listOf("apps", "cards", "topBar")
        val compRoots = linkedMapOf<String, List<View>>()
        val compFocusables = linkedMapOf<String, List<View>>()
        val contentRef = AtomicReference<View?>()
        val cueRef = AtomicReference<View?>()
        val entryTagRef = AtomicReference<String?>()
        fun inside(root: View?, v: View?): Boolean {
            var p = v
            while (p != null) {
                if (p === root) return true
                p = p.parent as? View
            }
            return false
        }
        fun componentOf(v: View?): String? {
            if (v == null) return null
            for ((name, roots) in compRoots) if (roots.any { inside(it, v) }) return name
            return null
        }
        // The entry tile, resolved fresh on the main thread at each use: the apps row can re-render
        // after that tile's tag is saved below, detaching the old View object.
        fun entryTile(): View? {
            val host = live.homeApps.host ?: return null
            val tag = entryTagRef.get()
            return (0 until host.childCount).map { host.getChildAt(it) }.firstOrNull { it.tag == tag }
                ?: live.homeApps.first()
        }

        // A probe start re-resolved live (main thread only) when the snapshot View is detached or hidden
        // by a Home re-render, by its stable key: apps tile by tag in the live host, card frame by its
        // R.id.watchRow Prog key, top-bar view by id. Null when no live equivalent exists; the caller
        // fails hard naming the stale view rather than skipping the probe.
        fun liveProbeStart(comp: String, stale: View): View? {
            if (stale.isAttachedToWindow && stale.isShown) return stale
            return when (comp) {
                "apps" -> {
                    val host = live.homeApps.host ?: return null
                    val tag = stale.tag ?: return null
                    (0 until host.childCount).map { host.getChildAt(it) }.firstOrNull { it.tag == tag }
                }
                "cards" -> (stale.getTag(R.id.watchRow) as? Prog)?.let { live.homeCards.viewFor(live.cardKey(it)) }
                "topBar" -> {
                    val bar = live.homeTop.bar ?: return null
                    if (stale.id == View.NO_ID) null else {
                        var found: View? = null
                        walk(bar) { v -> if (found == null && v.id == stale.id) found = v }
                        found
                    }
                }
                else -> null
            }
        }

        // The entry tile's tag, captured before seeding/revealing move focus (only the tag: the
        // apps row may re-render and detach the View itself before it is used again below).
        runner.runOnMainSync {
            val host = live.homeApps.host
            val focused = live.currentFocus
            val entry = focused?.takeIf { host != null && focused.parent === host } ?: live.homeApps.first()
            entryTagRef.set(entry?.tag as? String)
        }

        // Seed cards: this emulator publishes no Watch Next programmes, so without a fixture the
        // cards component (and Wall's Down reveal) would never be exercised. Wait for the onResume
        // refresh (refreshWatchNext -> io query -> ui.post showWatchNext) to land first, or its
        // empty result would replace the fixture; nothing in this check re-triggers that refresh
        // (the fixture has no sources to cycle between, and opening Settings does not refresh).
        await("PackNav $pack: initial cards refresh did not settle") { live.homeCards.watchKey != null }
        // Specific readiness condition for that onResume-queued refreshWatchNext: a marker on the
        // activity's single-thread io executor. FIFO: the marker runs after the queued query, whose
        // ui.post(showWatchNext) is then enqueued before the seeding block below, so the refresh's
        // (empty) result lands before the fixture is seeded, not after it.
        val drained = CountDownLatch(1)
        live.io.execute { drained.countDown() }
        check(drained.await(5, TimeUnit.SECONDS)) {
            "PackNav $pack: onResume cards refresh did not drain before seeding"
        }
        runner.runOnMainSync {
            live.homeCards.showWatchNext(Cards(emptyList(), null, List(4) {
                Prog("Fixture $it", "", 50, null, null, "dev.plume.test.card$it")
            }))
        }
        if (pack == "wall") {
            // Wall's cards start hidden (show:"down"): reveal them with a real Down from the last
            // grid tile, so the snapshot below sees the shown card frames.
            val preTagRef = AtomicReference<String?>()
            runner.runOnMainSync {
                val host = checkNotNull(live.homeApps.host) { "PackNav $pack: apps host missing" }
                check(host.childCount > 0) { "PackNav $pack: no app tiles to reveal cards from" }
                val tile = host.getChildAt(host.childCount - 1)
                check(tile.requestFocus()) { "PackNav $pack: last tile did not take focus to reveal cards" }
                preTagRef.set(tile.tag as? String)
            }
            check(preTagRef.get() != null) { "PackNav $pack: last tile to reveal cards has no tag" }
            await("PackNav $pack: last tile did not take focus to reveal cards") {
                val focus = live.currentFocus
                focus != null && focus.tag == preTagRef.get() && focus.parent === live.homeApps.host
            }
            runner.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_DOWN)
            runner.waitForIdleSync()
        }
        await("PackNav $pack: seeded cards did not show focusable cards") {
            live.homeCards.host?.let { host ->
                (0 until host.childCount).any { index ->
                    val frame = (host.getChildAt(index) as? ViewGroup)?.getChildAt(0)
                    frame != null && frame.isShown && frame.isFocusable && frame.width > 0 && frame.height > 0 &&
                        (frame.getTag(R.id.watchRow) is Prog)
                }
            } == true
        }

        // Q4 from the apps row, with the title focusable (By title, two sources). Rail's apps are a column left of the
        // cards, so Right from an app tile must land on a card, not the title (the Down-to-title rule is for stacked rows).
        if (pack == "rail") {
            // Two sources make the By title row's title focusable (canCycle); the probes below keep the plain fixture.
            val sources = listOf(CardSource("fixture-a", "Fixture A"), CardSource("fixture-b", "Fixture B"))
            val fixture = List(4) { Prog("Fixture $it", "", 50, null, null, "dev.plume.test.card$it") }
            runner.runOnMainSync { live.homeCards.showWatchNext(Cards(sources, sources[0], fixture)) }
            runner.waitForIdleSync()
            runner.runOnMainSync {
                check(live.homeCards.title?.isFocusable == true) { "PackNav $pack: cards title is not focusable (By title, 2 sources)" }
                check(entryTile()?.requestFocus() == true) { "PackNav $pack: entry tile did not take focus for the sidebar Right" }
            }
            runner.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_RIGHT)
            runner.waitForIdleSync()
            runner.runOnMainSync {
                val focus = live.currentFocus
                check(focus?.getTag(R.id.watchRow) is Prog) {
                    "PackNav $pack: Right from the apps column landed on ${focus?.tag} (title=${focus === live.homeCards.title}), expected a card"
                }
                live.homeCards.showWatchNext(Cards(emptyList(), null, fixture))
            }
            runner.waitForIdleSync()
        }

        runner.runOnMainSync {
            val appsHost = live.homeApps.host
            val cardsBlock = (live.homeCards.host?.parent as? View)?.parent as? View
            val roots = linkedMapOf(
                "apps" to listOfNotNull(appsHost),
                "cards" to listOfNotNull(cardsBlock, live.homeCards.title, live.homeCards.host),
                "topBar" to listOfNotNull(live.homeTop.bar),
            )
            compRoots.putAll(roots)
            for ((name, rs) in roots) {
                val list = ArrayList<View>()
                for (root in rs) walk(root) { v ->
                    if (v.isShown && v.isFocusable && v.width > 0 && v.height > 0 && !list.contains(v)) list += v
                }
                compFocusables[name] = list
            }
            contentRef.set(live.layout.content ?: live.findViewById<View>(R.id.content))
            cueRef.set(live.findViewById<View>(R.id.cue))
        }

        check(compFocusables["cards"].orEmpty().isNotEmpty()) {
            "PackNav $pack: seeded cards produced no shown focusable cards"
        }

        // Targeted geometry, before the key probes: the component viewports and the app tiles must
        // lie inside the window and not overlap each other, except the intentional overlays per pack
        // (Wall's cards over its apps, and the Cue pill over its stack-mates).
        val geomRects = linkedMapOf<String, Rect>()
        val tileRects = ArrayList<Pair<String, Rect>>()
        val decorRef = AtomicReference<Rect>()
        fun strictOverlap(a: Rect, b: Rect) =
            a.left < b.right && b.left < a.right && a.top < b.bottom && b.top < a.bottom
        runner.runOnMainSync {
            val decor = live.window.decorView
            decorRef.set(Rect(0, 0, decor.width, decor.height))
            fun windowRect(v: View?): Rect? {
                if (v == null || !v.isShown || v.width == 0 || v.height == 0) return null
                val at = IntArray(2)
                v.getLocationInWindow(at)
                val r = Rect(at[0], at[1], at[0] + v.width, at[1] + v.height)
                // A scroller's negative margins plus equal padding are its focus-lift bleed (HomeBuilder.scroller):
                // compare its content area, not the bleed.
                if (v is ScrollView || v is HorizontalScrollView)
                    r.set(r.left + v.paddingLeft, r.top + v.paddingTop, r.right - v.paddingRight, r.bottom - v.paddingBottom)
                return r
            }
            val components = linkedMapOf<String, View?>(
                "clock" to live.layout.clock.column,
                "apps" to live.layout.appScroll,
                "cards" to live.homeCards.scroll,
                "topBar" to live.homeTop.bar,
                "cue" to cueRef.get(),
            )
            for ((name, view) in components) windowRect(view)?.let { geomRects[name] = it }
            // Live tiles, not the snapshot: a re-rendered row's detached tiles would be silently
            // omitted by windowRect's isShown guard, leaving them out of the overlap check.
            val appsHost = checkNotNull(live.homeApps.host) { "PackGeom $pack: apps host missing" }
            check(appsHost.childCount > 0) { "PackGeom $pack: no live app tiles" }
            for (index in 0 until appsHost.childCount) {
                val tile = appsHost.getChildAt(index)
                windowRect(tile)?.let { tileRects += "${tile.idString()} tag=${tile.tag}" to it }
            }
        }
        Log.i("PackGeomCheck", "$pack " + geomRects.entries.joinToString(", ") { "${it.key}=${it.value}" })
        for ((name, rect) in geomRects) {
            check(decorRef.get().contains(rect)) {
                "PackGeom $pack: $name $rect outside decor bounds ${decorRef.get()}"
            }
        }
        val allowed: Set<Set<String>> = if (pack == "wall") {
            setOf(setOf("cards", "apps"), setOf("cue", "clock"), setOf("cue", "topBar"))
        } else {
            emptySet() // Rail: the cue shares the top bar's stack, clear of the cards
        }
        val geomNames = geomRects.keys.toList()
        for (i in geomNames.indices) for (j in i + 1 until geomNames.size) {
            val a = geomNames[i]
            val b = geomNames[j]
            if (setOf(a, b) in allowed) continue
            val ra = geomRects.getValue(a)
            val rb = geomRects.getValue(b)
            check(!strictOverlap(ra, rb)) { "PackGeom $pack: $a $ra overlaps $b $rb" }
        }
        for (i in tileRects.indices) for (j in i + 1 until tileRects.size) {
            val (descA, rectA) = tileRects[i]
            val (descB, rectB) = tileRects[j]
            check(!strictOverlap(rectA, rectB)) { "PackGeom $pack: app tiles $descA $rectA overlaps $descB $rectB" }
        }

        // No dead key: real keys from every shown focusable view must land on a shown home view.
        // Cards are probed first: on Wall an Up probe unreveals the overlay (focus leaving the cards
        // hides them again), so apps/top-bar probes afterwards are unaffected.
        val edges = mutableMapOf<View, MutableList<View>>()
        // Each landed view's component when the key landed: the apps row can re-render mid-probe (a package
        // update on the emulator), detaching tiles a key really reached, so the BFS must not re-resolve it later.
        val landComp = HashMap<View, String?>()
        val dirs = listOf(
            KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN,
            KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT,
        )
        // A worklist, not the snapshot alone: a key can land on a view the snapshot missed (the apps row can
        // re-render with another app after it), and that view's keys must be probed too.
        val work = ArrayList<Pair<String, View>>()
        for (c in listOf("cards", "apps", "topBar")) for (v in compFocusables[c].orEmpty()) work += c to v
        val queued = HashSet<View>().apply { work.forEach { add(it.second) } }
        var next = 0
        while (next < work.size) {
        check(next < 200) { "PackNav $pack: probed 200 views without finishing" }
        val (comp, start) = work[next++]
        for (dir in dirs) {
            if (pack == "wall" && comp == "cards") {
                val shownRef = AtomicReference(false)
                runner.runOnMainSync { shownRef.set(start.isAttachedToWindow && start.isShown) }
                if (!shownRef.get()) {
                    // An earlier Up probe unrevealed the overlay: reveal it again with a real Down
                    // from the last grid tile before focusing this card.
                    runner.runOnMainSync {
                        val host = checkNotNull(live.homeApps.host) { "PackNav $pack: apps host missing" }
                        check(host.childCount > 0) { "PackNav $pack: no app tile to re-reveal the cards" }
                        val tile = host.getChildAt(host.childCount - 1)
                        check(tile.requestFocus()) { "PackNav $pack: last tile did not take focus to re-reveal the cards" }
                    }
                    runner.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_DOWN)
                    runner.waitForIdleSync()
                    await("PackNav $pack: cards did not re-show for a card probe") {
                        live.homeCards.scroll?.isShown == true
                    }
                }
            }
            val focusedRef = AtomicReference(false)
            val probeDescRef = AtomicReference("${start.idString()} tag=${start.tag}")
            runner.runOnMainSync {
                val probeStart = checkNotNull(liveProbeStart(comp, start)) {
                    "PackNav $pack: stale probe start ${start.idString()} tag=${start.tag} in $comp " +
                        "has no live equivalent for ${KeyEvent.keyCodeToString(dir)}"
                }
                if (probeStart !== start) probeDescRef.set("${probeStart.idString()} tag=${probeStart.tag} (live, was detached)")
                focusedRef.set(probeStart.requestFocus())
            }
            check(focusedRef.get()) {
                "PackNav $pack: could not focus ${start.idString()} tag=${start.tag} in $comp for ${KeyEvent.keyCodeToString(dir)}"
            }
            runner.sendKeyDownUpSync(dir)
            runner.waitForIdleSync()
            val resultRef = AtomicReference<View?>()
            val startDescRef = AtomicReference<String>()
            val resultDescRef = AtomicReference<String>()
            val aliveRef = AtomicReference(false)
            runner.runOnMainSync {
                val result = live.currentFocus
                resultRef.set(result)
                if (result != null) landComp[result] = componentOf(result)
                startDescRef.set(probeDescRef.get())
                resultDescRef.set(result?.let { "${it.idString()} tag=${it.tag}" } ?: "null")
                aliveRef.set(result != null && result.isShown &&
                    (inside(contentRef.get(), result) || inside(cueRef.get(), result)))
            }
            check(aliveRef.get()) {
                "PackNav $pack dead key ${KeyEvent.keyCodeToString(dir)} from $comp ${startDescRef.get()} -> ${resultDescRef.get()}"
            }
            val landed = resultRef.get()!! // the alive check above proved it non-null
            // Keyed by the snapshot start, not probeStart: it is the BFS graph node for this focusable,
            // and a live re-resolution is the same focusable by stable key.
            edges.getOrPut(start) { ArrayList() } += landed
            componentOf(landed)?.let { c -> if (queued.add(landed)) work += c to landed }
        }
        }

        // Reachability: BFS over the recorded keys, from each component's first focusable.
        val distances = linkedMapOf<Pair<String, String>, Int?>()
        for (src in names) {
            val first = compFocusables[src].orEmpty().firstOrNull()
            if (first == null) {
                for (dst in names) distances[src to dst] = null
                continue
            }
            val dist = mutableMapOf<View, Int>(first to 0)
            val queue = ArrayList<View>().apply { add(first) }
            var head = 0
            while (head < queue.size) {
                val view = queue[head++]
                val depth = dist.getValue(view)
                if (depth >= 6) continue
                for (next in edges[view].orEmpty()) {
                    if (next !in dist) {
                        dist[next] = depth + 1
                        queue += next
                    }
                }
            }
            for (dst in names) {
                distances[src to dst] = if (src == dst) 0 else dist.entries
                    .filter { (if (it.key in landComp) landComp[it.key] else componentOf(it.key)) == dst }
                    .minOfOrNull { it.value }
            }
        }
        Log.i("PackNavCheck", "$pack distances " + distances.entries.joinToString(" ") {
            "${it.key.first}->${it.key.second}=${it.value ?: "none"}"
        } + " probed=${work.size} focusables=" + names.joinToString(",") { "$it=${compFocusables[it].orEmpty().size}" })
        for (name in names) check(compFocusables[name].orEmpty().isNotEmpty()) { "PackNav $pack: $name has nothing to focus" }
        for ((pair, distance) in distances) {
            check(distance != null && distance <= 6) {
                "PackNav $pack: ${pair.first} -> ${pair.second} distance=${distance ?: -1} keys, expected <= 6; matrix=$distances"
            }
        }

        // Wall only: its seeded cards are a show:"down" overlay revealed from the grid's last row.
        if (pack == "wall") {
            // Re-resolve from the live layout, by tag on each poll: compFocusables is a snapshot from
            // before the key probes, and the apps row can re-render in between (a package broadcast
            // triggers refreshApps -> renderApps), detaching the captured tile. renderApps refocuses
            // the same tag on the rebuilt tile, so asserting the old View object would never pass.
            val lastTagRef = AtomicReference<String?>()
            runner.runOnMainSync {
                val host = checkNotNull(live.homeApps.host) { "PackNav $pack: apps host missing" }
                check(host.childCount > 0) { "PackNav $pack: no app tile in the grid's last row" }
                val tile = host.getChildAt(host.childCount - 1)
                check(tile.requestFocus()) { "PackNav $pack: last-row tile did not take focus" }
                lastTagRef.set(tile.tag as? String)
            }
            check(lastTagRef.get() != null) { "PackNav $pack: last-row tile has no tag" }
            await("PackNav $pack: last-row tile did not take focus") {
                val focus = live.currentFocus
                focus != null && focus.tag == lastTagRef.get() && focus.parent === live.homeApps.host
            }
            runner.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_DOWN)
            runner.waitForIdleSync()
            await("PackNav $pack: Down from the grid's last row did not show the cards and focus a card") {
                live.homeCards.scroll?.isShown == true &&
                    (live.currentFocus?.getTag(R.id.watchRow) is Prog)
            }
            runner.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_UP)
            runner.waitForIdleSync()
            await("PackNav $pack: Up from a card did not return focus to an app tile and hide the cards") {
                val focus = live.currentFocus
                focus != null && focus.parent === live.homeApps.host &&
                    live.homeCards.scroll?.isShown == false
            }
        }

        // §4.7 rule 1: long OK on a tile, last hold-menu item opens Plume settings.
        val tileRef = AtomicReference<View?>()
        runner.runOnMainSync { tileRef.set(entryTile()) }
        check(tileRef.get() != null) { "PackNav $pack: no app tile for the hold menu" }
        runner.runOnMainSync {
            check(tileRef.get()?.requestFocus() == true) { "PackNav $pack: tile did not take focus for the hold menu" }
        }
        await("PackNav $pack: tile did not take focus for the hold menu") {
            val focus = live.currentFocus
            focus != null && focus.tag == entryTagRef.get() && focus.parent === live.homeApps.host
        }
        val heldAt = SystemClock.uptimeMillis()
        runner.runOnMainSync {
            // A real remote hold, as routeKey expects: the initial Down clears holdFired, the first
            // auto-repeat fires the hold menu (and cancels the tile's pending long-click/click).
            live.dispatchKeyEvent(KeyEvent(heldAt, heldAt, KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_CENTER, 0))
            live.dispatchKeyEvent(KeyEvent(heldAt, heldAt + 50, KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_CENTER, 1))
        }
        await("PackNav $pack: hold menu did not open on long OK") { live.activeMenu != null }
        runner.runOnMainSync {
            // Release as the framework does after a long press: an Up carrying
            // FLAG_CANCELED_LONG_PRESS. Dispatched to the activity (not the popup window), routeKey
            // consumes it while holdFired is set, so the Up clicks nothing in the menu.
            live.dispatchKeyEvent(KeyEvent(heldAt, heldAt + 100, KeyEvent.ACTION_UP,
                KeyEvent.KEYCODE_DPAD_CENTER, 0, KeyEvent.FLAG_CANCELED_LONG_PRESS))
        }
        val expectedRef = AtomicReference<String>()
        val lastTextsRef = AtomicReference<List<String>>(emptyList())
        val lastItemRef = AtomicReference<View?>()
        runner.runOnMainSync {
            val menu = checkNotNull(live.activeMenu) { "PackNav $pack: hold menu missing" }
            val list = checkNotNull(menu.contentView as? ViewGroup) { "PackNav $pack: hold menu content is not a list" }
            var row: View? = null // the last thing in the menu that takes focus, in the plain menu and in the column
            walk(list) { v -> if (v.isFocusable) row = v }
            val last = checkNotNull(row) { "PackNav $pack: hold menu is empty" }
            lastItemRef.set(last)
            val texts = ArrayList<String>()
            walk(last) { v -> (v as? TextView)?.let { texts += it.text.toString() } }
            lastTextsRef.set(texts)
            expectedRef.set(live.getString(R.string.plume_settings))
        }
        check(lastTextsRef.get().contains(expectedRef.get())) {
            "PackNav $pack: hold menu last item is ${lastTextsRef.get()}, expected '${expectedRef.get()}'"
        }
        runner.runOnMainSync {
            check(lastItemRef.get()?.performClick() == true) { "PackNav $pack: last hold item did not click" }
        }
        await("PackNav $pack: Plume settings did not open from the hold menu") {
            live.findViewById<View>(R.id.settingsScrim).isShown
        }
        runner.runOnMainSync {
            live.closeLauncherSettings()
            check(live.settingsList.childCount == 0) {
                "PackNav $pack: closed settings kept ${live.settingsList.childCount} rows"
            }
        }
        await("PackNav $pack: focus did not return after closing settings") {
            live.currentFocus?.isShown == true && !live.findViewById<View>(R.id.settingsScrim).isShown
        }

        val entryRef = AtomicReference<View?>()
        runner.runOnMainSync { entryRef.set(entryTile()) }
        val entry = checkNotNull(entryRef.get()) { "PackNav $pack: no entry tile to restore focus to" }
        runner.runOnMainSync {
            check(entry.requestFocus()) { "PackNav $pack: entry tile did not take focus to restore" }
        }
        await("PackNav $pack: entry tile focus was not restored") {
            val focus = live.currentFocus
            focus != null && focus.tag == entryTagRef.get() && focus.parent === live.homeApps.host
        }
        checkCueDown(live, pack)
        // The seeded fixture is left in place: the next pack switch recreates this activity and its
        // onResume refresh replaces the cards with the provider's (empty) result, and the later
        // checks (retention, reorder, grid packs) only run on recreated activities or their own
        // detached rows, so none of them need the fixture cleared here.
    }

    /** Cue Down lands on the box under the Cue: Rail has the cards there, Wall the apps grid. A timer makes the pill. */
    private fun checkCueDown(live: MainActivity, pack: String) {
        val expected = if (pack == "rail") "cards" else "apps"
        val cue = live.findViewById<View>(R.id.cue)
        try {
            runner.runOnMainSync { CueTimers.startTimer(live.applicationContext, 10 * 60_000L) }
            await("CueDown $pack: Cue pill did not show for the timer") { cue.visibility == View.VISIBLE }
            runner.runOnMainSync { cue.requestFocus() }
            repeat(6) { if (live.currentFocus === cue) runner.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_DOWN) }
            runner.waitForIdleSync()
            runner.runOnMainSync {
                val landed = live.currentFocus
                val actual = when {
                    landed?.parent === live.homeApps.host -> "apps"
                    landed?.getTag(R.id.watchRow) is Prog || landed === live.homeCards.title -> "cards"
                    else -> "$landed"
                }
                check(actual == expected) { "CueDown $pack: Cue Down landed on $actual, expected $expected" }
            }
        } finally {
            runner.runOnMainSync { CueTimers.cancelTimer(live.applicationContext) }
            await("CueDown $pack: Cue pill stayed after its timer was cancelled") { cue.visibility != View.VISIBLE }
            runner.runOnMainSync { live.homeApps.first()?.requestFocus() }
        }
    }

    /**
     * Left from the top bar's first icon reaches the Cue pill on every pack. Rail's apps column lies left of the bar, so
     * the box search used to take the key first; TopRow's step now asks for the Cue before the box search does.
     */
    private fun checkBarCueEntry(live: MainActivity, pack: String) {
        val cue = live.isl.cue
        // Put focus back where it was: the next pack switch checks that the focused tile is restored.
        val before = AtomicReference<View?>()
        runner.runOnMainSync { before.set(live.currentFocus) }
        try {
            runner.runOnMainSync { CueTimers.startTimer(live.applicationContext, 10 * 60_000L) }
            await("BarCueEntry $pack: Cue pill did not show for the timer") { cue.visibility == View.VISIBLE }
            runner.runOnMainSync {
                val icon = live.findViewById<View>(live.homeTop.shownTop().first())
                check(icon.requestFocus()) { "BarCueEntry $pack: first top icon did not take focus" }
            }
            runner.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_LEFT)
            runner.waitForIdleSync()
            runner.runOnMainSync {
                val landed = live.currentFocus
                check(landed === cue) { "BarCueEntry $pack: Left from the first icon landed on $landed, expected the Cue" }
            }
        } finally {
            runner.runOnMainSync { CueTimers.cancelTimer(live.applicationContext) }
            await("BarCueEntry $pack: Cue pill stayed after its timer was cancelled") { cue.visibility != View.VISIBLE }
            runner.runOnMainSync { (before.get() ?: live.homeApps.first())?.requestFocus() }
        }
    }

    // A thread still running a destroyed screen's work (a blocked fetch, say) holds that screen through
    // its task; name the plume frames of every live thread so the holder can be seen, not guessed.
    private fun plumeThreadFrames() = Thread.getAllStackTraces().mapNotNull { (thread, stack) ->
        val plume = stack.filter { it.className.startsWith("dev.plume") }.take(3)
        if (plume.isEmpty()) null else "${thread.name}@${thread.state}: " + plume.joinToString(" <- ")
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
        val plumeThreads = if (retained.size > 1) plumeThreadFrames() else emptyList()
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

    // Diagnostic only: a kept observer retaining its screen shows up here as a non-empty list naming
    // the listener class. Hidden-API restrictions may block some fields; report what is readable.
    private fun observerListenerDump(observer: ViewTreeObserver) = listOf(
        "mOnGlobalFocusListeners", "mOnGlobalLayoutListeners", "mOnPreDrawListeners", "mOnDrawListeners",
        "mOnScrollChangedListeners", "mOnTouchModeChangeListeners", "mOnWindowFocusListeners",
        "mOnWindowAttachListeners",
    ).joinToString(", ") { name ->
        try {
            val field = ViewTreeObserver::class.java.getDeclaredField(name)
            field.isAccessible = true
            // Some lists (global layout, pre-draw, scroll) are ViewTreeObserver.CopyOnWriteArray, not a
            // Collection: read its backing mData list instead.
            val raw = field.get(observer)
            val listeners = raw as? Collection<*> ?: raw?.javaClass?.getDeclaredField("mData")
                ?.apply { isAccessible = true }?.get(raw) as? Collection<*>
            when (listeners) {
                null -> "$name=n/a"
                else -> "$name=${listeners.size}" +
                    if (listeners.isEmpty()) "" else ":[${listeners.joinToString(",") { it?.javaClass?.name ?: "null" }}]"
            }
        } catch (t: Throwable) {
            "$name=n/a"
        }
    }

    /**
     * The global-focus listener must let go of its screen. The API 30 emulator gives each recreated
     * Activity a new window, so the kept window of an Android 12 TV is simulated by holding the old
     * Activity's observer past recreate(): if onDestroy did not remove the listener, the observer's
     * listener list keeps the old Activity alive here too.
     */
    private fun checkFocusListenerReleased(start: MainActivity): MainActivity {
        fun recreateOnce(old: MainActivity): MainActivity {
            val monitor = runner.addMonitor(MainActivity::class.java.name, null, false)
            try {
                runner.runOnMainSync { old.recreate() }
                var next: MainActivity? = null
                val until = SystemClock.uptimeMillis() + 10_000
                do {
                    next = monitor.waitForActivityWithTimeout(maxOf(1L, until - SystemClock.uptimeMillis())) as? MainActivity
                } while (next === old && SystemClock.uptimeMillis() < until)
                val rebuilt = checkNotNull(next) { "Focus-listener recreate did not produce a new activity" }
                await("Focus-listener recreated activity did not regain focus") {
                    rebuilt.hasWindowFocus() && !rebuilt.isDestroyed
                }
                return rebuilt
            } finally {
                runner.removeMonitor(monitor)
            }
        }

        // The caller still holds [start], so the screen asserted on is the next one, held only in this
        // helper's frame: this process is debuggable, so ART keeps every local alive until its method returns.
        fun captureAndRecreate(): Triple<MainActivity, WeakReference<MainActivity>, ViewTreeObserver> {
            val old = recreateOnce(start)
            val observerRef = AtomicReference<ViewTreeObserver>()
            runner.runOnMainSync { observerRef.set(old.window.decorView.viewTreeObserver) }
            return Triple(recreateOnce(old), WeakReference(old), observerRef.get())
        }

        val (next, dead, observer) = captureAndRecreate()
        val until = SystemClock.uptimeMillis() + 20_000
        var tries = 0
        while (SystemClock.uptimeMillis() < until) {
            tries++
            System.gc()
            System.runFinalization()
            System.gc()
            if (dead.get() == null) break
            // Allocation pressure, so a heap that is only waiting for its next trigger still collects.
            val pressure = ArrayList<ByteArray>()
            repeat(8) { pressure += ByteArray(1024 * 1024) }
            check(pressure.size == 8) { "pressure" }
            SystemClock.sleep(100)
        }
        val released = dead.get() == null
        // Failure-only evidence: tell a blocked io thread (its task captures the screen) from a
        // listener still sitting in the kept observer's lists, instead of guessing next time.
        val holder = if (released) "" else
            " plumeThreads=${plumeThreadFrames()} observerListeners=${observerListenerDump(observer)}"
        Log.i("RetentionCheck", "focusListenerReleased=$released tries=$tries observer=$observer$holder")
        check(released) {
            "Old activity retained by its kept window's focus listener after recreate + forced GC: tries=$tries observer=$observer$holder"
        }
        return next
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
        // Advisory only (plan §5 testing policy): emulator timings are logged, the limits are TV measures.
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

        checkRowResize(activity, homePackField)
        // Cells wider than the item cap: a wide single column and a 2-column grid. Tiles stop at a Largest tile, sit at
        // the start with the gap between them, leave the spare space after, and D-pad steps follow the cells.
        checkCappedItems(activity, homePackField, pack("""{"schema":1,"id":"classic","name":"T",
            "layout":{"type":"column","children":[
              {"component":"apps","items":"column","width":600,"height":400},
              {"component":"cards","width":"fill"}]}}"""), columns = 1)
        checkCappedItems(activity, homePackField, pack("""{"schema":1,"id":"classic","name":"T",
            "layout":{"type":"column","children":[
              {"component":"apps","items":"grid","columns":2,"width":640,"height":400},
              {"component":"cards","width":"fill"}]}}"""), columns = 2)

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

    /**
     * The vertical apps list (Rail, Wall) with 48 fixture apps: its clip reaches the block's room, which is the screen
     * edge on both packs, and never a sibling; the focused tile and the last tile after scrolling to the end, as drawn
     * (focus scale and rise applied), stay fully inside the clip. Restores the apps and focus on [tag] after.
     */
    private fun checkScrollEdge(live: MainActivity, pack: String, tag: String?) {
        val saved = AtomicReference<List<App>>()
        val fixture = List(48) { App("dev.plume.test.edge$it", "Edge fixture $it", Intent(), ColorDrawable(Color.WHITE)) }
        runner.runOnMainSync { saved.set(live.apps); live.apps = fixture; live.homeApps.renderApps() }
        // Window rect of a view as drawn: every matrix (scale, translation) up the tree, and the scroll offsets.
        fun drawn(v: View): Rect {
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
        fun clip(scroll: View): Rect {
            val o = Outline()
            scroll.outlineProvider.getOutline(scroll, o)
            val r = Rect()
            check(o.getRect(r)) { "ScrollEdge $pack: apps clip is not a rect" }
            val at = IntArray(2)
            scroll.getLocationInWindow(at)
            r.offset(at[0], at[1])
            return r
        }
        fun siblings(): Map<String, Rect> = linkedMapOf<String, View?>(
            "clock" to live.layout.clock.column,
            "topBar" to live.homeTop.bar,
            "cards" to live.homeCards.scroll.takeIf { pack != "wall" }, // Wall's cards are an overlay over the apps
        ).mapNotNull { (name, v) ->
            if (v == null || !v.isShown || v.width == 0) return@mapNotNull null
            val r = drawn(v)
            if (v is HorizontalScrollView) r.set(r.left + v.paddingLeft, r.top + v.paddingTop, r.right - v.paddingRight, r.bottom - v.paddingBottom)
            name to r
        }.toMap()
        fun overlap(a: Rect, b: Rect) = a.left < b.right && b.left < a.right && a.top < b.bottom && b.top < a.bottom
        // No tile's visible part (drawn rect inside the clip) lies over a sibling.
        fun checkTiles(state: String) = runner.runOnMainSync {
            val scroll = checkNotNull(live.layout.appScroll) { "ScrollEdge $pack: appScroll missing" }
            val c = clip(scroll)
            val host = checkNotNull(live.homeApps.host)
            val others = siblings()
            for (i in 0 until host.childCount) {
                val visible = Rect(drawn(host.getChildAt(i)))
                if (!visible.intersect(c)) continue
                for ((name, r) in others) check(!overlap(visible, r)) { "ScrollEdge $pack $state: tile $i visible $visible over $name $r" }
            }
        }
        // Focuses tile [index] and waits until its drawn rect stops moving (scroll and focus animation done).
        fun settle(index: Int): Rect {
            // Via a neighbour: a tile focused by the re-render before its first layout keeps scale 1 until focus moves.
            runner.runOnMainSync { live.homeApps.host!!.getChildAt(if (index == 0) 1 else index - 1).requestFocus() }
            runner.waitForIdleSync()
            runner.runOnMainSync { check(live.homeApps.host!!.getChildAt(index).requestFocus()) { "ScrollEdge $pack: tile $index took no focus" } }
            var last: Rect? = null
            var result = Rect()
            await("ScrollEdge $pack: tile $index did not settle") {
                val tile = live.homeApps.host!!.getChildAt(index)
                val now = drawn(tile)
                val done = live.currentFocus === tile && tile.scaleX > 1f && now == last
                last = now; result = now
                done
            }
            return result
        }
        try {
            runner.waitForIdleSync()
            val count = AtomicReference(0)
            runner.runOnMainSync {
                val scroll = checkNotNull(live.layout.appScroll) as ScrollView
                val c = clip(scroll)
                val decor = live.window.decorView
                count.set(live.homeApps.host!!.childCount)
                Log.i("ScrollEdge", "$pack clip=$c scroller=${drawn(scroll)} decor=${decor.width}x${decor.height} siblings=${siblings()}")
                check(kotlin.math.abs(c.bottom - decor.height) <= 1) { "ScrollEdge $pack: clip bottom ${c.bottom} is not the screen edge ${decor.height}" }
                // Along the scroll axis, inside the block's width (the side bleed is focus room, not this check's).
                val block = drawn(scroll.parent as View)
                val along = Rect(block.left, c.top, block.right, c.bottom)
                for ((name, r) in siblings()) check(!overlap(along, r)) { "ScrollEdge $pack: clip $along reaches over $name $r" }
                check(count.get() == fixture.size) { "ScrollEdge $pack: ${count.get()} tiles, expected ${fixture.size}" }
            }
            checkTiles("rest")
            val first = settle(0)
            val firstClip = AtomicReference<Rect>()
            runner.runOnMainSync { firstClip.set(clip(live.layout.appScroll!!)) }
            check(firstClip.get().contains(first)) { "ScrollEdge $pack: focused first tile $first outside clip ${firstClip.get()}" }
            val lastTile = settle(count.get() - 1)
            runner.runOnMainSync {
                val scroll = live.layout.appScroll!!
                val c = clip(scroll)
                Log.i("ScrollEdge", "$pack first=$first last=$lastTile clip=$c scrollY=${scroll.scrollY}")
                check(!scroll.canScrollVertically(1)) { "ScrollEdge $pack: not scrolled to the end at the last tile" }
                check(c.contains(lastTile)) { "ScrollEdge $pack: focused last tile $lastTile outside clip $c" }
            }
            checkTiles("end")
            // Edit and single-app move modes show appsTitle above the list: walking the whole list with real keys, no
            // tile may draw over it, and the focused tile stays inside the clip. Back ends the mode and the clip
            // returns to the block's room. endEdit saves the order, so the order prefs are put back after.
            val order = live.prefs.getString("order", null)
            val sort = live.prefs.getString("sort", null)
            for (once in listOf(false, true)) {
                val mode = if (once) "move" else "edit"
                runner.runOnMainSync {
                    val host = live.homeApps.host!!
                    live.homeApps.startEdit(if (once) host.getChildAt(0) else null, once)
                }
                runner.waitForIdleSync()
                fun checkTitle(step: String) = runner.runOnMainSync {
                    val title = checkNotNull(live.layout.appsTitle) { "ScrollEdge $pack: appsTitle missing" }
                    check(title.isShown && title.height > 0) { "ScrollEdge $pack $mode: appsTitle not shown" }
                    val t = drawn(title)
                    val scroll = live.layout.appScroll!!
                    val c = clip(scroll)
                    check(c.top >= t.bottom) { "ScrollEdge $pack $mode $step: clip $c reaches over appsTitle $t" }
                    val host = live.homeApps.host!!
                    for (i in 0 until host.childCount) {
                        val visible = Rect(drawn(host.getChildAt(i)))
                        if (visible.intersect(c)) check(!overlap(visible, t)) { "ScrollEdge $pack $mode $step: tile $i visible $visible over appsTitle $t" }
                    }
                    val focus = live.currentFocus
                    if (focus?.parent === host) check(c.contains(drawn(focus))) {
                        "ScrollEdge $pack $mode $step: focused tile ${drawn(focus)} outside clip $c"
                    }
                }
                checkTitle("start")
                val keys = listOf(KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_DPAD_UP)
                for (key in keys) {
                    var moved = true
                    var step = 0
                    while (moved) {
                        val before = AtomicReference<Int>()
                        runner.runOnMainSync { before.set(live.homeApps.host!!.indexOfChild(live.currentFocus)) }
                        runner.sendKeyDownUpSync(key)
                        runner.waitForIdleSync()
                        checkTitle("${KeyEvent.keyCodeToString(key)} $step")
                        runner.runOnMainSync { moved = live.homeApps.host!!.indexOfChild(live.currentFocus) != before.get() }
                        check(++step <= fixture.size) { "ScrollEdge $pack $mode: ${KeyEvent.keyCodeToString(key)} never stopped" }
                    }
                    // The end of the walk: focus settled, the focused tile fully inside the clip.
                    var focusRect = Rect()
                    var lastRect: Rect? = null
                    await("ScrollEdge $pack $mode: focus did not settle") {
                        val f = live.currentFocus!!
                        val now = drawn(f)
                        val done = now == lastRect && f.scaleX > 1f
                        lastRect = now; focusRect = now
                        done
                    }
                    runner.runOnMainSync {
                        val c = clip(live.layout.appScroll!!)
                        check(c.contains(focusRect)) { "ScrollEdge $pack $mode: settled focus $focusRect outside clip $c" }
                        Log.i("ScrollEdge", "$pack $mode ${KeyEvent.keyCodeToString(key)} steps=$step focus=$focusRect clip=$c title=${drawn(live.layout.appsTitle!!)}")
                    }
                }
                runner.sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
                runner.waitForIdleSync()
                runner.runOnMainSync {
                    check(!live.homeApps.editing) { "ScrollEdge $pack $mode: Back did not end the mode" }
                    check(live.layout.appsTitle?.isShown != true) { "ScrollEdge $pack $mode: appsTitle still shown" }
                    val scroll = live.layout.appScroll!!
                    val blockView = scroll.parent as View
                    val block = drawn(blockView)
                    val c = clip(scroll)
                    // Along the scroll axis the clip reaches the sibling above (a gap is room between them).
                    val column = blockView.parent as ViewGroup
                    val above = column.indexOfChild(blockView).takeIf { it > 0 }?.let { drawn(column.getChildAt(it - 1)).bottom }
                    check(c.top == (above ?: block.top) && kotlin.math.abs(c.bottom - live.window.decorView.height) <= 1) {
                        "ScrollEdge $pack $mode: clip $c after the mode is not the block's room (block $block)"
                    }
                }
                live.prefs.edit().putString("order", order).putString("sort", sort).commit()
            }
        } finally {
            runner.runOnMainSync {
                live.apps = saved.get()
                live.homeApps.renderApps()
                live.layout.appScroll?.scrollTo(0, 0)
            }
            runner.waitForIdleSync()
            runner.runOnMainSync {
                val host = live.homeApps.host
                val tile = host?.let { h -> (0 until h.childCount).map { h.getChildAt(it) }.firstOrNull { it.tag == tag } }
                (tile ?: live.homeApps.first())?.requestFocus()
            }
            await("ScrollEdge $pack: focus not restored") { live.currentFocus?.tag == tag }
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

    /**
     * Classic's apps row, built off screen with twelve apps, resized by one pixel across a rounding boundary: at box B the
     * first tiles carry a leftover pixel and the last does not, at B + 1 every tile has the next width up. The first tile
     * keeps its width both ways, so only a full check sees it (a rebuild: the base changed); at B + 2 only a leftover pixel
     * moves (a resize in place). Every tile must match its share after each resize.
     */
    private fun checkRowResize(activity: MainActivity, homePackField: java.lang.reflect.Field) {
        val pack = homePackField.get(activity) as dev.plume.theme.Pack
        val savedApps = activity.apps
        activity.apps = List(12) { App("dev.plume.test.resize$it", "Resize fixture $it", Intent(), ColorDrawable(Color.WHITE)) }
        try {
            val home = HomeBuilder.buildHome(activity, pack)
            val scroll = home.findViewById<View>(R.id.appScroll)
            check(scroll is HorizontalScrollView) { "Row resize: ${pack.id} apps are not a row" }
            val host = home.findViewById<ViewGroup>(R.id.appRow)
            val apps = AppRow(activity, host, scroll)
            apps.renderApps()
            val height = activity.window.decorView.height
            fun lay(width: Int) = repeat(2) { // the first layout resizes the box and the listener rebuilds, the second places the tiles
                home.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY))
                home.layout(0, 0, width, height)
            }
            fun inner() = scroll.width - scroll.paddingLeft - scroll.paddingRight
            val window = activity.window.decorView.width
            lay(window)
            val outside = window - inner() // the home's width around the row's box
            val gap = activity.dp(activity.look.space.gridGap)
            val across = apps.rowTiles()
            // B: leftover across - 1, so B + 1 has none and a base one higher; the first tile is base + 1 at both.
            val base = (inner() - gap * (across - 1)) / across - 1
            val b = gap * (across - 1) + across * base + across - 1
            for (box in listOf(b, b + 1, b + 2, b + 1, b)) { // a new base each way at b | b + 1, leftover pixels only at b + 2
                lay(box + outside)
                check(inner() == box) { "Row resize: box ${inner()} px, expected $box" }
                // The widths the row gives its tiles (their params): off screen, a rebuild during layout is placed later.
                val widths = (0 until host.childCount).map { host.getChildAt(it).layoutParams.width }
                val expected = List(widths.size) { dev.plume.home.shareWidth(box, across, gap, it) }
                Log.i("RowResize", "box=$box across=$across gap=$gap widths=${widths.take(across)}")
                check(widths == expected) { "Row resize: at $box px the tiles are ${widths.take(across + 1)}, expected ${expected.take(across + 1)}" }
            }
        } finally {
            activity.apps = savedApps
        }
    }

    /** Builds [pack] off screen with six apps, lays it out at the window size and checks the capped tiles (see checkGridPacks). */
    private fun checkCappedItems(activity: MainActivity, homePackField: java.lang.reflect.Field, pack: dev.plume.theme.Pack, columns: Int) {
        val savedPack = homePackField.get(activity)
        val savedApps = activity.apps
        homePackField.set(activity, pack)
        activity.apps = List(6) { App("dev.plume.test.cap$it", "Capped fixture $it", Intent(), ColorDrawable(Color.WHITE)) }
        try {
            val home = HomeBuilder.buildHome(activity, pack)
            val grid = home.findViewById<GridLayout>(R.id.appRow)
            val apps = AppRow(activity, grid, home.findViewById(R.id.appScroll))
            apps.renderApps()
            val width = activity.window.decorView.width
            val height = activity.window.decorView.height
            repeat(2) { // the first layout gives the box its width, the scroller's listener resizes the tiles, the second places them
                home.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY))
                home.layout(0, 0, width, height)
            }
            val gap = activity.dp(activity.look.space.gridGap)
            val max = (activity.dp(dev.plume.home.REF_ROW_DP) - gap * (dev.plume.home.LARGEST_TILES - 1)) / dev.plume.home.LARGEST_TILES
            val box = grid.width
            val tiles = (0 until grid.childCount).map { grid.getChildAt(it) }
            val label = "capped $columns-column"
            check(tiles.size == 6) { "$label: ${tiles.size} tiles" }
            val tileH = if (dev.plume.home.isBannerStyle(apps.iconStyle())) max * 9 / 16 else activity.dp(76)
            check((box - gap * (columns - 1)) / columns > max) { "$label: cell is not wider than the cap (box $box, max $max)" }
            tiles.forEachIndexed { i, t ->
                check(t.width == max && t.height == tileH) { "$label: tile $i is ${t.width}x${t.height} px, expected ${max}x$tileH" }
                val col = i % columns
                val row = i / columns
                check(t.left == col * (max + gap)) { "$label: tile $i left ${t.left}, expected ${col * (max + gap)}" }
                if (row > 0) check(t.top == tiles[i - columns].bottom + gap) { "$label: tile $i top ${t.top} not one gap under tile ${i - columns}" }
            }
            check(tiles.maxOf { it.right } < box) { "$label: no spare space after the tiles in a $box px box" }
            fun step(i: Int, key: Int) = apps.step(tiles[i], key)?.let { tiles.indexOf(it) } ?: -1
            for (i in tiles.indices) {
                val right = step(i, KeyEvent.KEYCODE_DPAD_RIGHT)
                val down = step(i, KeyEvent.KEYCODE_DPAD_DOWN)
                if (right >= 0) check(tiles[right].left > tiles[i].right && tiles[right].top == tiles[i].top) { "$label: Right from $i went to $right" }
                if (down >= 0) check(tiles[down].top > tiles[i].bottom && tiles[down].left == tiles[i].left) { "$label: Down from $i went to $down" }
                if (right >= 0) check(step(right, KeyEvent.KEYCODE_DPAD_LEFT) == i) { "$label: Left from $right did not return to $i" }
                if (down >= 0) check(step(down, KeyEvent.KEYCODE_DPAD_UP) == i) { "$label: Up from $down did not return to $i" }
                val expectRight = if (i % columns < columns - 1) i + 1 else -1
                check(right == expectRight) { "$label: Right from $i went to $right, expected $expectRight" }
                check(down == (if (i + columns < tiles.size) i + columns else -1)) { "$label: Down from $i went to $down" }
            }
            Log.i("CappedItems", "$label box=$box max=$max gap=$gap tiles=${tiles.map { "${it.left},${it.top} ${it.width}x${it.height}" }}")
        } finally {
            homePackField.set(activity, savedPack)
            activity.apps = savedApps
        }
    }

}
