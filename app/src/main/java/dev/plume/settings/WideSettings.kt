package dev.plume.settings

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import dev.plume.MainActivity
import dev.plume.MainActivity.Companion.EASE
import dev.plume.R
import dev.plume.home.fitInk
import dev.plume.ui.CLEAR
import dev.plume.ui.FROSTED
import dev.plume.ui.GLASS_H
import dev.plume.ui.GLASS_W
import dev.plume.ui.GlassBox
import dev.plume.ui.dp
import dev.plume.ui.glassBlur
import dev.plume.wallpaper.frostedBlur
import dev.plume.wallpaper.glassSpec
import java.lang.ref.WeakReference
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.sqrt

/** How big Home is beside the settings, and how far down it stands in dp: under the panel's title line. */
private const val SMALL = 0.42f
private const val SMALL_TOP = 88
private const val WIDE_MS = 320L

/** With `style.settings.panel: "float"`, in dp: the small Home, and the panel with its room to the screen's sides. */
private const val HOME_W = 400
private const val HOME_X = 48
private const val HOME_Y = 104
private const val PANEL_W = 424
private const val PANEL_Y = 27

/**
 * `style.settings.view: "wide"`: while Plume settings are open, every layer under them stands together as one small live
 * Home at the side, on the plain ground or the blurred wallpaper. It is only scaled and moved, never laid out again.
 * With `panel: "float"` the panel is a rounded pane, Home has round corners too, and the row in focus is explained under it.
 */
