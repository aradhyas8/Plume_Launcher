package dev.plume

import android.app.Instrumentation
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.TextView
import dev.plume.home.CardSource
import dev.plume.home.Cards
import dev.plume.home.Prog
import dev.plume.settings.hashPin
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import dev.plume.settings.openLauncherSettings

/**
 * Holding OK on any other focusable view on Home opens a menu with Plume settings (PIN first when one is set), and what it
 * does on an app tile or in open settings stays as it was. -e class dev.plume.HoldSettingsCheck.
 */
class HoldSettingsCheck(private val runner: Instrumentation) {
    private val context = runner.targetContext
    private val prefs = context.getSharedPreferences("home", Context.MODE_PRIVATE)
    private lateinit var home: MainActivity

    fun run(test: (String, () -> Unit) -> Unit) {
        val saved = HashMap(prefs.all)
        var plain: View? = null
        try {
            val notes = context.packageManager.getPackageInfo(context.packageName, 0).versionName
            prefs.edit().putBoolean("setup_shown", true).putString("seen_notes", notes).putBoolean("isl_access_asked", true).putBoolean("isl_tip", true)
                .remove("lock_pin").putString("theme_pack", "classic").putString("theme", "dark").commit()
            home = runner.startActivitySync(Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) as MainActivity
            await("Home has no focus") { home.hasWindowFocus() && home.homeApps.first()?.isLaidOut == true }
            val p = main {
                View(home).apply { isFocusable = true; id = View.generateViewId() }.also {
                    home.findViewById<ViewGroup>(android.R.id.content).addView(it, FrameLayout.LayoutParams(200, 100))
                }
            }
            plain = p
            test("holdOnPlainView") { settingsFrom { p } }
            test("holdOnPlainViewAsksForThePin") { pinFirst { p } }
            test("holdOnAppTileIsAsBefore") { appTile() }
            test("holdInOpenSettingsIsAsBefore") { inSettings() }
            test("holdOnShowsTitleOpensTheMenuWithoutCycling") { title() }
        } finally {
            plain?.let { v -> runner.runOnMainSync { (v.parent as? ViewGroup)?.removeView(v) } }
            if (::home.isInitialized) {
                runner.runOnMainSync { home.activeMenu?.dismiss(); home.finish() }
            }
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

    /** Focus [target], hold OK: one row, Plume settings. Back returns the focus; hold again, press the row: settings open. */
    private fun settingsFrom(target: () -> View) {
        val v = focus(target)
        hold()
        awaitMenu(1)
        check(rows().single().isFocused) { "The Plume settings row has no focus" }
        check(!home.settingsScrim.isShown) { "Letting go of OK pressed the row" }
        key(KeyEvent.KEYCODE_BACK)
        await("Back did not return the focus to the view (focus ${home.currentFocus}, title focusable ${home.homeCards.title?.isFocusable}, sources ${home.homeCards.cardSources.size})") { home.activeMenu == null && home.hasWindowFocus() && v.isFocused }
        hold()
        awaitMenu(1)
        key(KeyEvent.KEYCODE_DPAD_CENTER)
        awaitSettings()
        closeSettings()
    }

    /** With a PIN set the PIN page comes first. */
    private fun pinFirst(target: () -> View) {
        prefs.edit().putString("lock_pin", hashPin("1234")).commit()
        try {
            main { home.unlockedUntil = 0L }
            val v = focus(target)
            hold()
            awaitMenu(1)
            key(KeyEvent.KEYCODE_DPAD_CENTER)
            await("Plume settings does not ask for the PIN") { home.hasWindowFocus() && home.pinBox?.hasFocus() == true }
            check(!main { home.findViewById<TextView>(R.id.settingsTitle).text.toString() == context.getString(R.string.plume_settings) }) { "Settings opened before the PIN" }
            "1234".forEach { key(KeyEvent.KEYCODE_0 + (it - '0')) }
            awaitSettings()
            closeSettings()
            main { home.unlockedUntil = 0L }
            focus { v }
            hold()
            awaitMenu(1)
            key(KeyEvent.KEYCODE_BACK)
            await("Back did not return the focus to the view (focus ${home.currentFocus}, title focusable ${home.homeCards.title?.isFocusable}, sources ${home.homeCards.cardSources.size})") { home.activeMenu == null && home.hasWindowFocus() && v.isFocused }
        } finally {
            prefs.edit().remove("lock_pin").commit()
            main { home.unlockedUntil = 0L }
        }
    }

    /** By title: a held OK opens the menu and leaves the source; a short OK shows the next source (saved as cards_src). */
    private fun title() {
        prefs.edit().putString("cards_rows", "title").remove("cards_src").commit()
        val sources = listOf(CardSource("hold-a", "Hold A"), CardSource("hold-b", "Hold B"))
        fun fixture() {
            main { home.homeCards.showWatchNext(Cards(sources, sources[0], List(4) { Prog("Show $it", "", 20, null, null, null) })) }
            await("The shows title is not selectable") { home.homeCards.title?.let { it.isFocusable && it.isShown } == true }
            focus { home.homeCards.title!! }
        }
        // Wait for Home's launch refresh to land before seeding, or its empty result would replace the fixture.
        await("The initial cards refresh did not settle") { home.homeCards.watchKey != null }
        val drained = CountDownLatch(1)
        home.io.execute { drained.countDown() }
        check(drained.await(5, TimeUnit.SECONDS)) { "The initial cards refresh did not drain" }
        fixture()
        hold()
        awaitMenu(1)
        check(prefs.getString("cards_src", null) == null) { "Holding OK changed the source" }
        key(KeyEvent.KEYCODE_BACK)
        await("The menu did not close") { home.activeMenu == null }
        focus { home.homeCards.title!! }
        key(KeyEvent.KEYCODE_DPAD_CENTER)
        await("A short OK did not show the next source") { prefs.getString("cards_src", null) == "hold-b" }
    }

    /** An app tile keeps its own menu: more than the one row. */
    private fun appTile() {
        focus { home.homeApps.first()!! }
        hold()
        await("An app tile has no hold menu") { home.activeMenu != null || home.homeApps.iconColumn() }
        if (home.activeMenu != null) check(rows().size > 1) { "The app menu has ${rows().size} row" }
        main { home.activeMenu?.dismiss() }
    }

    /** In open Plume settings holding OK opens no menu. */
    private fun inSettings() {
        main { home.openLauncherSettings() }
        awaitSettings()
        await("No row in settings has focus") { home.currentFocus?.let { home.settingsScrim.isShown && it.isShown } == true }
        hold()
        SystemClock.sleep(400)
        check(main { home.activeMenu == null }) { "Holding OK in settings opened a menu" }
        closeSettings()
    }

    private fun closeSettings() {
        key(KeyEvent.KEYCODE_BACK)
        await("Settings did not close") { !home.settingsScrim.isShown }
    }

    private fun awaitSettings() = await("Plume settings did not open") {
        home.settingsScrim.isShown && home.findViewById<TextView>(R.id.settingsTitle).text.toString() == context.getString(R.string.plume_settings)
    }

    private fun awaitMenu(count: Int) {
        await("No hold menu with $count row (focus ${home.currentFocus}, menu ${home.activeMenu})") { home.activeMenu?.contentView?.hasWindowFocus() == true }
        check(rows().size == count) { "The hold menu has ${rows().size} rows, not $count" }
    }

    private fun rows() = main {
        val list = home.activeMenu!!.contentView as ViewGroup
        (0 until list.childCount).map(list::getChildAt)
    }

    private fun focus(target: () -> View): View {
        val v = main { target().also { it.requestFocus() } }
        await("The view has no focus") { v.isFocused }
        SystemClock.sleep(300)
        return v
    }

    /** OK held: down, a key repeat, up, like a remote that repeats. */
    private fun hold() {
        val t = SystemClock.uptimeMillis()
        runner.sendKeySync(KeyEvent(t, t, KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_CENTER, 0))
        runner.sendKeySync(KeyEvent(t, SystemClock.uptimeMillis(), KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_CENTER, 1))
        runner.sendKeySync(KeyEvent(t, SystemClock.uptimeMillis(), KeyEvent.ACTION_UP, KeyEvent.KEYCODE_DPAD_CENTER, 0))
        runner.waitForIdleSync()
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
