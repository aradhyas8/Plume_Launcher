package dev.plume.home

import android.content.Context
import android.graphics.Paint
import android.util.TypedValue
import android.widget.TextView

/** Whether a text that is [wide] px stands whole on one line in [room] px; null: there is no limit. */
internal fun onOneLine(wide: Float, room: Int?): Boolean = room == null || wide <= room

/** A theme's text. The clock and a timer change it all the time, so new text of the same width does not lay Home out again. */
internal class PartText(context: Context) : TextView(context) {
    private var still = false
    private var large = 0f // px
    private var small = 0f // px; 0: the text has one size
    private var lines = 1
    private val probe = Paint()

    /** The text has a second size, [sp]: for when it does not fit on one line in the size it has now. Lines count only then. */
    fun small(sp: Float) {
        large = textSize
        small = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, sp, resources.displayMetrics)
        lines = maxLines
    }

    fun show(next: String) {
        val same = small == 0f || wide(next) == wide(text)
        still = same && maxLines == 1 && isLaidOut && !isLayoutRequested && paint.measureText(next) == paint.measureText(text, 0, text.length)
        text = next
        still = false
        if (!same) requestLayout() // a TextView with a fixed width does not ask by itself, and the size could change
    }

    /** The width of [t] in the large size, whatever size it has now: so the same text always gets the same answer. */
    private fun wide(t: CharSequence): Float {
        if ('\n' in t) return Float.POSITIVE_INFINITY
        probe.set(paint)
        probe.textSize = large
        return probe.measureText(t, 0, t.length)
    }

    override fun onMeasure(widthSpec: Int, heightSpec: Int) {
        if (small > 0f) {
            val one = onOneLine(wide(text), MeasureSpec.getSize(widthSpec).takeIf { MeasureSpec.getMode(widthSpec) != MeasureSpec.UNSPECIFIED })
            still = true // it is being measured already
            setTextSize(TypedValue.COMPLEX_UNIT_PX, if (one) large else small)
            maxLines = if (one) 1 else lines
            still = false
        }
        super.onMeasure(widthSpec, heightSpec)
    }

    /** TextView asks for a layout on every new text; without one it lays its line out again itself when it draws. */
    override fun requestLayout() {
        if (!still) super.requestLayout()
    }
}
