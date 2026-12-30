package dev.plume.home

import dev.plume.FakePrefs
import dev.plume.theme.Component
import dev.plume.theme.Items
import dev.plume.theme.Node
import dev.plume.theme.NodeType
import dev.plume.theme.Prop
import dev.plume.theme.ThemeException
import dev.plume.theme.ThemeFile
import dev.plume.theme.ThemeFileTest
import dev.plume.ui.Style
import dev.plume.ui.lookOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/** §4.6: style parsing, locks, and the value precedence behind [value] / [editable]. */
class PropsTest {
    private val layout = """{"type":"column","children":[{"component":"apps","width":"fill"},{"component":"clock"}]}"""

    private fun pack(style: String? = null, layout: String = this.layout): dev.plume.theme.Pack {
        val extra = if (style == null) "" else ",\"style\":$style"
        val json = """{"schema":1,"id":"classic","name":"T","layout":$layout$extra}"""
        return ThemeFile.parse(json.toByteArray(), "classic", ThemeFileTest.VOCAB)
    }

    private fun rejected(style: String? = null, layout: String = this.layout): String =
        assertThrows(ThemeException::class.java) { pack(style, layout) }.message ?: ""

    @Test fun styleKeysReadOverTheDefaults() {
        val style = pack("""{"type":{"dateSize":20,"tileLabelSize":9},"space":{"gridGap":4},
            "shape":{"tileRadius":2},"focus":{"lift":1.2,"rise":7,"duration":90}}""").style
        assertEquals(20, style.type.dateSize)
        assertEquals(9, style.type.tileLabelSize)
        assertEquals(15, style.type.weatherSize) // untouched key keeps the ui default
        assertEquals(4, style.space.gridGap)
        assertEquals(2, style.shape.tileRadius)
        assertEquals(8, style.shape.cardRadius)
        assertEquals(1.2f, style.focus.lift, 0f)
        assertEquals(7, style.focus.rise)
        assertEquals(90L, style.focus.duration)
    }

    @Test fun anEmptyStyleEqualsTheClassicLook() {
        val pack = pack()
        assertEquals(Style(), pack.style)
        assertEquals(lookOf(true), lookOf(true, style = pack.style))
    }

    @Test fun styleValuesClampToTheirRanges() {
        val style = pack("""{"type":{"dateSize":999},"space":{"gridGap":-3},
            "shape":{"tileRadius":999},"focus":{"lift":9.9,"duration":9999}}""").style
        assertEquals(48, style.type.dateSize)
        assertEquals(0, style.space.gridGap)
        assertEquals(32, style.shape.tileRadius)
        assertEquals(1.25f, style.focus.lift, 0f)
        assertEquals(500L, style.focus.duration)
    }

    @Test fun styleWrongTypesAndUnknownKeysAreRefused() {
        assertTrue(rejected("""{"type":{"dateSize":"big"}}""").contains("style.type.dateSize"))
        assertTrue(rejected("""{"focus":{"lift":"high"}}""").contains("style.focus.lift"))
        assertTrue(rejected("""{"type":{"bogus":1}}""").contains("bogus"))
        assertTrue(rejected("""{"bogus":{}}""").contains("bogus"))
        assertTrue(rejected("\"plain\"").contains("style"))
    }

    @Test fun aLockNamesASetUserProperty() {
        val clock = pack(layout = """{"type":"column","children":[
            {"component":"apps","width":"fill"},
            {"component":"clock","face":"serif","lock":["face"]}]}""")
            .layout.children[1]
        assertEquals(setOf(Prop.CLOCK_FACE), clock.locks)
        assertFalse(Prop.CLOCK_FACE.editable(clock))
    }

    @Test fun aLockNeedsItsValueAndAUserProperty() {
        val wrap = { node: String -> """{"type":"column","children":[{"component":"apps","width":"fill"},$node]}""" }
        assertTrue(rejected(layout = wrap("""{"component":"clock","lock":["face"]}""")).contains("lock"))
        assertTrue(rejected(layout = wrap("""{"component":"clock","face":"bold","lock":["show"]}""")).contains("lock"))
        assertTrue(rejected(layout = """{"type":"column","children":[{"component":"apps","items":"row","width":"fill","lock":["items"]}]}""").contains("lock"))
        assertTrue(rejected(layout = wrap("""{"component":"clock","face":"bold","lock":["face","face"]}""")).contains("lock"))
    }

    private fun clock(face: String? = null, locks: Set<Prop> = emptySet()) =
        Node(component = Component.CLOCK, clockFace = face, locks = locks)

