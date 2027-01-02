package dev.plume

import android.app.Instrumentation
import android.content.Context
import android.content.Intent
import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.ViewTreeObserver
import android.widget.ImageView
import android.widget.TextView
import dev.plume.cue.CueTimers
import dev.plume.home.App
import dev.plume.home.AppPictures
import dev.plume.home.Baked
import dev.plume.home.Cards
import dev.plume.home.HomeBuilder
import dev.plume.home.ItemList
import dev.plume.home.ItemValues
import dev.plume.home.Mark
import dev.plume.home.Parts
import dev.plume.home.Prog
import dev.plume.home.findComponent
import dev.plume.home.focusRef
import dev.plume.home.wantDark
import dev.plume.home.itemView
import dev.plume.settings.closeLauncherSettings
import dev.plume.settings.openLauncherSettings
import dev.plume.settings.settings
import dev.plume.theme.Component
import dev.plume.theme.ThemeFile
import dev.plume.theme.themeSettingKey
import dev.plume.ui.CLEAR
import dev.plume.ui.FROSTED
import dev.plume.ui.dp
import dev.plume.wallpaper.loadWallpaper
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

/**
 * The two sample themes (board, desk: debug builds only) on a real Home. In light and dark they build. In light the
 * D-pad reaches every control within six presses with no dead end, holding OK opens a menu with Plume settings,
 * a setting changes the layout, survives a recreate, leaves the other theme alone and resets; a plain state updates
 * text and resets on a rebuild; ticks change text without a layout pass; zero, one and 25 apps; edit mode moves a
 * custom app item; mono icon style keeps Board's own item grey; long French and Arabic labels stay in their boxes;
 * font scale 1.3 and a right-to-left layout keep every control on screen; off, frosted and clear glass keep controls,
 * labels and onGlass/onInk colours; controls are labelled for TalkBack. Needs an emulator, no TV.
 * -e class dev.plume.ThemePartsCheck.
 */
class ThemePartsCheck(private val runner: Instrumentation) {
    private val context = runner.targetContext
    private val prefs = context.getSharedPreferences("home", Context.MODE_PRIVATE)
    private val partsField = MainActivity::class.java.getDeclaredField("parts").apply { isAccessible = true }
    private val appCache = MainActivity::class.java.getDeclaredField("APPS").apply { isAccessible = true }
    internal lateinit var home: MainActivity

    private val packs = listOf("board", "desk")
    private val bannerPkg = "dev.plume.test.parts0"
    private val longFrench = "Réglages Plume et applications favorites pour le téléviseur du salon"
    private val longArabic = "المؤقت والإدخالات والشبكة وإعدادات التلفزيون"

    /** One setting: its theme, state and second value, and a number that must differ once it is set. */
    private class Setting(val pack: String, val state: String, val value: String, val probe: ThemePartsCheck.() -> Float, val differs: (Float, Float) -> Boolean)

    private val settings = listOf(
        // Board: tiles get narrower, the controls move to the end side, the names go and the banner picture shows.
        Setting("board", "tile", "compact", { appTile()?.width?.toFloat() ?: -1f }) { a, b -> b < a },
        Setting("board", "side", "end", { controlsLeftOfApps() }) { a, b -> a == 1f && b == 0f },
        Setting("board", "names", "off", { appTile()?.height?.toFloat() ?: -1f }) { a, b -> b < a },
        Setting("board", "art", "banners", { appItemPictures() }) { a, b -> b > a },
        // Desk: a smaller clock, and the clock text at the centre instead of the start.
        Setting("desk", "size", "medium", { clockText()?.textSize ?: -1f }) { a, b -> b < a },
        Setting("desk", "side", "center", { clockLeft() }) { a, b -> b > a },
    )

    fun run(test: (String, () -> Unit) -> Unit) = session { tests(test) }

