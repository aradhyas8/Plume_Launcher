package dev.plume.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LookTest {
    private val frosted = GlassLook(GlassStyle.FROSTED, false, Backdrop.PICTURE)

    @Test fun twoStylesDiffer() {
        val light = lookOf(false, frosted)
        val dark = lookOf(true, frosted)
        assertNotEquals(light, dark)
        assertNotEquals("the light tile colour differs", light.cardRest[0], dark.cardRest[0])
        assertNotEquals("frost over a picture tints the tiles", lookOf(false).cardRest[0], light.cardRest[0])
    }

    @Test fun theSameStyleIsEqual() {
        val a = lookOf(true, frosted)
        val b = lookOf(true, frosted)
        assertEquals(a, b)
        assertEquals(a.hashCode(), b.hashCode())
        assertTrue("the colours compare by value, not by array", a.cardRest.contentEquals(b.cardRest))
    }

    @Test fun theDefaultLookIsComplete() {
        val look = lookOf(false)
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
            val shape = lookOf(dark, frosted).shape
            assertEquals("one corner for every tile", 8, shape.tileRadius)
            assertEquals("cards share the tiles' corner", 8, shape.cardRadius)
            assertTrue("a corner fits inside a tile", shape.tileRadius in 1..30 && shape.cardRadius in 1..30)
            assertTrue("the pill and the panel are rounded, not square", shape.pillRadius > shape.tileRadius && shape.panelRadius > shape.tileRadius)
        }
    }

    @Test fun theGlassCarriesTheLookMode() {
        assertEquals(true, lookOf(true, frosted).glass.dark)
        assertEquals(false, lookOf(false, frosted).glass.dark)
    }
}