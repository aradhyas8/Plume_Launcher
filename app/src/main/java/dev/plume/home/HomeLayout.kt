package dev.plume.home

import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import dev.plume.MainActivity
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
    val clock: Clock = Clock(a.findViewById<View>(R.id.clock)?.parent as? ViewGroup,
        a.findViewById(R.id.clock), a.findViewById(R.id.date), a.findViewById(R.id.weather), a.findViewById(R.id.featured))
    val appsTitle: TextView? = a.findViewById(R.id.appsTitle)
    val appScroll: View? = a.findViewById(R.id.appScroll)
    val appRow: LinearLayout? = a.findViewById(R.id.appRow)
    val nameRow: LinearLayout? = a.findViewById(R.id.nameRow)
    val rowLabel: TextView? = a.findViewById(R.id.rowLabel)
    val watchScroll: View? = a.findViewById(R.id.watchScroll)
    val watchRow: LinearLayout? = a.findViewById(R.id.watchRow)
    val watchTitle: CrossfadeLabel? = a.findViewById(R.id.watchTitle)
}