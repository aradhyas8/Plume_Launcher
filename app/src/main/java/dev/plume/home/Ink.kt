package dev.plume.home

import android.animation.ValueAnimator
import android.content.res.ColorStateList
import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.LayerDrawable
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import dev.plume.MainActivity
import dev.plume.MainActivity.Companion.INK_MARK
import dev.plume.R
import dev.plume.ui.dp

/** White or near-black over a background of luminance [lum], whichever has the higher contrast (WCAG). */
/**
 * White or near-black text over [frames] (the luminances behind the text, one array per frame). Each colour is judged
 * by its worst case: white by the bright end (80th percentile) of the brightest frame, dark by the dim end (20th) of
 * the darkest, so one white thread or one bright scene counts, not the average. White wins unless dark reads clearly
 * better (1.5x), as white with its shadow holds up best on busy pictures.
 */
internal fun inkFor(frames: List<FloatArray>): Int {
    val dark = 0xFF111214.toInt()
    val darkLum = 0.0063f // luminance of #111214
    val ends = frames.filter { it.isNotEmpty() }.map { f -> f.sorted().let { it[it.size / 5] to it[(it.size - 1) * 4 / 5] } }
    if (ends.isEmpty()) return Color.WHITE
    val white = 1.05f / (ends.maxOf { it.second } + 0.05f)
    val black = (ends.minOf { it.first } + 0.05f) / (darkLum + 0.05f)
    return if (black > white * 1.5f) dark else Color.WHITE
}

internal const val DARK_TEXT = 0xFFF5F5F5.toInt()
internal const val DARK_TEXT_2 = 0xFF7A7A7A.toInt() // values, unfocused rows, supporting text

internal fun MainActivity.fitInk() {
    val top = listOf(R.id.clock, R.id.date, R.id.weather, R.id.featured).map { findViewById<TextView>(it) }
    val topInk = inkBehind(top)
    for (v in top) ink(v, topInk, fade = true)
    val icons = topIcons()
    iconInk = inkBehind(icons)
    for (v in icons) {
        if (!v.isFocused) v.setColorFilter(iconInk)
        iconShadow(v)
    }
    val names = findViewById<LinearLayout>(R.id.nameRow).let { row -> (0 until row.childCount).map { row.getChildAt(it) as TextView } }
    val apps = listOf(findViewById<TextView>(R.id.appsTitle)) + names
    // Measured over the whole row, so the On focus name keeps one colour as it moves from tile to tile.
    appsInk = inkBehind(apps + findViewById<View>(R.id.appScroll))
    for (v in apps) ink(v, appsInk, fade = true)
    ink(findViewById(R.id.rowLabel), appsInk, fade = true)
    val cols = (0 until homeCards.watchRow.childCount).map { homeCards.watchRow.getChildAt(it) as ViewGroup }
    val watch = listOf(homeCards.watchTitle) + cols.flatMap { col -> (0 until col.childCount).mapNotNull { col.getChildAt(it) as? TextView } }
    watchInk = inkBehind(watch)
    for (v in watch) ink(v, watchInk, fade = true)
    // The progress bar and the source mark go with the card's text.
    for (col in cols) for (i in 0 until col.childCount) when (val v = col.getChildAt(i)) {
        is ProgressBar -> v.progressDrawable = homeCards.progressBarDrawable(watchInk)
        is TextView -> if (v.tag == INK_MARK) v.compoundDrawablesRelative[0]?.setTint(watchInk)
    }
}

/**
 * A tight contrast shadow under a top icon so it stays readable on busy photos.
 * Drawn once into a small bitmap in the icon's background, under its focus ring; none on a plain wallpaper.
 */
