package dev.plume.ui

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Outline
import android.graphics.Rect
import android.util.AttributeSet
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.view.animation.DecelerateInterpolator
import android.widget.HorizontalScrollView

/**
 * A row that scrolls by whole items: when focus moves past an edge, the focused item lands flush with
 * that edge of the padded area, so the row always shows full tiles and never half-cut ones. The items
 * sit on a fixed grid that exactly fills the area, so aligning one edge aligns them all.
 *
 * The row runs its own glide. HorizontalScrollView jumps with no motion when steps come less than
 * 250 ms apart, which is every step of a held key. Here each step moves the glide's end and the row
 * keeps moving from where it is, so a held key gives one smooth run.
 */
class SnapScrollView(context: Context, attrs: AttributeSet?) : HorizontalScrollView(context, attrs) {
    private var gliding = false
    private val glide = ValueAnimator().apply {
        duration = 150
        interpolator = DecelerateInterpolator()
        addUpdateListener {
            gliding = true
            scrollTo(it.animatedValue as Int, scrollY)
            gliding = false
            val f = it.animatedFraction
            hide(from.first + ((to.first - from.first) * f).toInt(), from.second + ((to.second - from.second) * f).toInt())
        }
    }
    private var target = 0
    /** False when the content places itself (the Continue Watching carousel centres its selection): focus does not scroll. */
    var follow = true

    /** The row of tiles. One that does not fit whole at the end of a scroll is not shown there: the row ends at its last whole tile. */
    var tiles: ViewGroup? = null
    /** What [tiles] hides on the left and on the right, in px. */
    var hidden = 0 to 0
        private set
    private var from = 0 to 0
    private var to = 0 to 0

    init {
        // Clip to our own bounds. The parent can't do it: it leaves clipping off so other views can lift.
        outlineProvider = object : ViewOutlineProvider() {
            override fun getOutline(view: View, outline: Outline) = outline.setRect(hidden.first, 0, view.width - hidden.second, view.height)
        }
        clipToOutline = true
        clipChildren = false // or the row inside clips the first tile's focus lift to its own edge
    }

    // HorizontalScrollView asks this before every focus scroll. We do the scroll and tell it 0, so its own
    // scroller (and its instant jump) never runs.
    override fun computeScrollDeltaToGetChildRectOnScreen(rect: Rect): Int {
        if (!follow) return 0
        val from = if (glide.isRunning) target else scrollX
        val d = snapDelta(rect.left, rect.right, from, paddingLeft, width - paddingLeft - paddingRight)
        if (d != 0) glideTo(from + d)
        return 0
    }

    // HorizontalScrollView moves focus only to an item within this distance of what's on screen, and drops it
    // otherwise. On a held key the glide runs a few items behind focus (Continue watching cards are wide), so
    // allow the whole row: the next item is always one step away.
    override fun getMaxScrollAmount() = maxOf(width, getChildAt(0)?.width ?: 0)

    private fun glideTo(x: Int) {
        val max = maxOf(0, (getChildAt(0)?.width ?: 0) - (width - paddingLeft - paddingRight))
        target = x.coerceIn(0, max)
        if (!isLaidOut) return scrollTo(target, scrollY)
        glide.cancel()
        glide.setIntValues(scrollX, target)
        from = hidden
        to = cutAt(target)
        glide.start()
    }

    private fun hide(left: Int, right: Int) {
        if (hidden.first == left && hidden.second == right) return
        hidden = left to right
        invalidateOutline()
    }

    private fun cutAt(x: Int): Pair<Int, Int> {
        val row = tiles ?: return 0 to 0
        val box = Rect()
        val spans = (0 until row.childCount).map(row::getChildAt).filter { it.visibility == View.VISIBLE }.map {
            box.set(0, 0, it.width, 0)
            offsetDescendantRectToMyCoords(it, box)
            box.left to box.right
        }
        return cut(spans, x, paddingLeft, paddingRight, width)
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        super.onLayout(changed, l, t, r, b)
        if (glide.isRunning) to = cutAt(target) // the tiles changed on the way
    }

    // Any other scroll (a reset to the start) wins over the glide. A layout calls scrollTo with the place we're
    // already at (Continue watching adds cards as focus moves on); that must not stop the glide, or the row
    // stalls while focus walks off screen.
    override fun scrollTo(x: Int, y: Int) {
        if (!gliding && glide.isRunning && (x != scrollX || y != scrollY)) glide.cancel()
        super.scrollTo(x, y)
        // Also at the end of each layout, which scrolls to where it is.
        if (!gliding && !glide.isRunning) cutAt(scrollX).let { hide(it.first, it.second) }
    }

    companion object {
        /** How far a row scrolled to [at] must move so [left]..[right] fits its padded area of width [inner]. */
        fun snapDelta(left: Int, right: Int, at: Int, padLeft: Int, inner: Int): Int {
            val l = at + padLeft
            val r = l + inner
            return when {
                left < l -> left - l
                // Taller than the viewport (a layout pass mid-rebuild): show its start, as ScrollView does.
                right > r -> if (right - left > inner) left - l else right - r
                else -> 0
            }
        }

        /**
         * How much to hide on the left and right of a row [width] wide, scrolled to [at], so that none of its [spans] (left to
         * right) shows cut. A row whose tiles fill it exactly hides nothing.
         */
        fun cut(spans: List<Pair<Int, Int>>, at: Int, padLeft: Int, padRight: Int, width: Int): Pair<Int, Int> {
            val whole = spans.filter { it.first >= at + padLeft && it.second <= at + width - padRight }
            if (whole.isEmpty()) return 0 to 0
            val left = whole.minOf { it.first }
            val right = whole.maxOf { it.second }
            return (if (spans.any { it.first < left }) maxOf(0, left - padLeft - at) else 0) to
                (if (spans.any { it.second > right }) maxOf(0, width - (right + padRight - at)) else 0)
        }
    }
}
