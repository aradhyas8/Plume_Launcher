package dev.plume.settings

import dev.plume.FakePrefs
import dev.plume.theme.Change
import dev.plume.theme.Component
import dev.plume.theme.Node
import dev.plume.theme.NodeType
import dev.plume.theme.Only
import dev.plume.theme.Pack
import dev.plume.theme.Part
import dev.plume.theme.Piece
import dev.plume.theme.State
import dev.plume.theme.Template
import dev.plume.theme.ThemeFile
import dev.plume.theme.ThemeFileTest
import dev.plume.theme.When
import dev.plume.theme.readThemeFallback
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

    @Test fun onlySettingIsOffUntilTheNamedSettingHasItsValue() {
        val shape = State("shape", listOf("round", "square"), "Shape", listOf("Round", "Square"))
        val icon = State("icon", listOf("a", "b"), "Icon", listOf("A", "B"), only = Only("shape", "round", "Round only"))
        assertFalse(shape.isOff(mapOf("shape" to "square")))
        assertFalse(icon.isOff(mapOf("shape" to "round")))
        assertTrue(icon.isOff(mapOf("shape" to "square")))
        assertTrue(icon.isOff(emptyMap()))
        val both = listOf(shape, icon)
        assertEquals(both, both.settings())
        assertEquals(mapOf("icon" to "b"), settingsAfter(both, mapOf("icon" to "b"), "shape", "round"))
        assertEquals(mapOf("icon" to "b", "shape" to "square"), settingsAfter(both, mapOf("icon" to "b"), "shape", "square"))
        assertTrue(canReset(both, mapOf("shape" to "round", "icon" to "b")))
    }

    @Test fun onlySettingLeavesThePageAndRowsFollowWhatIsShown() {
        val look = State("look", listOf("original", "cinema"), "Look", listOf("Original", "Cinema"))
        val sides = State("sides", listOf("large", "off"), "Sides", listOf("Large", "Off"), only = Only("look", "original", "Original only"))
        val both = listOf(look, sides)
        val cinema = Pack("sample", "Sample", Node(type = NodeType.STACK), states = both, values = mapOf("look" to "cinema", "sides" to "large"), usedSettings = setOf("look", "sides"))
        assertEquals(listOf(look), both.visibleSettings(cinema.values))
        assertEquals(0, cinema.settingRow("look"))
        assertEquals(-1, cinema.settingRow("sides"))
        val original = cinema.copy(values = mapOf("look" to "original", "sides" to "off"))
        assertEquals(both, both.visibleSettings(original.values))
        assertEquals(0, original.settingRow("look"))
        assertEquals(1, original.settingRow("sides"))
    }

    @Test fun screenSourceReadsLargeFrom1280Dp() {
        val prefs = FakePrefs()
        assertEquals("normal", SharedSource.SCREEN.read(prefs, 1279))
        assertEquals("large", SharedSource.SCREEN.read(prefs, 1280))
        assertEquals("normal", SharedSource.SCREEN.read(prefs))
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

    @Test fun everySharedSourceMapsValuesUnknownAndLegacy() {
        for (source in SharedSource.entries) {
            val prefs = FakePrefs().apply { values[source.pref] = "not-a-value" }
            assertEquals(source.source, source.default, source.read(prefs))
        }
        fun read(source: String, vararg entries: Pair<String, Any>) =
            sharedSource(source)!!.read(FakePrefs().apply { values.putAll(entries.toMap()) })
        assertEquals("banner", read("iconStyle", "icon_style" to "banner"))
        assertEquals("colour", read("iconStyle", "colour_icons" to true)) // the old Colour switch
        assertEquals("largest", read("rowSize", "row_size" to "largest"))
        assertEquals("small", read("clockSize", "clock_size" to "38")) // the stored sp values
        assertEquals("large", read("clockSize", "clock_size" to "60"))
        assertEquals("serif", read("clockFace", "clock_style" to "serif"))
        assertEquals("shows", read("wallpaper", "wp_light" to "shows"))
        assertEquals("shows", read("wallpaper", "theme" to "dark", "wp_dark" to "shows"))
        assertEquals("other", read("wallpaper", "theme" to "dark", "wp_light" to "shows", "wp_dark" to "bing"))
    }

    private val fallbackBytes = """{"schema":1,"id":"sample","name":"Sample",
        "states":{
          "size":{"values":["big","small"],"setting":{"title":"Size","labels":["Big","Small"]}},
          "style":{"from":"iconStyle"},
          "clock":{"from":"clockSize"}},
        "layout":{"type":"column","children":[
          {"component":"apps","width":"fill",
           "when":[
             {"if":{"size":"small","style":"banner"},"set":{"width":"purple"}},
             {"if":{"style":"bannermono","clock":"large"},"set":{"width":"purple"}}]}]}}""".toByteArray()

    private val ownFaultBytes = """{"schema":1,"id":"sample","name":"Sample",
        "states":{
          "size":{"values":["big","small"],"setting":{"title":"Size","labels":["Big","Small"]}},
          "style":{"from":"iconStyle"}},
        "layout":{"type":"column","children":[
          {"component":"apps","width":"fill","when":[{"if":{"size":"small"},"set":{"width":"purple"}}]}]}}""".toByteArray()

    @Test fun fallbackEndsAtStoredThenStartWithPlumeThenStartWithDefaults() {
        val vocab = ThemeFileTest.VOCAB
        fun read(stored: Map<String, String>, shared: Map<String, String>, bytes: ByteArray = fallbackBytes) =
            readThemeFallback("sample", vocab, { bytes }, stored, "en", shared)

        val first = read(mapOf("size" to "big"), mapOf("iconStyle" to "banner"))
        assertEquals("big", first.pack!!.values["size"])
        assertEquals("banner", first.pack!!.values["style"])
        assertNull(first.reason)

        // Stored settings + a failing Plume value end at step 2 and keep the stored settings.
        val stored = mapOf("size" to "small")
        val second = read(stored, mapOf("iconStyle" to "banner"))
        assertEquals("big", second.pack!!.values["size"])
        assertEquals("banner", second.pack!!.values["style"])
        assertFalse(second.settingsFault)
        assertEquals("small", stored["size"])
        assertNotNull(second.reason)

        // A failing Plume combination with the start values ends at step 3.
        val third = read(mapOf("size" to "big"), mapOf("iconStyle" to "bannermono", "clockSize" to "large"))
        assertEquals("mono", third.pack!!.values["style"])
        assertEquals("medium", third.pack!!.values["clock"])
        assertFalse(third.settingsFault)

        // A stored setting that fails with the Plume defaults too is flagged.
        val own = read(mapOf("size" to "small"), emptyMap(), ownFaultBytes)
        assertEquals("big", own.pack!!.values["size"])
        assertTrue(own.settingsFault)

        // All three failing returns null without throwing.
        val broken = """{"schema":1,"id":"sample","name":"Sample","layout":{"type":"column","children":[
            {"component":"apps","width":"purple"}]}}""".toByteArray()
        val fail = read(mapOf("size" to "small"), mapOf("iconStyle" to "banner"), broken)
        assertNull(fail.pack)
        assertNotNull(fail.reason)
    }

    @Test fun refreshReadsOnlyWhenAReadPlumeValueChanged() {
        val styleOnly = ThemeFile.parse("""{"schema":1,"id":"sample","name":"Sample",
            "states":{"style":{"from":"iconStyle"}},
            "layout":{"type":"column","children":[{"component":"apps","width":"fill"}]}}""".toByteArray(), "sample", ThemeFileTest.VOCAB)
        val none = ThemeFile.parse("""{"schema":1,"id":"sample","name":"Sample",
            "layout":{"type":"column","children":[{"component":"apps","width":"fill"}]}}""".toByteArray(), "sample", ThemeFileTest.VOCAB)
        var reads = 0
        fun check(pack: Pack, used: Map<String, String>, now: Map<String, String>) =
            refreshSharedIfChanged(pack, used, now) { reads++; pack }
        assertNull(check(styleOnly, mapOf("iconStyle" to "banner"), mapOf("iconStyle" to "banner")))
        assertNull(check(styleOnly, mapOf("iconStyle" to "mono", "clockSize" to "medium"),
            mapOf("iconStyle" to "mono", "clockSize" to "large")))
        assertNull(check(none, mapOf("iconStyle" to "mono"), mapOf("iconStyle" to "banner")))
        assertEquals(0, reads)
        assertNotNull(check(styleOnly, mapOf("iconStyle" to "mono"), mapOf("iconStyle" to "banner")))
        assertEquals(1, reads)
    }
}
