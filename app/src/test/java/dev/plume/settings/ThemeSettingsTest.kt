package dev.plume.settings

import dev.plume.theme.Change
import dev.plume.theme.Component
import dev.plume.theme.Node
import dev.plume.theme.NodeType
import dev.plume.theme.Pack
import dev.plume.theme.Part
import dev.plume.theme.Piece
import dev.plume.theme.State
import dev.plume.theme.Template
import dev.plume.theme.ThemeFile
import dev.plume.theme.ThemeFileTest
import dev.plume.theme.When
import org.junit.Assert.*
import org.junit.Test

class ThemeSettingsTest {
    private val size = State("size", listOf("big", "small", "tiny"), "Size", listOf("Big", "Small", "Tiny"))
    private val plain = State("tab", listOf("a", "b"))
    private val states = listOf(size, plain)

    @Test fun readsOnlyThePacksOwnStringValues() {
        val all = mapOf("theme_set.sample.size" to "small", "theme_set.sample.look" to "dark", "theme_set.rail.size" to "tiny", "theme" to "dark")
        assertEquals(mapOf("size" to "small", "look" to "dark"), themeSettings(all, "sample"))
        assertTrue(themeSettings(all, "wall").isEmpty())
    }

    @Test fun startValueIsNotStored() {
        assertEquals(mapOf("size" to "small"), settingsAfter(states, emptyMap(), "size", "small"))
        assertTrue(settingsAfter(states, mapOf("size" to "small"), "size", "big").isEmpty())
    }

    /** A change in place shows the pack that was just read: its new settings, on the page the user is on. */
    @Test fun changeInPlaceKeepsOnlyTheStatesThatFollowFocus() {
        val page = State("page", listOf("apps", "shows"), focus = true)
        val read = Pack("sample", "Sample", Node(type = NodeType.STACK), states = listOf(size, plain, page),
            values = mapOf("size" to "small", "tab" to "a", "page" to "apps"))
        val old = mapOf("size" to "big", "tab" to "b", "page" to "shows")
        assertEquals(mapOf("size" to "small", "tab" to "a", "page" to "shows"), read.keepFocusStates(old::get).values)
        assertEquals(read, read.keepFocusStates { null })
    }

    @Test fun stepsRoundBothWays() {
        assertEquals("small", size.stepped("big", 1))
        assertEquals("big", size.stepped("tiny", 1))
        assertEquals("tiny", size.stepped("big", -1))
    }

    @Test fun resetIsActiveOnlyWhenSomethingDiffers() {
        assertFalse(canReset(states, mapOf("size" to "big", "tab" to "a")))
        assertTrue(canReset(listOf(size), mapOf("size" to "tiny")))
        assertFalse(canReset(states, mapOf("size" to "big", "tab" to "b"))) // a state without a setting is not the user's
    }

    @Test fun shortValuesShowAsChoices() {
        assertEquals(listOf("Big" to null, "Small" to null, "Tiny" to null), size.choices())
        assertNull(State("n", (1..5).map { "v$it" }, "N", (1..5).map { "$it" }).choices())
        assertNull(State("n", listOf("a", "b"), "N", listOf("A very long label", "B")).choices())
    }

    private fun text(vararg live: String) = Part(base = Change(text = Template(live.map { Piece.Live(it) })))
    private fun leaf(part: Part) = Node(type = NodeType.TEXT, part = part)
    private fun stack(vararg kids: Node) = Node(type = NodeType.STACK, children = kids.toList())

    @Test fun shippedStyleThemeKeepsEveryRow() {
        val layout = stack(Node(component = Component.CLOCK), Node(component = Component.APPS))
        val uses = layout.uses()
        assertTrue(uses.formats() && uses.weatherRows() && uses.clockSection())
    }

    @Test fun themeWithoutClockLosesTheClockRows() {
        val uses = stack(Node(component = Component.APPS), Node(component = Component.CARDS)).uses()
        assertFalse(uses.formats())
        assertFalse(uses.weatherRows())
        assertFalse(uses.clockSection())
    }

    @Test fun liveClockAndWeatherValuesBringTheirRowsBack() {
        val clockOnly = stack(leaf(text("clock.time"))).uses()
        assertTrue(clockOnly.formats()); assertFalse(clockOnly.weatherRows())
        val weatherOnly = stack(Node(type = NodeType.ROW, children = listOf(leaf(text("weather.temp"))))).uses()
        assertTrue(weatherOnly.weatherRows()); assertFalse(weatherOnly.formats())
        // in a condition, in a label and inside an item too
        val inWhen = Part(whens = listOf(When(mapOf("weather.icon" to "x"), Change())))
        assertTrue(stack(leaf(inWhen)).uses().weatherRows())
        val inLabel = Part(label = Template(listOf(Piece.Live("clock.date"))))
        assertTrue(stack(Node(type = NodeType.LIST, item = leaf(inLabel))).uses().formats())
    }

