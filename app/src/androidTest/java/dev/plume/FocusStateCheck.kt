package dev.plume

import android.app.Instrumentation
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Rect
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.LayerDrawable
import android.os.SystemClock
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import dev.plume.cue.CueTimers
import dev.plume.home.App
import dev.plume.home.Cards
import dev.plume.home.Luminance
import dev.plume.home.GRAB_RISE
import dev.plume.home.HINT_GAP
import dev.plume.home.Prog
import dev.plume.home.appMenu
import dev.plume.home.fitInk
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
    private val apps = List(5) { App("dev.plume.test.focus$it", "App $it", Intent(), ColorDrawable(Color.WHITE)) }
    private lateinit var home: MainActivity

    /** Runs the checks by name through [test], on one Home screen, with the preferences put back after. */
    fun run(test: (String, () -> Unit) -> Unit) {
        val saved = HashMap(prefs.all)
        try {
            val notes = context.packageManager.getPackageInfo(context.packageName, 0).versionName
            prefs.edit().putBoolean("setup_shown", true).putString("seen_notes", notes).putBoolean("isl_access_asked", true).putBoolean("isl_tip", true)
                .putBoolean("isl_on", true).putString("names", "focus").remove("row_hidden")
                .putString("sort", "manual").putString("order", apps.joinToString(",") { it.pkg }).commit()
            // Its own apps: a fresh emulator has too few to move one.
            main { MainActivity::class.java.getDeclaredField("APPS").apply { isAccessible = true }.set(null, apps) }
            start("classic")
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
                "movedIconRisesAndSettles" to ::movedIcon,
                "topIconShadowIsKeptWhileItFits" to ::iconShadowKept,
                "movingAppsMovesNothingElse" to ::hintRoom, // last: it leaves another theme on screen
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
        await("Home did not get the keys back") { home.hasWindowFocus() } // until then a key goes nowhere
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

    /** With shows on screen, in every theme: starting to move apps moves nothing else on Home, and the hint covers nothing. */
    private fun hintRoom() {
        val layouts = listOf(Triple("classic", "standard", true), Triple("classic", "large", true), Triple("classic", "largest", true),
            Triple("classic", "largest", false), Triple("rail", "standard", true), Triple("wall", "standard", true), Triple("reel", "standard", true))
        for ((pack, size, shows) in layouts) {
            prefs.edit().putString("row_size", size).commit()
            main { home.finish() }
            await("The old Home stayed") { home.isDestroyed } // else the next start can reach it, and waits forever
            start(pack)
            if (shows) main { home.homeCards.showWatchNext(Cards(emptyList(), null, List(4) { Prog("Show $it", "S1", 40, null, null, null) })) }
            val tile = main { tileAt(0).also { it.requestFocus() } } // the one under the date
            SystemClock.sleep(500) // the shows' and the lift's motion
            fun clearOfClock(at: String) = main {
                val top = drawn(tile).top
                home.layout.clock.inkViews.filter { it.isShown && it.width > 0 }.forEach {
                    check(box(it).bottom <= top) { "$at: the app at $top covers the clock block, which ends at ${box(it).bottom}" }
                }
            }
            clearOfClock("$pack $size selected")
            for ((once, timer) in listOf(true to false, false to false, true to true, false to true)) try {
                val at = "$pack $size${if (shows) "" else " no shows"} ${if (once) "move" else "edit"}${if (timer) " with Cue" else ""}"
                val cue = main { home.findViewById<View>(R.id.cue) }
                if (timer) {
                    main { CueTimers.startTimer(context, 600_000L); home.isl.show() }
                    await("$at: Cue is not on the screen") { cue.isShown && cue.width > 0 }
                    SystemClock.sleep(400) // it grows in
                }
                val before = main { places() }
                main { home.homeApps.startEdit(if (once) tile else null, once) }
                SystemClock.sleep(300)
                val hint = main { check(home.layout.appsTitle!!.isShown) { "$at: no hint" }; box(home.layout.appsTitle!!) }
                val moved = main { places() }.filter { (v, place) -> before[v] != place }
                check(moved.isEmpty()) { "$at: ${moved.size} parts of Home moved, first ${moved.entries.first().let { (v, to) -> "$v from ${before[v]} to $to" }}" }
                check(hint.left >= 0 && hint.top >= 0 && hint.right <= home.window.decorView.width) { "$at: the hint $hint is not on the screen" }
                val arrows = when (pack) { "rail", "reel" -> "▲ ▼"; else -> "◀ ▶" } // Wall's few apps here fill one line
                main { home.layout.appsTitle!!.text }.let { check(arrows in it && it.count { c -> c in "◀▶▲▼" } == 2) { "$at: the hint says $it, not $arrows" } }
                clearOfClock(at)
                val gap = context.dp(HINT_GAP) - 1 // a pixel for rounding
                val room = Rect(hint).apply { inset(-gap, -gap) }
                val others = main {
                    (home.layout.clock.inkViews + home.layout.topIcons.values + home.homeCards.host!! + cue).filter { it.isShown && it.width > 0 }.associateWith { box(it) } +
                        (0 until home.homeApps.appTileCount()).map(::tileAt).associateWith { drawn(it) }
                }
                others.forEach { (v, r) -> check(!Rect.intersects(r, room)) { "$at: the hint $hint is too close to $v at $r" } }
                android.util.Log.i("FocusStateCheck", "$at hint=$hint")
                key(KeyEvent.KEYCODE_BACK)
                await("$at: Back did not end it") { !home.homeApps.editing && !home.layout.appsTitle!!.isShown }
            } finally {
                if (timer) main { CueTimers.cancelTimer(context) }
            }
        }
    }

    /** Where [v] is drawn, with its lift and growth. */
    private fun drawn(v: View) = Rect().also { r ->
        val at = IntArray(2)
        v.getLocationInWindow(at)
        r.set(at[0], at[1], at[0] + (v.width * v.scaleX).toInt(), at[1] + (v.height * v.scaleY).toInt())
    }

    /** Where every part of Home is laid out, lifts and slides left out. */
    private fun places(): Map<View, Rect> {
        val content = home.layout.content!!
        val out = LinkedHashMap<View, Rect>()
        fun add(v: View) {
            if (v !is ViewGroup || v.id == R.id.cue) return // a clock's or a timer's own width changes with its text
            out[v] = Rect(0, 0, v.width, v.height).also { content.offsetDescendantRectToMyCoords(v, it) }
            for (i in 0 until v.childCount) add(v.getChildAt(i))
        }
        add(content)
        return out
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

    /** Fitting the ink again leaves a top icon's shadow as it is; another ink gives it a new one. */
    private fun iconShadowKept() {
        val icon = main { home.layout.topIcons.getValue(R.id.launcherSettings) }
        fun shadow() = (icon.background as LayerDrawable).getDrawable(0)
        val thumb = main { home.wpThumb }
        val samples = main { home.wpLuminance }
        main { // all in one go, so a wallpaper that arrives late cannot come between
            try {
                // A wallpaper picture and its samples: dark ones give white ink, bright ones dark ink.
                home.wpThumb = Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888)
                fun inkOn(lum: Float): Int { home.wpLuminance = Luminance(1, 1, listOf(floatArrayOf(lum))); home.fitInk(fade = false); return home.iconInk }
                check(inkOn(0.02f) == Color.WHITE) { "Dark samples did not give white ink" }
                val white = shadow()
                check(white.level == 1) { "A shadow was not drawn for white ink" }
                home.fitInk(fade = false)
                check(shadow() === white) { "Fitting the same ink drew the shadow again" }
                check(inkOn(0.8f) != Color.WHITE) { "Bright samples did not give dark ink" }
                check(shadow() !== white && shadow().level == 2) { "Another ink kept the old shadow" }
            } finally {
                home.wpThumb = thumb; home.wpLuminance = samples; home.fitInk(fade = false)
            }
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

    private fun start(pack: String) {
        prefs.edit().putString("theme_pack", pack).commit()
        home = runner.startActivitySync(Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) as MainActivity
        await("Home has no focus on a tile") { home.hasWindowFocus() && home.homeApps.appTileCount() > 2 && tileAt(0).isFocused }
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
