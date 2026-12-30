package dev.plume.ui

import android.content.Context
import android.graphics.Rect
import android.view.View
import android.widget.LinearLayout

/**
 * Rows of [across] children, laid out one under the other, that measure as one row: what stands below keeps its place,
 * and the whole moves up or down to show another row ([turn]). No row is laid out again for it.
 *
 * [room] px above and below the row on show are not cut, for a focused tile's lift, and the rows stand that far apart,
 * so nothing of another row shows at rest. [hides]: the children of the other rows are INVISIBLE too (texts whose colour
 * is measured behind all that is shown).
 */
internal class TurnRow(context: Context, private val room: Int, private val hides: Boolean = false) : LinearLayout(context) {
    var across = 1
        set(v) {
            if (field == v) return
            field = v
            requestLayout()
        }

    /** Row position: a row that is not full stands at the start, in the middle or at the end; mirrored in right-to-left. */
    var align = "left"
        set(v) {
            if (field == v) return
            field = v
            requestLayout()
        }
    private var row = 0f
    private val shown = Rect()

    /** Shows row [row], from 0; between two whole numbers a part of both. */
    fun turn(row: Float) {
        this.row = row
        val up = row * (height + room)
        translationY = -up
        shown.set(-room, up.toInt() - room, width + room, up.toInt() + height + room)
        clipBounds = shown // a view property, as the move is: nothing is drawn again
        if (hides) for (i in 0 until childCount) {
            val at = i / across
            getChildAt(i).visibility = if (at > row - 1 && at < row + 1) View.VISIBLE else View.INVISIBLE
        }
    }

    // ponytail: a child stands by its index, so one that a theme hides (GONE) leaves its place empty. Count only the
    // shown children, here and in appStep, if a theme needs the gap closed.
    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        var wide = 0
        var tall = 0
        var x = 0
        for (i in 0 until childCount) {
            val v = getChildAt(i)
            measureChildWithMargins(v, widthMeasureSpec, 0, heightMeasureSpec, 0)
            val p = v.layoutParams as LayoutParams
            if (i % across == 0) x = 0
            x += p.marginStart + v.measuredWidth + p.marginEnd
            wide = maxOf(wide, x)
            tall = maxOf(tall, v.measuredHeight)
        }
        setMeasuredDimension(resolveSize(wide, widthMeasureSpec), resolveSize(tall, heightMeasureSpec))
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        val widths = IntArray((childCount + across - 1) / across)
        for (i in 0 until childCount) {
            val v = getChildAt(i)
            val p = v.layoutParams as LayoutParams
            widths[i / across] += p.marginStart + v.measuredWidth + p.marginEnd
        }
        var x = 0
        for (i in 0 until childCount) {
            val v = getChildAt(i)
            val p = v.layoutParams as LayoutParams
            if (i % across == 0) x = rowOffset(r - l, widths[i / across], align)
            x += p.marginStart
            val left = if (layoutDirection == View.LAYOUT_DIRECTION_RTL) r - l - x - v.measuredWidth else x
            val top = i / across * (b - t + room)
            v.layout(left, top, left + v.measuredWidth, top + v.measuredHeight)
            x += v.measuredWidth + p.marginEnd
        }
        turn(row) // the height may be another one now
    }
}

/** Where a row of [width] px stands in a [box] px row: at the start, in the middle or at the end. */
internal fun rowOffset(box: Int, width: Int, align: String): Int = when (align) {
    "centre" -> (box - width) / 2
    "right" -> box - width
    else -> 0
}