    @Test fun valueRunsLockThenUserThenThemeThenClassic() {
        assertEquals("bold", Prop.CLOCK_FACE.value(clock("bold", setOf(Prop.CLOCK_FACE)), "serif"))
        assertEquals("serif", Prop.CLOCK_FACE.value(clock("bold"), "serif"))
        assertEquals("bold", Prop.CLOCK_FACE.value(clock("bold"), null))
        assertEquals("light", Prop.CLOCK_FACE.value(clock(), null))
    }

    @Test fun valueIsClassicWhereThePropertyDoesNotApply() {
        assertEquals("light", Prop.CLOCK_FACE.value(null, "serif"))
        assertEquals("light", Prop.CLOCK_FACE.value(Node(component = Component.APPS), "serif"))
        val stacked = Node(component = Component.CARDS, parent = NodeType.STACK, drop = true)
        assertEquals("false", Prop.CARDS_DROP.value(stacked, "true"))
        val gridded = Node(component = Component.APPS, items = Items.GRID, rowSize = "large")
        assertEquals("standard", Prop.ROW_SIZE.value(gridded, "largest"))
    }

    @Test fun appRowsApplyOnlyToPagedAppsAndDefaultToAll() {
        assertEquals("all", Prop.APP_ROWS.value(null, null))
        val paged = Node(component = Component.APPS, paged = true, maxRows = "2")
        assertEquals("2", Prop.APP_ROWS.value(paged, null))
        assertEquals("3", Prop.APP_ROWS.value(paged, "3"))
        assertEquals("all", Prop.APP_ROWS.value(Node(component = Component.APPS, maxRows = "2"), null))
        assertTrue(Prop.APP_ROWS.editable(paged))
        assertFalse(Prop.APP_ROWS.editable(Node(component = Component.APPS)))
    }

    @Test fun editableFollowsPlacementValidityAndLocks() {
        assertTrue(Prop.CLOCK_FACE.editable(clock("bold")))
        assertFalse(Prop.CLOCK_FACE.editable(clock("bold", setOf(Prop.CLOCK_FACE))))
        assertFalse(Prop.CLOCK_FACE.editable(null))
        assertFalse(Prop.ROW_SIZE.editable(Node(component = Component.APPS, items = Items.COLUMN)))
        assertTrue(Prop.ROW_SIZE.editable(Node(component = Component.APPS, items = Items.ROW)))
        assertFalse(Prop.CARDS_DROP.editable(Node(component = Component.CARDS, parent = NodeType.STACK)))
        assertTrue(Prop.CARDS_DROP.editable(Node(component = Component.CARDS, parent = NodeType.COLUMN)))
    }

    @Test fun choosingTheEffectiveDefaultRemovesTheOverride() {
        assertNull(Prop.CLOCK_FACE.overrideValue(clock("bold"), "bold")) // theme default: drop the pref
        assertEquals("serif", Prop.CLOCK_FACE.overrideValue(clock("bold"), "serif"))
        assertNull(Prop.CLOCK_FACE.overrideValue(clock(), "light")) // Classic default: drop the pref
        assertEquals("bold", Prop.CLOCK_FACE.overrideValue(clock(), "bold"))
    }

    @Test fun choosingThePlumeDefaultForAThemeReadSettingRemovesThePreference() {
        val cases = listOf(
            Triple(Prop.CLOCK_SIZE, "clock_size", "48"),
            Triple(Prop.CLOCK_FACE, "clock_style", "light"),
            Triple(Prop.ROW_SIZE, "row_size", "standard"),
        )
        for ((prop, key, default) in cases) {
            val prefs = FakePrefs().apply { values[key] = "something-else" }
            prop.storeValue(prefs, null, default, read = true)
            assertFalse(key, prefs.values.containsKey(key))
            prop.storeValue(prefs, null, "not-default", read = true)
            assertEquals(key, "not-default", prefs.values[key])
        }
        val prefs = FakePrefs().apply { values["clock_style"] = "bold" }
        Prop.CLOCK_FACE.storeValue(prefs, clock("bold"), "bold", read = false)
        assertFalse(prefs.values.containsKey("clock_style"))
    }

    @Test fun choosingThePlumeDefaultForAReadSettingKeepsItWhenTheThemeSetsItsOwn() {
        val prefs = FakePrefs().apply { values["row_size"] = "large" }
        Prop.ROW_SIZE.storeValue(prefs, Node(component = Component.APPS, rowSize = "large"), "standard", read = true)
        assertEquals("standard", prefs.values["row_size"])
    }
}
