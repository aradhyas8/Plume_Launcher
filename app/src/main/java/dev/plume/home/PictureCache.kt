package dev.plume.home

import android.graphics.Bitmap
import android.util.LruCache
import dev.plume.ui.Accent

/** Cache budget for all decoded theme pictures on a TV that gives an app [memoryClass] MB. */
internal fun pictureCacheBytes(memoryClass: Int) = (memoryClass / 16).coerceIn(4, 12) * 1024 * 1024

/** One byte-bounded cache shared by theme parts, classic posters and baked variants. Views still own what they show. */
internal class PictureCache(memoryClass: Int) : LruCache<String, Bitmap>(pictureCacheBytes(memoryClass)) {
    override fun sizeOf(key: String, value: Bitmap) = value.allocationByteCount
    val cachedBytes: Int get() = size()
    /** The accents read from show pictures, by uri; null: it has no colour. With the pictures: one from here brings none along. */
    val accents = HashMap<String, Accent?>()
    fun clearPictures() {
        evictAll()
        accents.clear()
    }
}
