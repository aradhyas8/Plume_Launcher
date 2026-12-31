package dev.plume.home

import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import dev.plume.MainActivity
import dev.plume.MainActivity.Companion.DECELERATE
import dev.plume.R
import dev.plume.ui.CrossfadeLabel

/**
 * Every Home view, resolved once per activity. All of them are nullable: a theme may place only some of them,
 * and a component that is not there does nothing (see each row class and [Clock]).
 */
internal class HomeLayout(a: MainActivity) {
    val root: ViewGroup? = a.findViewById(R.id.root)
    /** The Home content: everything a theme places. Focus inside it tells a first fill from a rebuild. */
    val content: ViewGroup? = a.findViewById(R.id.content)
    val wallpaper: View? = a.findViewById(R.id.wallpaper)
    val allApps: View? = a.findViewById(R.id.allApps)
    val allAppsTitle: TextView? = a.findViewById(R.id.allAppsTitle)
    val topBar: LinearLayout? = a.findViewById<View>(R.id.wifi)?.parent as? LinearLayout
    /** The bar's icons by id; an id that is not in the tree is left out. */
    val topIcons: Map<Int, ImageView> = TopRow.TOP_KEYS.keys.mapNotNull { id -> a.findViewById<ImageView>(id)?.let { id to it } }.toMap()
    val vpnIndicator: ImageView? = a.findViewById(R.id.vpnIndicator)
    val clock: Clock = Clock(a.findViewById<View>(R.id.clock)?.parent as? ViewGroup,
        a.findViewById(R.id.clock), a.findViewById(R.id.date), a.findViewById(R.id.weather), a.findViewById(R.id.featured))
    val appsTitle: TextView? = a.findViewById(R.id.appsTitle)
    val appScroll: View? = a.findViewById(R.id.appScroll)
    val appRow: ViewGroup? = a.findViewById(R.id.appRow)
    val groupRow: LinearLayout? = a.findViewById(R.id.groupRow)
    val nameRow: LinearLayout? = a.findViewById(R.id.nameRow)
    val rowLabel: TextView? = a.findViewById(R.id.rowLabel)
    val watchScroll: View? = a.findViewById(R.id.watchScroll)
    val watchRow: LinearLayout? = a.findViewById(R.id.watchRow)
    val watchTitle: CrossfadeLabel? = a.findViewById(R.id.watchTitle)
}

/**
 * One Home layer's move: translationY to [y] and alpha to [alphaTo], animated (250 ms, decelerate) or
 * snapped. The rows are layers: they move and fade without a layout, so a move costs no redraw, even on
 * a slow TV.
 */
internal fun View.rowSlide(y: Float, alphaTo: Float, animate: Boolean) {
    if (translationY == y && alpha == alphaTo) return // a layer that doesn't move only costs frames
    if (animate) animate().translationY(y).alpha(alphaTo).setDuration(250).setInterpolator(DECELERATE).start()
    else { animate().cancel(); translationY = y; alpha = alphaTo }
}

/**
 * How far the app row falls into the cards row's place: the column's space from the app scroller's bottom
 * to the cards scroller's bottom. The layout owns both rows' geometry (T1b), so the rows ask here instead
 * of measuring each other.
 */
internal fun MainActivity.dropSpan(): Float {
    val scroll = layout.watchScroll ?: return 0f
    val apps = layout.appScroll ?: return 0f
    // Layout position (sums of parent tops), not bottom: the scrollers sit in component blocks now,
    // so only a shared space compares them. Translation is excluded, as bottom excluded it.
    fun layoutBottom(v: View): Int {
        var y = v.top + v.height
        var p = v.parent as? View
        while (p != null) { y += p.top; p = p.parent as? View }
        return y
    }
    return (layoutBottom(scroll) - layoutBottom(apps)).toFloat().coerceAtLeast(0f)
}

/**
 * Puts the app row where "Show row" wants it: dropped into the cards row's place while that row is slid
 * out and "Apps when hidden" says drop, else back in its own place. The layout moves its own children
 * (T1b); the cards row no longer reaches into the app row.
 */
internal fun MainActivity.settleAppsRow(animate: Boolean) {
    val place = ShowRows.placement(homeCards.rowShow(), homeCards.watchList.isNotEmpty(), homeCards.rowDrops(), homeCards.rowOut)
    val y = if (place.hidden && homeCards.rowDrops()) dropSpan() else 0f
    layout.appScroll?.let { it.rowSlide(y, 1f, animate) }
}