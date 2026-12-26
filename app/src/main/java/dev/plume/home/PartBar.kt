package dev.plume.home

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.view.View
import dev.plume.ui.dp

/** A theme's progress: a bar, or a [ring] that starts at the top. [thick] is in px. A change only draws again. */
internal class PartBar(context: Context, private val ring: Boolean, private val thick: Float) : View(context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeWidth = thick
    }
    private var color = 0
    private var track = 0

    /** 0 to 1. */
    var share = 0f
        set(value) {
            if (field != value) invalidate()
            field = value
        }

    fun colors(color: Int, track: Int) {
        this.color = color
        this.track = track
        invalidate()
    }

    /** Without a size in the theme: a short bar as high as its line, or a small ring. */
    override fun onMeasure(widthSpec: Int, heightSpec: Int) = setMeasuredDimension(
        resolveSize(context.dp(if (ring) 48 else 120), widthSpec), resolveSize(if (ring) context.dp(48) else thick.toInt(), heightSpec))

    override fun onDraw(c: Canvas) {
        line(c, 1f, track)
        if (share > 0f) line(c, share, color)
    }

    private fun line(c: Canvas, part: Float, ink: Int) {
        paint.color = ink
        val half = thick / 2
        if (ring) {
            val r = minOf(width, height) / 2f - half
            if (r > 0) c.drawArc(width / 2f - r, height / 2f - r, width / 2f + r, height / 2f + r, -90f, 360 * part, false, paint)
        } else if (width > thick) c.drawLine(half, height / 2f, half + (width - thick) * part, height / 2f, paint)
    }
}
