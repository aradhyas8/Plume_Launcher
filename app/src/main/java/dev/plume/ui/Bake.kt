package dev.plume.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import kotlin.math.ceil
import kotlin.math.pow

/** A blurred picture is this many pixels across at most: a blur has no detail to keep, and it costs 230 KB, not 8 MB. */
internal const val BLUR_W = 320

/**
 * What is drawn into a picture once, so that nothing is left to do per frame: a [blur] of this radius on the
 * [BLUR_W] px copy (the same strength at any size), how far each side fades to nothing (0-1), and the theme's [mask] file.
 */
internal data class Bake(
    val blur: Int? = null, val left: Float = 0f, val top: Float = 0f, val right: Float = 0f, val bottom: Float = 0f, val mask: String? = null,
) {
    val fades get() = left > 0f || top > 0f || right > 0f || bottom > 0f
}

/** Which part of a picture is kept ([x], [y], [w], [h]) and the size it is drawn at. */
internal data class Cut(val x: Int, val y: Int, val w: Int, val h: Int, val outW: Int, val outH: Int)

/**
 * How a [sw] x [sh] picture goes into a [w] x [h] node (0: that side takes the picture's own size). [fill] crops it to
 * the node's shape, else it is kept whole. Never bigger than the node or the picture, nor wider than [most].
 */
internal fun cutFor(sw: Int, sh: Int, w: Int, h: Int, fill: Boolean, most: Int = Int.MAX_VALUE): Cut {
    val kx = if (w > 0) w.toFloat() / sw else Float.MAX_VALUE
    val ky = if (h > 0) h.toFloat() / sh else Float.MAX_VALUE
    val crop = fill && w > 0 && h > 0
    val k = if (crop) maxOf(kx, ky) else minOf(kx, ky)
    val cw = if (crop) Math.round(w / k).coerceIn(1, sw) else sw
    val ch = if (crop) Math.round(h / k).coerceIn(1, sh) else sh
    val s = minOf(k, 1f, most.toFloat() / cw)
    return Cut((sw - cw) / 2, (sh - ch) / 2, cw, ch, Math.round(cw * s).coerceAtLeast(1), Math.round(ch * s).coerceAtLeast(1))
}

/** Fades [px] ([w] x [h]) to nothing at its sides, each over its share of the picture; the ramp starts and ends softly. */
internal fun fadeSides(px: IntArray, w: Int, h: Int, left: Float, top: Float, right: Float, bottom: Float) {
    fun ramp(n: Int, from: Float, to: Float) = FloatArray(n) { i ->
        val at = (i + .5f) / n
        fun side(d: Float, over: Float) = if (over <= 0f) 1f else (d / over).coerceIn(0f, 1f).let { it * it * (3 - 2 * it) }
        side(at, from) * side(1 - at, to)
    }
    val across = ramp(w, left, right)
    val down = ramp(h, top, bottom)
    for (y in 0 until h) for (x in 0 until w) {
        val share = across[x] * down[y]
        if (share < 1f) px[y * w + x] = strength(px[y * w + x], share)
    }
}

/** Cuts [px] by the alpha of [mask], as many pixels, and multiplies them by its colour: white leaves them as they are. */
internal fun cutBy(px: IntArray, mask: IntArray) {
    for (i in px.indices) {
        val p = px[i]
        val m = mask[i]
        fun part(shift: Int) = ((p shr shift and 0xFF) * (m shr shift and 0xFF) + 127) / 255 shl shift
        px[i] = strength((p ushr 24 shl 24) or part(16) or part(8) or part(0), (m ushr 24) / 255f)
    }
}

private fun strength(p: Int, share: Float) = (p and 0xFFFFFF) or (((p ushr 24) * share + .5f).toInt() shl 24)

/** [boxBlur] for a picture with see-through parts: colours count as much as they show, or clear pixels would darken the edges. */
internal fun blurClear(px: IntArray, w: Int, h: Int, radius: Int): IntArray {
    val alpha = boxBlur(IntArray(px.size) { (px[it] ushr 24) * 0x010101 }, w, h, radius)
    val colour = boxBlur(IntArray(px.size) { i ->
        val a = px[i] ushr 24
        fun part(shift: Int) = (px[i] shr shift and 0xFF) * a / 255 shl shift
        part(16) or part(8) or part(0)
    }, w, h, radius)
    return IntArray(px.size) { i ->
        val a = alpha[i] and 0xFF
        fun part(shift: Int) = ((colour[i] shr shift and 0xFF) * 255 / a).coerceAtMost(255) shl shift
        if (a == 0) 0 else (a shl 24) or part(16) or part(8) or part(0)
    }
}

