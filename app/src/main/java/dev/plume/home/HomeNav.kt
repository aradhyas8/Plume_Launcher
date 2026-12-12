package dev.plume.home

import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import dev.plume.MainActivity
import dev.plume.R
import dev.plume.home.Prog
import dev.plume.home.tile



/**
 * The home screen is three rows: top bar, apps, Continue Watching. Left/Right stay inside a row.
 * Right from the last app returns to the first; other row ends stop focus. Up/Down move between
 * rows and land where you last were, not on whatever happens to sit nearest on screen.
 * Returns the view to focus (itself = stay), or null to let Android handle the key.
 */
internal fun MainActivity.homeNav(v: View, key: Int): View? {
    fun alive(x: View?) = x?.takeIf { it.isAttachedToWindow }
    val appRow = homeApps.host
    val apps = alive(homeApps.lastApp)?.takeIf { it.parent === appRow } ?: appRow?.getChildAt(0)
    val cards = homeCards.first()
    val top = alive(homeTop.last) ?: homeTop.first()
    val title = homeCards.title?.takeIf { it.isFocusable && it.visibility == View.VISIBLE }
    val isle = isl.cue.takeIf { it.visibility == View.VISIBLE }
    return when {
        v === isl.cue -> isl.key(key, apps ?: cards) // its rows and cells (see cueKey)
        v.parent === layout.topBar -> when (key) { // top bar
            KeyEvent.KEYCODE_DPAD_DOWN -> apps ?: cards ?: v // the apps row can be empty (all hidden)
            KeyEvent.KEYCODE_DPAD_UP -> v
            KeyEvent.KEYCODE_DPAD_LEFT -> if (v.id == homeTop.shownTop().first()) isle ?: v else null
            KeyEvent.KEYCODE_DPAD_RIGHT -> if (v.id == homeTop.shownTop().last()) v else null
            else -> null
        }
        appRow != null && v.parent === appRow -> when (key) {
            KeyEvent.KEYCODE_DPAD_UP -> top
            KeyEvent.KEYCODE_DPAD_DOWN -> title ?: cards ?: v
            KeyEvent.KEYCODE_DPAD_LEFT -> if (appRow.indexOfChild(v) == 0) v else null
            KeyEvent.KEYCODE_DPAD_RIGHT -> if (appRow.indexOfChild(v) == appRow.childCount - 1) appRow.getChildAt(0) else null
            else -> null
        }
        v === homeCards.title -> when (key) {
            KeyEvent.KEYCODE_DPAD_UP -> apps ?: top
            KeyEvent.KEYCODE_DPAD_DOWN -> cards ?: v
            else -> null
        }
        v.getTag(R.id.watchRow) is Prog -> {
            val i = homeCards.host?.indexOfChild(v.parent as View) ?: 0
            when (key) {
                KeyEvent.KEYCODE_DPAD_UP -> title ?: apps ?: top
                KeyEvent.KEYCODE_DPAD_DOWN -> v
                KeyEvent.KEYCODE_DPAD_LEFT -> if (i == 0) v else null
                KeyEvent.KEYCODE_DPAD_RIGHT -> if (i == (homeCards.host?.childCount ?: 1) - 1) v else null
                else -> null
            }
        }
        else -> null
    }
}

/** Overlays (All apps, launcher settings) sit on top of the home rows; keep focus from slipping behind them. */
internal fun MainActivity.homeFocusable(on: Boolean) {
    findViewById<ViewGroup>(R.id.content).descendantFocusability =
        if (on) ViewGroup.FOCUS_AFTER_DESCENDANTS else ViewGroup.FOCUS_BLOCK_DESCENDANTS
}

internal fun MainActivity.cardKey(p: Prog) = "card|${p.title}|${p.pkg}|${p.intent}"

internal fun MainActivity.focusKey(v: View?): String? = (v?.getTag(R.id.watchRow) as? Prog)?.let { cardKey(it) } ?: v?.tag as? String

/** The tile or card that [key] names, with the cards built up to it; null when it left the rows (uninstalled, hidden, off the list). */
internal fun MainActivity.homeViewFor(key: String): View? {
    return homeApps.viewFor(key) ?: homeCards.viewFor(key)
}

/** Where a restore lands: [preferred] when it can take focus, else the first usable view of the apps row, the cards row, the top bar. */
internal fun homeFallback(preferred: View?, apps: AppRow, cards: WatchRow, top: TopRow): View? {
    fun usable(v: View?) = v?.takeIf { it.isAttachedToWindow && it.isShown && it.isFocusable }
    return usable(preferred) ?: usable(apps.first()) ?: usable(cards.first()) ?: usable(top.first())
}

/** The same fallback, for a row that does not hold the other rows and so cannot name them. */
internal fun MainActivity.homeFallback(preferred: View?): View? = homeFallback(preferred, homeApps, homeCards, homeTop)
