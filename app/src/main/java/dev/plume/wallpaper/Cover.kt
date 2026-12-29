package dev.plume.wallpaper

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.TransitionDrawable
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.widget.FrameLayout
import android.widget.ImageView
import dev.plume.MainActivity
import dev.plume.home.Luminance
import dev.plume.home.fitInk
import dev.plume.home.luminanceOf
import dev.plume.home.modeNow
import dev.plume.ui.BLUR_W
import dev.plume.ui.Bake
import dev.plume.ui.CLEAR
import dev.plume.ui.GLASS_H
import dev.plume.ui.GLASS_W
import dev.plume.ui.GlassLook
import dev.plume.ui.baked
import dev.plume.ui.boxBlur
import dev.plume.ui.decode
import dev.plume.ui.glassScreen
import dev.plume.ui.glassSharp
import dev.plume.ui.lookOf
import java.lang.ref.WeakReference

private const val COVER_FADE_MS = 400L
/** The blur of a cover, see [Bake.blur]: colours and light, no shapes that fight the text. */
private const val COVER_BLUR = 12

/** The picture at [uri], or the wallpaper itself when that is null: [blurred], or [whole] over its own blur, or cut to the screen. */
internal data class CoverPicture(val uri: String?, val blurred: Boolean, val whole: Boolean = false)

/** Whether the blur of [want] can be made from [kept], the sharp cover of the same picture: nothing is loaded again. */
internal fun blurFromKept(kept: CoverPicture?, want: CoverPicture) =
    kept != null && want.uri != null && want.blurred && !want.whole && kept.uri == want.uri && !kept.blurred && !kept.whole

/** What `cards.cover` [mode] shows with the selected show's [picture]; null: the wallpaper as it is. */
internal fun coverFor(mode: String?, picture: String?, whole: Boolean): CoverPicture? = when (mode) {
    "picture" -> picture?.let { CoverPicture(it, blurred = false, whole) }
    "blur" -> picture?.let { CoverPicture(it, blurred = true) }
    "wallpaperBlur" -> CoverPicture(null, blurred = true)
    else -> null
}

/**
 * [next] stands in for the wallpaper; null: the wallpaper itself again. Text colours and glass follow. Cheap to call
 * again with the same picture; of quick calls the last wins.
 */
internal fun MainActivity.coverWallpaper(next: CoverPicture?) {
    if (next == null && cover == null) return
    (cover ?: Cover(this).also { cover = it }).want(next)
}

/** What a cover gives to all that reads the wallpaper: its picture, the text's copy and the glass's. */
internal class Covering(val shown: Bitmap, val thumb: Bitmap, val luminance: Luminance?, val screen: IntArray, var sharp: Bitmap?, val frost: Frost?)

/** The layer over the wallpaper, made for the first cover. UI thread. */
internal class Cover(private val a: MainActivity) {
    private var wanted: CoverPicture? = null
    /** The last show's picture, also while it does not stand in: a theme that switches back shows it at once. */
    private var last: Pair<CoverPicture, Covering>? = null
    @Volatile private var load = 0
    private var picture: Covering? = null
    private val view = ImageView(a).apply {
        scaleType = ImageView.ScaleType.CENTER_CROP
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        alpha = 0f
    }

    /** What stands in now. In the wallpaper picker's preview nothing does: it shows the wallpaper itself. */
    val now: Covering? get() = picture.takeIf { a.wallPreview == null }

