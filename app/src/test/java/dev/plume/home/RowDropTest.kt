package dev.plume.home

import org.junit.Assert.assertEquals
import org.junit.Test

class RowDropTest {
    private val span = 176f
    private val lift = 24f

    @Test fun aRowInPlaceNeverMoves() {
        for (show in listOf("always", "down", "never")) for (drops in listOf(false, true)) {
            assertEquals(0f, ShowRows.drop(show, has = true, drops = drops, out = true, span = span, lift = lift), 0f)
            assertEquals(0f, ShowRows.drop(show, has = false, drops = drops, out = false, span = span, lift = lift), 0f)
        }
        assertEquals(0f, ShowRows.drop("always", has = true, drops = true, out = false, span = span, lift = lift), 0f)
        assertEquals(0f, ShowRows.drop("never", has = true, drops = false, out = false, span = span, lift = lift), 0f)
    }

    @Test fun theDownRowMovesOnlyWhileItIsHidden() {
        assertEquals(0f, ShowRows.drop("down", has = true, drops = false, out = true, span = span, lift = lift), 0f)
        assertEquals(lift, ShowRows.drop("down", has = true, drops = false, out = false, span = span, lift = lift), 0f)
        assertEquals(span, ShowRows.drop("down", has = true, drops = true, out = false, span = span, lift = lift), 0f)
        assertEquals(0f, ShowRows.drop("down", has = true, drops = true, out = true, span = span, lift = lift), 0f)
    }

    @Test fun everyShowDropOutCombinationUsesTheRowsOwnOffset() {
        for (show in listOf("always", "down", "never"))
            for (has in listOf(false, true))
                for (drops in listOf(false, true))
                    for (out in listOf(false, true)) {
                        val hidden = show == "down" && has && !out
                        val expected = when {
                            !hidden -> 0f
                            drops -> span
                            else -> lift
                        }
                        assertEquals("$show/has=$has/drops=$drops/out=$out", expected,
                            ShowRows.drop(show, has, drops, out, span, lift), 0f)
                    }
    }
}
