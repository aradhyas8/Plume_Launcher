package dev.plume.home

import android.animation.TimeInterpolator
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MotionTest {
    private class One(from: Float, end: Float) : Run(floatArrayOf(.5f)) {
        var shown = from
        init {
            now[0] = from
            to[0] = end
        }
        override fun show(values: FloatArray) { shown = values[0] }
    }

    private val linear = TimeInterpolator { it }

    /** Runs to the end; gives the seconds it took. */
    private fun One.play(dt: Float): Float {
        var t = dt
        while (step(dt)) {
            t += dt
            assertTrue("never there", t < 10)
        }
        return t
    }

    @Test
    fun aMoveThatMayEndIsThereAtOnce() {
        fun time(until: (One.() -> Boolean)?) = One(0f, 670f).let { run ->
            until?.let { run.until = { run.it() } }
            run.start(null, 0f, 16f, 0f)
            run.play(1 / 60f).also {
                assertEquals(670f, run.shown, 0f)
                assertFalse(run.moving)
            }
        }
        assertEquals(time(null), time { false }, 0f)
        assertTrue(time { shown > 600f } < time(null) / 2) // the last bit of a spring takes the longest
    }

    @Test
    fun aSpringArrivesAndNeverSwingsPastItsEnd() {
        val run = One(0f, 600f)
        run.start(null, 0f, 12f, 0f)
        var before = 0f
        while (run.step(1 / 60f)) {
            assertTrue(run.shown in before..600f)
            before = run.shown
        }
        assertEquals(600f, run.shown, 0f)
        assertEquals(0f, run.speed[0], 0f)
        assertFalse(run.moving)
    }

    @Test
    fun aSpringTakesAsLongAtAnyFrameRate() {
        fun at(frames: Int, dt: Float): Float {
            val now = floatArrayOf(0f)
            val speed = floatArrayOf(0f)
            repeat(frames) { springStep(now, speed, floatArrayOf(100f), 0, 10f, dt) }
            return now[0]
        }
        assertEquals(at(1, .2f), at(12, .2f / 12), .01f)
        assertEquals(at(1, .2f), at(48, .2f / 48), .01f)
        // about 6 / rate seconds
        assertEquals(98.3f, at(1, .6f), .1f)
    }

    @Test
    fun aSpringSentElsewhereKeepsItsPlaceAndSpeed() {
        val run = One(0f, 100f)
        run.start(null, 0f, 10f, 0f)
        repeat(6) { run.step(1 / 60f) }
        val place = run.shown
        val speed = run.speed[0]
        assertTrue(speed > 0)
        run.to[0] = -50f // back the other way: it slows down first
        run.start(null, 0f, 10f, 0f)
        assertEquals(place, run.now[0], 0f)
        assertEquals(speed, run.speed[0], 0f)
        run.step(.001f)
        assertEquals(place + speed * .001f, run.shown, .02f)
        run.play(1 / 60f)
        assertEquals(-50f, run.shown, 0f)
    }

    @Test
    fun aFastSpringWithANearerEndStopsThere() {
        val now = floatArrayOf(0f)
        val speed = floatArrayOf(5000f)
        repeat(200) {
            springStep(now, speed, floatArrayOf(10f), 0, 10f, 1 / 60f)
            assertTrue(now[0] <= 10f)
        }
        assertEquals(10f, now[0], .01f)
    }

    @Test
    fun aCurveWaitsThenTakesItsTime() {
        val run = One(0f, 100f)
        run.start(linear, .2f, 0f, .1f)
        assertTrue(run.step(.05f))
        assertEquals(0f, run.shown, 0f)
        assertTrue(run.step(.15f)) // .05 of it is still waiting
        assertEquals(50f, run.shown, .01f)
        assertEquals(500f, run.speed[0], 1f)
        assertFalse(run.step(.1f))
        assertEquals(100f, run.shown, 0f)
    }

    @Test
    fun aNewCurveStartsWhereTheOldOneWas() {
        val run = One(0f, 100f)
        run.start(linear, .2f, 0f, 0f)
        run.step(.1f)
        run.to[0] = 0f
        run.start(linear, .2f, 0f, 0f)
        run.step(.1f)
        assertEquals(25f, run.shown, .01f)
        assertEquals(.1f, run.play(.05f), .001f)
    }

    @Test
    fun noTimeIsThereOnTheFirstFrame() {
        val run = One(0f, 100f)
        run.start(linear, 0f, 0f, 0f)
        assertFalse(run.step(0f))
        assertEquals(100f, run.shown, 0f)
    }

    @Test
    fun aValueSomeoneElseMovesNeverHoldsTheOthersUp() {
        val run = One(Float.NaN, Float.NaN)
        assertTrue(run.there())
        run.start(null, 0f, 10f, 0f)
        assertFalse(run.step(.1f))
    }

    @Test
    fun blendMixesEveryValue() {
        val out = FloatArray(2)
        blend(floatArrayOf(0f, 1f), floatArrayOf(10f, 0f), .25f, out)
        assertArrayEquals(floatArrayOf(2.5f, .75f), out, .0001f)
        assertEquals(Place(), Place(clip = null))
        assertEquals(Place(scale = Float.NaN), Place(scale = Float.NaN)) // or an item would be placed on every change
    }
}
