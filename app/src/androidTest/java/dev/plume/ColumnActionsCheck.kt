package dev.plume

import android.animation.ValueAnimator
import android.app.Instrumentation
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Rect
import android.graphics.drawable.ColorDrawable
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import dev.plume.home.App
import dev.plume.home.Cards
import dev.plume.home.Prog
import dev.plume.home.appMenu
import dev.plume.settings.hashPin

/** Holding OK on an app in Rail and Reel: its column becomes its actions. -e class dev.plume.ColumnActionsCheck. */
class ColumnActionsCheck(private val runner: Instrumentation) {
    private val context = runner.targetContext
    private val prefs = context.getSharedPreferences("home", Context.MODE_PRIVATE)
    private lateinit var home: MainActivity

    fun run(test: (String, () -> Unit) -> Unit) {
        val saved = HashMap(prefs.all)
        try {
            val notes = context.packageManager.getPackageInfo(context.packageName, 0).versionName
            for (pack in listOf("rail", "reel")) {
                prefs.edit().putBoolean("setup_shown", true).putString("seen_notes", notes).putBoolean("isl_access_asked", true).putBoolean("isl_tip", true)
                    .remove("lock_pin").putString("theme_pack", pack).putString("sort", "manual")
                    .putString("order", (List(9) { "dev.plume.test.col$it" } + (MainActivity.HDMI + "test")).joinToString(",")).commit()
                home = runner.startActivitySync(Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) as MainActivity
                await("Home has no focus") { home.hasWindowFocus() && home.homeApps.first()?.isLaidOut == true }
                test("${pack}ColumnActions") { column() }
                test("${pack}LockedColumnActions") { locked() }
                test("${pack}ColumnWithoutAnimations") { still() }
                main { home.activeMenu?.dismiss(); home.finish() }
                await("Home did not close") { home.isDestroyed }
            }
        } finally {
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

    private fun column() {
        main {
            // More apps than fit, so the column scrolls, and an input as the last one.
            home.apps = List(9) { App("dev.plume.test.col$it", "App $it", Intent(), ColorDrawable(Color.WHITE)) } +
                App(MainActivity.HDMI + "test", "HDMI 1", Intent(), ColorDrawable(Color.WHITE))
            home.homeApps.renderApps()
            home.homeCards.showWatchNext(Cards(emptyList(), null, List(4) { Prog("Show $it", "", 20, null, null, null) }))
        }
        await("The column does not show the apps") { host().childCount == 10 && host().getChildAt(9).isLaidOut }
        val tops = listOf(0, 7, 9).map { i ->
            val app = open(i)
            val rows = rows()
            check(rows.size == if (i == 9) 3 else 5) { "App $i has ${rows.size} actions" } // the test apps are not installed: no Uninstall
            val pane = box(rows.first().parent as View)
            val clock = main { home.layout.clock.inkViews.filter { it.isShown }.maxOf { box(it).bottom } }
            check(pane.top >= clock) { "The actions at $pane cover the clock, which ends at $clock" }
            val shows = main { home.layout.watchScroll!! }.let { box(it).left + it.paddingLeft }
            check(pane.right <= shows) { "The actions at $pane cover the shows, which start at $shows" }
            main {
                val (p, held) = (home.activeMenu!!.contentView as ViewGroup).let { it.getChildAt(0) to it.getChildAt(1) }
                check(held.z > p.z) { "The held app lies under its pane" }
            }
            check(pane.bottom <= main { home.window.decorView.height }) { "The actions at $pane leave the screen" }
            expect(rows.first(), "The actions open")
            key(KeyEvent.KEYCODE_DPAD_UP)
            expect(rows.first(), "Up on the first")
            repeat(rows.size + 2) { key(KeyEvent.KEYCODE_DPAD_DOWN) }
            expect(rows.last(), "Down past the last")
            await("The column is still there behind the actions") { host().alpha == 0f }
            key(listOf(KeyEvent.KEYCODE_BACK, KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT)[listOf(0, 7, 9).indexOf(i)])
            await("App $i did not come back with the focus") { home.activeMenu == null && app.isFocused && app.alpha == 1f && host().alpha == 1f }
            pane.top
        }
        check(tops.distinct().size == 1) { "The actions open at different heights: $tops" }

        // An app that installs meanwhile draws the column anew.
        val before = open(7)
        main { home.homeApps.renderApps() }
        SystemClock.sleep(300)
        key(KeyEvent.KEYCODE_BACK)
        await("After a new drawing the focus is not on the same app") {
            home.activeMenu == null && host().alpha == 1f && host().getChildAt(7).let { it.isFocused && it.alpha == 1f && it.tag == before.tag }
        }

        val app = open(7)
        key(KeyEvent.KEYCODE_DPAD_CENTER)
        await("Move did not pick the app up") { home.activeMenu == null && home.hasWindowFocus() && home.homeApps.grabbed === app && host().alpha == 1f && app.alpha == 1f }
        key(KeyEvent.KEYCODE_BACK)
        await("Back did not end the move") { !home.homeApps.editing }
    }

    /** With the layout locked: open, unlock or settings, and the focus is back on the app after each way out. */
    private fun locked() {
        prefs.edit().putString("lock_pin", hashPin("1234")).commit()
        main { home.unlockedUntil = 0L }
        var opened = false
        val app = open(7)
        main { app.setOnClickListener { opened = true } }
        check(rows().size == 3) { "Locked: ${rows().size} actions" }
        expect(rows().first(), "The locked actions open")
        repeat(4) { key(KeyEvent.KEYCODE_DPAD_DOWN) }
        expect(rows().last(), "Down past the last locked action")
        key(KeyEvent.KEYCODE_BACK)
        back(app, "Back")

        open(7)
        key(KeyEvent.KEYCODE_DPAD_CENTER)
        await("Open did not open the app") { opened }
        back(app, "Open")

        open(7)
        repeat(2) { key(KeyEvent.KEYCODE_DPAD_DOWN) }
        key(KeyEvent.KEYCODE_DPAD_CENTER)
        await("Plume settings does not ask for the PIN") { home.hasWindowFocus() && home.pinBox?.hasFocus() == true }
        type("1234")
        val title = context.getString(R.string.plume_settings)
        await("The right PIN did not open Plume settings") { home.settingsScrim.isShown && home.findViewById<TextView>(R.id.settingsTitle).text.toString() == title }
        key(KeyEvent.KEYCODE_BACK)
        back(app, "Back from Plume settings")
        main { home.unlockedUntil = 0L }

        fun askPin() {
            open(7)
            key(KeyEvent.KEYCODE_DPAD_DOWN)
            key(KeyEvent.KEYCODE_DPAD_CENTER)
            await("Unlock to edit does not ask for the PIN") { home.hasWindowFocus() && home.pinBox?.hasFocus() == true }
        }
        askPin()
        key(KeyEvent.KEYCODE_BACK)
        back(app, "Back from the PIN")
        askPin()
        type("9999")
        SystemClock.sleep(400)
        check(main { home.activeMenu == null && home.pinBox?.hasFocus() == true }) { "A wrong PIN left the PIN page" }
        type("1234")
        await("The right PIN did not bring the actions back") { home.activeMenu?.contentView?.hasWindowFocus() == true && app.alpha == 0f }
        check(rows().size == 5) { "Unlocked: ${rows().size} actions" }
        expect(rows().first(), "The unlocked actions open")
        key(KeyEvent.KEYCODE_BACK)
        back(app, "Back after unlocking")
        prefs.edit().remove("lock_pin").commit()
    }

    /** Nothing moves or fades with Plume's animations off (Open from tile), nor with the system's. */
    private fun still() {
        fun shell(command: String) = ParcelFileDescriptor.AutoCloseInputStream(runner.uiAutomation.executeShellCommand(command)).use { it.readBytes().decodeToString().trim() }
        fun atOnce(app: View): Boolean {
            val open = main {
                home.appMenu(app)
                val (pane, held) = (home.activeMenu!!.contentView as ViewGroup).let { it.getChildAt(0) as ViewGroup to it.getChildAt(1) }
                pane.alpha == 1f && pane.getChildAt(0).alpha == 1f && held.translationY == 0f && held.scaleX == 1f
            }
            await("The column stayed behind the actions") { app.alpha == 0f && host().alpha == 0f }
            return main { home.activeMenu!!.dismiss(); app.alpha == 1f && host().alpha == 1f } && open
        }
        fun app() = main { host().getChildAt(7).also { it.requestFocus() } }.also { SystemClock.sleep(300) }
        val scale = shell("settings get global animator_duration_scale")
        try {
            shell("settings put global animator_duration_scale 1") // CI starts its emulators with them off
            await("The system's animations did not turn on") { ValueAnimator.areAnimatorsEnabled() }
            check(!atOnce(app())) { "Nothing moves with animations on" }
            prefs.edit().putBoolean("app_anim", false).commit()
            check(atOnce(app())) { "The column moves with Plume's animations off" }
            prefs.edit().remove("app_anim").commit()
            shell("settings put global animator_duration_scale 0")
            await("The system's animations are still on") { !ValueAnimator.areAnimatorsEnabled() }
            check(atOnce(app())) { "The column moves with the system's animations off" }
        } finally {
            shell("settings put global animator_duration_scale ${if (scale == "null") "1" else scale}")
            if (scale == "null") shell("settings delete global animator_duration_scale")
        }
    }

    private fun back(app: View, what: String) = await("$what: the focus is not back on the app") {
        home.activeMenu == null && home.hasWindowFocus() && app.isFocused && app.alpha == 1f && host().alpha == 1f
    }

    /** The last digit sends the PIN. */
    private fun type(pin: String) = pin.forEach { key(KeyEvent.KEYCODE_0 + (it - '0')) }

    private fun open(i: Int): View {
        val app = main { host().getChildAt(i).also { it.requestFocus() } }
        SystemClock.sleep(300) // the scroll and the lift
        main { home.appMenu(app) }
        await("No actions for app $i") { home.activeMenu?.contentView?.hasWindowFocus() == true && app.alpha == 0f }
        return app
    }

    private fun host() = home.homeApps.host!!

    private fun rows() = main {
        val pane = (home.activeMenu!!.contentView as ViewGroup).getChildAt(0) as ViewGroup
        (0 until pane.childCount).map(pane::getChildAt)
    }

    private fun expect(row: View, what: String) = check(main { row.isFocused }) { "$what: the focus is not on ${main { rows().indexOf(row) }}" }

    private fun box(v: View): Rect {
        val at = IntArray(2).also { v.getLocationOnScreen(it) }
        return Rect(at[0], at[1], at[0] + v.width, at[1] + v.height)
    }

    private fun key(code: Int) {
        runner.sendKeyDownUpSync(code)
        runner.waitForIdleSync()
    }

    private fun <T> main(body: () -> T): T {
        var out: Result<T>? = null
        runner.runOnMainSync { out = runCatching(body) }
        return out!!.getOrThrow()
    }

    private fun await(what: String, condition: () -> Boolean) {
        val until = SystemClock.uptimeMillis() + 5_000
        while (!main(condition)) {
            check(SystemClock.uptimeMillis() < until) { what }
            SystemClock.sleep(30)
        }
    }
}
