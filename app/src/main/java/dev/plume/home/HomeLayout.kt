package dev.plume.home

import android.view.SurfaceView
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextClock
import android.widget.TextView
import dev.plume.MainActivity
import dev.plume.R
import dev.plume.ui.CrossfadeLabel

/**
 * Every Home view, resolved once per activity. All of them are nullable: a theme may place only some of them,
 * and a component that is not there does nothing (see each row class and [Clock]).
 */
internal class HomeLayout(a: MainActivity, val root: FrameLayout?) {
    val content: ViewGroup = a.findViewById(R.id.content)
    val wallpaper: ImageView = a.findViewById(R.id.wallpaper)
    val photoWallpaper: SurfaceView = a.findViewById(R.id.photoWallpaper)
    val videoWallpaper: SurfaceView = a.findViewById(R.id.videoWallpaper)
    val cue: LinearLayout? = a.findViewById(R.id.cue)
    val allApps: View? = a.findViewById(R.id.allApps)
    val allAppsTitle: TextView? = a.findViewById(R.id.allAppsTitle)
    /** The bar's icons by id; an id that is not in the tree is left out. */
    val topIcons: Map<Int, ImageView> = TopRow.TOP_KEYS.keys.mapNotNull { id -> a.findViewById<ImageView>(id)?.let { id to it } }.toMap()
    val topBar: LinearLayout? = topIcons.values.firstOrNull()?.parent as? LinearLayout
    val clock: Clock = a.findViewById<TextClock>(R.id.clock).let {
        Clock(it?.parent as? ViewGroup, it, a.findViewById(R.id.date), a.findViewById(R.id.weather), a.findViewById(R.id.featured))
    }
    val appsTitle: TextView? = a.findViewById(R.id.appsTitle)
    val appScroll: View? = a.findViewById(R.id.appScroll)
    val appRow: LinearLayout? = a.findViewById(R.id.appRow)
    val nameRow: LinearLayout? = a.findViewById(R.id.nameRow)
    val rowLabel: TextView? = a.findViewById(R.id.rowLabel)
    val watchScroll: View? = a.findViewById(R.id.watchScroll)
    val watchRow: LinearLayout? = a.findViewById(R.id.watchRow)
    val watchTitle: CrossfadeLabel? = a.findViewById(R.id.watchTitle)
}