package dev.plume.home

import android.view.View
import dev.plume.MainActivity
import dev.plume.R

/** The ids of Home's focus stops, in reading order. */
internal object NavOrder {
    const val TOP = "topBar"
    const val APPS = "apps"
    const val TITLE = "cards.title"
    const val CARDS = "cards"

    /** The stops that exist, in the order they are read: the top bar, the apps row, the cards title, the cards row. */
    fun order(top: Boolean, apps: Boolean, title: Boolean, cards: Boolean): List<String> =
        buildList { if (top) add(TOP); if (apps) add(APPS); if (title) add(TITLE); if (cards) add(CARDS) }
}

/**
 * Home's focus stops read from the tree the rows really are in, not from a fixed sequence. A stop knows its first view,
 * the view Up/Down returns to (the last one focused there), and whether a view belongs to it. A stop with no view is
 * absent, which is how a hidden or empty row leaves the D-pad.
 */
internal class NavGroups(private val a: MainActivity) {
    internal class Group(val id: String, val first: View?, val entry: View?, val owns: (View) -> Boolean)

    internal fun groups(): List<Group> = with(a) {
        val bar = homeTop.bar
        val topFirst = homeTop.first()
        val appHost = homeApps.host
        val appFirst = homeApps.tileAt(0)
        val appEntry = homeApps.lastApp?.takeIf { it.isAttachedToWindow && homeApps.indexOf(it) >= 0 } ?: appFirst
        val title = homeCards.title?.takeIf { it.isFocusable && it.visibility == View.VISIBLE }
        val cardFirst = homeCards.firstCard()
        val cardEntry = homeCards.first()
        val stops = buildMap {
            if (bar != null && topFirst != null) put(NavOrder.TOP,
                Group(NavOrder.TOP, topFirst, homeTop.last?.takeIf { it.isAttachedToWindow && it.parent === bar } ?: topFirst) { it.parent === bar })
            // The apps are one group whatever their axis: a tile's flat place in the row, the column or the grid is the
            // same index HomeNav steps by, so a grid tile belongs even though its parent is a grid row, not the host.
            if (appHost != null && appEntry != null) put(NavOrder.APPS, Group(NavOrder.APPS, appFirst, appEntry) { homeApps.indexOf(it) >= 0 })
            if (title != null) put(NavOrder.TITLE, Group(NavOrder.TITLE, title, title) { it === title })
            if (cardFirst != null && homeCards.cardsShown()) put(NavOrder.CARDS,
                Group(NavOrder.CARDS, cardFirst, cardEntry) { it.getTag(R.id.watchRow) is Prog })
        }
        NavOrder.order(stops.containsKey(NavOrder.TOP), stops.containsKey(NavOrder.APPS),
            stops.containsKey(NavOrder.TITLE), stops.containsKey(NavOrder.CARDS)).mapNotNull(stops::get)
    }
}