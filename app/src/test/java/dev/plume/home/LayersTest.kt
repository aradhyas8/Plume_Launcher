package dev.plume.home

import dev.plume.theme.Change
import dev.plume.theme.Layer
import dev.plume.theme.Layers
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Where layered items stand, and how they get there. */
class LayersTest {
    private fun table(shown: IntRange, vararg passing: Int, loop: Boolean) =
        Layers((shown.toList() + passing.toList()).associateWith { Layer(Change(visible = if (it in passing) false else null)) }, loop)

    private fun places(selected: Int, count: Int, layers: Layers) = (0 until count).map { layerPlace(it, selected, count, layers) }

    @Test fun inALineOnlyTheTablesPlacesAreTaken() {
        val t = table(-1..2, loop = false)
        assertEquals(emptyList<Int?>(), places(0, 0, t))
        assertEquals(listOf(0), places(0, 1, t))
        assertEquals(listOf(0, 1), places(0, 2, t))
        assertEquals(listOf(-1, 0, 1), places(1, 3, t))
        assertEquals(listOf(null, null, -1, 0, 1, 2, null), places(3, 25, t).take(7))
        assertEquals(0, layerPlace(0, 0, 1, Layers(emptyMap()))) // the selected one needs no entry
    }

    @Test fun inALoopTheLastStandsBeforeTheFirst() {
        val t = table(-2..2, loop = true)
        val at = places(0, 25, t)
        assertEquals(listOf(0, 1, 2, null), at.take(4))
        assertEquals(listOf(null, -2, -1), at.takeLast(3))
        assertEquals(listOf(0), places(0, 1, t))
        assertEquals(listOf(0, 1), places(0, 2, t)) // ahead first, never twice
        assertEquals(listOf(0, 1, 2), places(0, 3, t))
    }

    @Test fun aPassingPlaceIsNotForResting() {
        val t = table(0..2, -1, 3, loop = true)
        assertEquals(listOf(0, 1), places(0, 2, t))
        assertEquals(listOf(0, 1, 2), places(0, 3, t))
        assertEquals(listOf(0, 1, 2, 3), places(0, 4, t)) // no other place is left: it rests unseen
        val back = table(-1..0, 1, loop = true)
        assertEquals(listOf(0, -1), places(0, 2, back))
    }

    @Test fun theSelectionTurnsTheWayOfTheKey() {
        assertEquals(1, layerStep(24, 0, 25, loop = true, dir = 1))
        assertEquals(-1, layerStep(0, 24, 25, loop = true, dir = -1))
        assertEquals(1, layerStep(0, 1, 2, loop = true, dir = 1))
        assertEquals(-1, layerStep(0, 1, 2, loop = true, dir = -1))
        assertEquals(-1, layerStep(0, 24, 25, loop = true, dir = 0)) // no key: the shorter way
        assertEquals(24, layerStep(0, 24, 25, loop = false, dir = 1))
    }

    @Test fun anItemThatWrapsLeavesByTheEdgeFirst() {
        // Three in a loop, one passing place before the selected one: the selected one goes out there, then stands last.
        assertEquals(Turn(out = -1, from = 3, to = 2), layerTurn(was = 0, out = null, now = 2, step = 1, first = -1, last = 3))
        assertEquals(Turn(out = -1, from = 2, to = 2), layerTurn(0, null, 2, 1, -1, 2))
        // Two in a loop: the place before the selected one is in sight, so it goes on to the last one there is.
        assertEquals(Turn(out = -2, from = 2, to = 1), layerTurn(0, null, 1, 1, -2, 2))
        // It is still seen on the way out: the next press lets it go on out, the opposite one turns it back from where it is,
        // and so does the one that makes it the selected one.
        assertEquals(Turn(out = -1, from = 2, to = 1), layerTurn(2, -1, 1, 1, -1, 2))
        assertEquals(Turn(to = 0), layerTurn(2, -1, 0, -1, -1, 2))
        assertEquals(Turn(to = 0), layerTurn(2, -1, 0, 1, -1, 2))
        // The one that is selected does not leave first.
        assertEquals(Turn(from = -1, to = 0), layerTurn(1, null, 0, -1, -1, 1))
    }

