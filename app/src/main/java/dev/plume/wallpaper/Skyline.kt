package dev.plume.wallpaper

import android.annotation.SuppressLint
import android.graphics.Canvas
import android.graphics.Path
import android.graphics.Rect
import android.view.Gravity
import android.view.View
import android.view.ViewTreeObserver
import android.widget.FrameLayout
import android.widget.LinearLayout
import dev.plume.MainActivity
import dev.plume.home.shownScale
import dev.plume.theme.BehindFit
import dev.plume.ui.Backdrop
import dev.plume.ui.GLASS_H
import dev.plume.ui.GLASS_W
import dev.plume.ui.dp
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
 * It finds only land darker than its sky, all across the picture; [middleSkyline] looks for the rest.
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
        val y = rows[x]
        (y + peak(down[(y - 1) * w + x], down[y * w + x], if (y + 1 < h) down[(y + 1) * w + x] else 0f)) / h
    }
}

/** Between two rows: where the step would peak, from the one at a row and its neighbours. */
private fun peak(up: Float, here: Float, under: Float): Float {
    val bend = up - 2 * here + under
    return if (bend < 0f) ((up - under) / (2 * bend)).coerceIn(-.5f, .5f) else 0f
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

/** The land's line in [px]: the one all across the picture, or else the one in its middle. */
internal fun landLine(px: IntArray, w: Int, h: Int): FloatArray? = skyline(px, w, h) ?: middleSkyline(px, w, h)

/** How many rows the second line may climb or fall from one column to the next. */
private const val SLOPE = 4
/** The second line's mean step, at least, and the step under which a column of it is weak. */
private const val MIDDLE_STEP = 32f
private const val MIDDLE_FAINT = 9f
/** The mean step in the sky over it, at most: leaves, reefs and towns have edges everywhere. */
private const val MIDDLE_SKY = 2.6f
/** The mean step in the land under it, at least: a cloud has a sharp top too, but it is smooth inside. */
private const val MIDDLE_LAND = 5.5f
/** The same when the land is lighter than its sky, as most clouds are: only snow or rock has this much in it. */
private const val MIDDLE_LIGHT_LAND = 14f
/** The columns, as a share, where the colour a little under the line may be the one over it: a wire has it on both sides. */
private const val MIDDLE_SAME = .13f
/** The most rows it climbs in 8 columns: more is a jump from one thing to another. */
private const val MIDDLE_JUMP = 16

/**
 * A second look, for a picture that has no [skyline]: land that is lighter than its sky (snow at night, a sunlit dune),
 * or that has a clear line only in the middle. It looks at the middle half of the width, and not near the top or the
 * bottom. The line has a sharp step of either sign, a calm sky over it and a busier land under it. It is NaN in the
 * columns it does not cover: no box that reaches into them is cut or fitted. More pictures have such a line than have
 * land, so a doubtful one is none.
 */
internal fun middleSkyline(px: IntArray, w: Int, h: Int): FloatArray? {
    val n = w / 2
    val left = w / 4
    // Sums down each column, so the mean of any run of pixels is one subtraction.
    val sums = Array(3) { IntArray((h + 1) * n) }
    for (y in 0 until h) for (x in 0 until n) for (c in 0..2)
        sums[c][(y + 1) * n + x] = sums[c][y * n + x] + (px[y * w + left + x] shr (16 - 8 * c) and 0xFF)
    /** How much the [k] pixels from (x, y) down differ from the [k] over them. */
    fun step(x: Int, y: Int, k: Int): Float {
        if (y < k || y > h - k) return 0f
        var d = 0
        for (s in sums) d += abs(s[(y + k) * n + x] - 2 * s[y * n + x] + s[(y - k) * n + x])
        return d / (3f * k)
    }
    val fine = FloatArray(h * n) { if (it < n) 0f else step(it % n, it / n, 1) }
    val sharp = FloatArray(h * n) // the sharp steps down to a row, added up
    val all = FloatArray(h * n) // all steps down to a row, added up
    for (i in n until h * n) {
        sharp[i] = sharp[i - n] + maxOf(0f, fine[i] - MIDDLE_FAINT)
        all[i] = all[i - n] + minOf(45f, fine[i])
    }
    fun worth(x: Int, y: Int): Float {
        val i = y * n + x
        return ((fine[i] - 4) * 1.33f).coerceIn(0f, 40f) + minOf(40f, step(x, y, 3)) / 2 -
            minOf(30f, sharp[i - 3 * n] * .12f) + (all[i + 8 * n] - all[i + n]) * .067f
    }
    val top = h * 3 / 20
    val rows = h * 3 / 5 - top
    val from = Array(n) { ByteArray(rows) }
    var best = FloatArray(rows) { worth(0, top + it) }
    for (x in 1 until n) {
        val next = FloatArray(rows)
        for (y in 0 until rows) {
            var most = Float.NEGATIVE_INFINITY
            for (d in maxOf(-SLOPE, -y)..minOf(SLOPE, rows - 1 - y)) {
                val v = best[y + d] - d * d * 1.5f
                if (v > most) { most = v; from[x][y] = d.toByte() }
            }
            next[y] = most + worth(x, top + y)
        }
        best = next
    }
    val line = IntArray(n)
    line[n - 1] = top + best.indices.maxByOrNull { best[it] }!!
    for (x in n - 1 downTo 1) line[x - 1] = line[x] + from[x][line[x] - top]

    fun at(x: Int, down: Int = 0) = fine[(line[x] + down) * n + x]
    if ((0 until n).count { at(it) < MIDDLE_FAINT } > n * .04f) return null
    if ((0 until n).sumOf { at(it).toDouble() } < MIDDLE_STEP * n) return null
    if ((8 until n).any { abs(line[it] - line[it - 8]) > MIDDLE_JUMP }) return null
    val land = (0 until n).sumOf { x -> ((all[(line[x] + 19) * n + x] - all[(line[x] + 3) * n + x]) / 16).toDouble() } / n
    var same = 0
    var light = 0
    for (x in 0 until n) {
        var size = 0
        var lighter = 0
        for (s in sums) {
            fun run(from: Int) = s[(line[x] + from + 8) * n + x] - s[(line[x] + from) * n + x]
            val d = run(2) - run(-10)
            size += abs(d)
            lighter += d
        }
        if (size < 3 * 8 * 8) same++
        if (lighter > 0) light++
    }
    if (same > n * MIDDLE_SAME || land < if (light * 2 > n) MIDDLE_LIGHT_LAND else MIDDLE_LAND) return null
    val sky = FloatArray(n) { x -> (h / 9 until line[x] - 3).sumOf { maxOf(0f, fine[it * n + x] - 3).toDouble() }.toFloat() / maxOf(1, line[x] - 3 - h / 9) }
    sky.sort()
    if (sky[n / 2] > MIDDLE_SKY) return null
    return FloatArray(w) { x -> if (x - left !in 0 until n) Float.NaN else (line[x - left] + peak(at(x - left, -1), at(x - left), at(x - left, 1))) / h }
}

/** How much of the box from ([left], [top]) to ([right], [bottom]) (shares of the screen) is under [line], 0-1; NaN when it reaches where [line] is not known. */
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

/** A stack that may change its size hides at most this much of itself, and at most [FIT_PART] of each quarter of its width: a digit. */
private const val FIT_LAND = 1f / 6
private const val FIT_PART = .4f
private const val FIT_STEPS = 24

/** How a stack stands behind the land: its scale from its top, and how far it moved up; [front]: it cannot, so it stands in front. */
internal data class LandPlace(val scale: Float = 1f, val up: Float = 0f, val front: Boolean = false)

private val AS_LAID_OUT = LandPlace()

/**
 * The biggest scale of [least]..[most] at which the box ([left] to [bottom], shares of the screen) can still be read behind
 * the land under [line]; when there is none, then a half or all of [rise] higher. It grows from its top, at [middle] across.
 * It stays as it is when the land does not reach it, and in front when the land hides too much at any size.
 */
internal fun landPlace(
    line: FloatArray, left: Float, top: Float, right: Float, bottom: Float, middle: Float, least: Float, most: Float, rise: Float,
): LandPlace {
    fun land(scale: Float, up: Float, a: Float = 0f, b: Float = 1f): Float {
        val from = middle + (left - middle) * scale
        val wide = (right - left) * scale
        return landShare(line, from + wide * a, top - up, from + wide * b, top - up + (bottom - top) * scale)
    }
    // At the biggest size whose whole place has a known line; none, not even as laid out: it stays in front.
    val big = maxOf(most, 1f)
    val reach = (0..FIT_STEPS).asSequence().map { land(big - (big - 1) * it / FIT_STEPS, 0f) }.firstOrNull { !it.isNaN() }
    if (reach == null || reach == 0f) return AS_LAID_OUT
    for (up in floatArrayOf(0f, rise / 2, rise)) for (i in 0..FIT_STEPS) {
        val scale = most - (most - least) * i / FIT_STEPS
        if (land(scale, up) <= FIT_LAND && (0..3).all { land(scale, up, it / 4f, (it + 1) / 4f) <= FIT_PART }) return LandPlace(scale, up)
    }
    return LandPlace(front = true)
}

/** The last wallpaper's line, by its pixels: a rebuilt Home gets it at once. UI thread only. */
private var known: Pair<WeakReference<IntArray>, FloatArray?>? = null

/**
 * A theme's `behindWallpaper` stack: what is in it ends where the wallpaper's land begins, as if it stood behind it. The
 * path is made when the line, the size or the place changes, and drawing only clips to it. With [may] the stack also takes
 * the size and the place at which it can be read there. That is drawn, not laid out: its motion keeps the view's own.
 */
@SuppressLint("ViewConstructor")
internal class BehindStack(private val a: MainActivity, private val may: BehindFit?) : FrameLayout(a) {
    private var line: FloatArray? = null
    private var reading: IntArray? = null // the wallpaper whose line is being looked for
    private var clipped = false
    private val path = Path()
    private val at = IntArray(2)
    private val wall = IntArray(2)
    private var fit = AS_LAID_OUT // [LandPlace.up] in px
    private var middle = 0f // where across it grows from, px
    private var fitLine: FloatArray? = null // what [fit] is for
    private val fitBox = Rect()
    private val box = Rect()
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
        if (px == null || last?.first?.get() === px) {
            show(if (px == null) null else last?.second)
            // Under a cover, and until a new wallpaper's line is known, it keeps its size.
            if (line == null && fit != AS_LAID_OUT && a.cover?.now == null) { fit = AS_LAID_OUT; fitLine = null; invalidate() }
            return
        }
        show(null)
        if (a.isDestroyed || reading === px) return
        reading = px
        a.io.execute {
            val found = landLine(px, GLASS_W, GLASS_H)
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

    /** The [fit] for [line] where the layout has the stack: a motion on its way must not change it. */
    private fun refit(line: FloatArray, back: View) {
        if (may == null) return
        box.set(0, 0, width, height)
        a.layout.root?.offsetDescendantRectToMyCoords(this, box)
        if (line === fitLine && box == fitBox) return
        fitLine = line
        fitBox.set(box)
        val gravity = layoutParams.let { if (it is LinearLayout.LayoutParams) it.gravity else (it as? LayoutParams)?.gravity ?: 0 }
        middle = when (Gravity.getAbsoluteGravity(gravity, layoutDirection) and Gravity.HORIZONTAL_GRAVITY_MASK) {
            Gravity.LEFT -> 0f
            Gravity.RIGHT -> width.toFloat()
            else -> width / 2f
        }
        val w = back.width.toFloat()
        val h = back.height.toFloat()
        fit = landPlace(line, (box.left + paddingLeft) / w, (box.top + paddingTop) / h, (box.right - paddingRight) / w, (box.bottom - paddingBottom) / h,
            (box.left + middle) / w, may.least, may.most, context.dp(may.rise) / h).let { it.copy(up = it.up * h) }
        invalidate()
    }

    private fun place() {
        val line = line ?: return
        val back = a.layout.wallpaper ?: return
        if (back.width == 0 || width == 0) return
        back.getLocationInWindow(wall)
        getLocationInWindow(at)
        val scale = shownScale(this)
        val size = ((back.width * 31 + back.height) * 31 + width) * 31 + height
        if (seen == size && seenX == at[0] - wall[0] && seenY == at[1] - wall[1] && seenScale == scale || scale == 0f) return
        seen = size
        seenX = at[0] - wall[0]
        seenY = at[1] - wall[1]
        seenScale = scale
        // As it stands on the screen: Home can be small beside the settings.
        val shown = shownScale(back)
        val w = back.width * shown
        val h = back.height * shown
        refit(line, back)
        fun across(px: Int) = (seenX + (middle + (px - middle) * fit.scale) * scale) / w
        fun down(px: Int) = (seenY + (paddingTop + (px - paddingTop) * fit.scale - fit.up) * scale) / h
        val land = landShare(line, across(paddingLeft), down(paddingTop), across(width - paddingRight), down(height - paddingBottom))
        val was = clipped
        clipped = !fit.front && land > 0f && land <= MOST_LAND
        if (clipped) {
            // Everything above the line, far past the screen's other sides: a lifted child may reach over the stack's own.
            fun x(px: Float) = (px - seenX) / scale
            fun y(px: Float) = (px - seenY) / scale
            path.rewind()
            path.moveTo(x(-w), y(-h))
            fun row(i: Int) = y(if (line[i].isNaN()) 2 * h else line[i] * h) // where it is not known, nothing is cut
            path.lineTo(x(-w), row(0))
            for (i in line.indices) path.lineTo(x((i + .5f) / line.size * w), row(i))
            path.lineTo(x(2 * w), row(line.lastIndex))
            path.lineTo(x(2 * w), y(-h))
            path.close()
        }
        if (clipped || was) invalidate()
    }

    override fun dispatchDraw(canvas: Canvas) {
        if (!clipped && fit == AS_LAID_OUT) return super.dispatchDraw(canvas)
        val saved = canvas.save()
        if (clipped) canvas.clipPath(path)
        canvas.translate(0f, -fit.up)
        canvas.scale(fit.scale, fit.scale, middle, paddingTop.toFloat())
        super.dispatchDraw(canvas)
        canvas.restoreToCount(saved)
    }
}
