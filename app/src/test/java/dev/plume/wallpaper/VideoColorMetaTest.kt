package dev.plume.wallpaper

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream

class VideoColorMetaTest {
    @Test fun roundTripPreservesDimensionsAndSamples() {
        val meta = VideoColorMeta(4, 2, listOf(
            byteArrayOf(0, 1, 2, 3, 4, 5, 6, 7),
            byteArrayOf(8, 9, 10, 11, 12, 13, 14, 15),
        ))
        val bytes = ByteArrayOutputStream().also { meta.writeTo(it) }.toByteArray()
        val read = VideoColorMeta.readFrom(ByteArrayInputStream(bytes))
        assertEquals(4, read!!.width)
        assertEquals(2, read.height)
        assertEquals(2, read.frames.size)
        assertEquals(0f, read.luminance(0, 0, 0), 0.001f)
        assertEquals(15f / 255f, read.luminance(1, 3, 1), 0.001f)
    }

    @Test fun truncatedOrCorruptDataIsRejected() {
        val meta = VideoColorMeta(2, 2, listOf(byteArrayOf(1, 2, 3, 4)))
        val bytes = ByteArrayOutputStream().also { meta.writeTo(it) }.toByteArray()
        assertNull(VideoColorMeta.readFrom(ByteArrayInputStream(bytes.copyOf(bytes.size - 1))))
        bytes[0] = 0
        assertNull(VideoColorMeta.readFrom(ByteArrayInputStream(bytes)))
    }
}
