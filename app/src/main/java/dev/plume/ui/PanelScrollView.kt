package dev.plume.ui

import android.content.Context
import android.graphics.Rect
import android.util.AttributeSet
import android.view.ViewGroup
import android.widget.ScrollView

/** How much of what scrolls away dissolves at the list's edge, in dp. */
internal const val LIST_FADE = 28

/**
 * Where a list [view] px high, scrolled to [at], goes for a row from [top] to [bottom]: down, the row's end lands on the
 * list's end; up, [fade] px of what is above stay in sight, above the row's group title when it has one ([head], else
 * [top]). The row itself always wins.
 */
internal fun listScroll(at: Int, view: Int, head: Int, top: Int, bottom: Int, fade: Int): Int {
    if (bottom - top > view) return maxOf(0, top)
    val low = bottom - view
    return maxOf(0, at.coerceIn(low, maxOf(low, head - fade)))
}

/** How much of [fade] shows at the end of a list that ends at [edge]: as much as is cut of the row there, none when no row is. */
internal fun endFade(edge: Int, top: Int, bottom: Int, fade: Int): Float =
    (minOf(bottom - edge, edge - top).toFloat() / fade).coerceIn(0f, 1f)

/** The settings panel's list. Rows dissolve where they leave it, instead of being cut, and the focused one never does. */
class PanelScrollView(context: Context, attrs: AttributeSet?) : ScrollView(context, attrs) {
    init {
        isVerticalFadingEdgeEnabled = true
        setFadingEdgeLength(context.dp(LIST_FADE))
    }

    private val list get() = getChildAt(0) as? ViewGroup

    // ScrollView's own keeps the focused row a whole fade away from both ends, which moves the list at every step.
    // The list's own bottom padding stays free under the focused row, wherever it is.
    override fun computeScrollDeltaToGetChildRectOnScreen(rect: Rect): Int {
        val rows = list ?: return 0
        val at = (0 until rows.childCount).firstOrNull { rows.getChildAt(it).hasFocus() } ?: -1
        val title = rows.getChildAt(at - 1)?.takeIf { !it.hasFocusable() }
        return listScroll(scrollY, height - paddingTop - paddingBottom, title?.top ?: rect.top, rect.top, rect.bottom + rows.paddingBottom, verticalFadingEdgeLength) - scrollY
    }

    override fun getBottomFadingEdgeStrength(): Float {
        val rows = list ?: return 0f
        val edge = scrollY + height - paddingBottom
        val cut = (0 until rows.childCount).map(rows::getChildAt).firstOrNull { it.top < edge && it.bottom > edge } ?: return 0f
        return endFade(edge, cut.top, cut.bottom, verticalFadingEdgeLength)
    }
}
