package dev.plume.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL

fun Context.dp(v: Int) = (v * resources.displayMetrics.density).toInt()

/** Downsamples to at least [wide] px across (halved while it stays that wide). [config] RGB_565 keeps a dozen card posters near 1-2 MB; ARGB is for large art. */
fun Context.decode(uri: String, wide: Int = dp(220), config: Bitmap.Config = Bitmap.Config.RGB_565): Bitmap? {
    val bytes = openStream(uri).use { it.readBytes() }
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    var sample = 1
    while (bounds.outWidth / (sample * 2) >= wide) sample *= 2
    val opts = BitmapFactory.Options().apply {
        inSampleSize = sample
        inPreferredConfig = config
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
