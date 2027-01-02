package dev.plume.ui

import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.drawable.Drawable

/**
 * A small picture of a settings choice, drawn in the panel's [ink]. [kind] picks the drawing: "size" (apps row at 8, 6 or 4 tiles
 * across), "position" (apps row left, centre or right), "layout" (Home layouts 0..5), "shape" (tile shapes 0..3), "spacing" (gaps 0..2)
 * or "rows" (one or two rows of 6). The picked one ([on]) gets a stronger frame, stronger still while its row has [focused].
 */
internal class OptionArt(private val kind: String, private val index: Int, private val density: Float) : Drawable() {
    var ink = 0xFF000000.toInt()
    var on = false
    var focused = false
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    private fun ink(a: Float) = (ink and 0xFFFFFF) or ((a * 255).toInt() shl 24)

    /** Draws [n] rounded tiles of width [w] and height [h], [gap] apart, starting at ([left], [top]). */
    private fun tileRow(c: Canvas, n: Int, left: Float, top: Float, w: Float, gap: Float, h: Float, r: Float = h * .18f) {
        for (i in 0 until n) {
            val x = left + i * (w + gap)
            c.drawRoundRect(x, top, x + w, top + h, r, r, paint)
        }
    }

    override fun draw(c: Canvas) {
        val b = RectF(bounds).apply { inset(density, density) }
        val r = b.height() * 0.16f
        paint.style = Paint.Style.FILL
        paint.color = ink(if (on) .12f else .06f)
        c.drawRoundRect(b, r, r, paint)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = density * if (on) 1.5f else 1f
        paint.color = ink(if (on) (if (focused) .9f else .5f) else .2f)
        c.drawRoundRect(b, r, r, paint)
        paint.style = Paint.Style.FILL
        val tile = ink(if (on) .85f else .45f)
        paint.color = tile
        when (kind) {
            "size" -> {
                val n = intArrayOf(8, 6, 4)[index]
                val m = b.width() * 0.1f
                val gap = b.width() * 0.025f
                val w = (b.width() - 2 * m - (n - 1) * gap) / n
                val h = b.height() * 0.4f // one height for all three, so only the tiles' width and count change
                tileRow(c, n, b.left + m, b.centerY() - h / 2, w, gap, h)
            }
            "position" -> {
                val w = b.width() * 0.15f
                val gap = b.width() * 0.03f
                val group = 3 * w + 2 * gap
                val m = b.width() * 0.1f
                val left = when (index) { 0 -> b.left + m; 1 -> b.centerX() - group / 2; else -> b.right - m - group }
                val h = w * 0.75f
                tileRow(c, 3, left, b.centerY() - h / 2, w, gap, h)
            }
            "layout" -> {
                val m = b.width() * 0.08f
                val gap = b.width() * 0.025f
                val cw = b.width() - 2 * m
                val aw = (cw - 7 * gap) / 8 // app tile width, 8 across
                val ah = b.height() * 0.11f
                val ow = (cw - 3 * gap) / 4 // show card width, 4 across
                val oh = b.height() * 0.2f
                val bar = b.height() * 0.07f
                val at = { f: Float -> b.top + b.height() * f }
                val centred = index == 4
                val clockW = b.width() * when (index) { 4 -> .4f; 2 -> .16f; else -> .3f }
                val clockX = if (centred) b.centerX() - clockW / 2 else b.left + m
                val clockY = if (centred) at(.2f) - bar / 2 else at(.12f)
                tileRow(c, 1, clockX, clockY, clockW, 0f, bar, bar / 2)
                val appRows = when (index) { 0 -> floatArrayOf(.48f); 1 -> floatArrayOf(.74f); 2, 3 -> floatArrayOf(.78f); 4 -> floatArrayOf(.46f); else -> floatArrayOf(.58f, .76f) }
                for (f in appRows) {
                    val n = if (centred) 6 else 8
                    tileRow(c, n, if (centred) b.centerX() - (6 * aw + 5 * gap) / 2 else b.left + m, at(f), aw, gap, ah)
                }
                val cardRow = when (index) { 0, 4 -> .68f; 1 -> .42f; 2 -> .24f; else -> -1f }
                if (cardRow >= 0) tileRow(c, 4, b.left + m, at(cardRow), ow, gap, oh)
            }
            "shape" -> {
                val ratio = floatArrayOf(94f / 76, 1f, 1f, 130f / 74)[index]
                val gap = b.width() * 0.03f
                val room = b.width() * 0.94f - 2 * gap // width the three tiles may take
                var h = b.height() * 0.42f
                if (3 * h * ratio > room) h = room / 3 / ratio // wide: shrink so three still fit
                val w = h * ratio
                val r = when (index) { 2 -> h / 2; 1 -> h * .17f; else -> h * .16f }
                tileRow(c, 3, b.centerX() - (3 * w + 2 * gap) / 2, b.centerY() - h / 2, w, gap, h, r)
            }
            "spacing" -> {
                val m = b.width() * 0.1f
                val gap = b.width() * floatArrayOf(.05f, .015f, .1f)[index]
                val w = (b.width() - 2 * m - 3 * gap) / 4
                val h = b.height() * 0.42f
                tileRow(c, 4, b.left + m, b.centerY() - h / 2, w, gap, h)
            }
            "rows" -> {
                val m = b.width() * 0.1f
                val gap = b.width() * 0.03f
                val w = (b.width() - 2 * m - 5 * gap) / 6
                val h = b.height() * 0.22f
                val vg = b.height() * 0.06f
                val tops = if (index == 0) floatArrayOf(b.centerY() - h / 2) else floatArrayOf(b.centerY() - h - vg / 2, b.centerY() + vg / 2)
                for (t in tops) tileRow(c, 6, b.left + m, t, w, gap, h)
            }
        }
    }

    override fun setAlpha(alpha: Int) {}
    override fun setColorFilter(colorFilter: ColorFilter?) {}
    @Deprecated("Deprecated in Java")
    override fun getOpacity() = PixelFormat.TRANSLUCENT
}
