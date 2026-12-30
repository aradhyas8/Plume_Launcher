package dev.plume.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LookTest {
    private val frosted = GlassLook(FROSTED, false, Backdrop.PICTURE)

    @Test fun twoStylesDiffer() {
        val light = lookOf(false, frosted)
        val dark = lookOf(true, frosted)
        assertNotEquals(light, dark)
        assertNotEquals("the light tile colour differs", light.cardRestTop, dark.cardRestTop)
        assertNotEquals("frost over a picture tints the tiles", lookOf(false).cardRestTop, light.cardRestTop)
    }

    @Test fun theSameStyleIsEqual() {
        val a = lookOf(true, frosted)
        val b = lookOf(true, frosted)
        assertEquals(a, b)
        assertEquals(a.hashCode(), b.hashCode())
    }

    @Test fun aGradientStopChangeIsNotEqual() {
        val a = lookOf(false)
        assertNotEquals(a, a.copy(cardRestBottom = a.cardRestBottom + 1))
        assertNotEquals(a, a.copy(cardLitTop = a.cardLitTop + 1))
    }

    @Test fun theDefaultLookIsComplete() {
        val look = lookOf(false)
        assertEquals("light ground", 0xFFF3F5F7.toInt(), look.ground)
        assertEquals("light ink", 0xFF111214.toInt(), look.fg)
        assertEquals("light cards at rest", 0xF0E2E5E9.toInt() to 0xF0D8DCE1.toInt(), look.cardRestTop to look.cardRestBottom)
        assertEquals("light cards lit", 0xFFFFFFFF.toInt() to 0xFFFFFFFF.toInt(), look.cardLitTop to look.cardLitBottom)
        assertEquals("rim light", listOf(0x17FFFFFF, 0x0AFFFFFF, 0x38FFFFFF, 0x17FFFFFF),
            listOf(look.rimTop, look.rimSide, look.rimTopLit, look.rimSideLit))
        assertEquals("sheen", 0x40FFFFFF to 0x00FFFFFF, look.sheenTop to look.sheenBottom)
        assertEquals(0.3f, look.bannerDim, 0f)
        val dark = lookOf(true)
        assertEquals("dark ground", DARK_BG, dark.ground)
        assertEquals("dark cards at rest", 0xE60B0B0B.toInt() to 0xE6040404.toInt(), dark.cardRestTop to dark.cardRestBottom)
        assertEquals("dark cards lit", 0xF2141414.toInt() to 0xF2070707.toInt(), dark.cardLitTop to dark.cardLitBottom)
        assertTrue("glass is off", look.glass.active == null)
        assertTrue("the palette is opaque", look.fg ushr 24 == 0xFF && look.ground ushr 24 == 0xFF)
        assertTrue("focus lifts", look.focus.lift > 1f)
        assertTrue("the gap stays positive", look.space.gridGap > 0)
    }

    @Test fun tileRadiiFitTheLook() {
        for (dark in listOf(false, true)) {
            val shape = lookOf(dark, frosted).shape
            assertEquals("one corner for every tile", 8, shape.tileRadius)
            assertEquals("cards share the tiles' corner", 8, shape.cardRadius)
            assertTrue("a corner fits inside a tile", shape.tileRadius in 1..30 && shape.cardRadius in 1..30)
        }
    }

    @Test fun theGlassCarriesTheLookMode() {
        assertEquals(true, lookOf(true, frosted).glass.dark)
        assertEquals(false, lookOf(false, frosted).glass.dark)
    }

    @Test fun theWhitePlateSettingsRowHasDarkInkInBothModes() {
        for (dark in listOf(false, true)) {
            val row = whitePlateLook(lookOf(dark, frosted).glass, Style())
            assertFalse("light look in both modes", row.dark)
            assertEquals("dark title ink", 0xFF111214.toInt(), row.focusInk())
            assertTrue("dark value ink", (row.valueInk(true) and 0xFFFFFF) <= 0x202020)
            assertTrue("dark secondary ink", (row.valueInk(false) and 0xFFFFFF) <= 0x202020)
        }
    }

    @Test fun theInkLadderFollowsTheMode() {
        val dark = lookOf(true)
        assertEquals(0xFFFFFFFF.toInt(), dark.focusInk())
        assertEquals(DARK_TEXT, dark.fg)
        assertEquals(DARK_TEXT_2, dark.text2)
        assertEquals(0xFFCCCCCC.toInt(), lookOf(true, frosted).text2)
        assertEquals(dark.ink(1f), dark.fg)
    }
}
