package dev.plume.home

import android.view.View
import android.view.ViewGroup

/** The first view in [v], itself included, that focus may enter: a control, or the item a list is entered on. */
internal fun Parts.firstIn(v: View): View? {
    lists.firstOrNull { it.view === v }?.let { return it.stop().entry("", 0)?.takeIf(::takesFocus) }
    if (v in controls && takesFocus(v)) return v
    if (v is ViewGroup) for (i in 0 until v.childCount) firstIn(v.getChildAt(i))?.let { return it }
    return null
}

/** Hides all of [content] that is not on the way to [panel] from TalkBack; gives those views and the importance they had. */
internal fun hushAround(panel: View, content: ViewGroup?): List<Pair<View, Int>> {
    val hushed = ArrayList<Pair<View, Int>>()
    var on = panel
    while (on !== content) {
        val group = on.parent as? ViewGroup ?: break
        for (i in 0 until group.childCount) {
            val v = group.getChildAt(i)
            if (v === on) continue
            hushed += v to v.importantForAccessibility
            v.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        }
        on = group
    }
    return hushed
}
