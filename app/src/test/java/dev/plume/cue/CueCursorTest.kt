package dev.plume.cue

import dev.plume.cue.CueView.CueRow
import dev.plume.cue.CueView.CueRow.ACTIONS
import dev.plume.cue.CueView.CueRow.BAR
import dev.plume.cue.CueView.CueRow.MARKS
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The cursor in open Cue goes with an item and a button, never with a position. */
class CueCursorTest {
    private fun item(vararg ids: String, kind: CueKind = CueKind.TIMER) =
        CueItem("k", kind, "k", actions = ids.map { CueAction(label = it, id = it) {} })

    private fun at(at: CueCursor?, item: CueItem, vararg rows: CueRow, same: Boolean = true) = cueCursor(at, item, same, rows.toList())

    @Test fun opensOnTheFirstButtonAndMusicOnPlay() {
        assertEquals(CueCursor(ACTIONS, "a"), at(null, item("a", "b", "c"), MARKS, ACTIONS))
        assertEquals(CueCursor(ACTIONS, "play"), at(null, item("prev", "play", "next", kind = CueKind.MEDIA), BAR, ACTIONS))
        assertEquals("nothing to press: the marks", CueCursor(MARKS), at(null, item(), MARKS))
        assertEquals(CueCursor(null), at(null, item()))
    }

    @Test fun staysOnItsButtonWhenRowsAndButtonsMove() {
        val on = CueCursor(ACTIONS, "b")
        assertEquals("a mark row came above", on, at(on, item("a", "b"), MARKS, ACTIONS))
        assertEquals("the button moved", on, at(on, item("b", "a"), ACTIONS))
        assertEquals("the bar stays the bar", CueCursor(BAR), at(CueCursor(BAR), item("a"), MARKS, BAR, ACTIONS))
    }

    @Test fun selectsNothingWhenItsButtonRowOrItemIsGone() {
        assertEquals(CueCursor(ACTIONS), at(CueCursor(ACTIONS, "b"), item("a", "c"), ACTIONS))
        assertEquals(CueCursor(ACTIONS), at(CueCursor(BAR), item("a"), ACTIONS))
        assertEquals("the other item has a button of that name", CueCursor(ACTIONS), at(CueCursor(ACTIONS, "a"), item("a"), ACTIONS, same = false))
        assertEquals("another player's bar", CueCursor(ACTIONS), at(CueCursor(BAR), item("a"), BAR, ACTIONS, same = false))
        assertEquals("buttons that come later are not selected either", CueCursor(ACTIONS), at(CueCursor(null), item("a"), ACTIONS))
    }

    @Test fun marksStayTheMarks() {
        assertEquals(CueCursor(MARKS), at(CueCursor(MARKS), item("a"), MARKS, ACTIONS, same = false))
        assertEquals("the other things left", CueCursor(ACTIONS), at(CueCursor(MARKS), item("a"), ACTIONS))
    }

    @Test fun aButtonIsNamedByItsFaceUnlessItSaysSo() {
        assertEquals("+1", CueAction(label = "+1") {}.id)
        assertEquals("7", CueAction(icon = 7) {}.id)
        assertEquals("toggle", CueAction(icon = 7, id = "toggle") {}.id)
        assertNull(cueFirstButton(item()))
    }
}
