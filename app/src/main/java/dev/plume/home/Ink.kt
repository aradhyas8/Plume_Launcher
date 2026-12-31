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
import android.graphics.drawable.GradientDrawable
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
import dev.plume.theme.Component
import dev.plume.ui.dp
import dev.plume.wallpaper.glassActive
import dev.plume.wallpaper.glassLook

/**
 * How bright each pixel of the wallpaper's small samples is: one frame for a photo, more for a video. Worked out once, off
 * the UI thread, so that measuring a place on the wallpaper only reads numbers.
 */
internal class Luminance(val width: Int, val height: Int, val frames: List<FloatArray>) {
    // The samples never change, so a place keeps its answer. UI thread only; cleared when full, as views that move ask about many places.
    private val seen = HashMap<List<Int>, Int>()

    /** The ink for text over this part of the samples, the last column and row included. */
    fun ink(left: Int, top: Int, right: Int, bottom: Int): Int {
        if (seen.size >= 256) seen.clear()
        return seen.getOrPut(listOf(left, top, right, bottom)) { measure(left, top, right, bottom) }
    }

    private fun measure(left: Int, top: Int, right: Int, bottom: Int): Int {
        val w = right - left + 1
        return inkFor(frames.map { f ->
            FloatArray(w * (bottom - top + 1)).also { for (y in top..bottom) f.copyInto(it, (y - top) * w, y * width + left, y * width + right + 1) }
        })
    }
}

/** The samples [frames], which all have the same size; null without any. Off the UI thread. */
internal fun luminanceOf(frames: List<Bitmap>): Luminance? {
    val first = frames.firstOrNull() ?: return null
    val (w, h) = first.width to first.height
    val px = IntArray(w * h)
    return Luminance(w, h, frames.map { f ->
        f.getPixels(px, 0, w, 0, 0, w, h)
        FloatArray(px.size) { Color.luminance(px[it]) }
    })
}

/**
 * White or near-black text over [frames] (the luminances behind the text, one array per frame). Each colour is judged
 * by its worst case: white by the bright end (80th percentile) of the brightest frame, dark by the dim end (20th) of
 * the darkest, so one white thread or one bright scene counts, not the average. White wins unless dark reads clearly
 * better (1.5x), as white with its shadow holds up best on busy pictures. It sorts the arrays it is given.
 */
internal fun inkFor(frames: List<FloatArray>): Int {
    val dark = 0xFF111214.toInt()
    val darkLum = 0.0063f // luminance of #111214
    val ends = frames.filter { it.isNotEmpty() }.map { it.sort(); it[it.size / 5] to it[(it.size - 1) * 4 / 5] }
    if (ends.isEmpty()) return Color.WHITE
    val white = 1.05f / (ends.maxOf { it.second } + 0.05f)
    val black = (ends.minOf { it.first } + 0.05f) / (darkLum + 0.05f)
    return if (black > white * 1.5f) dark else Color.WHITE
}

internal fun MainActivity.fitInk(fade: Boolean = true) {
    val top = layout.clock.inkViews
    val topInk = inkBehind(top)
    for (v in top) ink(v, topInk, fade = fade)
    val icons = topIcons() + listOfNotNull(layout.vpnIndicator)
    iconInk = inkBehind(icons)
    for (v in icons) {
        if (v === layout.vpnIndicator) v.setColorFilter(iconInk) else paintTopIcon(v)
        iconShadow(v)
    }
    val groupNames = layout.groupRow?.let { row -> (0 until row.childCount).mapNotNull { row.getChildAt(it) as? TextView } }.orEmpty()
    val names = layout.nameRow?.let { row -> (0 until row.childCount).map { row.getChildAt(it) as TextView } }.orEmpty() + groupNames
    // Measured over the whole row, so the On focus name keeps one colour as it moves from tile to tile.
    appsInk = inkBehind(names + listOfNotNull(layout.appScroll))
    for (v in names) ink(v, appsInk, fade = fade)
    layout.rowLabel?.let { ink(it, appsInk, fade = fade) }
    layout.appsTitle?.let { if (it.isShown) ink(it, inkBehind(listOf(it)), fade = fade) }
    // Mono tile marks with no explicit tint take the row's ink too, not the theme colour: on a clear-glass
    // tile over a dark wallpaper a light theme's near-black mark would vanish. Child 0 is the mark in every
    // tile layout; banner tiles carry no tag and keep their own picture.
    val appHost = homeApps.host
    if (appHost != null) for (i in 0 until appHost.childCount) {
        val tile = appHost.getChildAt(i) as? ViewGroup
        // An app line: its name and mono mark follow the row's adaptive ink.
        if (tile != null && homeApps.iconRows()) { homeApps.paintRow(tile); continue }
        val mark = tile?.getChildAt(0) as? ImageView
        if (mark?.tag == INK_MARK) mark.setColorFilter(appsInk)
    }
    // Carousel panels keep white text on their art; only their dots follow the wallpaper. A theme's own cards are its parts' business.
    val cols = homeCards.host?.takeIf { homeCards.view == null }?.let { row -> (0 until row.childCount).map { row.getChildAt(it) as ViewGroup } }.orEmpty()
    val watch = listOfNotNull(homeCards.title, homeCards.view?.dots) + cols.flatMap { col -> (0 until col.childCount).mapNotNull { col.getChildAt(it) as? TextView } }
    watchInk = inkBehind(watch)
    for (v in watch) if (v is TextView) ink(v, watchInk, fade = fade)
    homeCards.view?.dots?.ink = watchInk
    // The progress bar and the source mark go with the card's text.
    for (col in cols) for (i in 0 until col.childCount) when (val v = col.getChildAt(i)) {
        is ProgressBar -> v.progressDrawable = homeCards.progressBarDrawable(watchInk)
        is TextView -> if (v.tag == INK_MARK) v.compoundDrawablesRelative[0]?.setTint(watchInk)
    }
    parts?.fitInk(fade)
}

