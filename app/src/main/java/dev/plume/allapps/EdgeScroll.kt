package dev.plume.allapps

import android.content.Context
import android.graphics.Rect
import android.util.AttributeSet
import android.widget.ScrollView

/** The scroller of All apps. With [edge] set, the item in focus stops that far from the top and the bottom, and the first row shows what is above it. */
internal class EdgeScroll(context: Context, attrs: AttributeSet?) : ScrollView(context, attrs) {
    var edge = 0

    override fun computeScrollDeltaToGetChildRectOnScreen(rect: Rect): Int {
        if (edge == 0 || childCount == 0) return super.computeScrollDeltaToGetChildRectOnScreen(rect)
        val end = maxOf(0, getChildAt(0).height + paddingTop + paddingBottom - height)
        val to = when {
            rect.top < height / 4 -> 0
            rect.top - edge < scrollY -> rect.top - edge
            rect.bottom + edge > scrollY + height -> rect.bottom + edge - height
            else -> scrollY
        }
        return to.coerceIn(0, end) - scrollY
    }
}
