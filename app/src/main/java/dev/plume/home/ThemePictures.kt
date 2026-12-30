package dev.plume.home

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ColorFilter
import android.graphics.drawable.Drawable
import android.os.Handler
import dev.plume.theme.ThemeAssets
import dev.plume.ui.Accent
import dev.plume.ui.decode
import dev.plume.ui.dp
import java.io.FileNotFoundException
import java.io.InputStream
import java.util.concurrent.Executor

/**
 * What one list item shows and does. [picture]: a uri. [accent]: the app's own colour; a show's comes from its picture. [own]: the app's icon in its own colours.
 * The icon is [icon], or what [iconOf] makes, and only when an item asks for it.
 */
internal class ItemValues(
    val key: String, val name: String, icon: Mark? = null, val banner: (() -> Drawable?)? = null, val picture: String? = null,
    val episode: String? = null, val left: String? = null, val progress: Float? = null, val accent: Int? = null, val own: (() -> Drawable?)? = null,
    iconOf: (() -> Mark)? = null,
) {
    val icon: Mark by lazy(LazyThreadSafetyMode.NONE) { icon ?: iconOf!!() }
}

/** A picture and how to colour it. [mono]: takes the node's colour, or [tint] when set; else [filter] is its own (a mono style's greyscale). */
internal class Mark(val drawable: Drawable, val mono: Boolean, val tint: Int? = null, val filter: ColorFilter? = null)

/** The picture of the selected show. */
internal const val SHOW_PICTURE = "show.picture"

/** The biggest picture file a theme may bring, in px. */
internal const val MAX_PICTURE_W = 1920
internal const val MAX_PICTURE_H = 1080

/** How far a [w] x [h] picture can be halved and still cover [toW] x [toH]; 0 is a side that takes the picture's own size. */
internal fun pictureSample(w: Int, h: Int, toW: Int, toH: Int): Int {
    var sample = 1
    while ((toW > 0 || toH > 0) && w / (sample * 2) >= maxOf(toW, 1) && h / (sample * 2) >= maxOf(toH, 1)) sample *= 2
    return sample
}

/** Runs [read] off the UI thread, leaving the picture out instead of taking the screen down. */
internal fun <T> attempt(what: String, read: () -> T?): T? = try {
    read()
} catch (e: Exception) {
    android.util.Log.w("PlumeTheme", "$what is left out", e)
    null
} catch (e: OutOfMemoryError) {
    android.util.Log.w("PlumeTheme", "$what is left out: no memory")
    null
}

private fun opened(assets: ThemeAssets, id: String, file: String): InputStream =
    assets.open(id, file) ?: throw FileNotFoundException("themes/$id/$file")

/** The size of the picture in [stream], read without its pixels; fails when it is past the limit. */
private fun boundsOf(stream: InputStream): BitmapFactory.Options {
    val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeStream(stream, null, o)
    require(o.outWidth in 1..MAX_PICTURE_W && o.outHeight in 1..MAX_PICTURE_H) { "${o.outWidth}x${o.outHeight} px, the most is ${MAX_PICTURE_W}x$MAX_PICTURE_H" }
    return o
}

/** [file] of the theme [id], at least [w] x [h] px where it has them. Opened once: opening an installed one reads it whole. */
internal fun decodeTheme(assets: ThemeAssets, id: String, file: String, w: Int, h: Int): Bitmap? = opened(assets, id, file).use { stream ->
    stream.mark(Int.MAX_VALUE)
    val o = boundsOf(stream)
    stream.reset()
    o.inJustDecodeBounds = false
    o.inSampleSize = pictureSample(o.outWidth, o.outHeight, w, h)
    BitmapFactory.decodeStream(stream, null, o)
}

/** The mask [file], stretched to [w] x [h]; null, which cuts nothing, when it cannot be read. */
private fun maskOf(assets: ThemeAssets, id: String, file: String, w: Int, h: Int): IntArray? = attempt("Mask $file") {
    decodeTheme(assets, id, file, w, h)?.let { m ->
        IntArray(w * h).also { Bitmap.createScaledBitmap(m, w, h, true).getPixels(it, 0, w, 0, 0, w, h) }
    }
}

/**
 * Picture plumbing shared by theme parts and the classic shows row: one bounded cache, one decoder path for
 * theme files and remote pictures, and the accents read from show pictures. Holds no Activity.
 */
internal class ThemePictures(
    private val context: Context,
    private val assets: ThemeAssets,
    private val cache: PictureCache,
    private val files: Executor,
    private val posters: Executor,
    private val ui: Handler,
) {
    val cachedBytes: Int get() = cache.cachedBytes
    fun cached(key: String): Bitmap? = cache.get(key)
    fun retain(key: String, bitmap: Bitmap) { cache.put(key, bitmap) }
    fun release(key: String) { cache.remove(key) }

    /** A theme file of [theme], at least [w] x [h] px where it has them. */
    fun themeFile(theme: String, file: String, w: Int, h: Int): Bitmap? = decodeTheme(assets, theme, file, w, h)
    /** The size of a theme file, without reading its pixels; null when it cannot be read. */
    fun themeSize(theme: String, file: String): Pair<Int, Int>? = attempt("Mask $file") { opened(assets, theme, file).use(::boundsOf).let { it.outWidth to it.outHeight } }
    fun themeMask(theme: String, file: String, w: Int, h: Int): IntArray? = maskOf(assets, theme, file, w, h)

    /** At [uri] (http or content), downsampled to [wide] px. */
    fun decodeUri(uri: String, wide: Int = context.dp(220), config: Bitmap.Config = Bitmap.Config.RGB_565, exact: Boolean = false): Bitmap? =
        context.decode(uri, wide, config, exact)

    fun hasAccent(uri: String) = uri in cache.accents
    fun accent(uri: String): Accent? = cache.accents[uri]
    fun rememberAccent(uri: String, accent: Accent?) { cache.accents[uri] = accent }

    /** Theme files read on [files], remote pictures on [posters]. */
    fun background(local: Boolean, task: () -> Unit) { (if (local) files else posters).execute(task) }
    fun onMain(task: () -> Unit) { ui.post(task) }
}
