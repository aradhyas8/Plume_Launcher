package dev.plume.wallpaper

import dev.plume.home.Luminance
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.InputStream
import java.io.OutputStream

/** Bounded luminance samples of a video, cached beside its poster so ink does not decode frames again. */
internal class VideoColorMeta(val width: Int, val height: Int, val frames: List<ByteArray>) {
    init {
        require(width > 0 && height > 0 && frames.isNotEmpty() && frames.all { it.size == width * height })
    }

    fun luminance() = Luminance(width, height, frames.map { f -> FloatArray(f.size) { (f[it].toInt() and 0xFF) / 255f } })

    fun writeTo(out: OutputStream) {
        val d = DataOutputStream(out)
        d.writeInt(MAGIC)
        d.writeInt(VERSION)
        d.writeInt(width)
        d.writeInt(height)
        d.writeInt(frames.size)
        for (frame in frames) d.write(frame)
        d.flush()
    }

    companion object {
        private const val MAGIC = 0x504C4D45 // "PLME"
        private const val VERSION = 1
        internal const val MAX_SIDE = 64
        private const val MAX_FRAMES = 16

        fun readFrom(input: InputStream): VideoColorMeta? {
            return try {
                val d = DataInputStream(input)
                if (d.readInt() != MAGIC || d.readInt() != VERSION) return null
                val w = d.readInt()
                val h = d.readInt()
                val count = d.readInt()
                if (w !in 1..MAX_SIDE || h !in 1..MAX_SIDE || count !in 1..MAX_FRAMES) return null
                val size = w * h
                val frames = ArrayList<ByteArray>(count)
                repeat(count) {
                    val frame = ByteArray(size)
                    d.readFully(frame)
                    frames += frame
                }
                VideoColorMeta(w, h, frames)
            } catch (_: Exception) {
                null
            }
        }
    }
}
