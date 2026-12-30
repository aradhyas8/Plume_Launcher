package dev.plume.cue

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The cover colour rule: a solid surface on which white text keeps 6:1 and 80% white 4.5:1. */
class CueToneTest {
    private fun channel(c: Int): Double {
        val x = c / 255.0
        return if (x <= 0.04045) x / 12.92 else Math.pow((x + 0.055) / 1.055, 2.4)
    }

    private fun lum(c: Int) = 0.2126 * channel(c shr 16 and 0xFF) + 0.7152 * channel(c shr 8 and 0xFF) + 0.0722 * channel(c and 0xFF)

    private fun contrast(a: Int, b: Int): Double {
        val la = lum(a)
        val lb = lum(b)
        return (maxOf(la, lb) + 0.05) / (minOf(la, lb) + 0.05)
    }

    private fun white80(surface: Int): Int {
        fun mix(c: Int) = (c * 0.2 + 255 * 0.8).toInt()
        return (0xFF shl 24) or (mix(surface shr 16 and 0xFF) shl 16) or (mix(surface shr 8 and 0xFF) shl 8) or mix(surface and 0xFF)
    }

    @Test fun coversGiveAReadableSurface() {
        val covers = listOf(
            0xFFFFFFFF.toInt(), 0xFF000000.toInt(), 0xFF808080.toInt(),
            0xFF00FF00.toInt(), 0xFFFF00FF.toInt(), 0xFF6B2D3E.toInt(),
        )
        for (cover in covers) {
            val surface = cueAccent(cover)
            assertTrue("white on %08X is %.2f".format(surface, contrast(surface, 0xFFFFFFFF.toInt())), contrast(surface, 0xFFFFFFFF.toInt()) >= 6.0)
            assertTrue("80%% white on %08X is %.2f".format(surface, contrast(surface, white80(surface))), contrast(surface, white80(surface)) >= 4.5)
        }
    }

    @Test fun greyCoversStayGrey() {
        for (grey in listOf(0xFFFFFFFF.toInt(), 0xFF000000.toInt(), 0xFF808080.toInt())) {
            val surface = cueAccent(grey)
            val r = surface shr 16 and 0xFF
            val g = surface shr 8 and 0xFF
            val b = surface and 0xFF
            assertEquals("red/green for %08X".format(grey), r, g)
            assertEquals("green/blue for %08X".format(grey), g, b)
        }
    }

    @Test fun colourCoversKeepTheirColour() {
        val neon = cueAccent(0xFF00FF00.toInt())
        assertTrue((neon shr 8 and 0xFF) > (neon shr 16 and 0xFF))
        val normal = cueAccent(0xFF6B2D3E.toInt())
        assertNotEquals(normal shr 16 and 0xFF, normal and 0xFF)
    }
}