    init {
        a.layout.root?.let { it.addView(view, it.indexOfChild(a.layout.wallpaper) + 1, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT)) }
    }

    fun want(next: CoverPicture?) {
        if (next == wanted) return
        wanted = next
        make()
    }

    fun trim() { last = null }

    /** Light or dark changed: what does not fill the screen stands on the other ground. */
    fun modeChanged() {
        last = null
        if (wanted != null) make()
    }

    /** The wallpaper has other pixels: a blur of it follows. */
    fun wallpaperChanged() {
        if (wanted != null && wanted?.uri == null) make()
    }

    /** Loads [wanted]; also when Clear glass became the style, which needs the cover's sharp copy. */
    fun make() {
        val load = ++load
        val want = wanted ?: return show(null)
        if (a.isDestroyed) return
        // The sharp cover of the same picture holds its pixels: its blur needs no download.
        val own = if (want.uri == null) a.ownPixels ?: return show(null)
            else last?.takeIf { blurFromKept(it.first, want) }?.second?.screen
        val ctx = a.applicationContext
        val screen = a.resources.displayMetrics
        val (w, h) = screen.widthPixels to screen.heightPixels
        val ground = a.ground or (0xFF shl 24)
        val glass = lookOf(a.modeNow(), a.glassLook(), a.homePack.style).glass
        last?.takeIf { it.first == want && (glass.active != CLEAR || it.second.sharp != null) }?.let { return show(it.second) }
        val ui = Handler(Looper.getMainLooper())
        val me = WeakReference(this)
        a.posterIo.execute {
            if (me.get()?.load != load) return@execute // another one is wanted by now
            val made = try {
                val pic = if (own != null) Bitmap.createBitmap(boxBlur(own, GLASS_W, GLASS_H, COVER_BLUR), GLASS_W, GLASS_H, Bitmap.Config.ARGB_8888).also { it.setHasAlpha(false) }
                    else ctx.decode(want.uri!!, if (want.blurred) BLUR_W * 2 else w, Bitmap.Config.ARGB_8888, exact = true)?.let {
                        if (want.whole) wholeOver(it, w, h, ground)
                        else solid(baked(it, w, h, fill = true, if (want.blurred) Bake(blur = COVER_BLUR) else null) { _, _ -> null }, ground)
                    }
                pic?.let { covering(it, ground, glass) }
            } catch (e: Exception) {
                android.util.Log.w("PlumeTheme", "Cover is left out: ${want.uri} ($e)")
                null
            } catch (_: OutOfMemoryError) {
                android.util.Log.w("PlumeTheme", "Cover is left out: no memory")
                null
            }
            ui.post { me.get()?.let {
                if (load != it.load || it.a.isDestroyed) return@let
                if (made != null && want.uri != null) it.last = want to made
                it.show(made)
            } }
        }
    }

    /** [next] stands in from now on; null: the wallpaper does. */
    private fun show(next: Covering?) {
        // A failed load must not suppress the next request for the same picture.
        if (next == null && wanted?.uri != null) wanted = null
        if (next == null && picture == null) return
        val old = view.drawable
        picture = next
        a.ui.removeCallbacks(settle)
        if (a.wallPreview != null) return settle.run() // it comes when the preview ends
        a.applyGlass()
        a.fitInk()
        // TransitionDrawable and the handler do not know the system's animation speed.
        val ms = if (!a.resumed || !a.homeApps.animationsOn()) 0L
            else (COVER_FADE_MS * Settings.Global.getFloat(a.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)).toLong()
        view.animate().cancel()
        if (ms == 0L) return settle.run()
        view.visibility = View.VISIBLE
        if (next == null) uncover()
        else {
            val picture = BitmapDrawable(a.resources, next.shown)
            // The old one stays whole under the new one, so the wallpaper does not shine through between two covers.
            view.setImageDrawable(if (old == null) picture else TransitionDrawable(arrayOf(old, picture)).apply { startTransition(ms.toInt()) })
        }
        view.animate().alpha(if (next == null) 0f else 1f).setDuration(COVER_FADE_MS).start()
        a.ui.postDelayed(settle, ms)
    }

    /** After the fade, or without one: one picture is kept, and what is not seen is not drawn. */
    private val settle = Runnable {
        if (a.isDestroyed) return@Runnable
        view.animate().cancel()
        view.setImageDrawable(picture?.let { BitmapDrawable(a.resources, it.shown) })
        view.alpha = if (picture == null) 0f else 1f
        view.visibility = if (now == null) View.GONE else View.VISIBLE
        if (now == null) uncover() else {
            a.videoWallpaper.held = true
            a.layout.wallpaper?.alpha = 1f // a video's still, for when it comes back
            a.layout.wallpaper?.visibility = View.INVISIBLE
        }
    }

    private fun uncover() {
        a.layout.wallpaper?.visibility = View.VISIBLE
        a.videoWallpaper.held = false
    }

    /** The picker's preview began or ended. */
    fun previewed() {
        if (picture == null) return
        a.ui.removeCallbacks(settle)
        settle.run()
        a.applyGlass()
        a.fitInk()
    }
}

/** [pic] without see-through parts: the wallpaper must not shine through it. */
private fun solid(pic: Bitmap, ground: Int): Bitmap {
    if (!pic.hasAlpha()) return pic
    val out = Bitmap.createBitmap(pic.width, pic.height, Bitmap.Config.ARGB_8888)
    Canvas(out).apply { drawColor(ground); drawBitmap(pic, 0f, 0f, null) }
    out.setHasAlpha(false)
    return out
}

/** [pic] whole in the middle of a [w] x [h] picture, over its own blur. */
private fun wholeOver(pic: Bitmap, w: Int, h: Int, ground: Int): Bitmap {
    val back = baked(pic, w, h, fill = true, Bake(blur = COVER_BLUR)) { _, _ -> null }
    val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val paint = Paint(Paint.FILTER_BITMAP_FLAG)
    Canvas(out).apply {
        drawColor(ground)
        drawBitmap(back, null, Rect(0, 0, w, h), paint)
        val at = wholeIn(pic.width, pic.height, w, h)
        drawBitmap(pic, null, Rect(at[0], at[1], at[2], at[3]), paint)
    }
    out.setHasAlpha(false)
    return out
}

/** Where a [sw] x [sh] picture stands whole, as big as it can, in the middle of [w] x [h]: left, top, right, bottom. */
internal fun wholeIn(sw: Int, sh: Int, w: Int, h: Int): IntArray {
    val k = minOf(w.toFloat() / sw, h.toFloat() / sh)
    val (pw, ph) = Math.round(sw * k) to Math.round(sh * k)
    val (x, y) = (w - pw) / 2 to (h - ph) / 2
    return intArrayOf(x, y, x + pw, y + ph)
}

private fun covering(pic: Bitmap, ground: Int, glass: GlassLook): Covering {
    val screen = glassScreen(pic, ground)
    // Scaling to the same size can return pic itself, which inGraphicsMemory can recycle.
    val thumb = if (pic.width == 64) checkNotNull(pic.copy(Bitmap.Config.ARGB_8888, false))
        else Bitmap.createScaledBitmap(pic, 64, maxOf(1, 64 * pic.height / pic.width), true)
    val sharp = if (glass.active == CLEAR) glassSharp(pic, ground) else null
    val luminance = luminanceOf(listOf(thumb))
    return Covering(inGraphicsMemory(pic), thumb, luminance, screen, sharp, if (glass.active != null) frostOf(screen, glass) else null) // it gives [pic] up
}