internal class WideHome(private val a: MainActivity) {
    private var share = 0f // 0: the whole Home, 1: the small one
    private var from = 0f
    private var to = 0f
    private val ground = if (a.homePack.floatSettings) HomeGround(a) else null
    private val panel = a.findViewById<GlassBox>(R.id.settingsPanel)
    private val pane = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, null).apply { cornerRadius = a.dp(30).toFloat(); setDither(true) }
    private val name = text(22f, Typeface.create("sans-serif-medium", Typeface.NORMAL))
    private val about = text(16f, Typeface.DEFAULT)
    /** Gives the settings panel the places back that [float] changed. */
    private var undo: (() -> Unit)? = null
    // The first size, and a layer that comes later (a preview, another wallpaper's own view).
    private val sized = View.OnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> if (share > 0f) place(share) }
    private val move = ValueAnimator.ofFloat(0f, 1f).apply {
        duration = WIDE_MS
        interpolator = EASE
        addUpdateListener { place(from + (to - from) * it.animatedFraction) }
    }

    private fun text(size: Float, face: Typeface) = TextView(a).apply {
        textSize = size
        typeface = face
        setLineSpacing(0f, 1.1f)
        maxLines = 6
    }

    init {
        ground?.let { float(it) }
        a.layout.root?.addOnLayoutChangeListener(sized)
    }

    /** Another theme has other settings: the panel stands as the layout has it again. Only while the settings are closed. */
    fun leave() {
        finish()
        a.layout.root?.removeOnLayoutChangeListener(sized)
        undo?.invoke()
        undo = null
    }

    /** The floating panel's places. They stay until [leave]. */
    private fun float(ground: HomeGround) {
        val scrim = a.settingsScrim as FrameLayout
        val title = a.findViewById<TextView>(R.id.settingsTitle)
        val help = a.findViewById<View>(R.id.settingsHelp)
        val pads = listOf(panel, a.settingsList, title).associateWith { listOf(it.paddingStart, it.paddingTop, it.paddingEnd, it.paddingBottom) }
        val place = panel.layoutParams
        val size = title.textSize
        a.layout.root?.run { addView(ground, indexOfChild(scrim), FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT)) }
        panel.layoutParams = FrameLayout.LayoutParams(a.dp(PANEL_W), MATCH_PARENT, Gravity.END).apply { topMargin = a.dp(PANEL_Y); bottomMargin = a.dp(PANEL_Y); marginEnd = a.dp(HOME_X) }
        panel.setPaddingRelative(a.dp(4), a.dp(24), a.dp(4), a.dp(8))
        a.settingsList.run {
            setPaddingRelative(a.dp(12), a.dp(4), a.dp(12), a.dp(14)) // room for the row in focus to grow, and under the last one
            clipToPadding = false
            clipChildren = false
        }
        title.run { setPaddingRelative(a.dp(28), 0, 0, 0); textSize = 28f }
        help.visibility = View.GONE
        val said = LinearLayout(a).apply {
            orientation = LinearLayout.VERTICAL
            addView(name)
            addView(about, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = a.dp(4) })
        }
        scrim.addView(said, FrameLayout.LayoutParams(a.dp(HOME_W), WRAP_CONTENT, Gravity.TOP or Gravity.START).apply { topMargin = a.dp(HOME_Y + HOME_W * 9 / 16 + 22); marginStart = a.dp(HOME_X) })
        undo = {
            a.layout.root?.removeView(ground)
            scrim.removeView(said)
            panel.animate().cancel()
            panel.alpha = 1f
            panel.translationX = 0f
            panel.layoutParams = place
            for ((v, p) in pads) v.setPaddingRelative(p[0], p[1], p[2], p[3])
            a.settingsList.clipToPadding = true
            a.settingsList.clipChildren = true
            title.setTextSize(TypedValue.COMPLEX_UNIT_PX, size)
            help.visibility = View.VISIBLE
        }
    }

    /** The settings row in focus and what it is for. */
    fun tell(row: CharSequence, help: String?) {
        name.text = row
        about.text = help
    }

    /** The floating panel's own surface: light over the blurred ground, brightest at its top edge; solid without glass. */
    fun paint() {
        val dark = a.dark
        pane.colors = when (a.glassSpec()) {
            null -> (if (dark) 0xFF202227.toInt() else 0xFFF4F5F7.toInt()).let { intArrayOf(it, it) }
            CLEAR -> if (dark) intArrayOf(0x1FFFFFFF, 0x08FFFFFF, 0x12FFFFFF) else intArrayOf(0x80FFFFFF.toInt(), 0x40FFFFFF, 0x59FFFFFF)
            else -> if (dark) intArrayOf(0x36FFFFFF, 0x14FFFFFF, 0x1FFFFFFF) else intArrayOf(0xB3FFFFFF.toInt(), 0x73FFFFFF, 0x8CFFFFFF.toInt())
        }
        panel.background = pane
        panel.setWillNotDraw(true)
        a.findViewById<TextView>(R.id.settingsTitle).setShadowLayer(0f, 0f, 0f, 0)
        name.setTextColor(a.look.focusInk())
        about.setTextColor(a.look.ink(.75f))
    }

    /** Small beside the open settings; whole without them, and while a wallpaper is previewed. */
    fun fit() {
        val next = if (a.settingsScrim.visibility == View.VISIBLE && a.wallPreview == null && a.photoPreview == null) 1f else 0f
        if (next == to) return
        to = next
        from = share
        move.cancel()
        // The frost is a layer of its own that reads from the screen where the tiles are: scaled with them it would be
        // scaled twice. The tiles keep their tint without it.
        a.glass.visibility = View.INVISIBLE
        dress()
        // Before the first frame (the settings open again after a new theme) there is nothing to move from.
        if (share == to || a.layout.root?.isLaidOut != true || !a.homeApps.animationsOn() || !ValueAnimator.areAnimatorsEnabled()) return place(to)
        move.start()
        if (ground != null && to == 1f) panel.run {
            alpha = 0f
            translationX = a.dp(40) * if (layoutDirection == View.LAYOUT_DIRECTION_RTL) -1f else 1f
            animate().alpha(1f).translationX(0f).setDuration(240).setInterpolator(EASE).start()
        }
    }

    /** What stands behind the small Home: with `style.settings.ground: "blur"` the wallpaper, blurred, when it is a picture. */
    fun dress() {
        if (share == 0f && to == 0f) return
        if (ground != null) return ground.dress(a.glassPixels.takeIf { a.homePack.blurSettings })
        if (!a.homePack.blurSettings) return
        a.frostedBlur()?.let { a.layout.root?.background = BitmapDrawable(a.resources, it) } ?: a.layout.root?.setBackgroundColor(a.ground)
    }

    /** To the end of the motion, for what reads places from the screen. */
    fun finish() {
        if (move.isRunning) move.end()
    }

    /** The Home tree was built again while this Home is small: place the new tree where the old one was. */
    fun refresh() {
        if (share > 0f) place(share)
    }

    private fun place(at: Float) {
        share = at
        val root = a.layout.root ?: return
        val panel = panel.layoutParams.width
        val rtl = root.layoutDirection == View.LAYOUT_DIRECTION_RTL
        val small = if (ground == null || root.width == 0) SMALL else a.dp(HOME_W) / root.width.toFloat()
        val scale = 1 + (small - 1) * at
        val x = at * when {
            ground == null -> (if (rtl) panel else 0) + (root.width - panel - root.width * SMALL) / 2 // the panel stands at the end
            rtl -> root.width - a.dp(HOME_X + HOME_W).toFloat()
            else -> a.dp(HOME_X).toFloat()
        }
        val y = a.dp(if (ground == null) SMALL_TOP else HOME_Y) * at
        ground?.show(at, x, y, scale)
        for (i in 0 until root.indexOfChild(ground ?: a.settingsScrim)) root.getChildAt(i).apply {
            pivotX = 0f
            pivotY = 0f
            scaleX = scale
            scaleY = scale
            translationX = x
            translationY = y
        }
        if (at > 0f || to > 0f) return // the opening starts at 0 too
        a.glass.visibility = View.VISIBLE
        if (a.homePack.blurSettings) a.layout.root?.setBackgroundColor(a.ground)
        // What a setting changed meanwhile was measured on the small Home.
        a.homeCards.placeRow(animate = false)
        a.fitInk(fade = false)
    }
}

