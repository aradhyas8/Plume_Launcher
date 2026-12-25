package dev.plume.ui

import org.junit.Assert.assertEquals
import org.junit.Test

// A list 400 px high with rows of 100 px and a fade of 28 px.
class PanelScrollTest {
    private fun scroll(row: Int, at: Int, title: Int = 0) = listScroll(at, 400, row * 100 - title, row * 100, row * 100 + 100, 28)

    @Test
    fun rowInSightStays() = assertEquals(150, scroll(row = 3, at = 150))

    @Test
    fun nextRowLandsOnTheEnd() = assertEquals(100, scroll(row = 4, at = 0))

    @Test
    fun earlierRowKeepsTheFadeAboveIt() = assertEquals(172, scroll(row = 2, at = 300))

    @Test
    fun groupTitleStaysWithItsRow() = assertEquals(132, scroll(row = 2, at = 300, title = 40))

    @Test
    fun firstRowIsTheTop() = assertEquals(0, scroll(row = 0, at = 300))

    // A picture above the row (the QR code of an upload) is taller than what is left of the list: the row comes first.
    @Test
    fun tallTitleNeverHidesTheRow() = assertEquals(100, listScroll(100, 400, 0, 400, 500, 28))

    @Test
    fun rowTallerThanTheListShowsItsStart() = assertEquals(50, listScroll(0, 400, 50, 50, 500, 28))

    @Test
    fun endFadesOnlyWhatIsCut() {
        assertEquals(0f, endFade(400, 300, 400, 28), 0f)
        assertEquals(1f, endFade(400, 350, 450, 28), 0f)
        assertEquals(0.5f, endFade(400, 386, 486, 28), 0f)
    }
}
