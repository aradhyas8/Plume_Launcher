package dev.plume.home

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RowPlacementTest {
    private fun place(show: String, has: Boolean, drops: Boolean, out: Boolean) =
        ShowRows.placement(show, has, drops, out)

    @Test fun alwaysIsOnScreenWithShowsAndGoneWithout() {
        val shown = place("always", has = true, drops = false, out = false)
        assertEquals(ShowRows.Vis.SHOWN, shown.vis)
        assertFalse(shown.spacer)
        assertFalse(shown.hidden)

        val empty = place("always", has = false, drops = false, out = false)
        assertEquals(ShowRows.Vis.GONE, empty.vis)
        assertFalse(empty.spacer)
    }

    @Test fun staysPutHoldsTheSpaceWhenThereAreNoShows() {
        val place = place("down", has = false, drops = false, out = false)
        assertTrue(place.spacer)
        assertEquals(ShowRows.Vis.HELD, place.vis)
    }

    @Test fun aDroppingRowTakesNoSpaceWithNoShows() {
        val place = place("down", has = false, drops = true, out = false)
        assertFalse(place.spacer)
        assertEquals(ShowRows.Vis.GONE, place.vis)
    }

    @Test fun downIsShownAndSlidesOutUntilFocusIsOnIt() {
        val out = place("down", has = true, drops = false, out = false)
        assertEquals(ShowRows.Vis.SHOWN, out.vis)
        assertTrue(out.hidden)

        val focused = place("down", has = true, drops = false, out = true)
        assertFalse(focused.hidden)
    }

    @Test fun neverKeepsItsSpaceUnlessItDrops() {
        val kept = place("never", has = true, drops = false, out = false)
        assertEquals(ShowRows.Vis.HELD, kept.vis)
        assertFalse(kept.hidden)

        assertEquals(ShowRows.Vis.GONE, place("never", has = true, drops = true, out = false).vis)
    }

    @Test fun neverWithNoShowsAlsoHoldsOrDrops() {
        assertTrue(place("never", has = false, drops = false, out = false).spacer)
        assertEquals(ShowRows.Vis.GONE, place("never", has = false, drops = true, out = false).vis)
    }

    @Test fun onlyDownCanBeHidden() {
        assertFalse(place("always", has = true, drops = false, out = false).hidden)
        assertFalse(place("never", has = true, drops = false, out = false).hidden)
    }
}