/** The last ground made: [screen] is the wallpaper it is for. A Home that is built again has it at once. UI thread only. */
private class MadeGround(val screen: WeakReference<IntArray>, val dark: Boolean, val rtl: Boolean, val picture: Bitmap)

private var madeGround: MadeGround? = null

/**
 * What stands round the small Home of a floating panel: it lies over Home, with a hole with round corners that Home is
 * seen through. So Home's own layers are not cut, which would cost each of them a buffer.
 */
@SuppressLint("ViewConstructor")
private class HomeGround(private val a: MainActivity) : View(a) {
    private val paint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val all = RectF()
    private val hole = RectF()
    private val path = Path()
    private val round = a.dp(22).toFloat()
    private var at = 0f
    private var picture: Bitmap? = null
    private var making: IntArray? = null

    init { visibility = GONE }

    fun show(at: Float, x: Float, y: Float, scale: Float) {
        this.at = at
        visibility = if (at > 0f) VISIBLE else GONE
        hole.set(x, y, x + width * scale, y + height * scale)
        invalidate()
    }

    /** The blurred [screen] as the ground, or the plain one. It is made off the UI thread, so it can come a little later. */
    fun dress(screen: IntArray?) {
        val dark = a.dark
        val rtl = a.layout.root?.layoutDirection == LAYOUT_DIRECTION_RTL
        paint.color = a.ground
        val last = madeGround?.takeIf { screen != null && it.screen.get() === screen && it.dark == dark && it.rtl == rtl }
        if (screen == null || last != null) {
            making = null // an older one still on its way is not wanted now
            return set(last?.picture)
        }
        if (making === screen) return
        making = screen
        a.io.execute {
            val made = homeGround(glassBlur(screen, FROSTED.radius, dark), dark, rtl)
            a.ui.post {
                if (making !== screen) return@post
                making = null
                madeGround = MadeGround(WeakReference(screen), dark, rtl, made)
                if (a.isDestroyed) return@post
                if (dark == a.dark) set(made) else dress(screen) // light or dark changed while it was made
            }
        }
    }

