package dev.plume.wallpaper

import org.junit.Assert.assertArrayEquals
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

    @Test fun theFirstLineIsKeptWhenThereIsOne() {
        val top = IntArray(w / 20) { 80 + r.nextInt(25) }
        val city = picture { x, y -> if (y < top[x / 20]) sky(y) else if (r.nextInt(5) == 0) Triple(200, 180, 90) else Triple(30, 30, 36) }
        assertNotNull(skyline(city, w, h))
        assertArrayEquals(skyline(city, w, h)!!, landLine(city, w, h)!!, 0f)
    }

    private val night = Triple(15, 25, 60)
    private val middle = w / 4 until w * 3 / 4

    private fun top(x: Int) = 75 + 15 * sin(x * 2 * PI / 160)

    /** Rock and snow: patches of two pixels, light and dark. */
    private fun snow() = List(w / 2 * (h / 2)) { r.nextInt(110) }.let { patch ->
        { x: Int, y: Int -> patch[y / 2 * (w / 2) + x / 2].let { Triple(110 + it, 120 + it, 140 + it) } }
    }

    @Test fun lightLandUnderADarkSkyIsFoundInTheMiddle() {
        val snow = snow()
        val pic = picture { x, y -> if (y < top(x)) night else snow(x, y) }
        assertNull("not land darker than its sky", skyline(pic, w, h))
        val line = landLine(pic, w, h)
        assertNotNull(line)
        val off = middle.map { abs(line!![it] * h - top(it)) }
        assertTrue("mean distance ${off.average()}, worst ${off.maxOrNull()}", off.average() < 1.0 && off.maxOrNull()!! < 4)
        assertTrue("not known outside the middle", line!!.indices.all { it in middle || line[it].isNaN() })
    }

    @Test fun whatOnlyLooksLikeLandGivesNone() {
        val snow = snow()
        assertNull("a cloud: a sharp top, smooth inside", landLine(picture { x, y -> if (y < top(x)) Triple(60, 110, 180) else Triple(225, 228, 235) }, w, h))
        assertNull("a cloud with folds", landLine(picture { x, y ->
            val fold = (12 * sin(x / 5.0) * sin(y / 4.0)).toInt()
            if (y < top(x)) Triple(60, 110, 180) else Triple(215 + fold, 218 + fold, 225 + fold)
        }, w, h))
        assertNull("a wire over a cloud", middleSkyline(picture { x, y ->
            val down = y - 70 - x / 12
            if (down in 0..1) Triple(20, 20, 20) else (if (down < 0) 0 else if (down % 6 < 3) 10 else -14).let { Triple(150 + it, 120 + it, 150 + it) }
        }, w, h))
        assertNull("a jump from a far ridge to a near one", landLine(picture { x, y -> if (y < (if (x < w / 2) 55 else 95)) night else snow(x, y) }, w, h))
        assertNull("no calm sky over it", landLine(picture { x, y -> if (y < 90) snow(x, y) else Triple(20, 20, 30) }, w, h))
        assertNull("a weak edge", middleSkyline(picture { x, y -> if (y < top(x)) Triple(100, 110, 130) else if ((y - top(x)).toInt() % 6 < 3) Triple(78, 88, 108) else Triple(98, 108, 128) }, w, h))
    }

    @Test fun aFlatHorizonIsFlat() =
        follows(skyline(picture { _, y -> if (y < 110) sky(y) else Triple(30, 60, 90) }, w, h), .6) { 110.0 }

    @Test fun whatHasNoClearLineGivesNone() {
        assertNull("noise", landLine(IntArray(w * h) { (0xFF shl 24) or r.nextInt(0x1000000) }, w, h))
        assertNull("a gradient", landLine(picture { _, y -> Triple(y, y, 255 - y) }, w, h))
        assertNull("a plain colour", landLine(IntArray(w * h) { 0xFF336699.toInt() }, w, h))
        assertNull("soft clouds", landLine(picture { x, y ->
            val puff = listOf(60 to 50, 150 to 80, 250 to 60, 200 to 130).sumOf { (cx, cy) ->
                110 * exp(-((x - cx) * (x - cx) / 1800.0 + (y - cy) * (y - cy) / 500.0))
            }.toInt()
            Triple(100 + puff, 140 + puff, 200 + puff / 2)
        }, w, h))
        assertNull("a busy picture", landLine(picture { x, y -> if ((x / 9 + y / 7) % 2 == 0) Triple(200, 180, 90) else Triple(50, 70, 40) }, w, h))
        assertNull("a ridge over half the width", landLine(picture { x, y -> if (x > 160 || y < ridge(x)) sky(y) else Triple(40, 45, 50) }, w, h))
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

    @Test fun aBoxThatLeavesTheMiddleStaysInFront() {
        val line = FloatArray(100) { if (it in 25 until 75) .4f else Float.NaN }
        assertEquals(.5f, landShare(line, .3f, .2f, .7f, .6f), .001f)
        assertTrue(landShare(line, .1f, .2f, .7f, .6f).isNaN())
        assertEquals("beside the middle", LandPlace(), landPlace(line, .0f, .1f, .4f, .5f, .2f, .6f, 1.2f, .1f))
        val fits = landPlace(line, .3f, .1f, .7f, .5f, .5f, .6f, 1.6f, 0f)
        assertTrue("a size that would leave the middle is not taken $fits", fits.scale in .87f..0.91f)
        val low = FloatArray(100) { if (it in 25 until 75) .8f else Float.NaN }
        assertEquals("the land is far below: it does not grow", LandPlace(), landPlace(low, .3f, .1f, .7f, .5f, .5f, .6f, 1.6f, 0f))
        assertEquals("nor shrink to get into the middle", LandPlace(), landPlace(low, .2f, .1f, .8f, .5f, .5f, .6f, 1f, 0f))
        assertEquals("wider than the middle", LandPlace(), landPlace(line, .2f, .1f, .8f, .5f, .5f, .6f, 1f, 0f))
    }

    @Test fun aStackTakesTheBiggestSizeThatReadsBehindTheLand() {
        /** A box from .1 down, .4 high, in the middle of the screen. */
        fun place(line: FloatArray, least: Float = .6f, most: Float = 1.2f, rise: Float = .1f) = landPlace(line, .3f, .1f, .7f, .5f, .5f, least, most, rise)
        fun flat(at: Float) = FloatArray(100) { at }
        assertEquals("the land is far below", LandPlace(), place(flat(.8f)))
        val fits = place(flat(.4f))
        assertTrue("$fits", fits.up == 0f && fits.scale in 0.87f..0.901f) // (.1 + .4s - .4) / .4s = 1/6 at s = .9
        assertEquals("higher land, smaller", .65f, place(flat(.32f)).scale, .02f)
        val risen = place(flat(.27f))
        assertTrue("higher still: it moves up, and is as big as it can be there $risen", risen.up == .05f && risen.scale in 0.63f..0.661f)
        assertEquals("only smaller sizes are allowed", LandPlace(.8f), place(flat(.45f), most = .8f)) // clear at .8, not as laid out
        assertEquals("no size fits: in front", LandPlace(front = true), place(flat(.1f)))
        // One peak over a quarter of the width hides a digit, however little of the whole that is.
        fun peak(at: Float) = FloatArray(100) { if (it in 32..38) at else .9f }
        assertEquals("a cut digit does not read", LandPlace(front = true), place(peak(.2f), 1.1f, 1.1f, 0f))
        assertEquals(LandPlace(1.1f), place(peak(.4f), 1.1f, 1.1f, 0f))
        // It grows from the side it stands on.
        assertEquals(place(flat(.4f)), landPlace(flat(.4f), .1f, .1f, .5f, .5f, .1f, .6f, 1.2f, .1f))
    }
}
