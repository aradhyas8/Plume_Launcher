package dev.plume

import android.app.Instrumentation
import android.content.Context
import android.content.Intent
import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Rect
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.ColorDrawable
import android.util.TypedValue
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import dev.plume.home.App
import dev.plume.home.HomeBuilder
import dev.plume.home.Parts
import dev.plume.home.flatIcon
import dev.plume.theme.ThemeFile
import kotlin.math.abs

/**
 * States that follow focus, keys in the middle of a slide, two-size titles, openPower, an app's own icon and the memory
 * format of pictures, on the debug sample Harbor (a sidebar that opens with focus, two pages that slide, large layered show
 * cards), at 960 x 540 dp and 1280 x 720 dp. The session, the shows and the frame readers are [ThemeMotionCheck]'s, the walk
 * over every control is [ThemePartsCheck]'s. Needs an emulator, no TV, an English device.
 * -e class dev.plume.ThemeFocusCheck.
 */
class ThemeFocusCheck(private val runner: Instrumentation) {
    private val motion = ThemeMotionCheck(runner)
    private val parts = motion.parts
    private val context = runner.targetContext
    private val density = context.resources.displayMetrics.density
    private val home get() = parts.home

    fun run(test: (String, () -> Unit) -> Unit) = motion.session {
        motion.writePicture(format = Bitmap.CompressFormat.JPEG) // as posters are: a PNG with alpha always takes 4 bytes a pixel
        test("harbor/states follow focus, and stay under a hold menu and Settings") { follow() }
        test("flip/two nodes that hide each other do not loop") { noLoop() }
        test("harbor/rebuilding the apps does not flip a state") { rebuild() }
        test("harbor/a key in the middle of a slide ends where it ends at rest") { midSlide() }
        test("harbor/title sizes at font scale 1 and 1.3, then no frame") { titles() }
        test("harbor/openPower opens on the pressed control") { power() }
        test("harbor/own icon colours and picture formats") { pictures() }
        test("harbor/five recreations leave one Activity that follows focus") { recreate() }
        test("harbor/960 x 540 dp") { usable(960) }
        test("harbor/1280 x 720 dp") { at1280 { usable(1280) } }
    }

    private fun open(shows: Int = 0) {
        parts.close()
        parts.open("harbor", "light")
        if (shows > 0) motion.seed(shows)
    }

    // --- What is on screen ------------------------------------------------------------------------------------

    private fun <T> main(body: () -> T): T = parts.main(body)

    private fun show(k: Int) = main { motion.rawShow(k) }
    private fun side(id: String) = main { parts.card(id) }
    private fun app(k: Int) = main { home.homeApps.host!!.getChildAt(k) }
    private fun tools(): List<View> = main { parts.collect(toolsList()) { it.isFocusable && it.contentDescription != null } }

    // These four on the main thread only.
    private fun toolsList() = home.parts!!.lists.first { it.key == "tools" }.view
    private fun toolsX() = (toolsList().parent as View).translationX
    private fun showsX() = (toolsList().parent.parent as ViewGroup).getChildAt(0).translationX
    private fun sidebarX() = (parts.card("timerSide").parent.parent as View).translationX

    /** "area/zone". Main thread. */
    private fun states() = "${home.parts!!.state("area")}/${home.parts!!.state("zone")}"

    private fun focus(v: View, states: String) {
        parts.focus(v)
        parts.await("${parts.name(v)} has focus, but the states are not $states") { states() == states }
    }

    // --- States that follow focus -----------------------------------------------------------------------------

