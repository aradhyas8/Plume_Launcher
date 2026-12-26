package dev.plume.wallpaper

import android.annotation.SuppressLint
import android.graphics.Canvas
import android.graphics.Path
import android.view.View
import android.view.ViewTreeObserver
import android.widget.FrameLayout
import dev.plume.MainActivity
import dev.plume.ui.Backdrop
import dev.plume.ui.GLASS_H
import dev.plume.ui.GLASS_W
import java.lang.ref.WeakReference
import kotlin.math.abs

// ---------- the foreground of a wallpaper ----------
// A ridge or a skyline under a calm sky: a line from the left edge to the right one. It is found on the small copy that
// glass already has, and only for a theme that draws something behind it.

/** An edge is the step between the mean of this many pixels on each side of it. */
private const val REACH = 2
/** What the line pays per row to climb or fall across a plain sky; less along an upright edge (the side of a house). */
private const val CLIMB = 12f
/** What it pays for the edges it leaves above itself, up to [MOST_ABOVE]: the top one is the skyline, not a shore under it. */
private const val ABOVE = .25f
private const val MOST_ABOVE = 25f
/** Steps smaller than this, in levels, are texture and noise. */
private const val FAINT = 8f
/** The mean step along a clear line, in levels, and how many times the sky's it is, at least. */
private const val CLEAR_STEP = 20f
private const val CLEAR_TIMES = 5f
/** A line that climbs more than this across plain sky, in rows per column, went round a cloud or the moon. */
private const val BARE = .07f

/**
 * The line between the sky and the land of [px] ([w] x [h], as the screen shows them): for each column how far down it
 * is, 0-1. Null when there is no clear one: soft clouds, a busy picture, a plain colour.
 *
 * It is the path from left to right along the strongest steps from light to dark (dynamic programming), then tested. The
 * numbers were tuned on real landscapes: a line in the wrong place cuts a clock in half, so a doubtful one is none.
 * ponytail: only land darker than its sky; snow under a night sky gives none. A second pass for light land would find it,
 * with more false lines to refuse.
 */
internal fun skyline(px: IntArray, w: Int, h: Int): FloatArray? {
    val down = steps(px, w, h, across = false)
    val across = steps(px, w, h, across = true)
    val from = IntArray(w * h) // the row in the column before that the best path to here came from
    var best = FloatArray(h)
    var next = FloatArray(h)
    for (x in 0 until w) {
        fun climb(y: Int) = maxOf(1f, CLIMB - abs(across[y * w + x]) / 2)
        // The cheapest way to each row, in two passes: from above, then from below.
        for (y in 0 until h) from[y * w + x] = y
        for (y in 1 until h) (best[y - 1] - climb(y - 1)).let { if (it > best[y]) { best[y] = it; from[y * w + x] = from[(y - 1) * w + x] } }
        for (y in h - 2 downTo 0) (best[y + 1] - climb(y)).let { if (it > best[y]) { best[y] = it; from[y * w + x] = from[(y + 1) * w + x] } }
        var above = 0f
        for (y in 0 until h) {
            if (y >= 2 * REACH) above += maxOf(0f, down[(y - 2 * REACH) * w + x] - FAINT)
            next[y] = best[y] + if (y < REACH || y > h - REACH) -255f
                else down[y * w + x].coerceIn(0f, 60f) - minOf(above * ABOVE, MOST_ABOVE)
        }
        val t = best
        best = next
        next = t
    }
    val rows = IntArray(w)
    rows[w - 1] = best.indices.maxByOrNull { best[it] }!!
    for (x in w - 1 downTo 1) rows[x - 1] = from[rows[x] * w + x]
    if (!clear(down, across, rows, w, h)) return null
    return FloatArray(w) { x ->
        // Between two rows: where the step would peak, from its neighbours.
        val y = rows[x]
        val up = down[(y - 1) * w + x]
        val under = if (y + 1 < h) down[(y + 1) * w + x] else 0f
        val bend = up - 2 * down[y * w + x] + under
        (y + if (bend < 0f) ((up - under) / (2 * bend)).coerceIn(-.5f, .5f) else 0f) / h
    }
}

/** For each pixel how much the colour changes from those above it (or left of it, [across]) to it and on; below 0: it gets lighter. */
private fun steps(px: IntArray, w: Int, h: Int, across: Boolean): FloatArray {
    val stride = if (across) 1 else w
    val out = FloatArray(w * h)
    for (y in 0 until h) for (x in 0 until w) {
        if ((if (across) x else y) !in REACH..(if (across) w else h) - REACH) continue
        val i = y * w + x
        var r = 0
        var g = 0
        var b = 0
        for (k in 0 until REACH) {
            val p = px[i - (k + 1) * stride]
            val q = px[i + k * stride]
            r += (p shr 16 and 0xFF) - (q shr 16 and 0xFF)
            g += (p shr 8 and 0xFF) - (q shr 8 and 0xFF)
            b += (p and 0xFF) - (q and 0xFF)
        }
        val size = (abs(r) + abs(g) + abs(b)) / (3f * REACH)
        out[i] = if (r * 3 + g * 6 + b < -10 * REACH) -size else size
    }
    return out
}

