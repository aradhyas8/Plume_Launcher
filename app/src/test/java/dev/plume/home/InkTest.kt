package dev.plume.home

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

class InkTest {
    private val dark = 0xFF111214.toInt()
    private val white = -1 // Color.WHITE

    @Test
    fun brightPhotoGetsDarkText() = assertEquals(dark, inkFor(listOf(FloatArray(10) { 0.8f })))

    @Test
    fun darkPhotoGetsWhiteText() = assertEquals(white, inkFor(listOf(FloatArray(10) { 0.05f })))

    @Test
    fun aBusyPatternGetsWhiteNotTheAverage() = // dark threads and pale straw: the average is mid-tone, dark text would sink
        assertEquals(white, inkFor(listOf(FloatArray(10) { if (it % 2 == 0) 0.03f else 0.6f })))

    @Test
    fun aVideoIsJudgedByItsWorstFrame() { // bright scenes want dark text, one night scene makes it white
        assertEquals(dark, inkFor(listOf(FloatArray(10) { 0.8f }, FloatArray(10) { 0.7f })))
        assertEquals(white, inkFor(listOf(FloatArray(10) { 0.8f }, FloatArray(10) { 0.02f })))
    }

    @Test
    fun aPlaceIsMeasuredAloneAndTheSamplesStayInPlace() { // 6 x 4, dark but for a bright block at columns 2-4, rows 1-2
        val block = { x: Int, y: Int -> x in 2..4 && y in 1..2 }
        val frame = FloatArray(24) { if (block(it % 6, it / 6)) 0.8f else 0.02f }
        val before = frame.copyOf()
        val samples = Luminance(6, 4, listOf(frame))
        repeat(2) {
            assertEquals(dark, samples.ink(2, 1, 4, 2))
            assertEquals(white, samples.ink(0, 0, 5, 3))
            assertEquals(white, samples.ink(5, 3, 5, 3))
        }
        assertArrayEquals(before, frame, 0f)
    }

    @Test
    fun placesThatOverlapOrShareCornersEachGetTheirOwnAnswer() { // 6 x 4, bright on the left three columns, dark on the right three
        val frame = FloatArray(24) { if (it % 6 < 3) 0.8f else 0.02f }
        val samples = Luminance(6, 4, listOf(frame))
        val places = listOf(listOf(0, 0, 2, 3), listOf(3, 0, 5, 3), listOf(2, 0, 3, 3), listOf(0, 0, 5, 3), listOf(2, 3, 3, 3), listOf(0, 0, 0, 0))
        val asked = places.map { (l, t, r, b) -> samples.ink(l, t, r, b) }
        assertEquals(listOf(dark, white, white, white, white, dark), asked)
        assertEquals(asked, places.reversed().map { (l, t, r, b) -> samples.ink(l, t, r, b) }.reversed())
    }

    @Test
    fun aRepeatedQuestionDoesNotReadTheSamplesAgain() {
        val frame = FloatArray(24) { 0.8f }
        val samples = Luminance(6, 4, listOf(frame))
        assertEquals(dark, samples.ink(1, 1, 3, 2))
        frame.fill(0.02f) // read again, this place would now be white
        assertEquals(dark, samples.ink(1, 1, 3, 2))
        assertEquals(white, samples.ink(0, 0, 1, 1)) // a place not asked before reads the samples
    }
}
