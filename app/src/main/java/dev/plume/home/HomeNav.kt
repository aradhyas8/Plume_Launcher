package dev.plume.home

import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import dev.plume.MainActivity
import dev.plume.R
import dev.plume.home.Prog
import dev.plume.home.addCardsTo
import dev.plume.home.tile



/**
 * The home screen is three rows: top bar, apps, Continue Watching. Left/Right stay inside a row.
 * Right from the last app returns to the first; other row ends stop focus. Up/Down move between
 * rows and land where you last were, not on whatever happens to sit nearest on screen.
 * Returns the view to focus (itself = stay), or null to let Android handle the key.
 */
internal fun MainActivity.homeNav(v: View, key: Int): View? {
    fun alive(x: View?) = x?.takeIf { it.isAttachedToWindow }
    val apps = alive(lastApp)?.takeIf { it.parent === appRow } ?: appRow.getChildAt(0)
    val cards = if (watchScroll.visibility != View.VISIBLE) null
        else alive(lastCard) ?: (watchRow.getChildAt(0) as? ViewGroup)?.getChildAt(0)
    val top = alive(lastTop) ?: findViewById(R.id.launcherSettings)
    val title = watchTitle.takeIf { it.isFocusable && it.visibility == View.VISIBLE }
    val isle = isl.cue.takeIf { it.visibility == View.VISIBLE }
    return when {
        v === isl.cue -> isl.key(key, apps ?: cards) // its rows and cells (see cueKey)
        v.parent === wifi.parent -> when (key) { // top bar
            KeyEvent.KEYCODE_DPAD_DOWN -> apps ?: cards ?: v // the apps row can be empty (all hidden)
            KeyEvent.KEYCODE_DPAD_UP -> v
            KeyEvent.KEYCODE_DPAD_LEFT -> if (v.id == shownTop().first()) isle ?: v else null
            KeyEvent.KEYCODE_DPAD_RIGHT -> if (v.id == shownTop().last()) v else null
            else -> null
        }
        v.parent === appRow -> when (key) {
            KeyEvent.KEYCODE_DPAD_UP -> top
            KeyEvent.KEYCODE_DPAD_DOWN -> title ?: cards ?: run {
                if (dev.plume.calendar.CalendarStore.enabled(prefs)) { calendarView.open(v); v } else v
            }
            KeyEvent.KEYCODE_DPAD_LEFT -> if (appRow.indexOfChild(v) == 0) v else null
            KeyEvent.KEYCODE_DPAD_RIGHT -> if (appRow.indexOfChild(v) == appRow.childCount - 1) appRow.getChildAt(0) else null
            else -> null
        }
        v === watchTitle -> when (key) {
            KeyEvent.KEYCODE_DPAD_UP -> apps ?: top
            KeyEvent.KEYCODE_DPAD_DOWN -> cards ?: v
            else -> null
        }
        v.getTag(R.id.watchRow) is Prog -> {
            val i = watchRow.indexOfChild(v.parent as View)
            when (key) {
                KeyEvent.KEYCODE_DPAD_UP -> title ?: apps ?: top
                KeyEvent.KEYCODE_DPAD_DOWN -> {
                    if (dev.plume.calendar.CalendarStore.enabled(prefs)) calendarView.open(v)
                    v
                }
                KeyEvent.KEYCODE_DPAD_LEFT -> if (i == 0) v else null
                KeyEvent.KEYCODE_DPAD_RIGHT -> if (i == watchRow.childCount - 1) v else null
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
    (0 until appRow.childCount).map { appRow.getChildAt(it) }.firstOrNull { it.tag == key }?.let { return it }
    val at = watchList.indexOfFirst { cardKey(it) == key }
    if (at < 0) return null
    addCardsTo(at)
    return (watchRow.getChildAt(at) as? ViewGroup)?.getChildAt(0)
}