    private fun follow() {
        open(shows = 6)
        check(main { states() } == "content/cards") { "Harbor starts at ${main { states() }}, not content/cards" }
        focus(side("timerSide"), "sidebar/cards")
        parts.await("The sidebar did not open") { abs(sidebarX()) < 1f }
        focus(app(0), "content/apps")
        parts.await("The sidebar did not close") { sidebarX() <= -140 * density }
        focus(show(0), "content/cards")
        focus(tools().first(), "content/tools")
        parts.await("The pages did not slide") { abs(toolsX()) < 1f && showsX() <= -960 * density + 1 }

        // The sidebar takes area only, so both states are now away from the value they start with: a reset would show.
        val control = side("plumeSide")
        fun stays(when_: String) {
            motion.rest()
            check(main { states() == "sidebar/tools" && abs(toolsX()) < 1f }) { "$when_: the states are ${main { states() }}, the tools page is at ${main { toolsX() }}" }
        }
        focus(control, "sidebar/tools")
        stays("focus on the sidebar")
        parts.hold()
        parts.await("No hold menu") { home.activeMenu?.contentView?.hasWindowFocus() == true }
        stays("under the hold menu")
        parts.key(KeyEvent.KEYCODE_BACK)
        parts.await("Back did not close the hold menu") { home.activeMenu == null && home.hasWindowFocus() }
        stays("after the hold menu")
        parts.key(KeyEvent.KEYCODE_DPAD_CENTER)
        parts.await("Settings did not open") { home.settingsScrim.isShown && home.currentFocus !== control }
        stays("under Settings")
        parts.key(KeyEvent.KEYCODE_BACK)
        parts.await("Back did not close Settings") { !home.settingsScrim.isShown && control.isFocused }
        stays("after Settings")

        focus(show(1), "content/cards")
        parts.await("The pages did not slide back") { toolsX() >= 960 * density - 1 && abs(showsX()) < 1f }
    }

    /** Each of two controls hides itself when the state names it, and the state follows focus: without a guard, focus goes to and fro without end. */
    private fun noLoop() {
        fun control(id: String) = """{"type":"stack","id":"$id","width":200,"height":80,"action":"openTimer","label":"$id",
            "when":[{"if":{"which":"$id"},"set":{"visible":false}}],"children":[{"type":"text","text":"$id","size":20}]}"""
        val json = """{"schema":1,"id":"flip","name":"Flip","states":{"which":{"values":["a","b"],"focus":true}},
            "layout":{"type":"row","gap":16,"children":[${control("a")},${control("b")}]}}"""
        open()
        val pack = ThemeFile.parse(json.toByteArray(), "flip", main { home.themeVocab() })
        val content = main { home.findViewById<ViewGroup>(android.R.id.content) }
        val realParts = main { home.parts }
        val flip = main { Parts(home, pack) }
        var built: View? = null
        try {
            main {
                parts.setParts(flip)
                built = HomeBuilder.buildHome(home, pack, flip).also {
                    it.id = View.NO_ID // Home's own tree has this id
                    content.addView(it, ViewGroup.LayoutParams(1200, 500))
                }
                flip.start()
            }
            parts.await("No control shows") { flip.controls.any { it.isShown } }
            val seen = motion.traced({ flip.state("which") }) {
                parts.focus(main { flip.controls.first { it.isShown } })
                repeat(3) { for (code in listOf(KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_DPAD_LEFT)) runner.sendKeyDownUpSync(code) }
                motion.rest() // a loop never does
            }
            val changes = seen.zipWithNext().count { (a, b) -> a != b }
            check(changes <= 8) { "the state changed $changes times for six keys: $seen" }
            check(main { home.currentFocus?.isShown == true }) { "focus is on a hidden or missing view after the keys" }
        } finally {
            main {
                parts.setParts(realParts)
                flip.stop()
                built?.let { content.removeView(it) }
                home.homeApps.first()?.requestFocus()
            }
        }
    }

    /** A row that is built again lets go of focus and takes it back: that is no move. */
    private fun rebuild() {
        open()
        focus(app(2), "content/apps")
        motion.rest()
        val seen = motion.traced({ states() }) {
            repeat(3) {
                val old = app(2)
                main { home.apps = parts.fixture(12); home.homeApps.renderApps() }
                parts.await("The apps were not built again with focus on one") { !old.isAttachedToWindow && home.currentFocus?.parent === home.homeApps.host }
                motion.rest()
            }
        }
        check(seen.isNotEmpty() && seen.all { it == "content/apps" }) { "building the apps again changed content/apps: ${seen.distinct()}" }
    }

    // --- Keys during a slide ----------------------------------------------------------------------------------

