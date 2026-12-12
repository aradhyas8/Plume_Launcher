package dev.plume.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LookTest {
    private val frosted = GlassLook(GlassStyle.FROSTED, false, Backdrop.PICTURE)

    private val classic = java.io.File("src/main/assets/themes/classic/theme.json").readText()

    @Test fun packStylesReachLook() {
        val theme = dev.plume.theme.ThemeFile.parse(classic.replace("#F3F5F7", "#123456")
            .replace("#F5F5F5", "#ABCDEF").replace("#F0E2E5E9", "#DD112233")
            .replace("\"clockFace\": \"light\"", "\"clockFace\": \"serif\"")
            .replace("\"dateSize\": 15", "\"dateSize\": 19")
            .replace("\"gridGap\": 16", "\"gridGap\": 12")
            .replace("\"cardRadius\": 8", "\"cardRadius\": 10")
            .replace("\"duration\": 160", "\"duration\": 140"), "classic").theme
        val light = lookOf(theme, false)
        assertEquals(0xFF123456.toInt(), light.ground)
        assertEquals(0xDD112233.toInt(), light.cardRest[0])
        assertEquals(0xFFABCDEF.toInt(), lookOf(theme, true).fg)
        assertEquals("serif", light.type.clockFace)
        assertEquals(19, light.type.dateSize)
        assertEquals(12, light.space.gridGap)
        assertEquals(10, light.shape.cardRadius)
        assertEquals(140L, light.focus.duration)
    }

    @Test fun lightGlassStillProvidesTheTileColours() {
        val theme = dev.plume.theme.ThemeFile.parse(classic, "classic").theme
        val look = lookOf(theme, false, frosted)
        assertEquals(0x38F3F3F3, look.cardRest[0])
        assertEquals(0x6BF3F3F3, look.cardLit[0])
    }

    @Test fun twoStylesDiffer() {
        val light = lookOf(null, false, frosted)
        val dark = lookOf(null, true, frosted)
        assertNotEquals(light, dark)
        assertNotEquals("the light tile colour differs", light.cardRest[0], dark.cardRest[0])
        assertNotEquals("frost over a picture tints the tiles", lookOf(null, false).cardRest[0], light.cardRest[0])
    }

    @Test fun theSameStyleIsEqual() {
        val a = lookOf(null, true, frosted)
        val b = lookOf(null, true, frosted)
        assertEquals(a, b)
        assertEquals(a.hashCode(), b.hashCode())
        assertTrue("the colours compare by value, not by array", a.cardRest.contentEquals(b.cardRest))
    }

    @Test fun theDefaultLookIsComplete() {
        val look = lookOf(null, false)
        assertEquals("light ground", 0xFFF3F5F7.toInt(), look.ground)
        assertEquals("light ink", 0xFF111214.toInt(), look.fg)
        assertTrue("glass is off", look.glass.active == null)
        assertEquals("two card stops at rest", 2, look.cardRest.size)
        assertEquals("two selected stops", 2, look.cardLit.size)
        assertTrue("the palette is opaque", look.fg ushr 24 == 0xFF && look.ground ushr 24 == 0xFF)
        assertTrue("focus lifts", look.focus.lift > 1f)
        assertTrue("gaps stay positive", look.space.gridGap > 0 && look.space.rowGap > 0)
    }

    @Test fun tileRadiiFitTheLook() {
        for (dark in listOf(false, true)) {
            val shape = lookOf(null, dark, frosted).shape
            assertEquals("one corner for every tile", 8, shape.tileRadius)
            assertEquals("cards share the tiles' corner", 8, shape.cardRadius)
            assertTrue("a corner fits inside a tile", shape.tileRadius in 1..30 && shape.cardRadius in 1..30)
            assertTrue("the pill and the panel are rounded, not square", shape.pillRadius > shape.tileRadius && shape.panelRadius > shape.tileRadius)
        }
    }

    @Test fun theGlassCarriesTheLookMode() {
        assertEquals(true, lookOf(null, true, frosted).glass.dark)
        assertEquals(false, lookOf(null, false, frosted).glass.dark)
    }
}