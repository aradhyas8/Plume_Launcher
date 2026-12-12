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

/** The part of Home a settings section changes; the spotlight lights its views. */
internal enum class Area { ALL, CLOCK, APPS, SHOWS }

/**
 * Every Home view, resolved once per activity. All of them are nullable: a theme may place only some of them,
 * and a component that is not there does nothing (see each row class and [Clock]).
 */
internal class HomeLayout(a: MainActivity, val root: FrameLayout, val content: ViewGroup = root.findViewById(R.id.content)) {
    val wallpaper: ImageView = a.findViewById(R.id.wallpaper)
    val photoWallpaper: SurfaceView = a.findViewById(R.id.photoWallpaper)
    val videoWallpaper: SurfaceView = a.findViewById(R.id.videoWallpaper)
    val cue: LinearLayout? = content.findViewById(R.id.cue)
    val allApps: View? = a.findViewById(R.id.allApps)
    val allAppsTitle: TextView? = a.findViewById(R.id.allAppsTitle)
    /** The bar's icons by id; an id that is not in the tree is left out. */
    val topIcons: Map<Int, ImageView> = TopRow.TOP_KEYS.keys.mapNotNull { id -> content.findViewById<ImageView>(id)?.let { id to it } }.toMap()
    val topBar: LinearLayout? = topIcons.values.firstOrNull()?.parent as? LinearLayout
    val clock: Clock = content.findViewById<TextClock>(R.id.clock).let {
        Clock(it?.parent as? ViewGroup, it, content.findViewById(R.id.date), content.findViewById(R.id.weather), content.findViewById(R.id.featured))
    }
    val appsTitle: TextView? = content.findViewById(R.id.appsTitle)
    val appScroll: View? = content.findViewById(R.id.appScroll)
    val appRow: LinearLayout? = content.findViewById(R.id.appRow)
    val nameRow: LinearLayout? = content.findViewById(R.id.nameRow)
    val rowLabel: TextView? = content.findViewById(R.id.rowLabel)
    val watchScroll: View? = content.findViewById(R.id.watchScroll)
    val watchRow: LinearLayout? = content.findViewById(R.id.watchRow)
    val watchTitle: CrossfadeLabel? = content.findViewById(R.id.watchTitle)

    /** The views that make up [area]; the whole screen has none of its own. */
    fun viewsFor(area: Area): List<View> = when (area) {
        Area.ALL -> emptyList()
        Area.CLOCK -> listOfNotNull(clock.column)
        Area.APPS -> listOfNotNull(appScroll)
        Area.SHOWS -> listOfNotNull(watchTitle, watchScroll)
    }
}