    /** [code] pressed on the first tool, with the tools page at rest or still sliding in, and what has focus once all is still. */
    private fun after(code: Int, sliding: Boolean): String {
        focus(app(11), "content/apps")
        focus(show(0), "content/cards")
        motion.rest()
        val tool = tools().first()
        main { tool.requestFocus() }
        if (!sliding) motion.rest()
        // Where the page is and the key are one step on the main thread, so no frame comes between them.
        parts.await("The tools page was never ${if (sliding) "in the middle of its slide" else "in"}") {
            val there = if (sliding) toolsX() in 100 * density..860 * density else abs(toolsX()) < 1f
            if (there) for (action in listOf(KeyEvent.ACTION_DOWN, KeyEvent.ACTION_UP)) home.dispatchKeyEvent(KeyEvent(action, code))
            there
        }
        motion.rest()
        return main { "${home.currentFocus?.let { parts.name(it) }} ${states()} ${toolsX().toInt()} ${showsX().toInt()}" }
    }

    private fun midSlide() {
        open(shows = 6)
        for (code in listOf(KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN)) {
            val rest = after(code, sliding = false)
            val slide = after(code, sliding = true)
            check(slide == rest) { "${KeyEvent.keyCodeToString(code)} ends at $slide in the middle of the slide, at $rest when it is done" }
        }
    }

    // --- The title --------------------------------------------------------------------------------------------

