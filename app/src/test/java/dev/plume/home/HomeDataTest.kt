package dev.plume.home

import dev.plume.FakePrefs
import dev.plume.cue.CueTimers
import dev.plume.theme.Act
import dev.plume.theme.Change
import dev.plume.theme.Node
import dev.plume.theme.NodeType
import dev.plume.theme.Pack
import dev.plume.theme.Part
import dev.plume.theme.Piece
import dev.plume.theme.Source
import dev.plume.theme.Template
import dev.plume.theme.Tone
import dev.plume.theme.When
import dev.plume.MainActivity
import dev.plume.cue.CueItem
import dev.plume.cue.CueKind
import dev.plume.cue.mediaState
import dev.plume.cue.visibleMusic
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeDataTest {
    private fun live(name: String) = Template(listOf(Piece.Live(name)))

    @Test
    fun theDigitsFollowThePersonsPattern() {
        assertTrue(hour24("HH:mm"))
        assertFalse(hour24("h:mm a"))
        assertFalse(hour24("h 'Hours'"))
        assertNull(clockDigit("0941", 0, h24 = false))
        assertEquals("0", clockDigit("0941", 0, h24 = true))
        assertEquals("1", clockDigit("1241", 0, h24 = false))
        assertEquals("9", clockDigit("0941", 1, h24 = false))
        assertEquals("0", clockDigit("0900", 2, h24 = false)) // only the hour's first digit goes
        assertNull(clockDigit("٠٩٤١", 0, h24 = false)) // Arabic digits
        assertEquals("9", clockDigit("٠٩٤١", 1, h24 = false))
    }

    @Test
    fun itWaitsForTheNextChangeOnly() {
        val now = 10 * 60_000L + 59_250
        assertNull(nextTick(now, clock = false, seconds = false, left = null))
        assertEquals(750L, nextTick(now, clock = true, seconds = false, left = null))
        assertEquals(60_000L, nextTick(120_000, clock = true, seconds = false, left = null))
        assertEquals(1000L, nextTick(120_000, clock = true, seconds = true, left = null))
        // The timer shows 0:05 from 5000 down to 4001 ms, so it changes with its own seconds, not the clock's.
        assertEquals(1000L, nextTick(120_000, clock = true, seconds = false, left = 5000))
        assertEquals(1L, nextTick(120_000, clock = true, seconds = false, left = 4001))
        assertNull(nextTick(now, clock = false, seconds = false, left = 0)) // over: CueTimers ends it, no empty loop
        // The music bar's progress moves each second only while a panel shows it and the song plays.
        assertNull(nextTick(now, clock = false, seconds = false, left = null, media = false))
        assertEquals(750L, nextTick(now, clock = true, seconds = false, left = null, media = true))
    }

    @Test
    fun theTreeNamesWhatItNeeds() {
        val tree = Node(NodeType.STACK, children = listOf(
            Node(NodeType.TEXT, part = Part(Change(text = live("clock.time")), whens = listOf(
                When(mapOf("focused" to "true", "timer.running" to "true"), Change(text = live("timer.left")))), label = live("clock.date"))),
            Node(NodeType.TEXT, part = Part(Change(text = Template(listOf(Piece.Live("menu.open"), Piece.Fixed(" "), Piece.Live("inputs.names")))))),
            Node(NodeType.LIST, part = Part(source = Source.INPUTS, whens = listOf(When(mapOf("empty" to "true"), Change(visible = false)))),
                item = Node(NodeType.TEXT, part = Part(Change(text = Template(listOf(Piece.Live("item.name"), Piece.Live("inputs.selected"))))))),
            Node(NodeType.LIST, part = Part(source = Source.CONTROLS, controls = listOf(Act.TIMER))),
        ))
        assertEquals(setOf("clock.time", "timer.running", "timer.left", "clock.date", "menu.open", "inputs.names", "inputs.count", "inputs.selected"), liveNames(tree))
        assertEquals(emptySet<String>(), liveNames(Node(NodeType.STACK)))
    }

    @Test
    fun aDrawerItemAloneSuppliesItsLiveNamesAndAccent() {
        val drawer = Node(NodeType.TEXT, part = Part(base = Change(text = live("clock.time"), color = Tone.Accent)))
        val layout = Node(NodeType.TEXT, part = Part(Change(text = live("clock.date"))))
        val pack = Pack("t", "T", layout, drawerItem = drawer)
        assertEquals(setOf("clock.date", "clock.time"), pack.liveNames())
        assertTrue(pack.accented())
        val plain = Pack("t", "T", layout)
        assertEquals(setOf("clock.date"), plain.liveNames())
        assertFalse(plain.accented())
        val itemOnly = Pack("t", "T", Node(NodeType.COLUMN), drawerItem = drawer)
        assertEquals(setOf("clock.time"), itemOnly.liveNames())
        assertTrue(itemOnly.accented())
        val none = Pack("t", "T", Node(NodeType.COLUMN))
        assertEquals(emptySet<String>(), none.liveNames())
        assertFalse(none.accented())
    }

    @Test
    fun listCountsStopAtTheRenderedCap() {
        assertEquals(0, listItemCount(0))
        assertEquals(5, listItemCount(5))
        assertEquals(MAX_LIST_ITEMS, listItemCount(MAX_LIST_ITEMS))
        assertEquals(MAX_LIST_ITEMS, listItemCount(25))
    }

    @Test
    fun theSelectedListIsLastOnlyAtTheEnd() {
        assertEquals("false", listsLast(emptyList(), "a"))
        assertEquals("false", listsLast(listOf("a", "b"), null))
        assertEquals("false", listsLast(listOf("a", "b"), "a"))
        assertEquals("true", listsLast(listOf("a", "b"), "b"))
        assertEquals("true", listsLast(listOf("a"), "a"))
    }

    @Test
    fun theTimerIsReadInEveryState() {
        val prefs = FakePrefs()
        assertNull(CueTimers.timer(prefs, 1000))
        fun state() = CueTimers.timer(prefs, 1000)?.state ?: "none"
        assertEquals("none", state())
        prefs.edit().putInt("isl_t_state", 1).putLong("isl_t_end", 61_000).putLong("isl_t_total", 120_000)
        CueTimers.timer(prefs, 1000)!!.let { assertEquals(60_000L, it.left); assertTrue(it.running); assertEquals(120_000L, it.total); assertEquals("running", it.state) }
        prefs.edit().putInt("isl_t_state", 2).putLong("isl_t_left", 30_000)
        CueTimers.timer(prefs, 1000)!!.let { assertEquals(30_000L, it.left); assertFalse(it.running); assertEquals("paused", it.state) }
        prefs.edit().putInt("isl_t_state", 3)
        CueTimers.timer(prefs, 1000)!!.let { assertEquals(0L, it.left); assertFalse(it.running); assertEquals("done", it.state) }
    }

    @Test fun cueHasOneStateAtATime() {
        assertEquals("none", cueState(shown = false, open = true, alert = true))
        assertEquals("rest", cueState(shown = true, open = false, alert = false))
        assertEquals("alert", cueState(shown = true, open = false, alert = true))
        assertEquals("open", cueState(shown = true, open = true, alert = true))
    }

    @Test fun musicHasThreeStates() {
        assertEquals("none", mediaState(null))
        assertEquals("none", mediaState(CueItem("timer", CueKind.TIMER, "Timer")))
        assertEquals("playing", mediaState(CueItem("media:a", CueKind.MEDIA, "Song")))
        assertEquals("paused", mediaState(CueItem("media:a", CueKind.MEDIA_PAUSED, "Song")))
    }

    @Test fun hiddenMusicIsNotTheThemeTrack() {
        val track = CueItem("media:a", CueKind.MEDIA, "Song")
        assertEquals(track, visibleMusic(track, emptySet()))
        assertEquals(null, visibleMusic(track, setOf("media:Song")))
        assertEquals(null, visibleMusic(null, setOf("media:Song")))
        assertEquals(null, visibleMusic(CueItem("timer", CueKind.TIMER, "Timer"), setOf("timer")))
    }

    @Test fun theSettingsNameThePartOfHomeTheyChange() {
        assertEquals("none", settingsArea(open = false, area = MainActivity.AREA_APPS))
        assertEquals(listOf("all", "clock", "apps", "shows", "other"),
            listOf(MainActivity.AREA_ALL, MainActivity.AREA_CLOCK, MainActivity.AREA_APPS, MainActivity.AREA_SHOWS, null).map { settingsArea(open = true, it) })
    }
}
