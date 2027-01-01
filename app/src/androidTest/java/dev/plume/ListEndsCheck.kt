package dev.plume

import android.app.Instrumentation
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Outline
import android.graphics.Rect
import android.graphics.drawable.ColorDrawable
import android.os.SystemClock
import android.view.InputDevice
import android.view.KeyCharacterMap
import android.view.KeyEvent
import android.view.KeyEvent.KEYCODE_DPAD_DOWN
import android.view.KeyEvent.KEYCODE_DPAD_LEFT
import android.view.KeyEvent.KEYCODE_DPAD_RIGHT
import android.view.KeyEvent.KEYCODE_DPAD_UP
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import dev.plume.home.App
import dev.plume.home.pickRowName
import dev.plume.settings.closeLauncherSettings
import dev.plume.theme.Action
import dev.plume.theme.Act
import dev.plume.settings.page
import dev.plume.settings.renderSettings
import dev.plume.settings.showPage
import dev.plume.settings.showPanel
import dev.plume.ui.SnapScrollView

/**
 * Focus stops at the ends of the apps row and of a settings page, on a single press and on a held key, and the keys
 * that leave a list still do. -e class dev.plume.ListEndsCheck.
 */
class ListEndsCheck(private val runner: Instrumentation) {
    private val context = runner.targetContext
    private val prefs = context.getSharedPreferences("home", Context.MODE_PRIVATE)
    private lateinit var home: MainActivity

