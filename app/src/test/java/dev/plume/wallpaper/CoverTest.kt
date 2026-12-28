package dev.plume.wallpaper

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CoverTest {
    @Test fun eachModeNamesItsPicture() {
        assertEquals(CoverPicture("p", blurred = false, whole = true), coverFor("picture", "p", whole = true))
        assertEquals(CoverPicture("p", blurred = true), coverFor("blur", "p", whole = true)) // a blur has no shape to keep
        assertEquals(CoverPicture(null, blurred = true), coverFor("wallpaperBlur", "p", whole = false))
        for (mode in listOf("none", null)) assertNull(coverFor(mode, "p", whole = false))
        for (mode in listOf("picture", "blur")) assertNull(coverFor(mode, null, whole = false)) // a show without a picture
    }

    @Test fun aWholePictureStandsInTheMiddle() {
        assertArrayEquals(intArrayOf(600, 0, 1320, 1080), wholeIn(400, 600, 1920, 1080)) // upright: full height
        assertArrayEquals(intArrayOf(0, 60, 1920, 1020), wholeIn(1000, 500, 1920, 1080)) // wider than the screen
        assertArrayEquals(intArrayOf(0, 0, 1920, 1080), wholeIn(1280, 720, 1920, 1080))
    }

    @Test fun aBlurComesFromTheSharpCoverOfTheSamePicture() {
        val blur = CoverPicture("p", blurred = true)
        assertTrue(blurFromKept(CoverPicture("p", blurred = false), blur))
        assertFalse(blurFromKept(CoverPicture("q", blurred = false), blur)) // another picture
        assertFalse(blurFromKept(blur, blur)) // kept is a blur already
        assertFalse(blurFromKept(CoverPicture("p", blurred = false, whole = true), blur)) // kept has a shape of its own
        assertFalse(blurFromKept(CoverPicture("p", blurred = false), CoverPicture("p", blurred = true, whole = true)))
        assertFalse(blurFromKept(CoverPicture("p", blurred = false), CoverPicture("p", blurred = false))) // sharp wanted
        assertFalse(blurFromKept(CoverPicture("p", blurred = false), CoverPicture(null, blurred = true))) // the wallpaper's blur
        assertFalse(blurFromKept(CoverPicture(null, blurred = false), CoverPicture(null, blurred = true)))
        assertFalse(blurFromKept(null, blur))
    }
}
