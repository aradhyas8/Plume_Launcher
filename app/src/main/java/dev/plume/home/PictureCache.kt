package dev.plume.home

import android.graphics.Bitmap
import android.util.LruCache

/** Cache budget for all decoded theme pictures on a TV that gives an app [memoryClass] MB. */
internal fun pictureCacheBytes(memoryClass: Int) = (memoryClass / 16).coerceIn(4, 12) * 1024 * 1024

/** One byte-bounded cache shared by theme parts, classic posters and baked variants. Views still own what they show. */
internal class PictureCache(memoryClass: Int) : LruCache<String, Bitmap>(pictureCacheBytes(memoryClass)) {
    override fun sizeOf(key: String, value: Bitmap) = value.allocationByteCount
    val cachedBytes: Int get() = size()
    fun clearPictures() = evictAll()
}
