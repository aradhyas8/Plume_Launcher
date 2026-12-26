package dev.plume.wallpaper

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Random
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sin

class SkylineTest {
    private val w = 320
    private val h = 180
    private val r = Random(3)

    /** A picture of greys and colours by place; [noise] levels of grain on it, as a photo has. */
    private fun picture(noise: Int = 3, at: (Int, Int) -> Triple<Int, Int, Int>) = IntArray(w * h) { i ->
        val (red, green, blue) = at(i % w, i / w)
        val n = r.nextInt(noise * 2 + 1) - noise
        fun c(v: Int) = (v + n).coerceIn(0, 255)
        (0xFF shl 24) or (c(red) shl 16) or (c(green) shl 8) or c(blue)
    }

    private fun sky(y: Int) = Triple(90 + y / 2, 130 + y / 2, 200)
    private fun ridge(x: Int) = 100 + 25 * sin(x * 2 * PI / 160) + 8 * sin(x * 2 * PI / 37)

    private fun follows(line: FloatArray?, near: Double, want: (Int) -> Double) {
        assertNotNull("there is a line", line)
        val off = (0 until w).map { abs(line!![it] * h - want(it)) }
        assertTrue("mean distance ${off.average()}", off.average() < near)
        assertTrue("worst ${off.maxOrNull()}", off.maxOrNull()!! < 6)
    }

    @Test fun aRidgeIsFollowed() =
        follows(skyline(picture { x, y -> if (y < ridge(x)) sky(y) else Triple(40, 45, 50) }, w, h), 1.0, ::ridge)

    @Test fun theRidgeWinsOverAStrongerShoreUnderIt() {
        val pic = picture { x, y -> if (y < ridge(x) - 30) sky(y) else if (y < 150) Triple(70, 80, 90) else Triple(250, 250, 250) }
        follows(skyline(pic, w, h), 1.0) { ridge(it) - 30 }
    }

    @Test fun aMoonDoesNotPullTheLineUp() {
        val pic = picture { x, y -> when {
            y >= ridge(x) -> Triple(20, 25, 35)
            (x - 250) * (x - 250) + (y - 30) * (y - 30) < 81 -> Triple(240, 240, 230)
            else -> Triple(70, 90, 140)
        } }
        follows(skyline(pic, w, h), 1.0, ::ridge)
    }

    @Test fun aSkylineOfHousesHasSteps() {
        val top = IntArray(w / 20) { 90 + r.nextInt(40) }
        val line = skyline(picture { x, y -> if (y < top[x / 20]) sky(y) else Triple(30, 30, 36) }, w, h)
        assertNotNull(line)
        val middles = (10 until w step 20).map { abs(line!![it] * h - top[it / 20]) }
        assertTrue("roofs: $middles", middles.all { it < 1.5f })
    }

    @Test fun aFlatHorizonIsFlat() =
        follows(skyline(picture { _, y -> if (y < 110) sky(y) else Triple(30, 60, 90) }, w, h), .6) { 110.0 }

    @Test fun whatHasNoClearLineGivesNone() {
        assertNull("noise", skyline(IntArray(w * h) { (0xFF shl 24) or r.nextInt(0x1000000) }, w, h))
        assertNull("a gradient", skyline(picture { _, y -> Triple(y, y, 255 - y) }, w, h))
        assertNull("a plain colour", skyline(IntArray(w * h) { 0xFF336699.toInt() }, w, h))
        assertNull("soft clouds", skyline(picture { x, y ->
            val puff = listOf(60 to 50, 150 to 80, 250 to 60, 200 to 130).sumOf { (cx, cy) ->
                110 * exp(-((x - cx) * (x - cx) / 1800.0 + (y - cy) * (y - cy) / 500.0))
            }.toInt()
            Triple(100 + puff, 140 + puff, 200 + puff / 2)
        }, w, h))
        assertNull("a busy picture", skyline(picture { x, y -> if ((x / 9 + y / 7) % 2 == 0) Triple(200, 180, 90) else Triple(50, 70, 40) }, w, h))
        assertNull("a ridge over half the width", skyline(picture { x, y -> if (x > 160 || y < ridge(x)) sky(y) else Triple(40, 45, 50) }, w, h))
    }

    @Test fun theLandsShareOfABox() {
        val line = FloatArray(100) { .5f }
        assertEquals(0f, landShare(line, .2f, .1f, .8f, .5f), .001f)
        assertEquals(.5f, landShare(line, .2f, .4f, .8f, .6f), .001f)
        assertEquals(1f, landShare(line, .2f, .6f, .8f, .9f), .001f)
        val step = FloatArray(100) { if (it < 50) 0f else 1f }
        assertEquals("only what is under it", 1f, landShare(step, 0f, .2f, .4f, .4f), .001f)
        assertEquals("a box of no size", 0f, landShare(line, .2f, .4f, .2f, .6f), .001f)
    }
}
