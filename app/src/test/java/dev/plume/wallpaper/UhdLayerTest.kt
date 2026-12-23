package dev.plume.wallpaper

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UhdLayerTest {
    @Test fun panelsThatShowTheLayerBlackSkipIt() {
        assertTrue(showsUhdLayerBlack("Hisense", "lushan"))
        assertTrue(showsUhdLayerBlack("Hisense", "hengshan"))
        assertTrue(showsUhdLayerBlack("HISENSE", "hengshan"))
    }

    @Test fun otherTvsKeepIt() {
        assertFalse(showsUhdLayerBlack("Hisense", "ginza"))
        assertFalse(showsUhdLayerBlack("Google", "hengshan"))
        assertFalse(showsUhdLayerBlack("Google", "sabrina"))
    }
}
