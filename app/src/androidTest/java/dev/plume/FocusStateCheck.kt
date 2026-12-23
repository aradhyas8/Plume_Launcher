package dev.plume

import android.app.Instrumentation
import android.content.Context
import android.content.Intent
import android.graphics.Rect
import android.os.SystemClock
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import dev.plume.cue.CueTimers
import dev.plume.home.Cards
import dev.plume.home.GRAB_RISE
import dev.plume.home.Prog
import dev.plume.home.appMenu
import dev.plume.settings.closeLauncherSettings
import dev.plume.settings.openLauncherSettings
import dev.plume.setup.homePopup
import dev.plume.ui.dp
import kotlin.math.abs

/**
 * What looks selected on Home. Behind a dialog nothing does, though the focus stays where it was for when the dialog
 * closes. An app or a top bar icon being moved rises above where the selected one is, at full strength.
 * Isolated emulator check: -e class dev.plume.FocusStateCheck.
 */
class FocusStateCheck(private val runner: Instrumentation) {
    private val context = runner.targetContext
    private val prefs = context.getSharedPreferences("home", Context.MODE_PRIVATE)
    private lateinit var home: MainActivity

    /** Runs the checks by name through [test], on one Home screen, with the preferences put back after. */
    fun run(test: (String, () -> Unit) -> Unit) {
        val saved = HashMap(prefs.all)
        try {
            val notes = context.packageManager.getPackageInfo(context.packageName, 0).versionName
            prefs.edit().putBoolean("setup_shown", true).putString("seen_notes", notes).putBoolean("isl_access_asked", true).putBoolean("isl_tip", true)
                .putBoolean("isl_on", true).putString("theme_pack", "classic").putString("names", "focus").remove("row_hidden").commit()
            home = runner.startActivitySync(Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) as MainActivity
            await("Home has no focus on a tile") { home.hasWindowFocus() && home.homeApps.appTileCount() > 2 && tileAt(0).isFocused }
            for ((name, body) in listOf(
                "dialogRestsTheTileAndGivesItBack" to ::dialogOverTile,
                "dialogAfterDialogShowsNoTileBetween" to ::dialogAfterDialog,
                "dialogOverARebuiltRow" to ::dialogOverRebuiltRow,
                "dialogRestsTheTopBarIcon" to ::dialogOverIcon,
                "dialogRestsTheSettingsRow" to ::dialogOverSettings,
                "dialogKeepsCuesCursor" to ::dialogOverCue,
                "holdMenuKeepsItsTileLifted" to ::holdMenu,
                "movedAppRisesAndSettles" to ::movedApp,
                "movedAppFollowsRapidKeys" to ::rapidMoves,
                "movingHintStaysClearAtEverySize" to ::hintRoom,
                "movedIconRisesAndSettles" to ::movedIcon,
            )) try {
                test(name) { body() }
            } finally {
                main { home.setupDialog?.dismiss(); home.activeMenu?.dismiss() }
                await("A dialog or menu stayed open") { home.setupDialog == null && home.activeMenu == null }
            }
        } finally {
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

    // ---------- behind a dialog ----------

    private fun dialogOverTile() {
        val tile = focusTile(1)
        await("The name is not under the tile") { home.layout.rowLabel!!.alpha > 0.5f }
        open()
        await("The tile still looks selected behind the dialog") { atRest(tile) && home.layout.rowLabel!!.alpha == 0f }
        check(main { home.currentFocus === tile }) { "The dialog moved Home's focus" }
        key(KeyEvent.KEYCODE_BACK)
        await("The tile did not come back after Back") { home.setupDialog == null && lifted(tile) && home.layout.rowLabel!!.alpha > 0.5f }
        open()
        await("The tile still looks selected behind the second dialog") { atRest(tile) }
        key(KeyEvent.KEYCODE_DPAD_CENTER) // the button closes it
        await("The tile did not come back after the button") { home.setupDialog == null && lifted(tile) }
        key(KeyEvent.KEYCODE_DPAD_RIGHT)
        await("Right did not go on from the same tile") { lifted(tileAt(2)) && atRest(tile) }
    }

    private fun dialogAfterDialog() {
        val tile = focusTile(1)
        open()
        await("The tile still looks selected behind the dialog") { atRest(tile) }
        repeat(3) {
            // As the flows do it: one replaces a dialog that shows, one closes it first.
            main { if (it == 1) home.setupDialog?.dismiss() }
            main { popup() }
            val until = SystemClock.uptimeMillis() + 300
            while (SystemClock.uptimeMillis() < until) check(main { atRest(tile) }) { "The tile lit up between two dialogs" }
        }
    }

    private fun dialogOverRebuiltRow() {
        val old = focusTile(1)
        val tag = old.tag
        open()
        main { home.homeApps.renderApps() }
        await("The rebuilt tile has no focus, or looks selected") { home.currentFocus.let { it !== old && it?.tag == tag && it!!.width > 0 && atRest(it) } }
        SystemClock.sleep(300) // a lift that waits for the layout would start by now
        check(main { atRest(home.currentFocus!!) }) { "The rebuilt tile lifted behind the dialog" }
        main { home.setupDialog!!.dismiss() }
        await("The rebuilt tile did not lift") { home.currentFocus?.tag == tag && lifted(home.currentFocus!!) }
        // The tile itself goes while the dialog is open.
        open()
        main { home.homeApps.putInRow(tag as String, false); home.homeApps.renderApps() }
        main { home.setupDialog!!.dismiss() }
        try {
            await("Nothing took over from the removed tile") { home.currentFocus.let { it != null && it.tag != tag && it.parent === home.homeApps.host && lifted(it) } }
        } finally {
            main { home.homeApps.putInRow(tag as String, true); home.homeApps.renderApps() }
        }
    }

    private fun dialogOverIcon() {
        val icon = main { home.homeTop.first()!!.also { it.requestFocus() } }
        await("The icon did not grow") { icon.scaleX > 1.1f }
        open()
        await("The icon still looks selected behind the dialog") { icon.scaleX == 1f && icon.isFocused }
        main { home.setupDialog!!.dismiss() }
        await("The icon did not come back") { icon.scaleX > 1.1f }
    }

    private fun dialogOverSettings() {
        main { home.openLauncherSettings() }
        try {
            await("Settings has no selected row") { home.currentFocus?.background != null && home.currentFocus?.parent === home.settingsList }
            val row = main { home.currentFocus!! }
            open()
            check(main { row.isFocused && row.background == null }) { "The settings row still looks selected behind the dialog" }
            main { home.setupDialog!!.dismiss() }
            await("The settings row did not come back") { row.isFocused && row.background != null }
        } finally {
            main { home.closeLauncherSettings() }
        }
    }

    private fun dialogOverCue() {
        try {
            main { CueTimers.startTimer(context, 600_000L); home.isl.started("timer") }
            await("Cue did not open") { home.isl.cueOpen && home.isl.cueAt != null }
            key(KeyEvent.KEYCODE_DPAD_RIGHT)
            val at = main { home.isl.cueAt }
            check(main { litButton() } >= 0) { "No button looks selected in Cue" }
            open()
            await("A button still looks selected behind the dialog") { litButton() < 0 }
            check(main { home.isl.cueOpen && home.isl.cueAt == at }) { "The dialog moved Cue's cursor" }
            main { home.setupDialog!!.dismiss() }
            await("Cue did not come back on its button") { litButton() >= 0 && home.isl.cueAt == at }
        } finally {
            main { CueTimers.cancelTimer(context); home.homeApps.first()?.requestFocus() }
        }
    }

    private fun holdMenu() {
        val tile = focusTile(1)
        main { home.appMenu(tile) }
        SystemClock.sleep(300)
        check(main { home.activeMenu != null && lifted(tile) }) { "The tile a hold menu opened from lost its lift" }
    }

    // ---------- moving ----------

    private fun movedApp() {
        val order = prefs.getString("order", null)
        val sort = prefs.getString("sort", null)
        val tile = focusTile(0)
        val selected = main { tile.translationY }
        try {
            main { home.homeApps.startEdit(tile, once = true) }
            await("The app did not rise to be moved") { held(tile, selected) }
            await("The name stayed under an app being moved") { home.layout.rowLabel!!.alpha == 0f }
            key(KeyEvent.KEYCODE_DPAD_RIGHT)
            await("The moved app did not stay up") { tileAt(1) === tile && held(tile, selected) }
            key(KeyEvent.KEYCODE_DPAD_CENTER)
            await("The placed app is not simply selected") { !home.homeApps.editing && settled(tile, selected) && home.layout.rowLabel!!.alpha > 0.5f }
            check(prefs.getString("order", "")!!.split(",")[1] == tile.tag) { "The new place was not saved" }
            // Editing the whole row: OK picks up and puts down, Back ends it.
            main { home.homeApps.startEdit(null) }
            val first = main { tileAt(0) }
            await("Editing starts on a selected app, not a picked-up one") { settled(first, selected) }
            key(KeyEvent.KEYCODE_DPAD_CENTER)
            await("OK did not pick the app up") { held(first, selected) }
            key(KeyEvent.KEYCODE_DPAD_CENTER)
            await("OK did not put the app down") { home.homeApps.editing && settled(first, selected) }
            key(KeyEvent.KEYCODE_DPAD_CENTER)
            key(KeyEvent.KEYCODE_BACK)
            await("Back left the app up") { !home.homeApps.editing && settled(first, selected) }
        } finally {
            main { if (home.homeApps.editing) home.homeApps.endEdit() }
            prefs.edit().putString("order", order).putString("sort", sort).commit()
            main { home.homeApps.renderApps() }
        }
    }

    private fun rapidMoves() {
        val order = prefs.getString("order", null)
        val sort = prefs.getString("sort", null)
        val tile = focusTile(0)
        val selected = main { tile.translationY }
        try {
            main { home.homeApps.startEdit(tile, once = true) }
            repeat(4) { for (code in listOf(KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_LEFT)) runner.sendKeyDownUpSync(code) }
            await("The moved app did not settle in its raised place") { tileAt(0) === tile && held(tile, selected) }
            await("Another app kept a lift") { (1 until home.homeApps.appTileCount()).all { atRest(tileAt(it)) } }
        } finally {
            main { home.homeApps.endEdit() }
            prefs.edit().putString("order", order).putString("sort", sort).commit()
        }
    }

    /** With shows on screen, the tightest home: the hint covers nothing, and starting to move an app moves nothing else. */
    private fun hintRoom() {
        val size = prefs.getString("row_size", null)
        try {
            main { home.homeCards.showWatchNext(Cards(emptyList(), null, List(4) { Prog("Show $it", "S1", 40, null, null, null) })) }
            for (s in listOf("standard", "large", "largest")) {
                prefs.edit().putString("row_size", s).commit()
                main { home.homeApps.renderApps() }
                val tile = focusTile(1)
                val selected = main { tile.translationY }
                fun spots() = listOf(home.layout.clock.column!!, home.homeCards.host!!, home.homeApps.host!!).map { box(it) }
                val before = main { spots() }
                main { home.homeApps.startEdit(tile, once = true) }
                await("$s: the app did not rise to be moved") { held(tile, selected) }
                val hint = main { box(home.layout.appsTitle!!) }
                check(main { spots() } == before) { "$s: the hint moved Home from $before to ${main { spots() }}" }
                check(hint.bottom < main { box(tile) }.top) { "$s: the hint $hint touches the app ${main { box(tile) }}" }
                val others = main { (home.layout.clock.inkViews + home.layout.topIcons.values).filter { it.isShown && it.width > 0 }.map { box(it) } }
                check(others.none { Rect.intersects(it, hint) }) { "$s: the hint $hint covers the clock or the top bar: $others" }
                key(KeyEvent.KEYCODE_BACK)
            }
        } finally {
            main { if (home.homeApps.editing) home.homeApps.endEdit() }
            prefs.edit().putString("row_size", size).commit()
            main { home.homeCards.showWatchNext(Cards(emptyList(), null, emptyList())); home.homeApps.renderApps() }
        }
    }

    private fun movedIcon() {
        val icon = main { home.homeTop.first()!!.also { it.requestFocus() } }
        val order = main { home.homeTop.topOrder() }
        val up = -context.dp(GRAB_RISE).toFloat()
        main { home.homeTop.startTopEdit(icon) }
        try {
            check(main { icon.translationY == 0f }) { "The icon rose before OK" }
            key(KeyEvent.KEYCODE_DPAD_CENTER)
            await("The icon did not rise to be moved") { icon.translationY == up && icon.alpha == 1f }
            key(KeyEvent.KEYCODE_DPAD_LEFT)
            await("The moved icon did not stay up") { icon.translationY == up && icon.scaleX > 1.1f && icon.isFocused && home.homeTop.topLive != order }
            key(KeyEvent.KEYCODE_BACK)
            await("Back did not put the icon back") { icon.translationY == 0f && icon.isFocused && home.homeTop.topLive == home.homeTop.topBefore && home.homeTop.editing }
            key(KeyEvent.KEYCODE_DPAD_CENTER)
            await("The icon did not rise again") { icon.translationY == up }
            key(KeyEvent.KEYCODE_DPAD_CENTER)
            await("The placed icon stayed up") { icon.translationY == 0f && icon.scaleX > 1.1f }
            check(main { home.homeTop.topOrder() } == order) { "Placing an icon where it was changed the saved order" }
        } finally {
            main { home.homeTop.endTopEdit() }
        }
    }

    // ---------- helpers ----------

    /** Up to be moved: [GRAB_RISE] above [selected], where it rests as the selected app, and never faded. */
    private fun held(v: View, selected: Float) = v.isFocused && v.alpha == 1f && abs(v.translationY - (selected - context.dp(GRAB_RISE))) < 0.5f

    private fun settled(v: View, selected: Float) = v.isFocused && v.alpha == 1f && abs(v.translationY - selected) < 0.01f

    /** Where [v] is drawn, its lift included. */
    private fun box(v: View): Rect {
        val at = IntArray(2).also { v.getLocationInWindow(it) }
        return Rect(at[0], at[1], at[0] + (v.width * v.scaleX).toInt(), at[1] + (v.height * v.scaleY).toInt())
    }

    private fun tileAt(i: Int): View = home.homeApps.host!!.getChildAt(i)

    private fun focusTile(i: Int): View {
        val tile = main { tileAt(i).also { it.requestFocus() } }
        await("Tile $i did not lift") { lifted(tile) }
        SystemClock.sleep(250) // the lift takes 160 ms: the checks compare with where it ends
        return tile
    }

    private fun atRest(v: View) = abs(v.scaleX - 1f) < 0.001f && abs(v.translationY) < 0.01f && abs(v.translationZ) < 0.01f

    private fun lifted(v: View) = v.isFocused && v.scaleX > 1.05f && v.translationY < -1f

    private fun litButton() = home.isl.cueActions.let { row: ViewGroup? -> if (row == null) -1 else (0 until row.childCount).indexOfFirst { row.getChildAt(it).background != null } }

    private fun popup() = home.homePopup(0, "Dialog", "Text", null, "Close" to { home.setupDialog!!.dismiss() })

    private fun open() {
        main { popup() }
        await("The dialog has no focus") { home.setupDialog?.window?.decorView?.hasWindowFocus() == true }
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