    @Test fun itemsComeInAndGoOutAtTheEdgeOfTheTable() {
        assertEquals(Turn(from = 3, to = 2), layerTurn(null, null, 2, 1, -2, 3))
        assertEquals(Turn(out = -2), layerTurn(-2, null, null, 1, -2, 3))
        assertEquals(Turn(out = -2), layerTurn(null, -2, null, 1, -2, 3)) // goes on
        assertEquals(Turn(to = -2), layerTurn(null, -2, -2, -1, -2, 3)) // comes back
        assertEquals(Turn(), layerTurn(null, null, null, 1, -2, 3))
        assertEquals(Turn(out = 3), layerTurn(2, null, null, -9, -2, 3)) // a jump
    }

    /** Presses without a pause and with one, in every size of list: each item ends at its place, and none crosses the screen. */
    @Test fun rapidStepsLeaveNothingBehind() {
        val tables = listOf(table(-2..2, loop = true), table(-2..2, loop = false), table(0..3, -1, 4, loop = true), table(-1..1, loop = true),
            table(-2..0, loop = true), Layers(emptyMap(), true), Layers(emptyMap(), false))
        val random = java.util.Random(7)
        for (t in tables) for (count in listOf(1, 2, 3, 4, 5, 25)) {
            val first = minOf(0, t.places.keys.minOrNull() ?: 0)
            val last = maxOf(0, t.places.keys.maxOrNull() ?: 0)
            var selected = 0
            val rest = places(0, count, t).toTypedArray()
            val out = arrayOfNulls<Int>(count)
            val seen = rest.copyOf() // where it stands or goes to
            repeat(400) {
                val dir = if (random.nextInt(4) == 0) -1 else 1
                val to = nextItem(selected, dir, count, t.loop) { true }
                if (to >= 0) {
                    val step = layerStep(selected, to, count, t.loop, dir)
                    assertEquals(dir, step)
                    selected = to
                    for (k in 0 until count) {
                        val turn = layerTurn(rest[k], out[k], layerPlace(k, selected, count, t), step, first, last)
                        // It moves from where it is one step at most, or leaves by the edge on the way of the step. Further only
                        // out by the last place there is, or back from there when it is the selected one.
                        val goes = turn.out ?: turn.to
                        if ((goes != null && turn.from == null || turn.out != null) && turn.out !in listOf(first, last) && !(out[k] != null && turn == Turn(to = 0))) seen[k]?.let { assertTrue("$count $it > $goes", kotlin.math.abs(it - goes!!) <= 1) }
                        rest[k] = turn.to
                        out[k] = turn.out
                        seen[k] = goes
                    }
                    assertEquals(0, seen[selected]) // focus is only ever at place 0
                    assertNull(out[selected])
                }
                if (random.nextInt(3) == 0) for (k in 0 until count) if (out[k] != null) { out[k] = null; seen[k] = rest[k] } // everything stands
                assertEquals(places(selected, count, t), rest.toList())
            }
        }
    }

    @Test fun theNearerIsDrawnOverTheFarther() {
        val table = mapOf(-1 to Layer(Change()), 1 to Layer(Change()), 2 to Layer(Change(), z = 5))
        assertArrayEquals(intArrayOf(4, 0, 2, 1, 3), layerOrder(listOf(-1, 0, 1, 2, null), table)) // the hidden one first, z wins
        assertEquals(0, layerOrder(emptyList(), table).size)
    }

    @Test fun theNextItemSkipsHiddenOnes() {
        assertEquals(2, nextItem(0, 1, 3, false) { it != 1 })
        assertEquals(-1, nextItem(2, 1, 3, false) { true })
        assertEquals(0, nextItem(2, 1, 3, true) { true })
        assertEquals(-1, nextItem(0, 1, 1, true) { true })
        assertEquals(-1, nextItem(0, 1, 3, true) { false })
        assertEquals(-1, nextItem(-1, 1, 3, true) { true })
        assertEquals(-1, nextItem(0, 1, 0, true) { true })
    }

    @Test fun theWindowOfShowsMovesSeldom() {
        assertEquals(IntRange.EMPTY, showWindow(0, 0, IntRange.EMPTY))
        assertEquals(0..2, showWindow(1, 3, IntRange.EMPTY))
        assertEquals(0..11, showWindow(0, 25, IntRange.EMPTY))
        assertEquals(0..11, showWindow(10, 25, 0..11))
        assertEquals(5..16, showWindow(11, 25, 0..11))
        assertEquals(13..24, showWindow(24, 25, 5..16))
        assertEquals(13..24, showWindow(24, 25, 13..24))
        assertEquals(0..11, showWindow(4, 12, 5..16)) // the list got shorter
    }
}