    /** Runs the checks by name through [test], with the preferences and the apps put back after. */
    fun run(test: (String, () -> Unit) -> Unit) {
        val saved = HashMap(prefs.all)
        val cache = MainActivity::class.java.getDeclaredField("APPS").apply { isAccessible = true }
        val oldCache = cache.get(null)
        try {
            val notes = context.packageManager.getPackageInfo(context.packageName, 0).versionName
            // A layout with an apps row, whatever the emulator was left on.
            prefs.edit().putBoolean("setup_shown", true).putString("seen_notes", notes).putBoolean("isl_access_asked", true)
                .putString("theme_pack", "classic").putString("theme", "dark").commit()
            home = runner.startActivitySync(Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) as MainActivity
            await("Home has no focus") { home.hasWindowFocus() && home.homeApps.first() != null }
            for ((name, body) in listOf(
                "appsRowStopsAtItsEnds" to { appsRow(cache::set) },
                "snapRowClipsOnlyCutTiles" to ::snapRow,
                "settingsStopAtTheirEnds" to { settingsEnds("Plume settings") { home.renderSettings(0) } },
                "longPageStopsAtItsEnds" to { settingsEnds("A page of 30") { home.showPage("Long", List(30) { home.page("Row $it") {} }) {} } },
                "oneRowPageKeepsFocus" to { settingsEnds("A page of one") { home.showPage("One", listOf(home.page("Row") {})) {} } },
                "fieldAboveTheRowsIsReached" to ::fieldAbove,
            )) test(name) { body() }
        } finally {
            cache.set(null, oldCache)
            if (::home.isInitialized) runner.runOnMainSync { home.finish() }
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

    /** Twelve apps: more than fit, so the row also scrolls. */
    private fun appsRow(cache: (Any?, Any?) -> Unit) {
        main {
            val apps = List(12) { App("dev.plume.test.end$it", "End $it", Intent(), ColorDrawable(Color.WHITE)) }
            cache(null, apps)
            home.apps = apps
            home.homeApps.renderApps()
        }
        await("The row does not show the 12 apps") { home.homeApps.host?.childCount == 12 && home.homeApps.first()!!.isLaidOut }
        main { home.homeApps.first()!!.requestFocus() }
        fun at() = main { home.homeApps.host!!.indexOfChild(home.currentFocus) }
        fun expect(want: Int, what: String) = at().let { check(it == want) { "Apps row: $what is on tile $it, not $want (-1 is outside the row)" } }

        press(KEYCODE_DPAD_RIGHT)
        expect(1, "Right on the first tile")
        press(KEYCODE_DPAD_LEFT)
        press(KEYCODE_DPAD_LEFT)
        expect(0, "Left on the first tile")
        hold(KEYCODE_DPAD_RIGHT, 30)
        expect(11, "Right held past the last tile")
        repeat(3) { press(KEYCODE_DPAD_RIGHT); expect(11, "Right on the last tile") }
        // The end of the row is not a trap: the keys that leave it still do, and Left still steps back.
        press(KEYCODE_DPAD_UP)
        val focus = main { home.currentFocus!! }
        check(main { home.homeTop.stop().owns(focus) || home.parts?.partOf(focus)?.action == Action(Act.OPEN, "control") }) {
            "Up on the last tile does not reach the top bar or Control centre"
        }
        press(KEYCODE_DPAD_DOWN)
        expect(11, "Down from the top bar")
        press(KEYCODE_DPAD_LEFT)
        expect(10, "Left on the last tile")
        hold(KEYCODE_DPAD_LEFT, 30)
        expect(0, "Left held past the first tile")
    }

    /** A scrolled row hides the tiles it cuts and keeps its full bounds for the focus lift of whole edge tiles. */
    private fun snapRow() {
        main {
            val row = LinearLayout(home).apply { orientation = LinearLayout.HORIZONTAL }
            val tiles = List(6) { View(home) }
            for (tile in tiles) row.addView(tile, LinearLayout.LayoutParams(100, 100).apply { marginEnd = 10 })
            val scroller = SnapScrollView(home, null).apply {
                this.tiles = row
                addView(row, android.widget.FrameLayout.LayoutParams(
                    android.view.ViewGroup.LayoutParams.WRAP_CONTENT, android.view.ViewGroup.LayoutParams.WRAP_CONTENT))
            }
            scroller.measure(View.MeasureSpec.makeMeasureSpec(430, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(100, View.MeasureSpec.EXACTLY))
            scroller.layout(0, 0, 430, 100)
            scroller.scrollTo(50, 0) // viewport 50..480: tiles 0 and 4 are cut, 1..3 are whole, 5 is off screen
            for ((i, tile) in tiles.withIndex()) {
                val clipped = tile.clipBounds != null
                val wantClip = i == 0 || i == 4
                check(clipped == wantClip) { "Tile $i is clipped=$clipped, expected $wantClip in a scrolled row" }
            }
            val outline = Outline()
            scroller.outlineProvider!!.getOutline(scroller, outline)
            val bounds = Rect()
            check(outline.getRect(bounds) && bounds.left == 0 && bounds.right == 430 && bounds.top == 0 && bounds.bottom == 100) {
                "The scroller clips its focus lift to $bounds instead of its own bounds"
            }
            scroller.scrollTo(0, 0)
            for ((i, tile) in tiles.withIndex()) {
                check(tile.clipBounds == null) { "Tile $i stayed clipped after scrolling back to a whole position" }
            }
        }
    }

    private fun settingsEnds(name: String, open: () -> Unit) {
        main { home.showPanel(); open() }
        SystemClock.sleep(SETTLE)
        val rows = main { list().let { l -> (0 until l.childCount).map { l.getChildAt(it) }.filter { it.isFocusable } } }
        fun expect(want: View, what: String) = main { home.currentFocus }.let {
            check(it === want) { "$name: $what is on row ${rows.indexOf(it)} of ${rows.size}, not ${rows.indexOf(want)} (-1 is outside the list)" }
        }
        main { rows.first().requestFocus() }
        repeat(2) { press(KEYCODE_DPAD_UP); expect(rows.first(), "Up on the first row") }
        for (row in rows.drop(1)) { press(KEYCODE_DPAD_DOWN); expect(row, "Down") } // group titles are skipped
        repeat(2) { press(KEYCODE_DPAD_DOWN); expect(rows.last(), "Down on the last row") }
        hold(KEYCODE_DPAD_UP, rows.size + 10)
        expect(rows.first(), "Up held past the first row")
        hold(KEYCODE_DPAD_DOWN, rows.size + 10)
        expect(rows.last(), "Down held past the last row")
        main { home.closeLauncherSettings() }
    }

    /** A text field above the rows is not the row's end: Up goes on to it. */
    private fun fieldAbove() {
        main { home.showPanel(); home.pickRowName() }
        SystemClock.sleep(SETTLE)
        val row = main { list().getChildAt(1).also { it.requestFocus() } }
        press(KEYCODE_DPAD_DOWN)
        check(main { row.isFocused }) { "Down on the only row left it" }
        press(KEYCODE_DPAD_UP)
        check(main { home.currentFocus is android.widget.EditText }) { "Up on the first row does not reach the field above it" }
        main { home.closeLauncherSettings() }
    }

    private fun list() = home.findViewById<ViewGroup>(R.id.settingsList)

    private fun press(code: Int) = hold(code, 0)

    /** As a remote sends it: one down, [repeats] more while the button is held, one up. */
    private fun hold(code: Int, repeats: Int) {
        val at = SystemClock.uptimeMillis()
        fun send(action: Int, count: Int) = runner.sendKeySync(KeyEvent(at, SystemClock.uptimeMillis(), action, code, count, 0,
            KeyCharacterMap.VIRTUAL_KEYBOARD, 0, 0, InputDevice.SOURCE_KEYBOARD or InputDevice.SOURCE_DPAD))
        for (count in 0..repeats) send(KeyEvent.ACTION_DOWN, count)
        send(KeyEvent.ACTION_UP, 0)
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

    private companion object {
        const val SETTLE = 700L // the page slides in
    }
}
