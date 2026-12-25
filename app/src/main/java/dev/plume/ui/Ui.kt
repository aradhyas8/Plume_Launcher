package dev.plume.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import dev.plume.MainActivity
import dev.plume.home.style
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL

fun Context.dp(v: Int) = (v * resources.displayMetrics.density).toInt()

/** A one-line label in the style's ink, cut at its end when it does not fit. */
internal fun Context.label(text: String, size: Float, look: Look) = TextView(this).apply {
    this.text = text
    textSize = size
    setTextColor(look.fg)
    maxLines = 1
    ellipsize = TextUtils.TruncateAt.END
}

/** A name that stays inside its box: it scrolls slowly while its tile is selected if it is too wide (see FittingLabel). */
internal fun Context.fittingLabel(text: String, size: Float, look: Look) = FittingLabel(this).apply {
    this.text = text
    textSize = size
    setTextColor(look.fg)
    maxLines = 1
    ellipsize = TextUtils.TruncateAt.END
}

/** Supporting text: the secondary grey in dark mode, [lightAlpha] of the main colour in light mode. */
internal fun TextView.secondary(lightAlpha: Float, look: Look) = if (look.dark) setTextColor(look.text2) else alpha = lightAlpha

/** A soft shadow under panel text, as the wallpaper's colour shows through the glass. */
internal fun TextView.panelShadow(look: Look) {
    if (look.glass.active != null) {
        setShadowLayer(context.dp(3).toFloat(), 0f, context.dp(1).toFloat(), if (look.dark) 0x73000000 else 0x59FFFFFF)
    }
}

/** A button in the home row's tile style (glass or rim card, rise on focus); [small] for the quiet ones. */
internal fun MainActivity.pill(text: String, small: Boolean = false, onClick: () -> Unit) = LinearLayout(this).apply {
    id = View.generateViewId()
    gravity = Gravity.CENTER
    if (small) setPadding(dp(14), dp(6), dp(14), dp(6)) else setPadding(dp(18), dp(8), dp(18), dp(8))
    addView(label(text, if (small) 13f else 15f, look))
    style(this, dp(look.shape.tileRadius), card = true)
    elevation = 0f
    setOnClickListener { onClick() }
}

/**
 * Downsamples to at least [wide] px across (halved while it stays that wide). [config] RGB_565 keeps a dozen card posters near 1-2 MB; ARGB is for large art.
 * [exact] also scales the decode down to [wide] itself, for big art where a power of two can leave nearly twice the pixels.
 */
fun Context.decode(uri: String, wide: Int = dp(220), config: Bitmap.Config = Bitmap.Config.RGB_565, exact: Boolean = false): Bitmap? {
    val bytes = openStream(uri).use { it.readBytes() }
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    var sample = 1
    while (bounds.outWidth / (sample * 2) >= wide) sample *= 2
    val opts = BitmapFactory.Options().apply {
        inSampleSize = sample
        inPreferredConfig = config
        val sampled = bounds.outWidth / sample
        if (exact && sampled > wide) { inScaled = true; inDensity = sampled; inTargetDensity = wide }
    }
    return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
}

fun Context.openStream(uri: String): InputStream =
    if (uri.startsWith("http")) {
        (URL(uri).openConnection() as HttpURLConnection).apply {
            connectTimeout = 5000
            readTimeout = 5000
        }.inputStream
    } else {
        contentResolver.openInputStream(Uri.parse(uri)) ?: throw IOException("no stream for $uri")
    }
