package dev.plume.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BakeTest {
    private fun px(r: Int, g: Int, b: Int, a: Int = 0xFF) = (a shl 24) or (r shl 16) or (g shl 8) or b
    private fun alpha(p: Int) = p ushr 24

    @Test fun aPictureIsCutToTheNodesShapeAndNeverBlownUp() {
        assertEquals(Cut(0, 0, 1920, 1080, 960, 540), cutFor(1920, 1080, 960, 540, fill = true))
        assertEquals("a poster in a wide node keeps its middle", Cut(0, 94, 200, 112, 200, 112), cutFor(200, 300, 960, 540, fill = true))
        assertEquals("a wide one in a tall node", Cut(720, 0, 480, 1080, 240, 540), cutFor(1920, 1080, 240, 540, fill = true))
        assertEquals("fit keeps it whole", Cut(0, 0, 200, 300, 200, 300), cutFor(200, 300, 960, 540, fill = false))
        assertEquals("fit makes it smaller", Cut(0, 0, 200, 300, 60, 90), cutFor(200, 300, 960, 90, fill = false))
        assertEquals("a side the picture decides", Cut(0, 0, 200, 300, 100, 150), cutFor(200, 300, 100, 0, fill = true))
        assertEquals("a blur needs few pixels", Cut(0, 0, 1920, 1080, 320, 180), cutFor(1920, 1080, 1920, 1080, fill = true, most = BLUR_W))
    }

    @Test fun aBlurredPictureKeepsItsSizeOnlyUnderAMaskWithNoMoreDetail() {
        assertTrue("a small smooth mask", keepsBlurSize(1000, 500, 320, 160, 240 to 150))
        assertTrue("a mask as big as the blurred picture", keepsBlurSize(1000, 500, 320, 160, 320 to 160))
        assertFalse("a mask as big as the node", keepsBlurSize(1000, 500, 320, 160, 1000 to 500))
        assertFalse("a mask taller than the picture", keepsBlurSize(1000, 500, 320, 160, 240 to 200))
        assertFalse("a mask wider than the picture", keepsBlurSize(1000, 500, 320, 160, 400 to 100))
        assertFalse("a mask that cannot be read", keepsBlurSize(1000, 500, 320, 160, null))
        assertFalse("a width the picture decides", keepsBlurSize(0, 500, 320, 160, 240 to 150))
        assertFalse("a height the picture decides", keepsBlurSize(1000, 0, 320, 160, 240 to 150))
    }

    @Test fun eachSideFadesOverItsOwnShare() {
        val w = 40
        val h = 20
        val pic = IntArray(w * h) { px(10, 20, 30) }
        fadeSides(pic, w, h, left = .5f, top = 0f, right = 0f, bottom = .25f)
        fun at(x: Int, y: Int) = alpha(pic[y * w + x])
        assertTrue("the left edge is nearly gone", at(0, 0) < 5)
        assertTrue("it grows", at(5, 0) < at(10, 0) && at(10, 0) < at(15, 0))
        assertEquals("the rest is whole", 255, at(20, 0))
        assertEquals("the right side does not fade", 255, at(39, 0))
        assertTrue("the bottom does", at(39, 19) < 20)
        assertEquals("the colour stays", px(10, 20, 30), pic[5] or (0xFF shl 24))
    }

    @Test fun aMaskCutsByItsAlphaAndShadesByItsColour() {
        val pic = intArrayOf(px(1, 2, 3), px(1, 2, 3), px(1, 2, 3, 128), px(200, 100, 50))
        cutBy(pic, intArrayOf(px(255, 0, 0, 0), px(255, 255, 255), px(9, 9, 9, 128), px(51, 51, 51)))
        assertEquals(listOf(0, 255, 64, 255), pic.map(::alpha))
        assertEquals(px(1, 2, 3), pic[1])
        assertEquals(px(40, 20, 10), pic[3])
    }

    @Test fun blurringASeeThroughPictureDoesNotDarkenItsEdge() {
        val w = 20
        val pic = IntArray(w * w) { if (it % w < 10) px(200, 100, 50) else 0 }
        val out = blurClear(pic, w, w, 2)
        val edge = out[10 * w + 10]
        assertTrue("the edge is soft", alpha(edge) in 20..235)
        assertTrue("and keeps its colour", (edge shr 16 and 0xFF) in 190..210)
        assertEquals(0, alpha(out[10 * w + 19]))
    }

    @Test fun theAccentIsTheStrongColourNotTheLargeDullOne() {
        val pic = IntArray(1000) { if (it < 850) px(90, 80, 70) else px(220, 30, 40) }
        val c = strongest(pic)!!
        assertTrue("red", (c shr 16 and 0xFF) > 180 && (c shr 8 and 0xFF) < 80)
        // Red lies on both ends of the hue circle.
        assertNotNull(strongest(IntArray(100) { if (it % 2 == 0) px(220, 20, 30) else px(220, 30, 20) }))
    }

    @Test fun greyHasNoAccent() {
        assertNull(strongest(IntArray(256) { px(it, it, it) }))
        assertNull(strongest(IntArray(256) { px(it, it * 95 / 100, it * 92 / 100) }))
        assertNull("clear pixels do not count", strongest(IntArray(100) { px(255, 0, 0, 0) }))
    }

    @Test fun theAccentReadsOnBothGrounds() {
        fun contrast(a: Float, b: Float) = (maxOf(a, b) + .05f) / (minOf(a, b) + .05f)
        val dark = luminance(px(0x11, 0x12, 0x14))
        val pale = luminance(px(0xF3, 0xF5, 0xF7))
        for (c in listOf(px(0, 0, 255), px(255, 240, 0), px(40, 0, 60), px(200, 30, 40), px(0, 0, 0), px(255, 255, 255))) {
            assertTrue("on dark", contrast(luminance(readable(c, dark = true)), dark) >= 2.99f)
            assertTrue("on pale", contrast(luminance(readable(c, dark = false)), pale) >= 2.95f)
        }
        assertEquals("one that reads already stays", px(200, 60, 60), readable(px(200, 60, 60), dark = true))
        val blue = readable(px(0, 0, 255), dark = true)
        assertTrue("blue stays blue", (blue and 0xFF) > (blue shr 16 and 0xFF) + 60)
    }

    @Test fun aBarReadsOnItsTrack() {
        fun contrast(a: Float, b: Float) = (maxOf(a, b) + .05f) / (minOf(a, b) + .05f)
        // A see-through track with what it looks like on the ground it is for, and tracks that are solid.
        for ((track, seen, least) in listOf(
            Triple(px(255, 255, 255, 64), px(102, 102, 102), 2.95f),
            Triple(px(0, 0, 0, 64), px(153, 153, 153), 2.95f),
            Triple(px(0, 0, 0, 128), px(102, 102, 102), 2.95f),
            Triple(px(40, 40, 40), px(40, 40, 40), 2.95f),
            Triple(px(230, 230, 230), px(230, 230, 230), 2.95f),
            // Half white over dark is mid grey: white is now the most it can read at, just under 3:1.
            Triple(px(255, 255, 255, 128), px(153, 153, 153), 2.8f),
        ))
            for (c in listOf(px(0, 0, 255), px(255, 120, 40), px(60, 30, 10), px(255, 255, 255)))
                assertTrue("${Integer.toHexString(c)} on ${Integer.toHexString(track)}", contrast(luminance(onTrack(c, track)), luminance(seen)) >= least)
        onTrack(px(255, 0, 0), px(128, 128, 128)) // no colour is 3:1 on either side of some greys: it still ends
        onTrack(px(255, 0, 0), px(255, 255, 255, 127))
    }
}