    private fun set(next: Bitmap?) {
        picture = next
        shade()
        invalidate()
    }

    private fun shade() {
        paint.shader = picture?.let { b -> BitmapShader(b, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply { setLocalMatrix(Matrix().apply { setScale(width / b.width.toFloat(), height / b.height.toFloat()) }) } }
    }

    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) = shade()
    override fun hasOverlappingRendering() = false

    override fun onDraw(c: Canvas) {
        all.set(0f, 0f, width.toFloat(), height.toFloat())
        // Plain rectangles round the hole, and only its four corners as a shape: a shape over the whole screen is worked out
        // for each pixel, which a weak TV cannot do in one frame.
        val l = floor(hole.left)
        val t = floor(hole.top)
        val r = ceil(hole.right)
        val b = ceil(hole.bottom)
        paint.isAntiAlias = false
        c.drawRect(0f, 0f, all.right, t, paint)
        c.drawRect(0f, b, all.right, all.bottom, paint)
        c.drawRect(0f, t, l, b, paint)
        c.drawRect(r, t, all.right, b, paint)
        paint.isAntiAlias = true
        val e = ceil(round * at) + 1
        for (x in floatArrayOf(l, r - e)) for (y in floatArrayOf(t, b - e)) corner(c, x, y, x + e, y + e)
    }

    private fun corner(c: Canvas, l: Float, t: Float, r: Float, b: Float) {
        c.save()
        c.clipRect(l, t, r, b)
        if (Build.VERSION.SDK_INT >= 29) c.drawDoubleRoundRect(all, 0f, 0f, hole, round * at, round * at, paint)
        else {
            path.rewind()
            path.addRoundRect(hole, round * at, round * at, Path.Direction.CW)
            c.clipOutPath(path)
            c.drawRect(l, t, r, b, paint)
        }
        c.restore()
    }
}

/**
 * [px], the blurred wallpaper, only as dark (or, in light mode, as pale) as the text on it needs, with the soft shadow of
 * the small Home in it: painted once, it costs a frame nothing.
 */
internal fun homeGround(px: IntArray, dark: Boolean, rtl: Boolean): Bitmap {
    fun mix(color: Int, part: Float, under: Int): Int {
        fun c(shift: Int) = ((color shr shift and 0xFF) * part + (under shr shift and 0xFF) * (1 - part)).toInt() shl shift
        return (0xFF shl 24) or c(16) or c(8) or c(0)
    }
    if (!dark) for (i in px.indices) px[i] = mix(0xFFF1F4F7.toInt(), .62f, px[i])
    else {
        // The brightest tenth decides: a night sky stays as it is, a snow field goes down.
        val high = px.indices.step(37).map { maxOf(px[it] shr 16 and 0xFF, px[it] shr 8 and 0xFF, px[it] and 0xFF) }.sorted().let { it[it.size * 9 / 10] }
        val part = (118f / maxOf(1, high)).coerceIn(.4f, .92f)
        for (i in px.indices) px[i] = mix(px[i], part, Color.BLACK)
    }
    val dp = GLASS_W / 960f
    val left = (if (rtl) 960 - HOME_X - HOME_W else HOME_X) * dp
    val right = left + HOME_W * dp
    val top = HOME_Y * dp
    val bottom = top + HOME_W * 9 / 16 * dp
    for (i in px.indices) {
        val x = i % GLASS_W + .5f
        val y = i / GLASS_W + .5f - 5 // the light comes from above
        val dx = maxOf(left + 6 - x, x - right + 6, 0f)
        val dy = maxOf(top + 6 - y, y - bottom + 6, 0f)
        val far = maxOf(0f, sqrt(dx * dx + dy * dy) - 6) / 15
        if (far < 1) px[i] = mix(px[i], 1 - (if (dark) .5f else .26f) * (1 - far) * (1 - far), Color.BLACK)
    }
    return Bitmap.createBitmap(px, GLASS_W, GLASS_H, Bitmap.Config.ARGB_8888).apply { setHasAlpha(false) } // nothing to mix with what is under it
}