private fun clear(down: FloatArray, across: FloatArray, rows: IntArray, w: Int, h: Int): Boolean {
    var line = 0f
    var weak = 0
    var sky = 0f
    var skyCount = 0
    var bare = 0
    for (x in 0 until w) {
        if (rows[x] < REACH || rows[x] > h - REACH) return false
        val s = down[rows[x] * w + x]
        line += s
        if (s < FAINT) weak++
        for (y in 0 until rows[x] - REACH) { sky += abs(down[y * w + x]); skyCount++ }
        if (x > 0) for (y in minOf(rows[x - 1], rows[x]) until maxOf(rows[x - 1], rows[x])) if (abs(across[y * w + x]) < FAINT) bare++
    }
    line /= w
    return line >= CLEAR_STEP && weak <= w * .03f && bare <= w * BARE &&
        skyCount > w * h * .06f && line > sky / skyCount * CLEAR_TIMES
}

/** How much of the box from ([left], [top]) to ([right], [bottom]) (shares of the screen) is under [line], 0-1. */
internal fun landShare(line: FloatArray, left: Float, top: Float, right: Float, bottom: Float): Float {
    if (bottom <= top || right <= left) return 0f
    val from = (left * line.size).toInt().coerceIn(0, line.size - 1)
    val to = (right * line.size).toInt().coerceIn(from, line.size - 1)
    var under = 0f
    for (x in from..to) under += ((bottom - line[x]) / (bottom - top)).coerceIn(0f, 1f)
    return under / (to - from + 1)
}

/** The most of the stack that the land may hide: more and what is in it no longer reads. */
internal const val MOST_LAND = 1f / 3

/** The last wallpaper's line, by its pixels: a rebuilt Home gets it at once. UI thread only. */
private var known: Pair<WeakReference<IntArray>, FloatArray?>? = null

/**
 * A theme's `behindWallpaper` stack: what is in it ends where the wallpaper's land begins, as if it stood behind it. The
 * path is made when the line, the size or the place changes, and drawing only clips to it.
 */
@SuppressLint("ViewConstructor")
internal class BehindStack(private val a: MainActivity) : FrameLayout(a) {
    private var line: FloatArray? = null
    private var reading: IntArray? = null // the wallpaper whose line is being looked for
    private var clipped = false
    private val path = Path()
    private val at = IntArray(2)
    private val wall = IntArray(2)
    private var seen = 0 // the size of the wallpaper and the stack that the path is for
    private var seenX = 0
    private var seenY = 0
    private var seenScale = 0f
    /** A motion moves the stack without drawing it again: its place is read before each frame, which costs a few additions. */
    private val frame = ViewTreeObserver.OnPreDrawListener { place(); true }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        a.behind = this
        fit()
    }

    override fun onDetachedFromWindow() {
        if (a.behind === this) a.behind = null
        show(null)
        super.onDetachedFromWindow()
    }

    /** The wallpaper on screen changed, or something stands in for it: only a still wallpaper itself has a foreground. */
    fun fit() {
        val px = a.glassPixels.takeIf { a.cover?.now == null && Backdrop.of(a.currentWallpaper()) == Backdrop.PICTURE }
        val last = known
        if (px == null || last?.first?.get() === px) return show(if (px == null) null else last?.second)
        show(null)
        if (a.isDestroyed || reading === px) return
        reading = px
        a.io.execute {
            val found = skyline(px, GLASS_W, GLASS_H)
            a.ui.post {
                if (reading === px) reading = null
                if (a.glassPixels !== px) return@post // a newer wallpaper started its own read
                known = WeakReference(px) to found
                if (a.behind === this) fit()
            }
        }
    }

    private fun show(next: FloatArray?) {
        if (next === line) return
        viewTreeObserver.removeOnPreDrawListener(frame)
        line = next
        seen = 0
        clipped = false
        if (next != null) viewTreeObserver.addOnPreDrawListener(frame)
        invalidate()
    }

    private fun place() {
        val line = line ?: return
        val back = a.layout.wallpaper ?: return
        if (back.width == 0 || width == 0) return
        back.getLocationInWindow(wall)
        getLocationInWindow(at)
        var scale = 1f
        var v: View? = this
        while (v != null) { scale *= v.scaleX; v = v.parent as? View }
        val size = ((back.width * 31 + back.height) * 31 + width) * 31 + height
        if (seen == size && seenX == at[0] - wall[0] && seenY == at[1] - wall[1] && seenScale == scale || scale == 0f) return
        seen = size
        seenX = at[0] - wall[0]
        seenY = at[1] - wall[1]
        seenScale = scale
        val w = back.width.toFloat()
        val h = back.height.toFloat()
        val land = landShare(line, (seenX + paddingLeft * scale) / w, (seenY + paddingTop * scale) / h,
            (seenX + (width - paddingRight) * scale) / w, (seenY + (height - paddingBottom) * scale) / h)
        val was = clipped
        clipped = land > 0f && land <= MOST_LAND
        if (clipped) {
            // Everything above the line, far past the screen's other sides: a lifted child may reach over the stack's own.
            fun x(px: Float) = (px - seenX) / scale
            fun y(px: Float) = (px - seenY) / scale
            path.rewind()
            path.moveTo(x(-w), y(-h))
            path.lineTo(x(-w), y(line[0] * h))
            for (i in line.indices) path.lineTo(x((i + .5f) / line.size * w), y(line[i] * h))
            path.lineTo(x(2 * w), y(line.last() * h))
            path.lineTo(x(2 * w), y(-h))
            path.close()
        }
        if (clipped || was) invalidate()
    }

    override fun dispatchDraw(canvas: Canvas) {
        if (!clipped) return super.dispatchDraw(canvas)
        val saved = canvas.save()
        canvas.clipPath(path)
        super.dispatchDraw(canvas)
        canvas.restoreToCount(saved)
    }
}