    /** Runs [body] with 12 fixture apps and a banner; every preference, the font scale and the banner are put back after it. */
    internal fun session(body: () -> Unit) {
        val saved = HashMap(prefs.all)
        val savedCache = appCache.get(null)
        val savedScale = shell("settings get system font_scale").trim()
        val bannerFile = AppPictures.file(context, bannerPkg, true)
        val savedBanner = bannerFile.takeIf { it.isFile }?.readBytes()
        try {
            writeBanner(bannerFile)
            runner.runOnMainSync { appCache.set(null, fixture(12)) }
            body()
        } finally {
            // Every step runs even when an earlier one throws (a Home that will not close must not leave the pack, font
            // scale or banner behind); the first failure is rethrown at the end.
            var failure: Throwable? = null
            fun step(body: () -> Unit) { try { body() } catch (e: Throwable) { if (failure == null) failure = e } }
            step { CueTimers.cancelTimer(context) }
            step { if (::home.isInitialized) finish() }
            step { shell(if (savedScale == "null" || savedScale.isEmpty()) "settings delete system font_scale" else "settings put system font_scale $savedScale") }
            step { runner.runOnMainSync { appCache.set(null, savedCache) } }
            step { if (savedBanner == null) bannerFile.delete() else bannerFile.writeBytes(savedBanner) }
            // Last, so a Home that is still closing cannot write over the restored values.
            step {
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
            failure?.let { throw it }
        }
    }

    private fun tests(test: (String, () -> Unit) -> Unit) {
        for (mode in listOf("light", "dark")) for (pack in packs) {
            open(pack, mode)
            test("$pack/$mode builds") { builds(pack) }
            // Neither theme has a rule for dark, so what follows cannot differ there.
            if (mode == "light") {
                test("$pack/$mode walk") { walk(pack) }
                test("$pack/$mode holdMenu") { holdMenus() }
                for (s in settings.filter { it.pack == pack }) test("$pack/${s.state} setting") { setting(s) }
                test("$pack/settings page changes and resets in place") { settingsPage(pack) }
                if (pack == "desk") {
                    test("desk/plain state updates text") { plainState() }
                    test("desk/ticks make no layout pass") { ticks() }
                    test("desk/inputs open, return and go") { inputs() }
                    test("desk/hidden items leave the counts and places") { hiddenItems() }
                    test("desk/focus never hides the item it is on") { focusHides() }
                } else {
                    test("board/zero one 12 and 25 apps") { appCounts() }
                    test("board/hidden banner is not built") { hiddenBanner() }
                    test("board/edit mode moves an item") { editMode() }
                    test("board/keys reach and leave Cue") { cueReach() }
                    test("board/hold actions run and return focus") { holdActions() }
                    test("board/mono icon style") { mono() }
                    test("board/custom item keeps its own fill and shadow") { ownItemFill() }
                }
                test("$pack/labels") { labels() }
                test("$pack/long text") { longText(pack) }
                test("$pack/font scale 1.3") { fontScale(pack) }
                test("$pack/right to left") { rightToLeft(pack) }
                test("$pack/glass styles") { glassStyles(pack) }
            }
            finish()
        }
        test("classic/text spacing") { open("classic", "light"); textSpacing(); finish() }
        test("atlas/wide settings keep the small Home in place") { wideSettings() }
        test("live/menu.open and item.started") { liveValues() }
        for (pack in listOf("classic", "board", "atlas")) test("$pack/appearance from settings in place") { appearanceStep(pack) }
        test("classic/appearance waits for what is open") { appearanceWaits() }
        test("classic/appearance from the wallpaper in place") { appearanceFromWallpaper() }
        test("atlas/setting back to wallpaper clears the show cover") { coverCleared() }
        test("sheet/all apps drawer") { sheetDrawer() }
    }

    /** Home shows [dark] everywhere the mode reaches, on the Activity and the Home tree it had. */
    private fun shows(dark: Boolean, same: MainActivity, content: View?) = home === same && !home.isDestroyed &&
        home.dark == dark && home.layout.content === content && home.glassShown?.first == home.look &&
        home.findViewById<TextView>(R.id.settingsTitle).currentTextColor == home.look.focusInk()

    /** The settings row steps light, dark, wallpaper, auto and back on one Activity: the row keeps focus, and Home its own after. */
    private fun appearanceStep(pack: String) {
        close()
        open(pack, "light")
        val same = home
        val content = main { home.layout.content }
        val root = main { home.findViewById<ViewGroup>(R.id.root) }
        val at = main { home.focusRef(home.currentFocus) }
        val wall = main { home.wallpaperLoad }
        runner.runOnMainSync { home.openLauncherSettings(R.string.theme) }
        await("Settings did not open") { home.currentFocus?.parent === home.settingsList }
        val rootChildren = main { root.childCount }
        val row = main { home.settingsList.indexOfChild(home.currentFocus) }
        fun step(code: Int, mode: String, dark: Boolean?) {
            key(code)
            await("$pack: $mode did not show in place") {
                prefs.getString("theme", null) == mode && shows(dark ?: home.wantDark(), same, content) &&
                    home.settingsScrim.visibility == View.VISIBLE && home.settingsList.indexOfChild(home.currentFocus) == row
            }
        }
        step(KeyEvent.KEYCODE_DPAD_RIGHT, "dark", true)
        step(KeyEvent.KEYCODE_DPAD_RIGHT, "wallpaper", null)
        step(KeyEvent.KEYCODE_DPAD_RIGHT, "auto", null)
        step(KeyEvent.KEYCODE_DPAD_LEFT, "wallpaper", null)
        step(KeyEvent.KEYCODE_DPAD_LEFT, "dark", true)
        step(KeyEvent.KEYCODE_DPAD_LEFT, "light", false)
        step(KeyEvent.KEYCODE_DPAD_RIGHT, "dark", true)
        check(main { root.childCount } == rootChildren) { "$pack: the mode added root views" }
        check(main { home.wallpaperLoad } == wall) { "$pack: the mode loaded the wallpaper again" }
        runner.runOnMainSync { home.closeLauncherSettings() }
        await("Settings did not close") { home.settingsScrim.visibility != View.VISIBLE && home.currentFocus != null }
        check(main { home.focusRef(home.currentFocus) } == at) { "$pack: focus is on ${main { home.focusRef(home.currentFocus) }}, not $at" }
        recreated { home.recreate() }
        check(main { home.dark && home.focusRef(home.currentFocus) == at }) { "$pack: a recreate lost the mode or the focus" }
    }

    /** The minute's check and a return to Home change the mode in place; open settings and All apps keep theirs until they close. */
    private fun appearanceWaits() {
        close()
        open("classic", "light")
        val same = home
        val content = main { home.layout.content }
        val at = main { home.focusRef(home.currentFocus) }
        fun want(mode: String) = check(prefs.edit().putString("theme", mode).commit())
        want("dark")
        main { home.themeTick.run() }
        check(main { shows(true, same, content) && home.focusRef(home.currentFocus) == at }) { "The minute's check did not change Home in place" }
        // Settings open.
        main { home.openLauncherSettings(R.string.theme) }
        want("light")
        main { home.themeTick.run() }
        check(main { home.dark }) { "Home changed under the open settings" }
        main { home.closeLauncherSettings() }
        check(main { shows(false, same, content) && home.focusRef(home.currentFocus) == at }) { "Closing the settings did not bring the light mode" }
        // All apps open: its buttons are made again for the next look.
        main { home.openAllApps() }
        val button = main { home.allAppsScreen.recentAppsButton }
        want("dark")
        main { home.themeTick.run() }
        check(main { !home.dark }) { "Home changed under All apps" }
        main { home.closeAllApps() }
        check(main { shows(true, same, content) && home.currentFocus != null }) { "Closing All apps did not bring the dark mode" }
        main { home.openAllApps() }
        check(main { home.allAppsScreen.recentAppsButton !== button && !button.isAttachedToWindow }) { "All apps kept a button of the light mode" }
        main { home.closeAllApps() }
        // Back from another screen.
        awaitHome()
        val from = main { home.focusRef(home.currentFocus) }
        val other = runner.startActivitySync(Intent(context, InputActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        await("Home did not pause") { !home.resumed }
        want("light")
        main { other.finish() }
        await("Coming back did not bring the light mode in place") { home.hasWindowFocus() && shows(false, same, content) }
        check(main { home.focusRef(home.currentFocus) } == from) { "Coming back moved focus" }
    }

    /** "Wallpaper" follows a dark and then a pale picture, each loaded once: the picture and the mode do not chase each other. */
    private fun appearanceFromWallpaper() {
        close()
        val files = listOf("Appearance dark.png" to Color.rgb(20, 20, 30), "Appearance pale.png" to Color.rgb(235, 235, 225)).map { (name, color) ->
            File(checkNotNull(context.getExternalFilesDir("wallpapers")), name).also { f ->
                val bmp = Bitmap.createBitmap(320, 180, Bitmap.Config.ARGB_8888).apply { eraseColor(color) }
                try { f.outputStream().use { check(bmp.compress(Bitmap.CompressFormat.PNG, 100, it)) } } finally { bmp.recycle() }
            }
        }
        try {
            open("classic", "wallpaper")
            for (glass in listOf("frosted", "clear", "off")) {
                check(prefs.edit().putString("glass_style", glass).commit())
                for ((i, f) in (files + files.first()).withIndex()) {
                    val dark = f === files.first()
                    val same = home
                    val content = main { home.layout.content }
                    val at = main { home.focusRef(home.currentFocus) }
                    check(prefs.edit().putString("wp_dark", "file:${f.name}").putString("wp_light", "file:${f.name}").commit())
                    val before = main { home.retainedWallpaper }
                    val load = main { home.loadWallpaper(); home.wallpaperLoad }
                    await("$glass/$i: Home did not follow the wallpaper in place") {
                        !home.wallpaperFadeRunning && home.retainedWallpaper !== before && home.retainedWallpaper?.choice == "file:${f.name}" && shows(dark, same, content)
                    }
                    SystemClock.sleep(300)
                    check(main { home.wallpaperLoad } == load) { "$glass/$i: the mode loaded the wallpaper again" }
                    check(main { home.focusRef(home.currentFocus) } == at) { "$glass/$i: focus moved" }
                    // Text over the picture: light on the dark one, dark on the pale one.
                    val ink = main { home.appsInk }
                    check((ink == Color.WHITE) == dark) { "$glass/$i: the text over the wallpaper is ${Integer.toHexString(ink)}" }
                }
            }
        } finally {
            close()
            files.forEach { it.delete() }
        }
    }

    /**
     * Changing Background from the selected show to the wallpaper in place drops the cover at once; a blocked cards
     * refresh keeps the seeded shows in place for both swaps.
     */
    private fun coverCleared() {
        close()
        val picture = File(context.cacheDir, "parts-cover.png")
        Bitmap.createBitmap(640, 360, Bitmap.Config.ARGB_8888).apply {
            eraseColor(Color.rgb(220, 120, 40))
            try { picture.outputStream().use { check(compress(Bitmap.CompressFormat.PNG, 100, it)) } } finally { recycle() }
        }
        val release = CountDownLatch(1)
        try {
            open("atlas", "light")
            await("The first cards refresh did not settle") { home.homeCards.watchKey != null }
            val drained = CountDownLatch(1)
            home.io.execute { drained.countDown() }
            check(drained.await(5, TimeUnit.SECONDS)) { "The cards refresh did not drain" }
            runner.runOnMainSync {
                home.homeCards.showWatchNext(Cards(emptyList(), null, listOf(
                    Prog("Cover show", "Episode 1", 25, "file://${picture.absolutePath}", null, "dev.plume.test.cover")
                )))
            }
            await("The show did not appear") { home.homeCards.watchList.isNotEmpty() }
            home.io.execute { release.await(10, TimeUnit.SECONDS) }
            inPlace { home.parts!!.setState("back", "show") }
            await("The show cover did not appear") { home.cover?.now != null }
            inPlace { home.parts!!.setState("back", "wallpaper") }
            await("The old show cover stayed after Background became wallpaper") { home.cover?.now == null }
        } finally {
            release.countDown()
            picture.delete()
        }
    }

    /**
     * Real text views from a small theme: letter spacing on plain, two-size, scrolling and ticking text, positive and
     * negative, 0 without the key; ticking text keeps its tabular digits.
     */
    private fun textSpacing() {
        fun text(text: String, attrs: String) = """{"type":"text","text":"$text","width":320,"height":40$attrs}"""
        val cases = listOf(
            0.08f to text("Plain positive", ""","spacing":0.08"""),
            -0.04f to text("Plain negative", ""","spacing":-0.04"""),
            0.1f to text("Two sizes positive", ""","size":[24,16],"spacing":0.1"""),
            -0.05f to text("Two sizes negative", ""","size":[24,16],"spacing":-0.05"""),
            0.06f to text("Scroll positive", ""","fit":"scroll","spacing":0.06"""),
            -0.06f to text("Scroll negative", ""","fit":"scroll","spacing":-0.06"""),
            0.12f to text("{clock.time}", ""","spacing":0.12"""),
            -0.07f to text("{clock.time}", ""","spacing":-0.07"""),
            0f to text("No spacing", ""),
        )
        val button = """{"type":"shape","width":48,"height":48,"label":"x","action":"openTimer"}""" // a theme needs something that takes focus
        val json = """{"schema":1,"id":"sp","name":"Sp","layout":{"type":"column","children":[${cases.joinToString(",") { it.second }},$button]}}"""
        val pack = ThemeFile.parse(json.toByteArray(), "sp", main { home.themeVocab() })
        val content = main { home.findViewById<ViewGroup>(android.R.id.content) }
        val realParts = main { home.parts }
        val parts = main { Parts(home, pack) }
        var built: View? = null
        try {
            main {
                setParts(parts)
                built = HomeBuilder.buildHome(home, pack, parts).also {
                    it.id = View.NO_ID // Home's own tree has this id
                    content.addView(it, ViewGroup.LayoutParams(1200, 600))
                }
                parts.start()
            }
            runner.waitForIdleSync()
            main {
                val views = collect(built!!) { it is TextView }.map { it as TextView }
                check(views.size == cases.size) { "Built ${views.size} text views, not ${cases.size}" }
                for ((i, case) in cases.withIndex()) {
                    val (want, _) = case
                    val v = views[i]
                    check(kotlin.math.abs(v.letterSpacing - want) < 1e-4f) { "Text $i (${v.text}) has letterSpacing ${v.letterSpacing}, not $want" }
                }
                for (v in views.subList(6, 8)) {
                    check(v.fontFeatureSettings == "tnum") { "Ticking text lost tnum: ${v.fontFeatureSettings}" }
                }
            }
        } finally {
            main {
                setParts(realParts)
                parts.stop()
                built?.let { content.removeView(it) }
            }
            main { home.homeApps.first()?.requestFocus() }
        }
    }

    /** A theme with a floating sheet for All apps and its own item: tiles carry the app's package, Back and Up come home. */
    private fun sheetDrawer() {
        close()
        open("classic", "light")
        val json = """{"schema":1,"id":"sheet","name":"Sheet","style":{"allApps":{"view":"sheet","open":"down","item":{"type":"stack","width":60,"height":60,
            "children":[{"type":"text","text":"{item.name}","size":12}]}}},"layout":{"type":"column","children":[
            {"component":"topBar"},{"component":"apps","width":"fill"}]}}"""
        val pack = ThemeFile.parse(json.toByteArray(), "sheet", main { home.themeVocab() })
        runner.runOnMainSync { home.showPack(pack) }
        awaitFocusedHome()
        main { home.openAllApps() }
        await("All apps did not open as a sheet") { home.allApps.visibility == View.VISIBLE && home.findViewById<ViewGroup>(R.id.allAppsGrid).childCount > 0 }
        val sheet = main {
            val parent = home.allApps.parent as ViewGroup
            val at = parent.indexOfChild(home.allApps)
            check(at > 0) { "All apps sheet has no surface" }
            parent.getChildAt(at - 1)
        }
        main {
            val lp = home.allApps.layoutParams as ViewGroup.MarginLayoutParams
            check(lp.leftMargin == home.dp(48) && lp.topMargin == home.dp(27)) { "All apps sheet has the wrong margins" }
            check(sheet.background != null && sheet.background !is Baked) { "All apps sheet drew a baked bitmap" }
            val grid = home.findViewById<ViewGroup>(R.id.allAppsGrid)
            for (i in 0 until grid.childCount) {
                val tag = grid.getChildAt(i).tag as? String
                check(tag != null && home.apps.any { it.pkg == tag }) { "Grid child $i has no app package tag" }
            }
        }
        key(KeyEvent.KEYCODE_BACK)
        await("Back did not close All apps") { home.allApps.visibility != View.VISIBLE && home.layout.content?.visibility == View.VISIBLE }
        main { check(sheet.background == null && sheet.parent == null) { "All apps sheet kept its surface after close" } }
        val from = main { home.homeApps.first()!!.also { it.requestFocus() }.tag }
        // Closing halfway through the opening motion still releases the sheet at once.
        val midway = main {
            home.openAllApps(below = true)
            val parent = home.allApps.parent as ViewGroup
            val at = parent.indexOfChild(home.allApps)
            check(at > 0) { "All apps sheet has no surface" }
            val surface = parent.getChildAt(at - 1)
            check(surface.background != null) { "All apps sheet had no background" }
            home.closeAllApps()
            check(surface.background == null && surface.parent == null) { "All apps sheet kept its surface when closed midway" }
            home.currentFocus
        }
        check(midway?.tag == from) { "Closing midway did not return focus to the app" }
        // A setting change rebuilds Home while All apps is open; closing still returns to the same app.
        main { home.openAllApps(below = true) }
        await("All apps did not open") { home.allApps.visibility == View.VISIBLE }
        main { home.refreshHome(home.dark) }
        main { home.closeAllApps() }
        check(main { home.currentFocus?.tag == from }) { "A setting change lost the app focus" }
        // A held Down opens All apps and stops there until it is released.
        val down = SystemClock.uptimeMillis()
        runner.sendKeySync(KeyEvent(down, down, KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_DOWN, 0))
        runner.waitForIdleSync()
        await("Down on the last line did not open All apps") { home.allApps.visibility == View.VISIBLE }
        val opened = main { home.currentFocus }
        runner.sendKeySync(KeyEvent(down, SystemClock.uptimeMillis(), KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_DOWN, 1))
        runner.waitForIdleSync()
        check(main { home.currentFocus === opened }) { "A held Down moved focus inside All apps" }
        runner.sendKeySync(KeyEvent(down, SystemClock.uptimeMillis(), KeyEvent.ACTION_UP, KeyEvent.KEYCODE_DPAD_DOWN, 0))
        runner.waitForIdleSync()
        // A held Up closes it once, restores the app, and stays there until released.
        val up = SystemClock.uptimeMillis()
        runner.sendKeySync(KeyEvent(up, up, KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_UP, 0))
        runner.waitForIdleSync()
        await("Up at the top did not go back to the app") { home.allApps.visibility != View.VISIBLE && home.currentFocus?.tag == from }
        val restored = main { home.currentFocus }
        runner.sendKeySync(KeyEvent(up, SystemClock.uptimeMillis(), KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_UP, 1))
        runner.waitForIdleSync()
        check(main { home.currentFocus === restored && home.currentFocus?.tag == from }) { "A held Up moved focus after All apps closed" }
        runner.sendKeySync(KeyEvent(up, SystemClock.uptimeMillis(), KeyEvent.ACTION_UP, KeyEvent.KEYCODE_DPAD_UP, 0))
        runner.waitForIdleSync()
    }

    /** A wide-settings theme keeps its new Home small beside the panel when a setting is changed on its own page. */
    private fun wideSettings() {
        open("atlas", "light")
        check(main { home.homePack.wideSettings && home.wide != null }) { "Atlas is not a wide-settings theme" }
        val same = home
        val root = main { home.findViewById<ViewGroup>(R.id.root) }
        val rootChildren = main { root.childCount }
        val oldContent = main { home.layout.content }
        val oldParts = main { home.parts!! }
        runner.runOnMainSync { home.openLauncherSettings(R.string.theme_pack) }
        await("Settings did not open") { home.settingsScrim.visibility == View.VISIBLE }
        val pageTitle = context.getString(R.string.theme_settings)
        val row = main {
            var v: View? = findText(home.settingsList, pageTitle)
            while (v != null && v.parent !== home.settingsList) v = v.parent as? View
            v
        }
        checkNotNull(row) { "Atlas: Theme has no Theme settings row" }
        key(KeyEvent.KEYCODE_DPAD_CENTER, on = row)
        await("Atlas theme settings page did not open") {
            home.settingsScrim.visibility == View.VISIBLE && home.findViewById<TextView>(R.id.settingsTitle).text.toString() == pageTitle
        }
        key(KeyEvent.KEYCODE_DPAD_RIGHT)
        await("Atlas setting did not change in place beside its panel") {
            home === same && home.parts !== oldParts && home.settingsScrim.visibility == View.VISIBLE &&
                home.findViewById<TextView>(R.id.settingsTitle).text.toString() == pageTitle &&
                home.layout.content?.scaleX?.let { it < 0.9f } == true
        }
        main {
            check(root.childCount == rootChildren) { "Atlas settings change added root views: ${root.childCount} vs $rootChildren" }
            check(oldContent?.parent == null && oldContent?.isAttachedToWindow != true) { "Atlas left the old Home attached" }
            val content = checkNotNull(home.layout.content)
            check(content.scaleX < 0.9f && content.scaleY < 0.9f) { "Atlas Home beside the panel is not small: ${content.scaleX}, ${content.scaleY}" }
        }
    }

    // --- Start and stop ---------------------------------------------------------------------------------------

    internal fun fixture(n: Int, label: (Int) -> String = { "Parts fixture $it" }) =
        List(n) { App("dev.plume.test.parts$it", label(it), Intent(), ColorDrawable(Color.WHITE)) }

    /** An uploaded banner for the first fixture app, wide enough for the row's size check. */
    private fun writeBanner(file: File) {
        file.parentFile?.mkdirs()
        val bmp = Bitmap.createBitmap(640, 360, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.rgb(200, 52, 92)) }
        try {
            check(AppPictures.save(file, bmp) { true }) { "Could not write the banner fixture" }
        } finally {
            bmp.recycle()
        }
    }

    /** A fresh Home on [pack]; settings of the sample themes are cleared first, so each run starts from the start values. */
    internal fun open(pack: String, mode: String) {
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

    internal fun awaitHome() {
        await("Home has no focus") { home.hasWindowFocus() && home.currentFocus != null && home.parts?.controls?.isNotEmpty() != false }
        SystemClock.sleep(300)
    }

    /** Home has focus, though its parts may only be All apps drawer items and it has no Home controls. */
    private fun awaitFocusedHome() {
        await("Home has no focus") { home.hasWindowFocus() && home.currentFocus != null }
        SystemClock.sleep(300)
    }

    /** Closes Home when one is open. */
    internal fun close() {
        if (::home.isInitialized && !home.isDestroyed) finish()
    }

    internal fun finish() {
        runner.runOnMainSync { home.activeMenu?.dismiss(); home.finish() }
        await("Home did not close") { home.isDestroyed }
    }

    /** Runs [change] (a setting of the theme) and returns once Home, built again in the same Activity, has focus where it was. */
    internal fun inPlace(change: () -> Unit) {
        val same = home
        val old = main { home.parts }
        val at = main { home.focusRef(home.currentFocus) }
        runner.runOnMainSync(change)
        check(main { home.parts } !== old) { "The setting did not build Home again" }
        awaitHome()
        check(home === same && !main { home.isDestroyed || home.isChangingConfigurations }) { "A setting made a new Activity" }
        check(main { home.focusRef(home.currentFocus) } == at) { "Focus is on ${main { home.focusRef(home.currentFocus) }}, not $at" }
        await("The crash count did not clear") { prefs.getInt("theme_fails", 0) == 0 }
    }

    /** Runs [change], which recreates Home, and returns once the new Home has focus. */
    internal fun recreated(change: () -> Unit) {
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

    internal fun builds(pack: String) {
        check(home.homePack.id == pack) { "Home shows ${home.homePack.id}, not $pack: the file was refused" }
        val parts = checkNotNull(main { home.parts }) { "$pack has no parts" }
        val controls = main { parts.controls.filter { it.isShown } }
        check(controls.isNotEmpty()) { "$pack shows no control" }
        check(main { home.currentFocus } != null) { "$pack has no first focus" }
        if (pack == "desk") check(main { parts.lists.size } == 2) { "desk has ${parts.lists.size} lists, not 2" }
    }

    /**
     * From the first focus, real keys: every shown view that takes focus is a state; Left/Right/Up/Down from each one
     * (put there directly) make a graph. Every control and every list's first item is within [presses], and no
     * focusable view is a dead end (a key that leaves it, whichever).
     */
    internal fun walk(pack: String, presses: Int = 6) {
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
        val far = must.filter { (dist[it] ?: Int.MAX_VALUE) > presses }
        check(far.isEmpty()) { "$pack: not reached within $presses presses: ${far.map { name(it) + "=" + dist[it] }} (reached ${dist.size})" }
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

    /**
     * A theme control's hold menu runs its rows: Clock & weather, Theme settings and Plume settings open their pages; a
     * control that opens a panel does so on hold OK. Closing the menu, settings or panel returns focus to the held control.
     */
    private fun holdActions() {
        val json = """{"schema":1,"id":"hold","name":"Hold","states":{"mode":{"values":["one","two"],"setting":{"title":"Mode","labels":["One","Two"]}}},"layout":{"type":"stack","children":[
            {"type":"column","width":"fill","height":"fill","padding":[48,48,48,48],"gap":8,"children":[
              {"type":"stack","id":"firstControl","width":200,"height":48,"action":"openPlumeSettings","label":"First",
                "children":[{"type":"text","text":"First"}]},
              {"type":"stack","id":"clockControl","width":200,"height":48,"action":"openPlumeSettings","label":"{clock.time}",
                "children":[{"type":"text","text":"{clock.time}"}]},
              {"type":"stack","id":"panelControl","width":200,"height":48,"action":"open:menu","label":"Open panel",
                "children":[{"type":"text","text":"Open panel"}]} ]},
            {"type":"stack","id":"menuPanel","panel":"menu","width":240,"height":120,"gravity":"center","children":[
              {"type":"stack","id":"closeControl","width":200,"height":48,"gravity":"center","action":"close","label":"Close",
                "children":[{"type":"text","text":"Close"}]} ]} ]}}"""
        val pack = ThemeFile.parse(json.toByteArray(), "hold", main { home.themeVocab() })
        val content = main { home.findViewById<ViewGroup>(android.R.id.content) }
        val realPack = main { home.homePack }
        val realParts = main { home.parts }
        val parts = main { Parts(home, pack) }
        var built: View? = null
        try {
            main {
                home.homePack = pack
                setParts(parts)
                built = HomeBuilder.buildHome(home, pack, parts).also {
                    it.id = View.NO_ID // Home's own tree has this id
                    content.addView(it, ViewGroup.LayoutParams(1200, 500))
                }
                parts.start()
            }
            val first = main { parts.controls.first { it.getTag(R.id.themePart) == "firstControl" } }
            val clock = main { parts.controls.first { it.getTag(R.id.themePart) == "clockControl" } }
            val panel = main { parts.controls.first { it.getTag(R.id.themePart) == "panelControl" } }
            val close = main { parts.controls.first { it.getTag(R.id.themePart) == "closeControl" } }
            await("The hold action controls did not show") { clock.width > 0 && panel.width > 0 }
            val clockRow = context.getString(R.string.section_clock_weather)
            val themeRow = context.getString(R.string.theme_settings)
            val plumeRow = context.getString(R.string.plume_settings)

            focus(first)
            hold()
            await("No hold menu on the first control") { home.activeMenu?.contentView?.hasWindowFocus() == true }
            val firstLabels = main { texts(home.activeMenu!!.contentView) }
            check(firstLabels == listOf(themeRow, plumeRow)) { "The first control menu has $firstLabels" }
            key(KeyEvent.KEYCODE_BACK)
            await("Back did not return focus to the first control") { home.activeMenu == null && home.hasWindowFocus() && first.isFocused }

            focus(clock)
            hold()
            await("No hold menu on the clock control") { home.activeMenu?.contentView?.hasWindowFocus() == true }
            val labels = main { texts(home.activeMenu!!.contentView) }
            check(labels.containsAll(listOf(clockRow, themeRow, plumeRow))) { "The clock control menu has $labels" }
            key(KeyEvent.KEYCODE_BACK)
            await("Back did not return focus to the held control") { home.activeMenu == null && home.hasWindowFocus() && clock.isFocused }

            fun actionRow(rowText: String, what: String) {
                focus(clock)
                main { home.lastSettings = 0 }
                hold()
                await("No hold menu on the clock control") { home.activeMenu?.contentView?.hasWindowFocus() == true }
                main {
                    val label = checkNotNull(findText(home.activeMenu!!.contentView, rowText)) { "The hold menu has no $rowText" }
                    var v: View? = label
                    while (v != null && !v.isClickable) v = v.parent as? View
                    checkNotNull(v) { "$rowText is not clickable" }.performClick()
                }
                await("$what did not open") {
                    home.settingsScrim.isShown && home.activeMenu == null &&
                        home.findViewById<TextView>(R.id.settingsTitle).text.toString() == rowText
                }
                main { home.closeLauncherSettings() }
                await("Closing $what did not return focus to the held control") {
                    !home.settingsScrim.isShown && home.activeMenu == null && home.hasWindowFocus() && clock.isFocused
                }
            }
            actionRow(clockRow, "Clock & weather")
            actionRow(themeRow, "Theme settings")
            actionRow(plumeRow, "Plume settings")

            focus(panel)
            hold()
            await("Holding OK did not open the panel") {
                parts.panel == "menu" && home.activeMenu == null && home.currentFocus === close
            }
            key(KeyEvent.KEYCODE_BACK)
            await("Back did not close the panel and return focus to the held control") {
                parts.panel == null && home.hasWindowFocus() && panel.isFocused
            }
        } finally {
            main {
                home.activeMenu?.dismiss()
                if (home.settingsScrim.visibility == View.VISIBLE) home.closeLauncherSettings()
                if (parts.panel != null) parts.closePanel()
                home.homePack = realPack
                setParts(realParts)
                parts.stop()
                built?.let { content.removeView(it) }
                home.homeApps.first()?.requestFocus()
            }
            await("The hold menu did not close") { home.activeMenu == null }
            await("Home did not get focus back") { home.currentFocus != null }
        }
    }

    // --- Once per theme ---------------------------------------------------------------------------------------

    /**
     * Sets the setting, as a user does: the value is stored under the theme's own key, Home is built again in place with the
     * layout changed, it stays after another recreate, the other theme starts at its start values, and putting the
     * first value back gives the first layout.
     */
    private fun setting(s: Setting) {
        val key = themeSettingKey(s.pack, s.state)
        val start = main { home.parts!!.state(s.state) }
        val before = s.probe(this)
        inPlace { home.parts!!.setState(s.state, s.value) }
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
        inPlace { home.parts!!.setState(s.state, start!!) }
        check(s.probe(this) == before) { "${s.state}: back at $start the layout is ${s.probe(this)}, not $before" }
        check(!prefs.contains(key)) { "${s.state}: back at $start still stores ${prefs.getString(key, null)}" }
    }

    /**
     * The theme's own settings page changes a value and resets in place, keeps its row and focus, and survives rapid
     * changes without adding root views or leaving the old Home attached.
     */
    private fun settingsPage(pack: String) {
        val same = home
        val root = main { home.findViewById<ViewGroup>(R.id.root) }
        val rootChildren = main { root.childCount }
        val states = main { home.homePack.states.settings() }
        check(states.isNotEmpty()) { "$pack has no settings" }
        val first = states.first()
        val start = main { home.parts!!.state(first.name) }
        val oldParts = main { home.parts!! }
        val oldContent = main { home.layout.content }
        val at = main { home.focusRef(home.currentFocus) }
        val pageTitle = context.getString(R.string.theme_settings)
        runner.runOnMainSync { home.openLauncherSettings(R.string.theme_pack) }
        await("Settings did not open") { home.settingsScrim.visibility == View.VISIBLE && home.currentFocus?.parent === home.settingsList }
        val row = main {
            var v: View? = findText(home.settingsList, pageTitle)
            while (v != null && v.parent !== home.settingsList) v = v.parent as? View
            v
        }
        checkNotNull(row) { "$pack: Theme has no Theme settings row" }
        key(KeyEvent.KEYCODE_DPAD_CENTER, on = row)
        await("Theme settings page did not open") {
            home.settingsScrim.visibility == View.VISIBLE &&
                home.findViewById<TextView>(R.id.settingsTitle).text.toString() == pageTitle &&
                home.currentFocus?.parent === home.settingsList
        }
        key(KeyEvent.KEYCODE_DPAD_RIGHT)
        val afterOne = main { home.parts!!.state(first.name) }
        await("${first.name} did not change in place on its page") {
            home === same && !home.isDestroyed && home.parts !== oldParts && afterOne != null && afterOne != start &&
                home.settingsScrim.visibility == View.VISIBLE &&
                home.findViewById<TextView>(R.id.settingsTitle).text.toString() == pageTitle &&
                home.settingsList.indexOfChild(home.currentFocus) == 0
        }
        check(prefs.getString(themeSettingKey(pack, first.name), null) == afterOne) { "$pack: ${first.name} was not stored" }
        val more = 4
        repeat(more) {
            runner.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_RIGHT)
            runner.waitForIdleSync()
        }
        val expected = first.values[((first.values.indexOf(afterOne) + more) % first.values.size)]
        await("Rapid setting changes did not land on $expected") {
            home === same && home.parts!!.state(first.name) == expected &&
                home.settingsScrim.visibility == View.VISIBLE &&
                home.settingsList.indexOfChild(home.currentFocus) == 0
        }
        main {
            check(root.childCount == rootChildren) { "Settings changes added root views: ${root.childCount} vs $rootChildren" }
            check(oldContent?.parent == null && oldContent?.isAttachedToWindow != true) { "The old Home is still attached" }
        }
        repeat(states.size) { key(KeyEvent.KEYCODE_DPAD_DOWN) }
        check(main { home.settingsList.indexOfChild(home.currentFocus) == states.size }) { "$pack: Reset row was not reached" }
        key(KeyEvent.KEYCODE_DPAD_CENTER)
        await("Reset did not return the page to the start settings in place") {
            home === same && !home.isDestroyed && home.settingsScrim.visibility == View.VISIBLE &&
                home.findViewById<TextView>(R.id.settingsTitle).text.toString() == pageTitle &&
                home.settingsList.indexOfChild(home.currentFocus) == 0 &&
                home.parts!!.pack.states.settings().all { home.parts!!.state(it.name) == it.values.first() } &&
                prefs.all.keys.none { it.startsWith("theme_set.$pack.") }
        }
        main { check(root.childCount == rootChildren) { "Reset added root views: ${root.childCount} vs $rootChildren" } }
        runner.runOnMainSync { home.closeLauncherSettings() }
        await("Settings did not close") { home.settingsScrim.visibility != View.VISIBLE && home.currentFocus != null }
        check(main { home.focusRef(home.currentFocus) } == at) { "$pack: closing settings did not restore Home focus" }
        // Rapid changes from Home: every step rebuilds in place, focus stays, and none of the old trees stay behind.
        val beforeRoot = main { root.childCount }
        val oldHome = main { home.layout.content }
        val partsBefore = main { home.parts!! }
        runner.runOnMainSync {
            repeat(8) {
                val p = home.parts
                if (p != null) {
                    val s = p.pack.states.settings().first()
                    val cur = p.state(s.name) ?: s.values.first()
                    p.setState(s.name, s.values[(s.values.indexOf(cur) + 1) % s.values.size])
                }
            }
            check(prefs.getInt("theme_fails", 0) == 1) { "$pack: in-place change was not counted before its first frame" }
        }
        awaitHome()
        val lastIndex = (8 % first.values.size)
        await("Rapid Home setting changes did not reach ${first.values[lastIndex]}") {
            home === same && home.parts !== partsBefore && home.parts!!.state(first.name) == first.values[lastIndex]
        }
        check(main { home.focusRef(home.currentFocus) } == at) { "$pack: rapid changes moved focus" }
        main {
            check(root.childCount == beforeRoot) { "Rapid changes added root views: ${root.childCount} vs $beforeRoot" }
            check(oldHome?.parent == null && oldHome?.isAttachedToWindow != true) { "Rapid changes left the old Home attached" }
        }
        if (lastIndex != 0) inPlace { home.parts!!.setState(first.name, first.values.first()) }
        // A value the state does not have changes nothing.
        val settled = main { home.parts!! }
        val stateNow = main { settled.state(first.name) }
        main { settled.setState(first.name, "not-a-value") }
        check(main { home.parts === settled && settled.state(first.name) == stateNow }) { "$pack: an invalid value changed Home" }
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
        main { home.parts!!.setState("note", "net") }
        await("The note did not change again") { texts(card) != before && home.parts!!.state("note") == "net" }
        recreated { home.recreate() }
        check(main { home.parts!!.state("note") } == "day") { "A plain state did not reset on a rebuild: ${main { home.parts!!.state("note") }}" }
        check(texts(card("noteCard")) == before) { "The note did not return to its first text after a rebuild" }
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

    internal fun setParts(p: Parts?) = partsField.set(home, p) // the setter is private; the check puts its own tree in for a while

    /**
     * Two lists of one source, built from a small theme of the test's own and set as Home's parts for the check, with items
     * hidden by a state (the engine's own path): the first list's label reads "place/count" of what shows. Hiding the others
     * puts the selected item first; hiding the selected one (while focus is elsewhere) leaves two items; showing again restores them. The second list
     * hides itself while it is empty (`empty`), at start and when all its items hide, and must come back each time.
     */
    private fun hiddenItems() {
        fun item(vararg rules: String) = """{"type":"stack","width":112,"height":72,"label":"{item.name}","when":[${rules.joinToString(",")}],
            "children":[{"type":"text","text":"{item.name}","size":14}]}"""
        fun hide(vararg tests: String) = """{"if":{${tests.joinToString(",")}},"set":{"visible":false}}"""
        fun list(id: String, label: String, item: String) = """{"type":"list","id":"$id","source":"inputs","items":"row","gap":12,"width":"fill","height":84,$label
            "when":[{"if":{"empty":true},"set":{"visible":false}}],"item":$item}"""
        val json = """{"schema":1,"id":"hid","name":"Hid","states":{"hide":{"values":["none","others","selected","second"]}},
            "layout":{"type":"column","children":[
            ${list("a", """"label":"{inputs.selected}/{inputs.count}",""", item(hide(""""hide":"others"""", """"selected":false"""), hide(""""hide":"selected"""", """"selected":true""", """"focused":false""")))},
            ${list("b", "", item(hide(""""hide":"second"""")))}]}}"""
        val pack = ThemeFile.parse(json.toByteArray(), "hid", main { home.themeVocab() })
        val content = main { home.findViewById<ViewGroup>(android.R.id.content) }
        val realParts = main { home.parts }
        val realSources = main { home.sources }
        val parts = main { Parts(home, pack) }
        var built: View? = null
        try {
            main {
                setParts(parts)
                home.sources = List(3) { App("input.parts$it", "HDMI ${it + 1}", Intent(android.provider.Settings.ACTION_SETTINGS), ColorDrawable(Color.WHITE)) }
                built = HomeBuilder.buildHome(home, pack, parts).also {
                    it.id = View.NO_ID // Home's own tree has this id
                    content.addView(it, ViewGroup.LayoutParams(1200, 500))
                }
                parts.start()
            }
            val (a, b) = main { parts.lists.toList() }
            fun label() = a.view.contentDescription?.toString() // reads only: on the main thread inside await
            fun shown(l: ItemList) = l.view.visibility == View.VISIBLE
            await("The lists did not show: ${a.count}, ${b.count}, ${shown(a)}, ${shown(b)}") { a.count == 3 && b.count == 3 && a.view.visibility == View.VISIBLE && b.view.visibility == View.VISIBLE && a.first()!!.width > 0 }
            focus(main { a.viewFor("input.parts2")!! })
            await("The third input was not 3/3: ${label()}") { label() == "3/3" }
            main { parts.setState("hide", "others") }
            await("The hidden inputs were counted: ${label()}") { a.count == 1 && a.selected == 1 && label() == "1/1" }
            main { parts.setState("hide", "none") }
            await("The inputs did not come back: ${label()}") { a.count == 3 && a.selected == 3 && label() == "3/3" }
            // Focus leaves for a control, so the selected input stays selected and hides (a rule that hid it while focused would loop).
            focus(main { realParts!!.controls.first { it.isShown } })
            main { parts.setState("hide", "selected") }
            await("The hidden selected input still had a place: ${label()}") { a.count == 2 && a.selected == null && label() == null }
            main { parts.setState("hide", "none") }
            await("The selected input did not come back: ${label()}") { a.count == 3 && a.selected == 3 && label() == "3/3" }
            // The second list shares the first one's numbers, which do not change when only its own items hide or show.
            main { parts.setState("hide", "second") }
            await("The emptied second list stayed: ${b.count}, ${shown(b)}") { b.count == 0 && b.view.visibility == View.GONE }
            main { parts.setState("hide", "none") }
            await("The second list did not come back: ${b.count}, ${shown(b)}") { b.count == 3 && b.view.visibility == View.VISIBLE }
        } finally {
            main {
                setParts(realParts)
                parts.stop()
                built?.let { content.removeView(it) }
                home.sources = realSources
            }
            main { home.homeApps.first()?.requestFocus() }
        }
    }

    /**
     * A text bound to menu.open reads true while a hold menu is open and false after Back; in a shows item item.started
     * is true for a show with progress and false for one without.
     */
    private fun liveValues() {
        close()
        open("classic", "light")
        await("The first cards refresh did not settle") { home.homeCards.watchKey != null }
        val drained = CountDownLatch(1)
        home.io.execute { drained.countDown() }
        check(drained.await(5, TimeUnit.SECONDS)) { "The cards refresh did not drain" }
        runner.runOnMainSync {
            home.homeCards.showWatchNext(Cards(emptyList(), null, listOf(
                Prog("Started", "Episode 1", 25, null, null, null),
                Prog("New", "Episode 2", 0, null, null, null),
            )))
        }
        val json = """{"schema":1,"id":"live","name":"Live","layout":{"type":"column","gap":8,"children":[
            {"type":"text","text":"menu {menu.open}","size":16},
            {"type":"stack","width":160,"height":48,"action":"openPlumeSettings","label":"Hold","children":[
              {"type":"text","text":"Hold","size":16}]},
            {"type":"list","id":"shows","source":"shows","items":"row","gap":8,"height":72,"item":{
              "type":"stack","width":200,"height":64,"label":"{item.name}","children":[
                {"type":"text","text":"{item.name} {item.started}","size":14}]}},
            {"component":"cards","width":"fill"}]}}"""
        val pack = ThemeFile.parse(json.toByteArray(), "live", main { home.themeVocab() })
        val content = main { home.findViewById<ViewGroup>(android.R.id.content) }
        val realParts = main { home.parts }
        val parts = main { Parts(home, pack) }
        var built: View? = null
        try {
            main {
                setParts(parts)
                built = HomeBuilder.buildHome(home, pack, parts).also {
                    it.id = View.NO_ID
                    content.addView(it, ViewGroup.LayoutParams(1200, 500))
                }
                parts.start()
            }
            await("The test Home did not lay out") { built!!.width > 0 }
            await("The live values did not show") {
                "menu false" in texts(built!!) && "Started true" in texts(built!!) && "New false" in texts(built!!)
            }
            val anchor = main { parts.controls.single() }
            focus(anchor)
            hold()
            await("The hold menu did not open") { home.activeMenu?.contentView?.hasWindowFocus() == true }
            await("menu.open did not turn true with the menu open") { "menu true" in texts(built!!) }
            key(KeyEvent.KEYCODE_BACK)
            await("Back did not close the menu") { home.activeMenu == null && home.hasWindowFocus() }
            await("menu.open did not turn false after Back") { "menu false" in texts(built!!) }
        } finally {
            main {
                home.activeMenu?.dismiss()
                setParts(realParts)
                parts.stop()
                built?.let { content.removeView(it) }
            }
            main { home.homeApps.first()?.requestFocus() }
        }
    }

    /**
     * Items whose own rules hide them once focused, or once selected: hiding the focused one would move focus to the next,
     * which hides too, without end. The focused item stays; its children still follow focus, and a state still hides it.
     */
    private fun focusHides() {
        val json = """{"schema":1,"id":"loop","name":"Loop","states":{"rule":{"values":["focused","selected","all"]}},
            "layout":{"type":"list","id":"a","source":"inputs","items":"row","gap":12,"item":{"type":"stack","width":112,"height":72,
            "label":"{item.name}","when":[{"if":{"rule":"focused","focused":true},"set":{"visible":false}},
            {"if":{"rule":"selected","selected":true},"set":{"visible":false}},{"if":{"rule":"all"},"set":{"visible":false}}],
            "children":[{"type":"text","text":"{item.name}","visible":false,"when":[{"if":{"focused":true},"set":{"visible":true}}]}]}}}"""
        val pack = ThemeFile.parse(json.toByteArray(), "loop", main { home.themeVocab() })
        val content = main { home.findViewById<ViewGroup>(android.R.id.content) }
        val realParts = main { home.parts }
        val realSources = main { home.sources }
        val parts = main { Parts(home, pack) }
        var built: View? = null
        try {
            main {
                setParts(parts)
                home.sources = List(3) { App("input.parts$it", "HDMI ${it + 1}", Intent(android.provider.Settings.ACTION_SETTINGS), ColorDrawable(Color.WHITE)) }
                built = HomeBuilder.buildHome(home, pack, parts).also {
                    it.id = View.NO_ID // Home's own tree has this id
                    content.addView(it, ViewGroup.LayoutParams(1200, 500))
                }
                parts.start()
            }
            val list = main { parts.lists.single() }
            await("The inputs did not show") { list.count == 3 && list.first()!!.width > 0 }
            val items = main { List(3) { list.viewFor("input.parts$it")!! } }
            for (rule in listOf("focused", "selected")) {
                main { parts.setState("rule", rule) }
                for (v in items) {
                    focus(v)
                    main {
                        check(v.isFocused && v.isShown) { "$rule: ${name(v)} hid itself under focus" }
                        val lit = items.filter { texts(it).isNotEmpty() }
                        check(lit == listOf(v)) { "$rule: the focused text shows on ${lit.map { name(it) }}, not on ${name(v)}" }
                    }
                }
            }
            main { parts.setState("rule", "all") }
            await("A state did not hide the focused item") { list.count == 0 && home.currentFocus.let { it != null && it !in items } }
        } finally {
            main {
                setParts(realParts)
                parts.stop()
                built?.let { content.removeView(it) }
                home.sources = realSources
            }
            main { home.homeApps.first()?.requestFocus() }
        }
    }

    /** Zero, one, 12 and 25 apps: the controls stay reachable, the last app takes focus and ends on screen, and Right stays on it. */
    private fun appCounts() {
        for (n in listOf(0, 1, 12, 25)) {
            showApps(n)
            val control = main { home.parts!!.controls.first { it.isShown } }
            focus(control)
            if (n > 0) rightStaysOnLast(n) // the network control is above and further right
        }
    }

    private fun showApps(n: Int) {
        runner.runOnMainSync { val apps = fixture(n); appCache.set(null, apps); home.apps = apps; home.homeApps.renderApps() }
        await("$n apps did not show") {
            val h = home.homeApps.host
            (h?.childCount ?: 0) == n && (n == 0 || h!!.getChildAt(0).isLaidOut)
        }
        runner.waitForIdleSync()
    }

    /** With [n] apps on a grid the last one is on screen, and Right stays on it, also below a top bar and in a short row. */
    internal fun rightStaysOnLast(n: Int) {
        if (home.homeApps.host?.childCount != n) showApps(n)
        val last = main { home.homeApps.host!!.getChildAt(n - 1) }
        focus(last)
        check(main { insideScreen(last) }) { "$n apps: the last app is off screen" }
        key(KeyEvent.KEYCODE_DPAD_RIGHT)
        SystemClock.sleep(300)
        check(main { last.isFocused }) { "$n apps: Right left the last app for ${main { home.currentFocus?.let(::name) }}" }
    }

    /** Board has no top bar: Up from an app reaches the Cue pill, and Down leaves it for another home view. */
    private fun cueReach() {
        runner.runOnMainSync { val apps = fixture(12); appCache.set(null, apps); home.apps = apps; home.homeApps.renderApps() }
        await("12 apps did not show") { home.homeApps.host?.childCount == 12 }
        try {
            CueTimers.startTimer(context, 90_000)
            await("The timer did not show on Cue") { home.isl.cue.isShown }
            focus(main { home.homeApps.host!!.getChildAt(2) })
            for (i in 0 until 3) if (!main { home.isl.cue.isFocused }) key(KeyEvent.KEYCODE_DPAD_UP)
            await("Up from an app did not reach Cue") { home.isl.cue.isFocused }
            key(KeyEvent.KEYCODE_DPAD_DOWN)
            await("Down did not leave Cue") { home.currentFocus.let { it != null && it !== home.isl.cue } }
        } finally {
            CueTimers.cancelTimer(context)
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
        await("Move did not pick the item up") {
            home.activeMenu == null && home.homeApps.grabbed === tile && home.hasWindowFocus() && home.currentFocus === tile
        }
        val at = main { home.homeApps.host!!.indexOfChild(tile) }
        key(KeyEvent.KEYCODE_DPAD_RIGHT)
        await("The item did not move one place") { home.homeApps.host!!.indexOfChild(tile) == at + 1 }
        key(KeyEvent.KEYCODE_BACK)
        await("Back did not end the edit") { !home.homeApps.editing }
    }

    /** Mono icon style on Board's own app item: the mark keeps its greyscale filter at rest and when focused. */
    private fun mono() {
        val saved = prefs.getString("icon_style", null)
        try {
            prefs.edit().putString("icon_style", "mono").commit()
            runner.runOnMainSync { home.homeApps.renderApps() }
            await("Board's apps did not render in mono") {
                val host = home.homeApps.host
                host != null && host.childCount == 12 && host.getChildAt(0).isLaidOut && home.homeApps.iconStyle() == "mono"
            }
            val rest = checkNotNull(appItemPicture()) { "Board's custom app item has no picture" }
            check(rest.colorFilter != null) { "Mono style lost its greyscale filter on Board's custom app item" }
            focus(main { home.homeApps.host!!.getChildAt(0) })
            val focused = checkNotNull(appItemPicture()) { "Board's custom app item has no picture while focused" }
            check(focused.colorFilter != null) { "Mono style lost its greyscale filter when Board's item was focused" }
        } finally {
            prefs.edit().apply { if (saved == null) remove("icon_style") else putString("icon_style", saved) }.commit()
            if (::home.isInitialized && !home.isDestroyed) runner.runOnMainSync { home.homeApps.renderApps() }
        }
    }

    /** An item whose root is a shape with a fixed fill and a shadow: focus styling must leave its fill and elevation alone. */
    private fun ownItemFill() {
        val fill = 0xFF336699.toInt()
        val json = """{"schema":1,"id":"t","name":"T","layout":{"type":"column","children":[
            {"component":"apps","items":"grid","columns":3,"width":320,"height":200,
             "item":{"type":"shape","width":100,"height":100,"fill":"#336699","shadow":8}}]}}"""
        val pack = ThemeFile.parse(json.toByteArray(), "t", main { home.themeVocab() })
        val node = checkNotNull(pack.layout.findComponent(Component.APPS)?.item) { "Test item missing" }
        val content = main { home.findViewById<ViewGroup>(android.R.id.content) }
        val item = main {
            val values = ItemValues("k", "Name", Mark(ColorDrawable(Color.WHITE), false))
            home.itemView(Parts(home, pack), node, values, 0, { false }) {}.also { content.addView(it, ViewGroup.LayoutParams(200, 200)) }
        }
        try {
            val shadow = main { item.elevation }
            check(shadow > 0f) { "The item's own shadow was lost: $shadow" }
            fun intact(when_: String) = main {
                val bg = item.background as? GradientDrawable
                check(bg?.color?.defaultColor == fill) { "The item's fill was replaced $when_: ${item.background}" }
                check(item.elevation == shadow) { "The item's shadow changed $when_: ${item.elevation}" }
            }
            intact("by itemView")
            focus(item)
            intact("by focus")
            main { item.clearFocus(); content.requestFocus() }
            await("The item kept focus") { !item.isFocused }
            SystemClock.sleep(300)
            intact("by unfocus")
        } finally {
            main { content.removeView(item) }
        }
    }

    /** Long French and Arabic labels in Board's custom app item and Desk's input list stay in their boxes. */
    private fun longText(pack: String) {
        if (pack == "board") {
            val apps = fixture(12) { i ->
                when (i) {
                    0 -> longFrench
                    1 -> longArabic
                    else -> "Parts fixture $i"
                }
            }
            runner.runOnMainSync { home.apps = apps; home.homeApps.renderApps() }
            await("Long app names did not show") {
                val h = home.homeApps.host
                h != null && h.childCount == 12 && h.getChildAt(0).isLaidOut
            }
            runner.waitForIdleSync()
            focus(main { home.parts!!.controls.first { it.isShown } }) // an unfocused tile is unscaled, so its layout box is its box
            runner.waitForIdleSync()
            main {
                val host = home.homeApps.host!!
                for (i in 0..1) {
                    val tile = host.getChildAt(i)
                    val name = apps[i].label
                    check(tile.contentDescription?.toString() == name) { "App $i lost its long name" }
                    val label = collect(tile) { it is TextView && it.isShown && (it as TextView).text.toString() == name }
                        .firstOrNull() as? TextView
                    checkNotNull(label) { "App $i did not render its ${name.length}-character name" }
                    check(label.ellipsize != null || label.maxLines > 1) { "App $i long name would clip instead of ellipsize" }
                    checkInside(label, tile, "App $i long name")
                }
                val off = home.parts!!.controls.filter { it.isShown && !insideScreen(it) }.map { name(it) }
                check(off.isEmpty()) { "Long app names pushed controls off the screen: $off" }
            }
            labels()
        } else {
            val long = App("input.parts0", longFrench, Intent(android.provider.Settings.ACTION_SETTINGS), ColorDrawable(Color.WHITE))
            val arabic = App("input.parts1", longArabic, Intent(android.provider.Settings.ACTION_SETTINGS), ColorDrawable(Color.WHITE))
            runner.runOnMainSync {
                home.sources = listOf(long, arabic)
                home.parts!!.lists.forEach { it.render() }
                home.parts!!.changed("inputs")
            }
            val list = main { home.parts!!.lists.first { it.key == "inputList" } }
            await("Long input names did not show") { list.count == 2 && list.view.isShown && list.first()!!.width > 0 }
            runner.waitForIdleSync()
            main {
                for (app in listOf(long, arabic)) {
                    val item = checkNotNull(list.viewFor(app.pkg)) { "No input item for ${app.pkg}" }
                    val name = app.label
                    check(item.contentDescription?.toString() == name) { "${app.pkg} lost its long name" }
                    val label = collect(item) { it is TextView && it.isShown && (it as TextView).text.toString() == name }
                        .firstOrNull() as? TextView
                    checkNotNull(label) { "${app.pkg} did not render its ${name.length}-character name" }
                    check(label.ellipsize != null || label.maxLines > 1) { "${app.pkg} long name would clip instead of ellipsize" }
                    checkInside(label, item, "${app.pkg} long name")
                }
                val off = home.parts!!.controls.filter { it.isShown && !insideScreen(it) }.map { name(it) }
                check(off.isEmpty()) { "Long input names pushed controls off the screen: $off" }
            }
            runner.runOnMainSync {
                home.sources = emptyList()
                home.parts!!.lists.forEach { it.render() }
                home.parts!!.changed("inputs")
            }
        }
    }

    /**
     * Off, frosted and clear glass on a picture backdrop: Home builds, controls and labels stay on screen, the stored
     * value is the active glass, and a control's onGlass text turns to onInk while it is focused.
     */
    private fun glassStyles(pack: String) {
        val savedGlass = prefs.getString("glass_style", null)
        val savedLight = prefs.getString("wp_light", null)
        val savedDark = prefs.getString("wp_dark", null)
        try {
            prefs.edit().putString("wp_light", "bing").putString("wp_dark", "bing").commit()
            for (style in listOf("off", "frosted", "clear")) {
                prefs.edit().putString("glass_style", style).commit()
                recreated { home.recreate() }
                val expected = when (style) {
                    "off" -> null
                    "frosted" -> FROSTED
                    else -> CLEAR
                }
                val id = main { home.homePack.id }
                check(id == pack) { "$pack/$style: Home shows $id" }
                val active = main { home.look.glass.active }
                check(active == expected) { "$pack/$style: the active glass is $active, not $expected" }
                check(main { home.parts!!.controls.any { it.isShown } && home.currentFocus != null }) { "$pack/$style: Home has no control or focus" }
                check(onScreen()) { "$pack/$style: a control or item leaves the screen" }
                labels()
                val (control, text) = checkNotNull(controlText()) { "$pack/$style: no unfocused control shows text" }
                val rest = main { text.currentTextColor }
                val fg = main { home.fg }
                check(rest == fg) { "$pack/$style: onGlass text is ${Integer.toHexString(rest)}, not ${Integer.toHexString(fg)}" }
                focus(control)
                runner.waitForIdleSync()
                val lit = main { text.currentTextColor }
                // onInk can equal the light theme's fg when the measured ink is white.
                check(lit == Color.WHITE || lit == 0xFF111214.toInt()) { "$pack/$style: focused text is ${Integer.toHexString(lit)}, not onInk" }
            }
        } finally {
            prefs.edit().apply {
                if (savedGlass == null) remove("glass_style") else putString("glass_style", savedGlass)
                if (savedLight == null) remove("wp_light") else putString("wp_light", savedLight)
                if (savedDark == null) remove("wp_dark") else putString("wp_dark", savedDark)
            }.commit()
        }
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

    /** Pictures shown in Board's first app item: its icon alone, or with the banner picture over it. */
    private fun appItemPictures(): Float = main {
        val tile = home.homeApps.host?.takeIf { it.childCount > 0 }?.getChildAt(0) ?: return@main 0f
        collect(tile) { it is ImageView && it.isShown && it.drawable != null }.size.toFloat()
    }

    /**
     * Board's banner picture is hidden at the start value of `art`, so it must not be made then. The first fixture app has a
     * banner: with `art` = banners one more picture shows, else the first check would pass for nothing.
     */
    private fun hiddenBanner() {
        fun hiddenWithPicture() = main {
            val tile = home.homeApps.host!!.getChildAt(0)
            collect(tile) { it is ImageView && !it.isShown && it.drawable != null }.size
        }
        val start = main { home.parts!!.state("art") }!!
        val shown = appItemPictures()
        check(hiddenWithPicture() == 0) { "a hidden banner view still holds its picture" }
        inPlace { home.parts!!.setState("art", "banners") }
        check(appItemPictures() > shown) { "art=banners shows no banner: the fixture banner is missing" }
        inPlace { home.parts!!.setState("art", start) }
    }

    private fun appItemPicture(): ImageView? = main {
        val tile = home.homeApps.host?.takeIf { it.childCount > 0 }?.getChildAt(0) ?: return@main null
        collect(tile) { it is ImageView && it.isShown && it.drawable != null }.firstOrNull() as? ImageView
    }

    /** The first shown, unfocused control that contains shown text, with that text. Main thread. */
    private fun controlText(): Pair<View, TextView>? = main {
        home.parts!!.controls.filter { it.isShown && !it.isFocused }.firstNotNullOfOrNull { c ->
            collect(c) { it is TextView && it.isShown && (it as TextView).text.isNotBlank() }
                .map { it as TextView }.firstOrNull()?.let { c to it }
        }
    }

    /** Every shown control and list item lies inside the screen. */
    private fun onScreen(): Boolean = main {
        val parts = home.parts!!
        val items = parts.lists.flatMap { list -> collect(list.view) { it.getTag(R.id.themePart) is String } }
        (parts.controls + items).filter { it.isShown }.all { insideScreen(it) }
    }

    /** [v]'s box lies inside [parent]'s box (one pixel of rounding) and inside the screen. Main thread. */
    internal fun checkInside(v: View, parent: View, what: String) {
        val a = IntArray(2)
        val b = IntArray(2)
        v.getLocationInWindow(a)
        parent.getLocationInWindow(b)
        check(a[0] >= b[0] - 1 && a[1] >= b[1] - 1 && a[0] + v.width <= b[0] + parent.width + 1 && a[1] + v.height <= b[1] + parent.height + 1) {
            "$what leaves its box (${a[0]},${a[1]} ${v.width}x${v.height} outside ${b[0]},${b[1]} ${parent.width}x${parent.height})"
        }
        check(insideScreen(v)) { "$what leaves the screen" }
    }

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

    internal fun insideScreen(v: View): Boolean {
        val at = IntArray(2)
        v.getLocationInWindow(at)
        val decor = home.window.decorView
        return at[0] >= -2 && at[1] >= -2 && at[0] + v.width <= decor.width + 2 && at[1] + v.height <= decor.height + 2
    }

    private fun offscreen() = main { home.parts!!.controls.filter { it.isShown && !insideScreen(it) }.map { name(it) } }

    internal fun card(id: String): View = home.parts!!.controls.first { it.getTag(R.id.themePart) == id }

    internal fun name(v: View): String = v.contentDescription?.toString() ?: (v.getTag(R.id.themePart) as? String) ?: v.javaClass.simpleName

    /** Every view under [root] (and [root]) that [match]es. Main thread. */
    internal fun collect(root: View, match: (View) -> Boolean): List<View> {
        val out = ArrayList<View>()
        fun walk(v: View) {
            if (match(v)) out += v
            (v as? ViewGroup)?.let { g -> for (i in 0 until g.childCount) walk(g.getChildAt(i)) }
        }
        walk(root)
        return out
    }

    /** The texts shown under [root]. Main thread. */
    internal fun texts(root: View): List<String> =
        collect(root) { it is TextView && it.isShown && it.text.isNotBlank() }.map { (it as TextView).text.toString() }

    internal fun findText(root: View, text: String): View? = collect(root) { it is TextView && it.text.toString() == text }.firstOrNull()

    internal fun layoutPasses(during: () -> Unit): Int {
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

    internal fun shell(command: String): String =
        ParcelFileDescriptor.AutoCloseInputStream(runner.uiAutomation.executeShellCommand(command)).use { String(it.readBytes()) }

    internal fun focus(v: View) {
        main { v.requestFocus() }
        await("${name(v)} did not take focus") { v.isFocused }
        SystemClock.sleep(120)
    }

    /** Puts [on] in focus first when given. */
    internal fun key(code: Int, on: View? = null) {
        on?.let { focus(it) }
        runner.sendKeyDownUpSync(code)
        runner.waitForIdleSync()
    }

    /** OK held: down, a key repeat, up, like a remote that repeats. */
    internal fun hold() {
        val t = SystemClock.uptimeMillis()
        runner.sendKeySync(KeyEvent(t, t, KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_CENTER, 0))
        runner.sendKeySync(KeyEvent(t, SystemClock.uptimeMillis(), KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_CENTER, 1))
        runner.sendKeySync(KeyEvent(t, SystemClock.uptimeMillis(), KeyEvent.ACTION_UP, KeyEvent.KEYCODE_DPAD_CENTER, 0))
        runner.waitForIdleSync()
    }

    internal fun <T> main(body: () -> T): T {
        var out: Result<T>? = null
        runner.runOnMainSync { out = runCatching(body) }
        return out!!.getOrThrow()
    }

    internal fun await(what: String, condition: () -> Boolean) {
        val until = SystemClock.uptimeMillis() + 8_000
        while (!main(condition)) {
            check(SystemClock.uptimeMillis() < until) { what }
            SystemClock.sleep(30)
        }
    }
}