    /** Show 0 has a short title, show 1 one that needs two lines. Each has its size, is whole and stays in its card. */
    private fun checkTitles(scale: Float) {
        open()
        motion.seed(2) { if (it == 0) "Motion show 0" else "Motion show of the Harbor Master and His Whole Crew 1" }
        for ((k, sp) in listOf(0 to 28f, 1 to 20f)) {
            parts.focus(show(k)) // only the show in the middle is drawn at its own size
            motion.rest()
            main {
                val title = motion.title(motion.rawShow(k)) as TextView
                val size = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, sp, home.resources.displayMetrics)
                check(title.lineCount == k + 1 && abs(title.textSize - size) <= 1f) {
                    "scale $scale: title $k has ${title.lineCount} lines at ${title.textSize} px, not ${k + 1} at $size"
                }
                check((0..k).all { title.layout.getEllipsisCount(it) == 0 } && title.height >= title.layout.height) { "scale $scale: title $k is cut" }
                parts.checkInside(title, motion.rawShow(k), "scale $scale: title $k")
            }
        }
    }

    private fun titles() {
        checkTitles(1f)
        motion.idle("harbor") // a title that asked for a layout while it is measured would draw on and on
        parts.close()
        parts.shell("settings put system font_scale 1.3")
        try {
            parts.await("The font scale did not apply") { Resources.getSystem().configuration.fontScale >= 1.29f }
            checkTitles(1.3f)
        } finally {
            parts.close()
            parts.shell("settings put system font_scale 1.0")
            parts.await("The font scale did not come back") { Resources.getSystem().configuration.fontScale <= 1.01f }
        }
    }

    // --- Power, pictures --------------------------------------------------------------------------------------

    /** Harbor has no top bar. Without the Home button service, the menu that offers it opens right under the pressed control. */
    private fun power() {
        open()
        check(HomeOverride.running == null) { "the Home button service is on; the offer cannot be checked" }
        val control = side("powerSide")
        focus(control, "sidebar/apps") // no shows here: Home starts on the apps
        motion.rest()
        val offer = context.getString(R.string.power_needs_home)
        parts.key(KeyEvent.KEYCODE_DPAD_CENTER)
        parts.await("OK on the power control did not open a menu with only \"$offer\"") { home.activeMenu?.contentView?.takeIf { it.hasWindowFocus() }?.let(parts::texts) == listOf(offer) }
        main {
            val menu = IntArray(2).also { home.activeMenu!!.contentView.getLocationOnScreen(it) }
            val at = IntArray(2).also { control.getLocationOnScreen(it) }
            check(abs(menu[0] - at[0]) <= 4 * density && abs(menu[1] - at[1] - control.height - 8 * density) <= 4 * density) {
                "the menu is at ${menu.toList()}, not under the control at ${at.toList()}, ${control.height} px high"
            }
        }
        parts.key(KeyEvent.KEYCODE_BACK)
        parts.await("Back did not return to the power control") { home.activeMenu == null && home.hasWindowFocus() && control.isFocused }
    }

    /** With show icons in greyscale, `"color": "none"` shows the app's own icon as it is. A plain picture takes 2 bytes a pixel, a baked one 4. */
    private fun pictures() {
        context.getSharedPreferences("home", Context.MODE_PRIVATE).edit().putBoolean("cw_colour", false).commit() // the session puts it back
        open()
        val pkg = context.packageName // installed, so its icon would come in greyscale
        main { home.apps = listOf(App(pkg, "Own", Intent(), ColorDrawable(Color.RED))) + parts.fixture(11) }
        motion.seed(3, pkg = { if (it == 0) pkg else "dev.plume.test.card$it" })
        check(main { home.homeCards.sourceMark(pkg)?.filter } != null) { "show icons are not in greyscale: there is nothing to tell the own icon from" }
        main { // two views with one adaptive icon share its picture, drawn once
            var drawn = 0
            val (one, two) = List(2) { home.flatIcon("check") { AdaptiveIconDrawable(ColorDrawable(Color.RED), null).also { drawn++ } } as BitmapDrawable }
            check(drawn == 1 && one !== two && one.bitmap === two.bitmap) { "an adaptive icon was drawn $drawn times, not once for both views" }
            MainActivity.FLAT_ICONS -= "check"
        }
        val images = main { parts.collect(motion.rawShow(0)) { it is ImageView }.map { it as ImageView } }
        val (picture, baked, icon) = images.also { check(it.size == 3) { "the card has ${it.size} images, not 3" } }
        main {
            check((icon.drawable as? ColorDrawable)?.color == Color.RED && icon.colorFilter == null && icon.drawable.colorFilter == null && icon.imageTintList == null) {
                "the own icon is ${icon.drawable}, filter ${icon.colorFilter}, tint ${icon.imageTintList}"
            }
        }
        fun config(v: ImageView) = (v.drawable as? BitmapDrawable)?.bitmap?.config
        parts.await("The pictures did not load") { config(picture) != null && config(baked) != null }
        main { check(config(picture) == Bitmap.Config.RGB_565 && config(baked) == Bitmap.Config.ARGB_8888) { "the plain picture is ${config(picture)}, the baked one ${config(baked)}" } }
    }

    // --- Recreate, sizes --------------------------------------------------------------------------------------

    /** Home goes while the follow-up of a focus change still waits: neither that nor the focus listener may hold on to it. */
    private fun recreate() {
        open()
        repeat(5) { recreateOnFocus() }
        val n = motion.activities()
        check(n == 1) { "$n Activities after five recreations, not 1" }
        focus(app(0), "content/apps")
        focus(side("timerSide"), "sidebar/apps")
    }

    /** On its own: a debug build keeps the views a function has used until it returns, and with them the old Home. */
    private fun recreateOnFocus() {
        focus(app(0), "content/apps")
        parts.recreated { check(parts.card("timerSide").requestFocus()) { "the control took no focus" }; home.recreate() }
    }

    /** The screen is 1920 x 1080 px; density 240 makes it 1280 x 720 dp. */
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

    /** Keys reach every control and leave it, each control comes to rest on screen, and the title keeps off the apps. */
    private fun usable(width: Int) {
        open(shows = 6)
        val dp = main { home.window.decorView.width / home.resources.displayMetrics.density }
        check(abs(dp - width) <= 2f) { "the screen is $dp dp wide, not $width" }
        parts.walk("harbor", presses = 8) // the tools lie behind the end of a row
        for (v in main { home.parts!!.controls.toList() } + tools() + app(11) + show(0)) {
            parts.focus(v)
            parts.await("$width: ${parts.name(v)} has focus off the screen") { v.isFocused && parts.insideScreen(v) }
        }
        motion.rest()
        main {
            val title = Rect().also { motion.title(motion.rawShow(0)).getGlobalVisibleRect(it) }
            val apps = Rect().also { home.homeApps.host!!.getGlobalVisibleRect(it) }
            check(!title.isEmpty && !Rect.intersects(title, apps)) { "$width: the title $title lies on the apps $apps" }
        }
    }
}
