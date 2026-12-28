package dev.plume.settings

import android.animation.ValueAnimator
import android.graphics.drawable.BitmapDrawable
import android.view.View
import dev.plume.MainActivity
import dev.plume.MainActivity.Companion.EASE
import dev.plume.R
import dev.plume.home.fitInk
import dev.plume.ui.dp
import dev.plume.wallpaper.frostedBlur

/** How big Home is beside the settings, and how far down it stands in dp: under the panel's title line. */
private const val SMALL = 0.42f
private const val SMALL_TOP = 88
private const val WIDE_MS = 320L

/**
 * `style.settings.view: "wide"`: while Plume settings are open, every layer under them stands together as one small live
 * Home at the side, on the plain ground or the blurred wallpaper. It is only scaled and moved, never laid out again.
 */
internal class WideHome(private val a: MainActivity) {
    private var share = 0f // 0: the whole Home, 1: the small one
    private var from = 0f
    private var to = 0f
    private val move = ValueAnimator.ofFloat(0f, 1f).apply {
        duration = WIDE_MS
        interpolator = EASE
        addUpdateListener { place(from + (to - from) * it.animatedFraction) }
    }

    init {
        // The first size, and a layer that comes later (a preview, another wallpaper's own view).
        a.layout.root?.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> if (share > 0f) place(share) }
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
        if (share == to || a.layout.root?.isLaidOut != true || !a.homeApps.animationsOn() || !ValueAnimator.areAnimatorsEnabled()) place(to) else move.start()
    }

    /** What stands behind the small Home: with `style.settings.ground: "blur"` the wallpaper, blurred, when it is a picture. */
    fun dress() {
        if (!a.homePack.blurSettings || share == 0f && to == 0f) return
        a.frostedBlur()?.let { a.layout.root?.background = BitmapDrawable(a.resources, it) } ?: a.layout.root?.setBackgroundColor(a.ground)
    }

    /** To the end of the motion, for what reads places from the screen. */
    fun finish() {
        if (move.isRunning) move.end()
    }

    private fun place(at: Float) {
        share = at
        val root = a.layout.root ?: return
        val panel = a.findViewById<View>(R.id.settingsPanel).layoutParams.width
        val start = if (root.layoutDirection == View.LAYOUT_DIRECTION_RTL) panel else 0 // the panel stands at the end
        val scale = 1 + (SMALL - 1) * at
        val x = (start + (root.width - panel - root.width * SMALL) / 2) * at
        val y = a.dp(SMALL_TOP) * at
        for (i in 0 until root.indexOfChild(a.settingsScrim)) root.getChildAt(i).apply {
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