/** [src] as [cut] says. The same bitmap when there is nothing to do. */
internal fun cut(src: Bitmap, cut: Cut): Bitmap {
    if (cut.outW == src.width && cut.outH == src.height) return src
    val out = Bitmap.createBitmap(cut.outW, cut.outH, if (src.hasAlpha()) Bitmap.Config.ARGB_8888 else src.config ?: Bitmap.Config.ARGB_8888)
    if (!src.hasAlpha()) out.setHasAlpha(false)
    Canvas(out).drawBitmap(src, Rect(cut.x, cut.y, cut.x + cut.w, cut.y + cut.h), Rect(0, 0, cut.outW, cut.outH),
        Paint(Paint.FILTER_BITMAP_FLAG))
    return out
}

/**
 * Whether a blurred picture of [blurW] x [blurH] keeps that size under a mask, in a node of [w] x [h] that it fills: only
 * when the mask file ([maskSize]) has no more detail than the picture, else the mask's edges would get soft.
 */
internal fun keepsBlurSize(w: Int, h: Int, blurW: Int, blurH: Int, maskSize: Pair<Int, Int>?) =
    w > 0 && h > 0 && maskSize != null && maskSize.first <= blurW && maskSize.second <= blurH

/**
 * [src] as a [w] x [h] node shows it, with [bake] drawn in. [mask] reads the mask file as pixels of a size; null leaves
 * the picture whole. [maskSize] is the file's own size, null when unknown. Slow: never on the UI thread. It has alpha only
 * where the picture, a fade or a mask needs it.
 */
internal fun baked(src: Bitmap, w: Int, h: Int, fill: Boolean, bake: Bake?, maskSize: () -> Pair<Int, Int>? = { null }, mask: (Int, Int) -> IntArray?): Bitmap {
    val whole = cutFor(src.width, src.height, w, h, fill)
    if (bake == null) return cut(src, whole)
    var pic = cut(src, if (bake.blur == null) whole else cutFor(src.width, src.height, w, h, fill, BLUR_W))
    var clear = src.hasAlpha()
    fun pixels() = IntArray(pic.width * pic.height).also { pic.getPixels(it, 0, pic.width, 0, 0, pic.width, pic.height) }
    fun show(px: IntArray) {
        pic = Bitmap.createBitmap(px, pic.width, pic.height, Bitmap.Config.ARGB_8888).also { it.setHasAlpha(clear) }
    }
    if (bake.blur != null) show(pixels().let { if (clear) blurClear(it, pic.width, pic.height, bake.blur) else boxBlur(it, pic.width, pic.height, bake.blur) })
    if (!bake.fades && bake.mask == null) return pic
    // A mask has sharp edges: it needs the node's own pixels, unless the blurred copy already has all the detail of the file.
    if (bake.mask != null) {
        val node = fill && w > 0 && h > 0
        val keep = bake.blur != null && fill && keepsBlurSize(w, h, pic.width, pic.height, maskSize())
        if (!keep) pic = Bitmap.createScaledBitmap(pic, if (node) w else whole.outW, if (node) h else whole.outH, true)
    }
    val px = pixels()
    if (bake.fades) fadeSides(px, pic.width, pic.height, bake.left, bake.top, bake.right, bake.bottom)
    if (bake.mask != null) mask(pic.width, pic.height)?.let { cutBy(px, it) }
    clear = true
    show(px)
    return pic
}

// ---------- the accent ----------

/** The strongest colour of a picture, made to read on a dark ground and on a pale one. */
internal class Accent(val onDark: Int, val onPale: Int)

private const val HUES = 36
/** The grounds the accent has to read on, as luminances: Plume's near-black and its soft white. */
private const val DARK_LUM = 0.0063f
private const val PALE_LUM = 0.91f
private const val CONTRAST = 3f

/**
 * The hue that [px] shows most, weighed by how saturated and bright it is, so a small strong colour beats a large dull
 * one; null for a picture without one (greys).
 */