/**
 * The colour of a top icon, and of the disc it sits on while it has focus: glass or the theme's lit colour, or with
 * `topBar.focus: "solid"` the icons' own ink, with the icon in the opposite colour.
 */
internal fun MainActivity.paintTopIcon(v: ImageView) {
    val focused = showsFocus(v)
    val solid = solidBar()
    ((v.background as? LayerDrawable)?.getDrawable(1) as? GradientDrawable)?.setColor(when {
        !focused -> 0
        solid -> iconInk
        glassActive() -> glassLook().tile(lit = true)
        else -> if (dark) look.cardLitTop else Color.WHITE
    })
    v.setColorFilter(if (!focused) iconInk else if (solid) onInk(iconInk) else fg)
}

internal fun MainActivity.solidBar() = component(Component.TOP_BAR)?.focus == "solid"

/**
 * A tight contrast shadow under a top icon so it stays readable on busy photos.
 * Drawn once into a small bitmap in the icon's background, under its focus ring; none on a plain wallpaper.
 * With `topBar.focus: "solid"` there is none: that bar stands on the theme's own shape, where a shadow is only a smudge.
 * It is not drawn again while it fits: its level says which it is (0 none, 1 for light ink, 2 for dark ink). A caller
 * that changed the icon's picture passes [force].
 */
internal fun MainActivity.iconShadow(v: ImageView, force: Boolean = false) {
    val layers = v.background as? LayerDrawable ?: return
    val box = v.layoutParams.width - v.paddingLeft - v.paddingRight
    val state = if (solidBar() || wpThumb == null || v.drawable?.constantState == null || box <= 0) 0 else if (iconInk == Color.WHITE) 1 else 2
    val now = layers.getDrawable(0)
    if (!force && now.level == state) {
        if (state != 0) now.alpha = if (showsFocus(v)) 0 else 255
        return
    }
    val icon = v.drawable?.constantState?.newDrawable(resources)?.mutate()
    if (state == 0 || icon == null) return layers.setDrawable(0, ColorDrawable(Color.TRANSPARENT))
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
    layers.setDrawable(0, BitmapDrawable(resources, mask).apply { level = state; alpha = if (showsFocus(v)) 0 else 255 })
    val inset = v.paddingLeft - blur
    layers.setLayerInset(0, inset, inset, inset, inset)
}

/**
 * White or near-black for text over [views], readable on every frame of the wallpaper (one for a photo, a video's
 * samples, see [inkFor]); the theme colour without a picture.
 */
internal fun MainActivity.inkBehind(views: List<View>): Int {
    val samples = wpLuminance ?: return fg
    val wall = findViewById<View>(R.id.wallpaper)
    val at = IntArray(2)
    wall.getLocationInWindow(at)
    val (wx, wy) = at[0] to at[1]
    val shown = shownScale(wall) // Home can stand small beside the settings: places on the screen are small then, sizes are not
    val r = Rect()
    for (v in views) if (v.isShown && v.width > 0) {
        v.getLocationInWindow(at)
        r.union(at[0] - wx, at[1] - wy, at[0] - wx + (v.width * shown).toInt(), at[1] - wy + (v.height * shown).toInt())
    }
    if (r.isEmpty || wall.width == 0) return fg
    val sw = samples.width
    val sh = samples.height
    // The wallpaper is centre-cropped: scaled to cover the screen, centred.
    val s = maxOf(wall.width * shown / sw, wall.height * shown / sh)
    val dx = (wall.width * shown - sw * s) / 2
    val dy = (wall.height * shown - sh * s) / 2
    fun tx(x: Int) = ((x - dx) / s).toInt().coerceIn(0, sw - 1)
    fun ty(y: Int) = ((y - dy) / s).toInt().coerceIn(0, sh - 1)
    return samples.ink(tx(r.left), ty(r.top), tx(r.right), ty(r.bottom))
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
