package dev.plume.home

import org.junit.Assert.assertEquals
import org.junit.Test

class PartsTest {
    private val dark = 0xFF111214.toInt()
    private val white = -1

    @Test
    fun onInkIsAlwaysTheOtherColour() {
        assertEquals(dark, onInk(white))
        assertEquals(dark, onInk(0xFFF5F5F5.toInt())) // the dark theme's text colour, on a plain wallpaper
        assertEquals(white, onInk(dark))
    }

    @Test
    fun aPictureIsHalvedOnlyWhileItCoversItsView() {
        assertEquals(1, pictureSample(1920, 1080, 1920, 1080))
        assertEquals(2, pictureSample(1920, 1080, 960, 540))
        assertEquals(1, pictureSample(1920, 1080, 961, 540))
        assertEquals(1, pictureSample(1920, 1080, 100, 1000)) // a tall view cuts the sides, not the height
        assertEquals(4, pictureSample(1920, 1080, 400, 0)) // height from the picture
        assertEquals(1, pictureSample(1920, 1080, 0, 0)) // its own size
        assertEquals(1, pictureSample(8, 8, 100, 100))
    }

    @Test fun aTextIsLargeWhileItStandsOnOneLine() {
        assertEquals(true, onOneLine(400f, 400))
        assertEquals(false, onOneLine(400.5f, 400))
        assertEquals(true, onOneLine(4000f, null)) // as wide as it likes
        assertEquals(false, onOneLine(Float.POSITIVE_INFINITY, 400)) // it has a line break
    }

    @Test fun aSmallTvKeepsFewerPictures() {
        assertEquals(4 * 1024 * 1024, pictureCacheBytes(48))
        assertEquals(8 * 1024 * 1024, pictureCacheBytes(128))
        assertEquals(12 * 1024 * 1024, pictureCacheBytes(512))
    }
}