internal fun strongest(px: IntArray): Int? {
    val weight = FloatArray(HUES)
    val sum = Array(3) { FloatArray(HUES) }
    for (p in px) {
        if (p ushr 24 < 128) continue
        val r = p shr 16 and 0xFF
        val g = p shr 8 and 0xFF
        val b = p and 0xFF
        val max = maxOf(r, g, b)
        val span = max - minOf(r, g, b)
        if (max < 40 || span * 4 < max) continue // near black, or under 25% saturated: it has no colour to speak of
        val sixth = when (max) {
            r -> (g - b).toFloat() / span
            g -> 2 + (b - r).toFloat() / span
            else -> 4 + (r - g).toFloat() / span
        }
        val hue = ((sixth + 6) % 6 * HUES / 6).toInt() % HUES
        val w = span / 255f // saturation times brightness
        weight[hue] += w
        sum[0][hue] += r * w
        sum[1][hue] += g * w
        sum[2][hue] += b * w
    }
    fun around(of: FloatArray, at: Int) = of[(at + HUES - 1) % HUES] + of[at] + of[(at + 1) % HUES] // one colour spreads over neighbours
    val best = (0 until HUES).maxByOrNull { around(weight, it) }!!
    val total = around(weight, best)
    if (total < px.size * .01f) return null
    fun part(of: FloatArray) = (around(of, best) / total).toInt().coerceIn(0, 255)
    return (0xFF shl 24) or (part(sum[0]) shl 16) or (part(sum[1]) shl 8) or part(sum[2])
}

internal fun luminance(c: Int): Float {
    fun part(shift: Int) = ((c shr shift and 0xFF) / 255f).let { if (it <= .04045f) it / 12.92f else ((it + .055f) / 1.055f).pow(2.4f) }
    return .2126f * part(16) + .7152f * part(8) + .0722f * part(0)
}

/** [c], lighter or darker until it reads 3:1 on a dark ground ([dark]) or a pale one. Its hue stays. */
internal fun readable(c: Int, dark: Boolean, ground: Float = if (dark) DARK_LUM else PALE_LUM): Int {
    fun each(change: (Int) -> Int) = { from: Int -> (0xFF shl 24) or (change(from shr 16 and 0xFF) shl 16) or (change(from shr 8 and 0xFF) shl 8) or change(from and 0xFF) }
    var now = c or (0xFF shl 24)
    if (!dark) {
        while (luminance(now) > ((ground + .05f) / CONTRAST - .05f).coerceAtLeast(0f)) now = each { it * 95 / 100 }(now)
        return now
    }
    val need = (CONTRAST * (ground + .05f) - .05f).coerceAtMost(.999f)
    while (luminance(now) < need) {
        val max = maxOf(now shr 16 and 0xFF, now shr 8 and 0xFF, now and 0xFF)
        // Brighter first, which keeps it as strong; a full blue is still too dark, so then toward white.
        now = if (max in 1..254) each { ceil(it * minOf(1.08f, 255f / max)).toInt().coerceAtMost(255) }(now) else each { it + (255 - it + 9) / 10 }(now)
    }
    return now
}

/**
 * [c] as a bar on [track], which it has to read on. A track that lets the ground through tells what that is: a pale one
 * lies on dark, a dark one on pale. That ground can be a picture, so it counts as less dark or pale than Plume's own;
 * where even white is short of 3:1, it takes white.
 */
internal fun onTrack(c: Int, track: Int): Int {
    val a = track ushr 24
    val dark = (luminance(track) >= .18f) != (a == 255)
    val base = if (dark) 0x33 else 0xCC
    fun over(shift: Int) = ((track shr shift and 0xFF) * a + base * (255 - a)) / 255 shl shift
    return readable(c, dark, luminance(over(16) or over(8) or over(0)))
}

/** The accent of [pic], from a small sample of it. Never on the UI thread. */
internal fun accentOf(pic: Bitmap): Accent? {
    val small = Bitmap.createScaledBitmap(pic, minOf(pic.width, 48), minOf(pic.height, 48), true)
    val px = IntArray(small.width * small.height).also { small.getPixels(it, 0, small.width, 0, 0, small.width, small.height) }
    return strongest(px)?.let { Accent(readable(it, dark = true), readable(it, dark = false)) }
}
