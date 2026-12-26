package dev.plume.home

import android.content.Context
import android.widget.TextView

/** A theme's text. The clock and a timer change it all the time, so new text of the same width does not lay Home out again. */
internal class PartText(context: Context) : TextView(context) {
    private var still = false

    fun show(next: String) {
        still = maxLines == 1 && isLaidOut && !isLayoutRequested && paint.measureText(next) == paint.measureText(text, 0, text.length)
        text = next
        still = false
    }

    /** TextView asks for a layout on every new text; without one it lays its line out again itself when it draws. */
    override fun requestLayout() {
        if (!still) super.requestLayout()
    }
}