internal fun MainActivity.iconShadow(v: ImageView) {
    val layers = v.background as? LayerDrawable ?: return
    val icon = v.drawable?.constantState?.newDrawable(resources)?.mutate()
    val box = v.layoutParams.width - v.paddingLeft - v.paddingRight
    if (wpThumb == null || icon == null || box <= 0) return layers.setDrawable(0, ColorDrawable(Color.TRANSPARENT))
    val blur = dp(1).coerceAtLeast(1)
    val mask = Bitmap.createBitmap(box + blur * 2, box + blur * 2, Bitmap.Config.ARGB_8888)
    icon.setBounds(blur, blur, blur + box, blur + box)
    icon.draw(Canvas(mask))
    val shape = mask.extractAlpha()
    mask.eraseColor(Color.TRANSPARENT)
    Canvas(mask).drawBitmap(shape, 0f, dp(1).toFloat(), Paint().apply {
        color = if (iconInk == Color.WHITE) 0x2E000000 else 0x2EFFFFFF
        maskFilter = BlurMaskFilter(blur.toFloat(), BlurMaskFilter.Blur.NORMAL)
    })
    shape.recycle()
    layers.setDrawable(0, BitmapDrawable(resources, mask).apply { alpha = if (v.isFocused) 0 else 255 })
    val inset = v.paddingLeft - blur
    layers.setLayerInset(0, inset, inset, inset, inset)
}

/**
 * White or near-black for text over [views], readable on every frame of the wallpaper (one for a photo, a video's
 * samples, see [inkFor]); the theme colour without a picture.
 */
internal fun MainActivity.inkBehind(views: List<View>): Int {
    val t = wpFrames.firstOrNull() ?: return fg
    val wall = findViewById<View>(R.id.wallpaper)
    val at = IntArray(2)
    wall.getLocationInWindow(at)
    val (wx, wy) = at[0] to at[1]
    val r = Rect()
    for (v in views) if (v.isShown && v.width > 0) {
        v.getLocationInWindow(at)
        r.union(at[0] - wx, at[1] - wy, at[0] - wx + v.width, at[1] - wy + v.height)
    }
    if (r.isEmpty || wall.width == 0) return fg
    // The wallpaper is centre-cropped: scaled to cover the screen, centred.
    val s = maxOf(wall.width.toFloat() / t.width, wall.height.toFloat() / t.height)
    val dx = (wall.width - t.width * s) / 2
    val dy = (wall.height - t.height * s) / 2
    fun tx(x: Int) = ((x - dx) / s).toInt().coerceIn(0, t.width - 1)
    fun ty(y: Int) = ((y - dy) / s).toInt().coerceIn(0, t.height - 1)
    // Every frame has the thumb's size, so one mapping serves all of them.
    return inkFor(wpFrames.map { f ->
        val px = ArrayList<Float>()
        for (y in ty(r.top)..ty(r.bottom)) for (x in tx(r.left)..tx(r.right)) px += Color.luminance(f.getPixel(x, y))
        px.toFloatArray()
    })
}

/**
 * Text colour plus a shadow in the opposite colour. Plume never darkens the picture, so on a busy one this shadow
 * is what keeps the text readable: wider and stronger than a plain drop shadow.
 */
/** Text colour, and the same for an icon beside the text (the weather's). */
private fun TextView.tint(color: Int) {
    setTextColor(color)
    compoundDrawableTintList = ColorStateList.valueOf(color)
}

internal fun MainActivity.ink(v: TextView, color: Int, fade: Boolean = false) {
    if (wpThumb == null) v.setShadowLayer(0f, 0f, 0f, 0)
    // Tight and light: a wide one is cut off at the view's edges and shows as a dark box behind the text.
    else v.setShadowLayer(dp(2).toFloat(), 0f, dp(1).toFloat(), if (color == Color.WHITE) 0x73000000 else 0x66FFFFFF)
    if (!fade || v.currentTextColor == color) return v.tint(color)
    ValueAnimator.ofArgb(v.currentTextColor, color).apply {
        duration = 800 // with the wallpaper's crossfade
        addUpdateListener { v.tint(it.animatedValue as Int) }
        start()
    }
}
