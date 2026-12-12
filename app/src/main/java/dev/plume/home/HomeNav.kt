package dev.plume.home

import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import dev.plume.MainActivity
import dev.plume.R
import dev.plume.theme.Items


/**
 * The home screen's focus stops, in the order [NavGroups] reads them: top bar, apps, cards title, cards.
 * Left/Right stay inside a stop, with each stop's own edge rule. Right from the last app returns to the first;
 * other ends stop focus. Up/Down move between stops and land on the view most recently focused there, not on
 * whatever happens to sit nearest on screen. The Cue pill stays outside the chain and keeps its own keys.
 * Returns the view to focus (itself = stay), or null to let Android handle the key.
 */
internal fun MainActivity.homeNav(v: View, key: Int): View? {
    val groups = NavGroups(this).groups()
    fun entryOf(id: String) = groups.firstOrNull { it.id == id }?.entry
    val apps = entryOf(NavOrder.APPS)
    val cards = entryOf(NavOrder.CARDS)
    val isle = layout.cue?.takeIf { it.visibility == View.VISIBLE }
    if (v === isle) return isl.key(key, apps ?: cards) // its rows and cells (see cueKey)
    val at = groups.indexOfFirst { it.owns(v) }
    if (at < 0) return null
    val group = groups[at]
    // The app the key moves to inside the apps, on whatever axis they are laid out; null everywhere else, and at an
    // edge, where the arrow goes on to the group above or below (a column's Down at its last tile reaches the cards).
    val inside = homeApps.step(v, key)
    return when (key) {
        KeyEvent.KEYCODE_DPAD_UP -> inside ?: if (at == 0) v else groups[at - 1].entry ?: v
        KeyEvent.KEYCODE_DPAD_DOWN -> {
            // The top bar's Down has always skipped the cards title: the apps row, else the cards row.
            val next = if (group.id == NavOrder.TOP) groups.firstOrNull { it.id == NavOrder.APPS }
                ?: groups.firstOrNull { it.id == NavOrder.CARDS } else groups.getOrNull(at + 1)
            inside ?: next?.entry ?: v
        }
        KeyEvent.KEYCODE_DPAD_LEFT -> when (group.id) {
            NavOrder.TOP -> if (v.id == homeTop.shownTop().first()) isle ?: v else null
            NavOrder.APPS -> if (homeApps.items != Items.ROW) inside ?: v
                else if (homeApps.host?.indexOfChild(v) == 0) v else null
            NavOrder.CARDS -> {
                val row = homeCards.host // no row to compare against: the card is its own edge
                if (row == null || row.indexOfChild(v.parent as View) == 0) v else null
            }
            else -> null
        }
        KeyEvent.KEYCODE_DPAD_RIGHT -> when (group.id) {
            NavOrder.TOP -> if (v.id == homeTop.shownTop().last()) v else null
            NavOrder.APPS -> if (homeApps.items != Items.ROW) inside ?: v else {
                val row = homeApps.host
                if (row != null && row.indexOfChild(v) == row.childCount - 1) row.getChildAt(0) else null
            }
            NavOrder.CARDS -> {
                val row = homeCards.host
                if (row == null || row.indexOfChild(v.parent as View) == row.childCount - 1) v else null
            }
            else -> null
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

internal fun MainActivity.focusRef(v: View?): HomeRef? {
    v ?: return null
    if (v === layout.cue) return HomeRef("cue", "cue")
    val group = NavGroups(this).groups().firstOrNull { it.owns(v) } ?: return null
    val key = if (group.id == NavOrder.TOP || group.id == NavOrder.TITLE) v.id.toString() else focusKey(v) ?: return null
    return HomeRef(group.id, key)
}

internal fun MainActivity.homeViewFor(ref: HomeRef?): View? = when (ref?.group) {
    "cue" -> layout.cue
    NavOrder.APPS -> homeApps.viewFor(ref.key)
    NavOrder.CARDS -> homeCards.viewFor(ref.key)
    NavOrder.TOP -> layout.topIcons.values.firstOrNull { it.id.toString() == ref.key }
    NavOrder.TITLE -> homeCards.title?.takeIf { it.id.toString() == ref.key }
    else -> null
}

/** Where a restore lands: [preferred] when it can take focus, else the first usable view of the apps row, the cards row, the top bar. */
internal fun homeFallback(preferred: View?, apps: AppRow, cards: WatchRow, top: TopRow): View? {
    fun usable(v: View?) = v?.takeIf { it.isAttachedToWindow && it.isShown && it.isFocusable }
    // An empty cards row holds its space with a spacer, which is never a place to land.
    return usable(preferred) ?: usable(apps.first())
        ?: (if (cards.cardsShown()) usable(cards.first()) else null)
        ?: usable(top.first())
}