    @Test fun customAppsItemThatDrawsTheNameHidesTheNameRow() {
        val own = stack(Node(component = Component.APPS, item = stack(leaf(text("item.name"))))).uses()
        assertTrue(own.apps)
        assertTrue(own.appsName)
        val plain = stack(Node(component = Component.APPS)).uses()
        assertTrue(plain.apps)
        assertFalse(plain.appsName)
    }

    @Test fun appRowOptionsNeedTheAppsComponent() {
        assertTrue(stack(Node(component = Component.APPS)).uses().apps)
        val without = stack(Node(component = Component.CLOCK), Node(type = NodeType.LIST, item = leaf(text("item.name")))).uses()
        assertFalse(without.apps)
        assertFalse(without.appsName)
    }

    @Test fun rejectedPackSettingsListIsOnlyItsOwn() {
        val all = mapOf("theme_set.sample.size" to "small", "theme_set.sample.look" to "dark",
            "theme_set.rail.size" to "tiny", "theme_set.sample2.size" to "big", "theme" to "dark")
        assertEquals(setOf("theme_set.sample.size", "theme_set.sample.look"), themeSettingKeys(all, "sample").toSet())
        assertTrue(themeSettingKeys(all, "wall").isEmpty())
    }

    @Test fun settingChangeStartsFromTheStoredChoices() {
        val chosen = themeSettings(mapOf("theme_set.sample.size" to "small", "theme_set.sample.tab" to "b"), "sample")
        assertEquals(mapOf("size" to "tiny", "tab" to "b"), settingsAfter(states, chosen, "size", "tiny"))
        assertEquals(mapOf("size" to "small"), settingsAfter(states, chosen, "tab", "a"))
    }

    @Test fun storedValuesThatAreNotShownDoNotReachTheNextChange() {
        val stored = mapOf("size" to "small", "tab" to "b", "later" to "x")
        assertEquals(stored, shownSettings(states, mapOf("size" to "small", "tab" to "b"), stored))
        assertEquals(mapOf("later" to "x"), shownSettings(states, mapOf("size" to "big", "tab" to "a"), stored))
        val newer = mapOf("size" to "huge") // a value of another release
        assertEquals(newer, shownSettings(states, mapOf("size" to "big"), newer))
    }

    @Test fun statesFromPlumeSettingsAreNotThemeSettings() {
        val shared = State("style", listOf("mono", "colour", "banner", "bannermono"), from = "iconStyle")
        val all = listOf(size, plain, shared)
        assertEquals(listOf(size), all.settings())
        assertFalse(canReset(all, mapOf("size" to "big", "style" to "banner")))
        assertTrue(canReset(all, mapOf("size" to "tiny", "style" to "banner")))
        assertEquals(emptyMap<String, String>(), shownSettings(all, mapOf("size" to "big", "style" to "banner"), mapOf("style" to "banner")))
    }

    private val combinedBytes = """{"schema":1,"id":"sample","name":"Sample",
        "states":{
          "size":{"values":["big","small"],"setting":{"title":"Size","labels":["Big","Small"]}},
          "style":{"from":"iconStyle"}},
        "layout":{"type":"column","children":[
          {"component":"apps","width":"fill","when":[{"if":{"size":"small","style":"banner"},"set":{"visible":false}}]}]}}""".toByteArray()

    @Test fun failedSharedChangeLeavesStoredSettingsAndPreferencesAlone() {
        val stored = mapOf("size" to "small")
        val pack = ThemeFile.parse(combinedBytes, "sample", ThemeFileTest.VOCAB, stored)
        var wrote = false
        val edit = applySharedEdit(pack, mapOf("iconStyle" to "banner"), { shared ->
            runCatching { ThemeFile.parse(combinedBytes, "sample", ThemeFileTest.VOCAB, stored, shared = shared) }
        }) { wrote = true }
        assertTrue(edit is SharedEdit.Failed)
        assertFalse(wrote)
    }

    @Test fun sharedChangeReadsFirstThenWritesAndSkipsUnchangedValues() {
        val stored = mapOf("size" to "big")
        val pack = ThemeFile.parse(combinedBytes, "sample", ThemeFileTest.VOCAB, stored)
        var wrote = false
        val updated = applySharedEdit(pack, mapOf("iconStyle" to "colour"), { shared ->
            runCatching { ThemeFile.parse(combinedBytes, "sample", ThemeFileTest.VOCAB, stored, shared = shared) }
        }) { wrote = true }
        assertTrue(updated is SharedEdit.Updated)
        assertTrue(wrote)
        assertEquals("colour", (updated as SharedEdit.Updated).pack.values["style"])
        wrote = false
        val unchanged = applySharedEdit(pack, mapOf("iconStyle" to "mono"), { error("no read") }) { wrote = true }
        assertTrue(unchanged is SharedEdit.Unchanged)
        assertTrue(wrote)
    }
}
