package dev.plume.wallpaper

import android.graphics.Bitmap
import android.graphics.Canvas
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
import dev.plume.home.fitInk
import dev.plume.home.wantDark
import dev.plume.ui.BLUR_W
import dev.plume.ui.Bake
import dev.plume.ui.CLEAR
import dev.plume.ui.GlassLook
import dev.plume.ui.baked
import dev.plume.ui.decode
import dev.plume.ui.glassScreen
import dev.plume.ui.glassSharp
import dev.plume.ui.lookOf
import java.lang.ref.WeakReference

private const val COVER_FADE_MS = 400L
/** The blur of a cover, see [Bake.blur]: colours and light, no shapes that fight the text. */
private const val COVER_BLUR = 12

/**
 * The picture at [uri] stands in for the wallpaper, [blurred] or as it is; null: the wallpaper itself again. Text colours
 * and glass follow. Cheap to call again with the same picture; of quick calls the last wins.
 */
internal fun MainActivity.coverWallpaper(uri: String?, blurred: Boolean) {
    if (uri == null && cover == null) return
    (cover ?: Cover(this).also { cover = it }).want(uri, blurred)
}

/** What a cover gives to all that reads the wallpaper: its picture, the text's copy and the glass's. */
internal class Covering(val shown: Bitmap, val thumb: Bitmap, val screen: IntArray, var sharp: Bitmap?, val frost: Frost?)

/** The layer over the wallpaper, made for the first cover. UI thread. */
internal class Cover(private val a: MainActivity) {
    private var wanted: String? = null
    private var blurred = false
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

    fun want(uri: String?, blurred: Boolean) {
        if (uri == wanted && (uri == null || blurred == this.blurred)) return
        wanted = uri
        this.blurred = blurred
        make()
    }

    /** Loads [wanted]; also when Clear glass became the style, which needs the cover's sharp copy. */
    fun make() {
        val load = ++load
        val uri = wanted ?: return show(null)
        if (a.isDestroyed) return
        val ctx = a.applicationContext
        val screen = a.resources.displayMetrics
        val (w, h) = screen.widthPixels to screen.heightPixels
        val bake = if (blurred) Bake(blur = COVER_BLUR) else null
        val ground = a.ground or (0xFF shl 24)
        val glass = lookOf(a.wantDark(), a.glassLook(), a.homePack.style).glass
        val ui = Handler(Looper.getMainLooper())
        val me = WeakReference(this)
        a.posterIo.execute {
            if (me.get()?.load != load) return@execute // another one is wanted by now
            val made = try {
                ctx.decode(uri, if (bake == null) w else BLUR_W * 2, Bitmap.Config.ARGB_8888, exact = true)?.let { covering(solid(baked(it, w, h, fill = true, bake) { _, _ -> null }, ground), ground, glass) }
            } catch (e: Exception) {
                android.util.Log.w("PlumeTheme", "Cover is left out: $uri ($e)")
                null
            } catch (_: OutOfMemoryError) {
                android.util.Log.w("PlumeTheme", "Cover is left out: no memory")
                null
            }
            ui.post { me.get()?.let { if (load == it.load && !it.a.isDestroyed) it.show(made) } }
        }
    }

    /** [next] stands in from now on; null: the wallpaper does. */
    private fun show(next: Covering?) {
        // A failed load must not suppress the next request for the same picture.
        if (next == null) wanted = null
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

private fun covering(pic: Bitmap, ground: Int, glass: GlassLook): Covering {
    val screen = glassScreen(pic, ground)
    // Scaling to the same size can return pic itself, which inGraphicsMemory can recycle.
    val thumb = if (pic.width == 64) checkNotNull(pic.copy(Bitmap.Config.ARGB_8888, false))
        else Bitmap.createScaledBitmap(pic, 64, maxOf(1, 64 * pic.height / pic.width), true)
    val sharp = if (glass.active == CLEAR) glassSharp(pic, ground) else null
    return Covering(inGraphicsMemory(pic), thumb, screen, sharp, if (glass.active != null) frostOf(screen, glass) else null) // it gives [pic] up
}
