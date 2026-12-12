package dev.plume.home

import dev.plume.ui.Backdrop
import dev.plume.ui.FROSTED
import dev.plume.ui.GlassLook
import dev.plume.ui.lookOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BakedKeyTest {
    private val look = lookOf(null, true, GlassLook(FROSTED, true, Backdrop.PICTURE))
    private val rev = 4
    private val radius = 8

    @Test fun aSheenColourChangeBakesAgain() {
        assertNotEquals("the top sheen", sheenKey(look, rev, radius), sheenKey(look.copy(sheenTop = 0x60FFFFFF), rev, radius))
        assertNotEquals("the bottom sheen", sheenKey(look, rev, radius), sheenKey(look.copy(sheenBottom = 0x20FFFFFF), rev, radius))
    }

    @Test fun aRimColourChangeBakesAgain() {
        val key = rimBakeKey(look, rev, radius, lit = false, solid = false, frosted = false)
        assertNotEquals("the top rim", key, rimBakeKey(look.copy(rimTop = 0x40FFFFFF), rev, radius, false, false, false))
        assertNotEquals("the lit top rim", key, rimBakeKey(look.copy(rimTopLit = 0x60FFFFFF), rev, radius, false, false, false))
        assertNotEquals("the side rim", key, rimBakeKey(look.copy(rimSide = 0x20FFFFFF), rev, radius, false, false, false))
        assertNotEquals("the lit side rim", key, rimBakeKey(look.copy(rimSideLit = 0x40FFFFFF), rev, radius, false, false, false))
    }

    @Test fun aRadiusChangeBakesAgain() {
        assertNotEquals(sheenKey(look, rev, 8), sheenKey(look, rev, 12))
        assertNotEquals(cardBakeKey(look, rev, 8, lit = false), cardBakeKey(look, rev, 12, lit = false))
    }

    @Test fun anIdenticalLookKeepsItsKey() {
        val other = lookOf(null, true, GlassLook(FROSTED, true, Backdrop.PICTURE))
        assertEquals(sheenKey(look, rev, radius), sheenKey(other, rev, radius))
        assertEquals(cardBakeKey(look, rev, radius, lit = true), cardBakeKey(other, rev, radius, lit = true))
        assertEquals(rimBakeKey(look, rev, radius, true, false, false), rimBakeKey(other, rev, radius, true, false, false))
    }

    @Test fun theCacheEvictsOldestFirstAndNeverExceedsAMegabyte() {
        assertEquals(1024 * 1024, BAKED_BUDGET)
        val cache = BakedCache<ByteArray>(BAKED_BUDGET) { it.size }
        val chunk = 200 * 1024
        repeat(10) {
            cache["k$it"] = ByteArray(chunk)
            assertTrue("${cache.size} entries: ${cache.values.sumOf { c -> c.size }} bytes", cache.values.sumOf { c -> c.size } <= BAKED_BUDGET)
        }
        assertEquals("five chunks fit", 5, cache.size)
        assertTrue("the newest stay", "k9" in cache && "k8" in cache)
        assertTrue("the oldest went first", "k0" !in cache && "k4" !in cache)
    }
}