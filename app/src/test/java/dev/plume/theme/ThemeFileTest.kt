package dev.plume.theme

import java.io.File
import kotlin.random.Random
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Every rule of section 4.4 accepted or refused with its path, the limits, and section 7.1's classic file.
 *
 * [everyRuleLayout] is the property table: it turns on every accepted pair at once, so a rule that starts
 * refusing one fails [everyRuleIsAccepted], and each refusal test pins one refused pair.
 */
class ThemeFileTest {
    private val classicBytes by lazy { classicFile().readBytes() }

    private fun classic() = JSONObject(classicBytes.toString(Charsets.UTF_8))

    /** Parses a pack whose layout is [layout]. The theme is whole, so the whole-theme rules run too. */
    private fun layout(layout: String) = parse(classic().put("layout", JSONObject(layout)))

    private fun parse(json: JSONObject): Pack = ThemeFile.parse(json.toString().toByteArray(), "classic", VOCAB)

    private fun read(text: String) = ThemeFile.parse(text.toByteArray(), "classic", VOCAB)

    private fun message(json: JSONObject): String =
        assertThrows(ThemeException::class.java) { parse(json) }.message ?: ""

    /** Asserts the refusal and that its message names each anchor. */
    private fun rejected(json: JSONObject, vararg anchors: String) {
        val text = message(json)
        for (anchor in anchors) assertTrue("\"$anchor\" in \"$text\"", text.contains(anchor))
    }

    private fun rejectedLayout(layout: String, vararg anchors: String) =
        rejected(classic().put("layout", JSONObject(layout)), *anchors)

    /** A column root holding [children]; a fixture without apps, cards or topBar gets a cards row, so the
     * whole-theme rule does not fire on an accepted fragment that is only exercising a node rule. */
    private val NEEDS_A_REQUIRED_COMPONENT = Regex("\"component\"\\s*:\\s*\"(apps|cards|topBar)\"")

    private fun column(children: String) = layout(
        "{\"type\":\"column\",\"children\":[$children" +
            (if (NEEDS_A_REQUIRED_COMPONENT.containsMatchIn(children)) "" else ",{\"component\":\"cards\",\"width\":\"fill\"}") +
            "]}",
    )

    private fun cueGravity(value: String) =
        layout("""{"type":"stack","children":[{"component":"cue","gravity":"$value"},{"component":"cards","width":"fill"}]}""")
            .layout.children[0].gravity

    private fun clocks(count: Int) = (0 until count).joinToString(",") { "{\"component\":\"clock\",\"id\":\"c$it\"}" }

    private fun spaceWith(space: String) = classic().put("style", JSONObject("""{"space":$space}"""))

    @Test fun titleGapParsesAndDefaultsToSixteen() {
        assertEquals(16, parse(classic()).style.space.titleGap) // Classic has no style block
        val space = parse(spaceWith("""{"titleGap":24}""")).style.space
        assertEquals(24, space.titleGap)
        assertEquals(16, space.gridGap)
    }

    @Test fun titleGapClampsToEightThirtyTwo() {
        // clamped() coerces into the range: out-of-range numbers are clamped, not refused.
        assertEquals(32, parse(spaceWith("""{"titleGap":99}""")).style.space.titleGap)
        assertEquals(8, parse(spaceWith("""{"titleGap":-5}""")).style.space.titleGap) // below 8 a focused card would cover the title
        assertEquals(32, parse(spaceWith("""{"gridGap":99}""")).style.space.gridGap)
    }

    @Test fun unknownSpaceKeyIsRefused() {
        rejected(spaceWith("""{"titleGapp":8}"""), "style.space.titleGapp")
    }

    @Test fun styleGroupsFollowSettingsAndFromStates() {
        val states = JSONObject("""{
            "gap":{"values":["tight","wide"],"setting":{"title":"Gap","labels":["Tight","Wide"]}},
            "corner":{"values":["sharp","round"],"setting":{"title":"Corner","labels":["Sharp","Round"]}},
            "style":{"from":"iconStyle"}
        }""")
        val style = JSONObject("""{
            "space":{"gridGap":8,"when":[{"if":{"gap":"wide"},"set":{"gridGap":24}}]},
            "shape":{"tileRadius":4,"when":[{"if":{"corner":"round","style":"banner"},"set":{"tileRadius":20}}]},
            "focus":{"lift":1.05,"rise":2,"duration":100,"when":[{"if":{"gap":"wide"},"set":{"lift":1.2,"rise":8,"duration":200}}]}
        }""")
        val root = classic().put("states", states).put("style", style)
        fun parse(settings: Map<String, String>, icon: String) =
            ThemeFile.parse(root.toString().toByteArray(), "classic", VOCAB, settings, shared = mapOf("iconStyle" to icon))
        val wide = parse(mapOf("gap" to "wide", "corner" to "round"), "banner").style
        assertEquals(24, wide.space.gridGap)
        assertEquals(20, wide.shape.tileRadius)
        assertEquals(1.2f, wide.focus.lift, 0f)
        assertEquals(8, wide.focus.rise)
        assertEquals(200L, wide.focus.duration)
        val tight = parse(mapOf("gap" to "tight", "corner" to "round"), "mono").style
        assertEquals(8, tight.space.gridGap)
        assertEquals(4, tight.shape.tileRadius)
        assertEquals(1.05f, tight.focus.lift, 0f)
        assertEquals(2, tight.focus.rise)
        assertEquals(100L, tight.focus.duration)
    }

    @Test fun styleWhenTakesOnlySettingsAndKeysOfThatGroup() {
        val states = JSONObject("""{
            "size":{"values":["big","small"],"setting":{"title":"Size","labels":["Big","Small"]}},
            "plain":{"values":["a","b"]}
        }""")
        fun withStyle(style: String) = classic().put("states", states).put("style", JSONObject(style))
        for ((group, key) in listOf("space" to "gridGap", "shape" to "tileRadius", "focus" to "rise")) {
            for ((test, value) in listOf("dark" to "true", "plain" to "\"a\"", "timer.running" to "true")) {
                rejected(withStyle("""{"$group":{"when":[{"if":{"$test":$value},"set":{"$key":8}}]}}"""),
                    "style.$group.when[0].if.$test")
            }
            val wrong = if (group == "space") "tileRadius" else "titleGap"
            rejected(withStyle("""{"$group":{"when":[{"if":{"size":"big"},"set":{"$wrong":8}}]}}"""),
                "style.$group.when[0].set.$wrong")
        }
        rejected(withStyle("""{"space":{"when":[{"if":{"size":"small"},"set":{"tileRadius":8}}]}}"""), "style.space.when[0].set.tileRadius")
        rejected(withStyle("""{"type":{"when":[]}}"""), "style.type.when")
    }

    @Test fun fontFilesParseByFace() {
        val pack = parse(classic().put("style", JSONObject("""{"font":{"regular":"body.ttf","medium":"title_bold-1.ttf"}}""")))
        assertEquals(mapOf("regular" to "body.ttf", "medium" to "title_bold-1.ttf"), pack.style.fonts)
        val all = parse(classic().put("style", JSONObject("""{"font":{"regular":"r.ttf","medium":"m.ttf","bold":"b.ttf"}}""")))
        assertEquals(setOf("regular", "medium", "bold"), all.style.fonts.keys)
    }

    @Test fun wrongFontNamesOrKeysAreRefused() {
        for (style in listOf(
            """{"font":{}}""",
            """{"font":"body.ttf"}""",
            """{"font":{"italic":"body.ttf"}}""",
            """{"font":{"regular":"Body.ttf"}}""",
            """{"font":{"regular":"body.otf"}}""",
            """{"font":{"regular":"../body.ttf"}}""",
            """{"font":{"regular":".ttf"}}""",
            """{"font":{"regular":1}}""",
            """{"font":{"regular":null}}""",
        )) {
            val error = message(classic().put("style", JSONObject(style)))
            assertTrue("$style: $error", error.contains("style.font"))
        }
        rejected(classic().put("style", JSONObject("""{"font":{"regular":"${"a".repeat(65)}.ttf"}}""")), "style.font.regular")
    }

    @Test fun aMaskStillRefusesAFontFile() {
        rejectedLayout(
            """{"type":"column","children":[{"type":"image","src":"bg.webp","mask":"body.ttf"},{"component":"cards","width":"fill"}]}""",
            "layout.children[0].mask",
        )
    }

    private fun textPart(attrs: String) =
        column("""{"type":"text","text":"Hello"$attrs}""").layout.children[0].part!!

    @Test fun textSpacingParsesAndDefaultsToZero() {
        assertEquals(0f, textPart("").spacing)
        assertEquals(0.12f, textPart(""","spacing":0.12""").spacing)
        assertEquals(-0.1f, textPart(""","spacing":-0.1""").spacing)
        assertEquals(0.2f, textPart(""","spacing":0.2""").spacing)
    }

    @Test fun textSpacingWorksWithFittedAndScrollingText() {
        assertEquals(0.08f, textPart(""","spacing":0.08,"size":[24,16]""").spacing)
        assertEquals(-0.08f, textPart(""","fit":"scroll","spacing":-0.08""").spacing)
    }

    @Test fun textSpacingOutsideItsLimitsOrNotANumberIsRefused() {
        for (value in listOf("-0.11", "0.21", "1e400", "-1e400", "\"0.1\"", "true")) {
            val error = assertThrows(ThemeException::class.java) {
                column("""{"type":"text","text":"Hello","spacing":$value}""")
            }.message!!
            assertTrue(error, error.contains("layout.children[0].spacing"))
            assertTrue(error, error.contains("number from -0.1 to 0.2"))
        }
    }

    @Test fun nullTextSpacingIsRefused() {
        val error = assertThrows(ThemeException::class.java) {
            column("""{"type":"text","text":"Hello","spacing":null}""")
        }.message!!
        assertTrue(error, error.contains("layout.children[0].spacing"))
        assertTrue(error, error.contains("must not be null"))
    }

    @Test fun classicPackParsesToItsStructure() {
        val pack = ThemeFile.parse(classicBytes, "classic", VOCAB)
        assertEquals("classic", pack.id)
        assertEquals("Plume Classic", pack.name)

        val root = pack.layout
        assertEquals(NodeType.COLUMN, root.type)
        assertEquals(Insets(27, 48, 32, 48), root.padding)
        assertEquals(listOf("stack", "spacer", "apps", "cards"), root.children.map { it.name })

        val stack = root.children[0]
        assertEquals(NodeType.STACK, stack.type)
        assertEquals(Size.FILL, stack.width)
        assertEquals(listOf("row", "cue"), stack.children.map { it.name })

        val row = stack.children[0]
        assertEquals(Size.FILL, row.width)
        assertEquals(listOf("clock", "topBar"), row.children.map { it.name })
        assertEquals(1, row.children[0].weight)
        assertEquals(Component.CLOCK, row.children[0].component)
        assertEquals(Component.TOP_BAR, row.children[1].component)

        val cue = stack.children[1]
        assertEquals(Component.CUE, cue.component)
        assertEquals(Gravity(Horizontal.CENTER_HORIZONTAL, Vertical.TOP), cue.gravity)

        val spacer = root.children[1]
        assertEquals(NodeType.SPACER, spacer.type)
        assertEquals(1, spacer.weight)

        val apps = root.children[2]
        assertEquals(Component.APPS, apps.component)
        assertEquals(Items.ROW, apps.items)
        assertEquals(Size.FILL, apps.width)

        val cards = root.children[3]
        assertEquals(Component.CARDS, cards.component)
        assertEquals(Size.FILL, cards.width)
        assertEquals(null, cards.show)
    }

    @Test fun omittedOptionalFieldsTakeTheirDefaults() {
        val nodes = column("""{"component":"clock"},{"component":"apps","width":"fill"},{"component":"cards","width":"fill"}""")
        val clock = nodes.layout.children[0]
        assertEquals(Size.WRAP, clock.width)
        assertEquals(Size.WRAP, clock.height)
        assertEquals(null, clock.weight)
        assertEquals(null, clock.padding)
        assertEquals(null, clock.margin)
        assertEquals(null, clock.gravity)
        assertEquals(null, clock.clockSize)
        assertEquals(null, clock.clockFace)
        assertEquals("clock", clock.name)

        val apps = nodes.layout.children[1]
        assertEquals(Items.ROW, apps.items)
        assertEquals(null, apps.columns)
        assertEquals(null, apps.rowSize)
        assertEquals(null, apps.align)
        assertEquals(null, apps.names)

        val cards = nodes.layout.children[2]
        assertEquals(null, cards.show)
        assertEquals(null, cards.rows)
        assertEquals(null, cards.drop)
        assertEquals(null, cards.title)
    }

    @Test fun everyRuleIsAccepted() {
        val root = read(everyRuleLayout()).layout
        assertEquals("everyRule", root.name)
        assertEquals(Insets(8, 12, 16, 20), root.padding)

        assertEquals(NodeType.ROW, root.type)

        val column = root.children[0]
        assertEquals(NodeType.COLUMN, column.type)
        assertEquals(Size.FILL, column.height)
        assertEquals(Insets(1, 2, 3, 4), column.margin)
        assertEquals(2, column.weight)
        assertEquals(Gravity(vertical = Vertical.CENTER_VERTICAL), column.gravity)

        val railApps = column.children[1]
        assertEquals(Items.COLUMN, railApps.items)
        assertEquals(3, railApps.weight)
        assertEquals(Size.FILL, railApps.width)

        val topBar = root.children[1].children[0].children[0]
        assertEquals(listOf("wifi", "apps", "plume"), topBar.order)
        assertEquals(Gravity(horizontal = Horizontal.END), topBar.gravity)

        val cards = root.children[1].children[0].children[2]
        assertEquals(Size.FILL, cards.width)
        assertEquals(8, cards.margin!!.end)
        assertEquals(ShowMode.DOWN, cards.show)
        assertEquals("title", cards.rows)
        assertEquals(false, cards.drop)
        assertEquals(false, cards.title)

        val cue = root.children[1].children[1]
        assertEquals(Gravity(horizontal = Horizontal.END, vertical = Vertical.BOTTOM), cue.gravity)

        // One instance per component type, so the remaining (property, parent) pairs get their own themes.
        val clock = read(everyRuleClockLayout()).layout.children[0]
        assertEquals(38, clock.clockSize)
        assertEquals("bold", clock.clockFace)
        assertEquals(16, clock.margin!!.start)

        val grid = read(everyRuleGridLayout()).layout.children[0]
        assertEquals(Items.GRID, grid.items)
        assertEquals(6, grid.columns)
        assertEquals(1, grid.weight)
        assertEquals("focus", grid.names)

        val rowApps = read(everyRuleRowAppsLayout()).layout.children[0]
        assertEquals(Items.ROW, rowApps.items)
        assertEquals(sizeOf(700), rowApps.width)
        assertEquals("largest", rowApps.rowSize)
        assertEquals("right", rowApps.align)
        assertEquals(Gravity(vertical = Vertical.BOTTOM), rowApps.gravity)
    }

    @Test fun anExplicitIdReplacesTheDefault() {
        val nodes = column("""{"component":"clock","id":"mainClock"},{"type":"row","children":[{"component":"topBar"}]}""")
        assertEquals("mainClock", nodes.layout.children[0].name)
        assertEquals("row", nodes.layout.children[1].name)
    }

    @Test fun idsAreChecked() {
        column("""{"component":"clock","id":"${"a" + "0".repeat(31)}"}""")
        rejectedLayout("""{"type":"column","children":[{"component":"clock","id":"Clock"}]}""", "layout.children[0].id", "id must match")
        rejectedLayout("""{"type":"column","children":[{"component":"clock","id":"1clock"}]}""", "layout.children[0].id", "id must match")
        rejectedLayout("""{"type":"column","children":[{"component":"clock","id":""}]}""", "layout.children[0].id", "id must match")
        rejectedLayout("""{"type":"column","children":[{"component":"clock","id":"a_b"}]}""", "layout.children[0].id", "id must match")
        rejectedLayout("""{"type":"column","children":[{"component":"clock","id":"${"a".repeat(33)}"}]}""", "layout.children[0].id")
        rejectedLayout("""{"type":"column","children":[{"component":"clock","id":1}]}""", "layout.children[0].id", "id must be a string")
    }

    @Test fun duplicateIdsAreRefused() {
        rejectedLayout(
            """{"type":"column","children":[{"component":"apps","width":"fill"},{"component":"clock","id":"apps"}]}""",
            "used twice", "apps",
        )
        rejectedLayout(
            """{"type":"column","children":[{"type":"row","id":"rail","children":[{"component":"clock"}]},{"type":"row","id":"rail","children":[{"component":"clock"}]}]}""",
            "used twice", "rail",
        )
    }

    @Test fun aComponentTypeAppearsAtMostOnce() {
        rejectedLayout("""{"type":"column","children":[{"component":"clock"},{"component":"clock"}]}""", "appears more than once", "clock")
        rejectedLayout(
            """{"type":"column","children":[{"type":"row","children":[{"component":"clock"}]},{"component":"clock"}]}""",
            "appears more than once",
        )
    }

    @Test fun aThemeNeedsAppsCardsOrTopBar() {
        rejectedLayout("""{"type":"column","children":[{"component":"clock"}]}""", "apps, cards or topBar")
        rejectedLayout("""{"type":"stack","children":[{"component":"cue"}]}""", "apps, cards or topBar")
    }

    @Test fun schemaMustBeUnderstood() {
        rejected(classic().put("schema", 2), "newer Plume", "schema")
        rejected(classic().put("schema", 0), "Unsupported schema", "schema")
        rejected(classic().put("schema", "1"), "schema")
        rejected(classic().put("schema", 1.5), "schema")
    }

    @Test fun topLevelKeysAreChecked() {
        rejected(classic().put("future", JSONObject().put("a", 1)), "future")
        rejected(classic().put("engine", 1), "engine")
        for (key in listOf("schema", "id", "name", "layout")) rejected(classic().also { it.remove(key) }, "Missing $key")
        rejected(classic().put("id", "Classic"), "id must match")
        // The folder check needs a second folder, so this one is asserted directly.
        assertTrue(
            assertThrows(ThemeException::class.java) {
                ThemeFile.parse(classic().put("id", "rail").toString().toByteArray(), "classic", VOCAB)
            }.message!!.contains("folder"),
        )
        rejected(classic().put("name", ""), "name")
        rejected(classic().put("name", "x".repeat(65)), "name")
        rejected(classic().put("name", 12), "name")
        rejected(classic().put("name", JSONObject.NULL), "must not be null")
        rejected(classic().put("layout", "clock"), "layout")
    }

    @Test fun aNodeRefusesUnknownKeysWithTheirPath() {
        rejectedLayout("""{"type":"column","children":[{"component":"clock","futureField":true}]}""", "layout.children[0].futureField")
        rejectedLayout(
            """{"type":"column","children":[{"type":"row","children":[{"component":"clock","a":1}]}]}""",
            "layout.children[0].children[0].a",
        )
        rejected(classic().put("layout", classic().getJSONObject("layout").put("futureField", true)), "layout.futureField")
    }

    @Test fun aNodeNeedsExactlyOneOfTypeAndComponent() {
        rejectedLayout("""{"type":"column","children":[{"type":"row","component":"clock"}]}""", "children[0]", "exactly one")
        rejectedLayout("""{"type":"column","children":[{}]}""", "children[0]", "exactly one")
        rejectedLayout("""{"type":"column","children":[{"type":"grid","children":[{"component":"clock"}]}]}""", "layout.children[0].type")
        rejectedLayout("""{"type":"column","children":[{"type":"dock","children":[{"component":"clock"}]}]}""", "layout.children[0].type")
        rejectedLayout("""{"type":"column","children":[{"component":"banner"}]}""", "layout.children[0].component")
        rejectedLayout("""{"type":"column","children":[{"component":7}]}""", "layout.children[0].component")
    }

    @Test fun aContainerNeedsOneToSixteenChildrenAndALeafHasNone() {
        rejectedLayout("""{"type":"column"}""", "layout.children")
        rejectedLayout("""{"type":"column","children":[]}""", "1-16")
        rejectedLayout("""{"type":"column","children":"clock"}""", "children", "must be an array")
        rejectedLayout("""{"type":"column","children":[1]}""", "children[0]", "must be an object")
        rejectedLayout(
            """{"type":"column","children":[{"component":"clock","children":[{"component":"clock"}]}]}""",
            "children",
        )
        rejectedLayout("""{"type":"column","children":[${clocks(17)}]}""", "1-16")
        rejectedLayout("""{"type":"column","children":[{"type":"spacer","weight":1,"children":[{"component":"clock"}]}]}""", "spacer")
    }

    @Test fun aRootMustBeAContainerWithoutASizeMarginWeightOrGravity() {
        rejectedLayout("""{"component":"clock"}""", "root")
        rejectedLayout("""{"type":"spacer","weight":1}""", "root")
        for (key in listOf("width", "height", "margin", "weight", "gravity")) {
            val value = if (key == "width") "\"fill\"" else if (key == "gravity") "\"start\"" else "1"
            rejectedLayout("""{"type":"column","$key":$value,"children":[{"component":"clock"}]}""", "layout.$key", "root")
        }
        layout("""{"type":"column","padding":8,"children":[{"component":"clock"},{"component":"cards","width":"fill"}]}""")
    }

    @Test fun widthAndHeightTakeWrapFillOrDpInRange() {
        column("""{"component":"clock","width":"wrap","height":"wrap"}""")
        column("""{"component":"clock","width":0,"height":960}""")
        column("""{"component":"clock","width":200}""")
        column("""{"type":"row","children":[{"component":"clock","width":300,"height":"fill"}]}""")
        rejectedLayout("""{"type":"column","children":[{"component":"clock","width":-1}]}""", "width")
        rejectedLayout("""{"type":"column","children":[{"component":"clock","width":961}]}""", "width")
        rejectedLayout("""{"type":"column","children":[{"component":"clock","height":1.5}]}""", "height")
        rejectedLayout("""{"type":"column","children":[{"component":"clock","width":"half"}]}""", "width")
        rejectedLayout("""{"type":"column","children":[{"component":"clock","width":true}]}""", "width")
    }

    @Test fun aChildOfARowOrColumnNeverFillsTheMainAxis() {
        rejectedLayout("""{"type":"row","children":[{"component":"clock","width":"fill"}]}""", "width", "weight")
        rejectedLayout("""{"type":"column","children":[{"component":"clock","height":"fill"}]}""", "height", "weight")
    }

    @Test fun aWeightLeavesTheMainAxisSizeToTheEngine() {
        rejectedLayout("""{"type":"row","children":[{"component":"clock","width":300,"weight":2}]}""", "weight", "0")
        rejectedLayout("""{"type":"column","children":[{"component":"clock","height":300,"weight":2}]}""", "weight", "0")
        rejectedLayout("""{"type":"row","children":[{"component":"clock","width":"wrap","weight":2}]}""", "weight", "0")
        rejectedLayout("""{"type":"column","children":[{"component":"clock","height":"wrap","weight":2}]}""", "weight", "0")
        rejectedLayout("""{"type":"row","children":[{"type":"spacer","width":"wrap","weight":1}]}""", "weight", "0")
        rejectedLayout("""{"type":"column","children":[{"type":"spacer","height":"wrap","weight":1}]}""", "weight", "0")
        column("""{"type":"row","children":[{"component":"clock","width":300,"height":"fill"}]}""")
    }

    @Test fun aContainerTakesNoComponentProperties() {
        rejectedLayout("""{"type":"column","show":"never","children":[{"component":"clock"}]}""", "show", "container")
        rejectedLayout("""{"type":"column","children":[{"type":"spacer","weight":1,"size":38}]}""", "size", "container")
        rejected(classic().put("layout", JSONObject("""{"type":"stack","items":"row","children":[{"component":"clock"}]}""")), "items", "container")
    }

    @Test fun aColumnOfAppsIsNotBoundedByARowWeight() {
        rejectedLayout("""{"type":"row","children":[{"component":"apps","items":"column","weight":1}]}""", "height", "bounded")
        column("""{"type":"column","children":[{"component":"apps","items":"column","width":"fill","weight":1}]}""")
    }

    @Test fun weightIsOneToHundredAndNeedsARowOrColumnParent() {
        column("""{"type":"column","weight":1,"children":[{"component":"clock"}]}""")
        column("""{"component":"clock","weight":100}""")
        rejectedLayout("""{"type":"column","children":[{"component":"clock","weight":0}]}""", "weight")
        rejectedLayout("""{"type":"column","children":[{"component":"clock","weight":101}]}""", "weight")
        rejectedLayout("""{"type":"column","children":[{"type":"stack","children":[{"component":"clock","weight":1}]}]}""", "weight")
        rejectedLayout("""{"type":"stack","children":[{"type":"column","weight":1,"children":[{"component":"clock"}]}]}""", "weight")
    }

    @Test fun paddingAndMarginTakeADpOrFourIntegersInRange() {
        column(
            """{"type":"row","padding":12,"margin":8,"children":[{"component":"clock"},
            {"type":"column","padding":[0,0,0,0],"children":[{"component":"topBar"}]}]}""",
        )
        column("""{"component":"clock","margin":[1,2,3,960]}""")
        rejectedLayout("""{"type":"column","children":[{"component":"clock","margin":[1,2,3]}]}""", "margin")
        rejectedLayout("""{"type":"column","children":[{"component":"clock","margin":[1,2,3,4,5]}]}""", "margin")
        rejectedLayout("""{"type":"column","children":[{"component":"clock","margin":[0,0,0,-1]}]}""", "margin[3]")
        rejectedLayout("""{"type":"column","children":[{"component":"clock","margin":961}]}""", "margin")
        rejectedLayout("""{"type":"column","children":[{"component":"clock","margin":"8"}]}""", "margin")
        rejectedLayout("""{"type":"column","children":[{"component":"clock","padding":8}]}""", "padding")
        rejectedLayout("""{"type":"column","children":[{"type":"spacer","weight":1,"padding":8}]}""", "padding")
    }

    @Test fun gravityParsesOneValuePerAxis() {
        assertEquals(Gravity(Horizontal.CENTER_HORIZONTAL, Vertical.TOP), cueGravity("top|center_horizontal"))
        assertEquals(Gravity(Horizontal.CENTER_HORIZONTAL, Vertical.CENTER_VERTICAL), cueGravity("center"))
        assertEquals(Gravity(Horizontal.END, Vertical.BOTTOM), cueGravity("bottom|end"))
        assertEquals(Gravity(Horizontal.START, Vertical.BOTTOM), cueGravity("start|bottom"))
        assertEquals(Gravity(vertical = Vertical.CENTER_VERTICAL), cueGravity("center_vertical"))
        assertEquals(Gravity(horizontal = Horizontal.CENTER_HORIZONTAL), cueGravity("center_horizontal"))
        rejectedLayout("""{"type":"stack","children":[{"component":"cue","gravity":"up"}]}""", "gravity", "up")
        rejectedLayout("""{"type":"stack","children":[{"component":"cue","gravity":"start|end"}]}""", "axis")
        rejectedLayout("""{"type":"stack","children":[{"component":"cue","gravity":"top|bottom"}]}""", "axis")
        rejectedLayout("""{"type":"stack","children":[{"component":"cue","gravity":"center|start"}]}""", "axis")
        rejectedLayout("""{"type":"stack","children":[{"component":"cue","gravity":""}]}""", "gravity")
        rejectedLayout("""{"type":"stack","children":[{"component":"cue","gravity":7}]}""", "gravity")
    }

    @Test fun gravityFollowsTheParentAxis() {
        column("""{"type":"column","children":[{"component":"clock","gravity":"center_horizontal"}]}""")
        column("""{"type":"row","children":[{"component":"clock","gravity":"top"},{"component":"topBar","gravity":"bottom"}]}""")
        rejectedLayout("""{"type":"column","children":[{"component":"clock","gravity":"top"}]}""", "column")
        column("""{"type":"column","children":[{"component":"clock","gravity":"start"}]}""")
        rejectedLayout("""{"type":"column","children":[{"component":"clock","gravity":"top"}]}""", "column")
        rejectedLayout("""{"type":"row","children":[{"component":"clock","gravity":"end"}]}""", "row")
        rejectedLayout("""{"type":"row","children":[{"component":"clock","gravity":"center_horizontal"}]}""", "row")
    }

    @Test fun cardsAndRowsOfAppsMustNotWrapTheirWidth() {
        column("""{"component":"cards","width":"fill"}""")
        column("""{"component":"cards","width":400}""")
        column("""{"component":"apps","width":"fill"}""")
        rejectedLayout("""{"type":"column","children":[{"component":"cards"}]}""", "width")
        rejectedLayout("""{"type":"column","children":[{"component":"cards","width":"wrap"}]}""", "width")
        rejectedLayout("""{"type":"column","children":[{"component":"apps"}]}""", "width")
        rejectedLayout("""{"type":"column","children":[{"component":"apps","width":"wrap"}]}""", "width")
        // A weight under a row bounds the rendered width, so the omitted (wrap) width is accepted there;
        // a weight under a column bounds height, not width, so it does not rescue a wrapped width.
        column("""{"type":"row","children":[{"component":"apps","weight":1}]}""")
        column("""{"type":"row","children":[{"component":"cards","weight":1}]}""")
        rejectedLayout("""{"type":"column","children":[{"component":"cards","weight":1}]}""", "width")
        rejectedLayout("""{"type":"column","children":[{"component":"apps","weight":1}]}""", "width")
    }

    @Test fun aColumnOrGridOfAppsNeedsABoundedHeight() {
        column("""{"type":"row","children":[{"component":"apps","items":"column","width":700,"height":"fill"}]}""")
        column("""{"type":"row","children":[{"component":"apps","items":"grid","columns":3,"width":700,"height":"fill"}]}""")
        column("""{"component":"apps","items":"column","width":"fill","height":400}""")
        column("""{"component":"apps","items":"column","width":"fill","weight":1}""")
        column("""{"type":"stack","children":[{"component":"apps","items":"column","width":"fill"}]}""")
        rejectedLayout("""{"type":"column","children":[{"component":"apps","items":"column","width":"fill"}]}""", "height", "bounded")
        rejectedLayout("""{"type":"column","children":[{"component":"apps","items":"grid","columns":3,"width":"fill"}]}""", "height", "bounded")
    }

    @Test fun spacersNeedAWeightOrADpMainAxisSize() {
        column("""{"type":"spacer","weight":1}""")
        column("""{"type":"row","children":[{"component":"clock"},{"type":"spacer","width":12}]}""")
        column("""{"type":"spacer","height":12}""")
        rejectedLayout("""{"type":"column","children":[{"type":"spacer"}]}""", "spacer", "weight")
        rejectedLayout("""{"type":"column","children":[{"type":"spacer","width":12}]}""", "spacer", "weight")
        rejectedLayout("""{"type":"column","children":[{"type":"spacer","width":"fill"}]}""", "spacer", "weight")
    }

    @Test fun aSpacerIsRefusedInAStack() {
        rejectedLayout("""{"type":"stack","children":[{"type":"spacer","weight":1}]}""", "spacer", "stack")
    }

    @Test fun cueMustSitInAStack() {
        rejectedLayout("""{"component":"cue"}""", "root")
        rejectedLayout("""{"type":"row","children":[{"component":"cue"}]}""", "cue", "stack")
        rejectedLayout("""{"type":"column","children":[{"type":"stack","children":[{"type":"row","children":[{"component":"cue"}]}]}]}""", "cue")
        column("""{"type":"stack","children":[{"component":"cue","gravity":"center"}]}""")
    }

    @Test fun gapParsesOnARowOrColumnAndIsNullWhenOmitted() {
        assertEquals(8, column("""{"type":"row","gap":8,"children":[{"component":"clock"}]}""").layout.children[0].gap)
        assertEquals(0, column("""{"type":"column","gap":0,"children":[{"component":"clock"}]}""").layout.children[0].gap)
        assertEquals(null, column("""{"type":"row","children":[{"component":"clock"}]}""").layout.children[0].gap)
        assertEquals(null, ThemeFile.parse(classicBytes, "classic", VOCAB).layout.gap)
    }

    @Test fun gapIsRefusedOnAStackSpacerOrComponent() {
        rejectedLayout("""{"type":"column","children":[{"type":"stack","gap":4,"children":[{"component":"clock"}]}]}""", "layout.children[0].gap", "gap")
        rejectedLayout("""{"type":"column","children":[{"type":"spacer","weight":1,"gap":4}]}""", "layout.children[0].gap", "gap")
        rejectedLayout("""{"type":"column","children":[{"component":"clock","gap":4}]}""", "layout.children[0].gap", "gap")
    }

    @Test fun gapIsZeroToSixtyFour() {
        rejectedLayout("""{"type":"column","children":[{"type":"row","gap":65,"children":[{"component":"clock"}]}]}""", "layout.children[0].gap", "0-64")
        rejectedLayout("""{"type":"column","children":[{"type":"row","gap":-1,"children":[{"component":"clock"}]}]}""", "layout.children[0].gap", "0-64")
    }

    @Test fun aComponentTakesOnlyItsOwnProperties() {
        rejectedLayout("""{"type":"stack","children":[{"component":"cue","size":48}]}""", "size", "cue")
        rejectedLayout("""{"type":"stack","children":[{"component":"cue","items":"row"}]}""", "items", "cue")
        rejectedLayout("""{"type":"column","children":[{"component":"clock","show":"never"}]}""", "show", "clock")
        rejectedLayout("""{"type":"column","children":[{"component":"apps","width":"fill","drop":true}]}""", "drop", "apps")
        rejectedLayout("""{"type":"column","children":[{"component":"cards","width":"fill","columns":2}]}""", "columns", "cards")
        rejectedLayout("""{"type":"column","children":[{"component":"topBar","size":48}]}""", "size", "topBar")
        rejectedLayout("""{"type":"column","children":[{"component":"clock","order":[]}]}""", "order", "clock")
    }

    @Test fun clockSizeAndFaceComeFromTheVocab() {
        column("""{"component":"clock","size":38,"face":"serif"}""")
        assertEquals(60, column("""{"component":"clock","size":60}""").layout.children[0].clockSize)
        assertEquals("bold", column("""{"component":"clock","face":"bold"}""").layout.children[0].clockFace)
        rejectedLayout("""{"type":"column","children":[{"component":"clock","size":50}]}""", "layout.children[0].size")
        rejectedLayout("""{"type":"column","children":[{"component":"clock","size":"48"}]}""", "size")
        rejectedLayout("""{"type":"column","children":[{"component":"clock","face":"rounded"}]}""", "layout.children[0].face")
        rejectedLayout("""{"type":"column","children":[{"component":"clock","face":2}]}""", "face")
    }

    @Test fun topBarOrderIsUniqueKeysFromTheVocab() {
        assertEquals(
            listOf("wifi", "apps", "plume"),
            column("""{"component":"topBar","order":["wifi","apps","plume"]}""").layout.children[0].order,
        )
        column("""{"component":"topBar","order":["plume"]}""")
        rejectedLayout("""{"type":"column","children":[{"component":"topBar","order":["wifi"]}]}""", "plume")
        rejectedLayout("""{"type":"column","children":[{"component":"topBar","order":["future"]}]}""", "order[0]")
        rejectedLayout("""{"type":"column","children":[{"component":"topBar","order":["apps","apps"]}]}""", "order[1]")
        rejectedLayout("""{"type":"column","children":[{"component":"topBar","order":"apps"}]}""", "order")
    }

    @Test fun appsPropertiesFollowTheirConditions() {
        column("""{"component":"apps","width":"fill","items":"row","rowSize":"large","align":"right","names":"focus"}""")
        column("""{"component":"apps","width":"fill","rowSize":"largest","align":"left"}""")
        rejectedLayout("""{"type":"column","children":[{"component":"apps","width":"fill","rowSize":"huge"}]}""", "rowSize")
        rejectedLayout("""{"type":"column","children":[{"component":"apps","width":"fill","align":"middle"}]}""", "align")
        rejectedLayout("""{"type":"column","children":[{"component":"apps","width":"fill","names":"sometimes"}]}""", "names")
        rejectedLayout("""{"type":"column","children":[{"component":"apps","width":"fill","items":"across"}]}""", "items")
    }

    @Test fun cardsViewIsRowOrCarousel() {
        assertEquals("carousel", column("""{"component":"cards","width":"fill","view":"carousel"}""").layout.children[0].view)
        assertEquals(null, column("""{"component":"cards","width":"fill"}""").layout.children[0].view)
        rejectedLayout("""{"type":"column","children":[{"component":"cards","width":"fill","view":"grid"}]}""", "view", "grid")
    }

    @Test fun columnsAreRequiredForGridAndRefusedOtherwise() {
        column("""{"component":"apps","items":"grid","columns":1,"weight":1}""")
        column("""{"component":"apps","items":"grid","columns":10,"weight":1}""")
        rejectedLayout("""{"type":"column","children":[{"component":"apps","items":"grid"}]}""", "columns", "required")
        rejectedLayout("""{"type":"column","children":[{"component":"apps","items":"grid","columns":0}]}""", "columns")
        rejectedLayout("""{"type":"column","children":[{"component":"apps","items":"grid","columns":11}]}""", "columns")
        rejectedLayout("""{"type":"column","children":[{"component":"apps","columns":3,"width":"fill"}]}""", "columns")
        rejectedLayout("""{"type":"column","children":[{"component":"apps","items":"column","columns":3,"weight":1,"width":"fill"}]}""", "columns")
    }

    @Test fun columnsAcceptsAutoOnlyOnAGrid() {
        assertEquals(AUTO_COLUMNS, column("""{"component":"apps","items":"grid","columns":"auto","weight":1}""").layout.children[0].columns)
        assertEquals(AUTO_COLUMNS, read(everyRuleGridLayout().replace("\"columns\":6", "\"columns\":\"auto\"")).layout.children[0].columns)
        rejectedLayout("""{"type":"column","children":[{"component":"apps","items":"column","columns":"auto","weight":1,"width":"fill"}]}""", "columns")
        rejectedLayout("""{"type":"column","children":[{"component":"apps","items":"row","columns":"auto","width":"fill"}]}""", "columns")
        rejectedLayout("""{"type":"column","children":[{"component":"apps","items":"grid","columns":"many","weight":1}]}""", "columns", "auto")
        rejectedLayout("""{"type":"column","children":[{"component":"apps","items":"grid","columns":"0","weight":1}]}""", "columns", "auto")
    }

    @Test fun appsMayShowEveryApp() {
        assertFalse(column("""{"component":"apps","width":"fill"}""").layout.children[0].all)
        assertTrue(column("""{"component":"apps","items":"grid","columns":10,"weight":1,"all":true}""").layout.children[0].all)
        rejectedLayout("""{"type":"column","children":[{"component":"apps","width":"fill","all":"yes"}]}""", "all", "must be a boolean")
        rejectedLayout("""{"type":"column","children":[{"component":"apps","width":"fill"},{"component":"cards","width":"fill","all":true}]}""", "all", "cards")
    }

    @Test fun columnsZeroIsNotANumber() {
        rejectedLayout("""{"type":"column","children":[{"component":"apps","items":"grid","columns":0,"weight":1}]}""", "columns", "1-10")
        rejectedLayout("""{"type":"column","children":[{"component":"apps","items":"grid","columns":11,"weight":1}]}""", "columns", "1-10")
        column("""{"component":"apps","items":"grid","columns":1,"weight":1}""")
        column("""{"component":"apps","items":"grid","columns":10,"weight":1}""")
    }

    @Test fun iconSizeIsOnlyForAColumnAndReadsBack() {
        assertEquals(64, column("""{"component":"apps","items":"column","iconSize":64,"width":"fill","weight":1}""").layout.children[0].iconSize)
        rejectedLayout("""{"type":"column","children":[{"component":"apps","width":"fill","iconSize":64}]}""", "iconSize", "column")
        rejectedLayout("""{"type":"column","children":[{"component":"apps","items":"grid","columns":3,"iconSize":64,"weight":1}]}""", "iconSize", "column")
    }

    @Test fun iconSizeBoundsAreThirtyTwoToOneTwentyEight() {
        column("""{"component":"apps","items":"column","iconSize":32,"width":"fill","weight":1}""")
        column("""{"component":"apps","items":"column","iconSize":128,"width":"fill","weight":1}""")
        rejectedLayout("""{"type":"column","children":[{"component":"apps","items":"column","iconSize":31,"width":"fill","weight":1}]}""", "iconSize", "32-128")
        rejectedLayout("""{"type":"column","children":[{"component":"apps","items":"column","iconSize":129,"width":"fill","weight":1}]}""", "iconSize", "32-128")
    }

    @Test fun iconSizeMustBeAWholeNumber() {
        rejectedLayout("""{"type":"column","children":[{"component":"apps","items":"column","iconSize":64.5,"width":"fill","weight":1}]}""", "iconSize", "whole number")
    }

    @Test fun maxRowsIsOnlyForPagedApps() {
        assertEquals("2", column("""{"component":"apps","width":"fill","paged":true,"maxRows":"2"}""").layout.children[0].maxRows)
        assertEquals("all", column("""{"component":"apps","width":"fill","paged":true,"maxRows":"all"}""").layout.children[0].maxRows)
        rejectedLayout("""{"type":"column","children":[{"component":"apps","width":"fill","maxRows":"2"}]}""", "maxRows", "paged")
        rejectedLayout("""{"type":"column","children":[{"component":"apps","width":"fill","paged":true,"maxRows":"5"}]}""", "maxRows")
    }

    @Test fun rowSizeAndAlignAreOnlyForARowOfApps() {
        rejectedLayout("""{"type":"column","children":[{"component":"apps","items":"column","weight":1,"width":"fill","rowSize":"large"}]}""", "rowSize")
        rejectedLayout("""{"type":"column","children":[{"component":"apps","items":"column","weight":1,"width":"fill","align":"left"}]}""", "align")
        rejectedLayout("""{"type":"column","children":[{"component":"apps","items":"grid","columns":3,"weight":1,"rowSize":"large"}]}""", "rowSize")
        rejectedLayout("""{"type":"column","children":[{"component":"apps","items":"grid","columns":3,"weight":1,"align":"left"}]}""", "align")
        assertEquals("large", column("""{"component":"apps","items":"column","iconSize":64,"weight":1,"width":"fill","rowSize":"large"}""").layout.children[0].rowSize)
    }

    @Test fun cardsPropertiesAreChecked() {
        column("""{"component":"cards","width":"fill","show":"never","rows":"stack","drop":true,"title":false}""")
        assertEquals(ShowMode.NEVER, column("""{"component":"cards","width":"fill","show":"never"}""").layout.children[0].show)
        rejectedLayout("""{"type":"column","children":[{"component":"cards","width":"fill","show":"sometimes"}]}""", "show")
        rejectedLayout("""{"type":"column","children":[{"component":"cards","width":"fill","rows":"grid"}]}""", "rows")
        rejectedLayout("""{"type":"column","children":[{"component":"cards","width":"fill","drop":"yes"}]}""", "drop")
        rejectedLayout("""{"type":"column","children":[{"component":"cards","width":"fill","title":1}]}""", "title")
    }

    @Test fun twoShowDownComponentsAreRefused() {
        // Only cards has show, and a second cards is refused as a duplicate before the down count runs.
        rejectedLayout(
            """{"type":"column","children":[{"component":"cards","width":"fill","show":"down"},{"component":"cards","id":"c2","width":"fill","show":"down"}]}""",
            "appears more than once",
        )
    }

    @Test fun cardsDropNeedsARowOrColumn() {
        column("""{"type":"row","children":[{"component":"cards","width":700,"drop":true}]}""")
        column("""{"component":"cards","width":"fill","drop":false}""")
        rejectedLayout("""{"type":"stack","children":[{"component":"cards","width":"fill","drop":true}]}""", "drop", "row or column")
        rejectedLayout("""{"type":"stack","children":[{"component":"cards","width":"fill","drop":false}]}""", "drop")
    }

    /** A root column of [columns] columns with [leaves] column spacers each, plus [extra] children of the last one. */
    private fun bigTheme(columns: Int, leaves: Int, last: String = ""): String {
        val spacer = """{"type":"spacer","weight":1}"""
        val column = """{"type":"column","children":[${List(leaves) { spacer }.joinToString(",")}]}"""
        val all = List(columns) { column } + listOfNotNull(last.takeIf { it.isNotEmpty() })
        return """{"schema":1,"id":"classic","name":"Plume Classic","layout":{"type":"column","children":[${all.joinToString(",")}]}}"""
    }

    @Test fun moreThanTwoHundredNodesIsRejected() {
        // 1 root + 15 x 13 + a last column (1 + cards + 2 spacers) = 200 passes; one more spacer is 201.
        val last = """{"type":"column","children":[{"component":"cards","width":"fill"},{"type":"spacer","weight":1},{"type":"spacer","weight":1}%s]}"""
        read(bigTheme(15, 12, last.format("")))
        val text = assertThrows(ThemeException::class.java) { read(bigTheme(15, 12, last.format(",{\"type\":\"spacer\",\"weight\":1}"))) }
        assertTrue(text.message.orEmpty().contains("200"))
    }

    @Test fun aDocumentNestedDeeperThanTwentyFourIsRejectedBeforeParsing() {
        val deep = "{\"a\":".repeat(24) + "1" + "}".repeat(24)
        // Within the limit the walk runs (and refuses the unknown key); beyond it the scan refuses first.
        assertTrue(assertThrows(ThemeException::class.java) { read(deep) }.message.orEmpty().contains("Unknown key"))
        assertTrue(assertThrows(ThemeException::class.java) { read("{\"a\":$deep}") }.message.orEmpty().contains("nested deeper than 24"))
    }

    @Test fun aFileOverSixtyFourKilobytesIsRejected() {
        val bytes = ByteArray(ThemeFile.MAX_FILE + 1) { ' '.code.toByte() }
        assertThrows(ThemeException::class.java) { ThemeFile.parse(bytes, "classic", VOCAB) }
    }

    @Test fun malformedDocumentsAreThemeExceptions() {
        for (text in listOf("", "{", "[]", "\"classic\"", "{} {}", "{\"schema\":1}{\"schema\":1}", "{\"schema\":}")) {
            assertThrows("$text", ThemeException::class.java) { read(text) }
        }
        for (bytes in listOf(byteArrayOf(0xC3.toByte()), byteArrayOf(0xFF.toByte(), 0xFE.toByte()))) {
            assertThrows(ThemeException::class.java) { ThemeFile.parse(bytes, "classic", VOCAB) }
        }
    }

    // Duplicate keys: the JVM org.json (testImplementation, see app/build.gradle.kts) refuses them, so on
    // the JVM a duplicate is ThemeException("not valid JSON"). Android's platform org.json instead keeps
    // the last value and accepts the document, so on device a duplicate key resolves last-wins. The parser
    // cannot tell the two apart once org.json has collapsed the object; theme authors must not rely on
    // duplicates, and this stricter JVM refusal is the behaviour tests enforce.
    @Test fun aControlHoldsNoComponent() {
        rejectedLayout(
            """{"type":"row","action":"openTimer","children":[{"type":"stack","children":[{"component":"cue"}]}]}""",
            "layout.children[0].children[0]", "a control inside a control",
        )
    }

    @Test fun unusedDefinitionsAreValidated() {
        fun withDefs(text: String) = classic().put("components", JSONObject(text))
        rejected(withDefs("""{"u":{"type":"grid"}}"""), "components.u.type")
        rejected(withDefs("""{"u":{"component":"banner"}}"""), "components.u.component")
        rejected(withDefs("""{"u":{"type":"column","children":[{"use":"ghost"}]}}"""), "components.u.children[0].use", "ghost")
        rejected(
            withDefs("""{"inner":{"params":["label"],"type":"text","text":"{param.label}"},"u":{"type":"column","children":[{"use":"inner"}]}}"""),
            "components.u.children[0].use", "label", "missing",
        )
        rejected(
            withDefs("""{"inner":{"params":["label"],"type":"text","text":"{param.label}"},"u":{"type":"column","children":[{"use":"inner","label":"x","bogus":1}]}}"""),
            "components.u.children[0].bogus", "not a parameter",
        )
        rejected(withDefs("""{"u":{"type":"text","text":"a","bogus":1}}"""), "Unknown key components.u.bogus")
        rejected(
            withDefs("""{"u":{"type":"column","children":[{"type":"text","text":"a","bogus":1}]}}"""),
            "Unknown key components.u.children[0].bogus",
        )
    }

    @Test fun unusedDefinitionCyclesAreRefused() {
        rejected(
            classic().put("components", JSONObject("""{"a":{"use":"b"},"b":{"use":"a"}}""")),
            "components: a > b > a",
        )
        rejected(
            classic().put("components", JSONObject("""{"a":{"type":"column","children":[{"use":"a"}]}}""")),
            "components: a > a",
        )
    }

    @Test fun validUnusedDefinitionsAreAccepted() {
        val defs = JSONObject(
            """{"inner":{"params":["label"],"type":"text","text":"{param.label}"},
               "wrapper":{"params":["label"],"use":"inner","label":"{param.label}"},
               "unused":{"type":"column","children":[
                 {"use":"inner","label":"hi"},
                 {"component":"clock","visible":false},
                 {"type":"shape"},
                 {"type":"image","src":"a.png","width":"fill","height":"fill"}]}}""",
        )
        val pack = parse(classic().put("components", defs))
        assertEquals("classic", pack.id)
    }

    private fun withStates(json: String, shared: Map<String, String> = emptyMap(), layout: String? = null): Pack {
        val root = classic().put("states", JSONObject(json))
        if (layout != null) root.put("layout", JSONObject(layout))
        return ThemeFile.parse(root.toString().toByteArray(), "classic", VOCAB, shared = shared)
    }

    private fun statesRefused(json: String, vararg anchors: String) {
        val error = assertThrows(ThemeException::class.java) { withStates(json) }
        val text = error.message.orEmpty()
        for (anchor in anchors) assertTrue("\"$anchor\" in \"$text\"", text.contains(anchor))
    }

    @Test fun aStateReadsPlumeSetting() {
        val pack = withStates("""{"style":{"from":"iconStyle"}}""", mapOf("iconStyle" to "banner"))
        val state = pack.states.single()
        assertEquals("style", state.name)
        assertEquals("iconStyle", state.from)
        assertEquals(listOf("mono", "colour", "banner", "bannermono"), state.values)
        assertEquals(null, state.title)
        assertEquals("banner", pack.values["style"])
    }

    @Test fun sharedStateSourcesTakeTheirDefaultsAndValues() {
        val json = """{
            "style":{"from":"iconStyle"},"size":{"from":"rowSize"},"clock":{"from":"clockSize"},
            "face":{"from":"clockFace"},"wall":{"from":"wallpaper"}
        }"""
        val defaults = withStates(json).values
        assertEquals(mapOf("style" to "mono", "size" to "standard", "clock" to "medium", "face" to "light", "wall" to "other"), defaults)
        val shared = mapOf("iconStyle" to "bannermono", "rowSize" to "largest", "clockSize" to "large",
            "clockFace" to "serif", "wallpaper" to "shows")
        assertEquals(mapOf("style" to "bannermono", "size" to "largest", "clock" to "large", "face" to "serif", "wall" to "shows"),
            withStates(json, shared).values)
        val unknown = mapOf("iconStyle" to "nope", "rowSize" to "huge", "clockSize" to "tiny", "clockFace" to "comic", "wallpaper" to "maybe")
        assertEquals(defaults, withStates(json, unknown).values)
    }

    @Test fun checkFindsAFaultBehindAPlumeSettingValue() {
        val layout = JSONObject("""{"type":"column","children":[{"component":"apps","width":"fill",
            "when":[{"if":{"style":"banner"},"set":{"width":"purple"}}]}]}""")
        val bytes = classic().put("states", JSONObject("""{"style":{"from":"iconStyle"}}""")).put("layout", layout).toString().toByteArray()
        ThemeFile.parse(bytes, "classic", VOCAB) // the start value is fine
        assertThrows(ThemeException::class.java) { ThemeFile.check(bytes, "classic", VOCAB) }
    }

    @Test fun checkReadsEachValueAloneNotTheirCombinations() {
        val layout = JSONObject("""{"type":"column","children":[{"component":"apps","width":"fill",
            "when":[{"if":{"style":"banner","clock":"large"},"set":{"width":"purple"}}]}]}""")
        val states = JSONObject("""{"style":{"from":"iconStyle"},"clock":{"from":"clockSize"}}""")
        val bytes = classic().put("states", states).put("layout", layout).toString().toByteArray()
        // The two values fail only together, which check never tries; each alone passes.
        assertThrows(ThemeException::class.java) {
            ThemeFile.parse(bytes, "classic", VOCAB, shared = mapOf("iconStyle" to "banner", "clockSize" to "large"))
        }
        ThemeFile.check(bytes, "classic", VOCAB)
    }

    @Test fun sharedStateIsTestedLikeAnyStateAndRefusesUnknownValues() {
        val layout = """{"type":"column","children":[{"component":"apps","width":"fill"},
            {"component":"clock","when":[{"if":{"style":"banner"},"set":{"visible":false}}]}]}"""
        val pack = withStates("""{"style":{"from":"iconStyle"}}""", mapOf("iconStyle" to "banner"), layout)
        assertEquals("banner", pack.values["style"])
        val bad = assertThrows(ThemeException::class.java) {
            withStates("""{"style":{"from":"iconStyle"}}""", layout = layout.replace("banner", "purple"))
        }
        assertTrue(bad.message.orEmpty().contains("style"))
    }

    @Test fun aStateFromRefusesValuesSettingFocusUnknownSourceAndRepeats() {
        statesRefused("""{"s":{"from":"iconStyle","values":["a","b"]}}""", "states.s.from", "values")
        statesRefused("""{"s":{"from":"iconStyle","setting":{"title":"T","labels":["a","b"]}}}""", "states.s.from", "setting")
        statesRefused("""{"s":{"from":"iconStyle","focus":true}}""", "states.s.from", "focus")
        statesRefused("""{"s":{"from":"nope"}}""", "states.s.from", "unknown source")
        statesRefused("""{"s":{"from":1}}""", "states.s.from", "string")
        statesRefused("""{"a":{"from":"iconStyle"},"b":{"from":"iconStyle"}}""", "states.b.from", "repeats")
    }

    @Test fun settingOnlyNamesAnotherSettingAndItsValue() {
        val pack = withStates("""{
            "icon":{"values":["a","b"],"setting":{"title":"Icon","labels":["A","B"],
                "only":{"state":"shape","value":"round","label":"Round only"}}},
            "shape":{"values":["round","square"],"setting":{"title":"Shape","labels":["Round","Square"]}}
        }""")
        assertEquals(Only("shape", "round", "Round only"), pack.states.first { it.name == "icon" }.only)
        assertEquals(null, pack.states.first { it.name == "shape" }.only)
    }

    @Test fun settingOnlyNeedsStateValueAndLabel() {
        val base = """{"shape":{"values":["round","square"],"setting":{"title":"Shape","labels":["Round","Square"]}},
            "icon":{"values":["a","b"],"setting":{"title":"Icon","labels":["A","B"],"only":%s}}}"""
        for ((only, key) in listOf(
            """{"value":"round","label":"R"}""" to "state",
            """{"state":"shape","label":"R"}""" to "value",
            """{"state":"shape","value":"round"}""" to "label",
        )) {
            statesRefused(base.format(only), "states.icon.setting.only.$key", "Missing")
        }
    }

    @Test fun settingOnlyRefusesUnknownAndWronglyTypedKeys() {
        val base = """{"shape":{"values":["round","square"],"setting":{"title":"Shape","labels":["Round","Square"]}},
            "icon":{"values":["a","b"],"setting":{"title":"Icon","labels":["A","B"],"only":%s}}}"""
        statesRefused(base.format("""{"state":"shape","value":"round","label":"R","colour":"red"}"""),
            "Unknown key states.icon.setting.only.colour")
        statesRefused(base.format("""["shape","round","R"]"""), "states.icon.setting.only", "must be an object")
        statesRefused(base.format("""{"state":1,"value":"round","label":"R"}"""), "states.icon.setting.only.state", "string")
        statesRefused(base.format("""{"state":"shape","value":1,"label":"R"}"""), "states.icon.setting.only.value", "string")
        statesRefused(base.format("""{"state":"shape","value":"round","label":1}"""), "states.icon.setting.only.label", "string")
    }

    @Test fun settingOnlyStateMustBeAnotherSettingOfTheTheme() {
        val base = """{"shape":{"values":["round","square"],"setting":{"title":"Shape","labels":["Round","Square"]}},
            "plain":{"values":["x","y"]},
            "external":{"from":"iconStyle"},
            "icon":{"values":["a","b"],"setting":{"title":"Icon","labels":["A","B"],"only":%s}}}"""
        statesRefused(base.format("""{"state":"ghost","value":"round","label":"R"}"""),
            "states.icon.setting.only.state", "ghost", "no state")
        statesRefused(base.format("""{"state":"plain","value":"x","label":"R"}"""),
            "states.icon.setting.only.state", "not a setting")
        statesRefused(base.format("""{"state":"external","value":"mono","label":"R"}"""),
            "states.icon.setting.only.state", "not a setting")
        statesRefused(base.format("""{"state":"icon","value":"a","label":"R"}"""),
            "states.icon.setting.only.state", "cannot depend on itself")
    }

    @Test fun settingOnlyValueMustBeOneOfTheOtherSetting() {
        val base = """{"shape":{"values":["round","square"],"setting":{"title":"Shape","labels":["Round","Square"]}},
            "icon":{"values":["a","b"],"setting":{"title":"Icon","labels":["A","B"],"only":%s}}}"""
        statesRefused(base.format("""{"state":"shape","value":"oval","label":"R"}"""),
            "states.icon.setting.only.value", "must be one of")
    }

    @Test fun settingOnlyCannotNameASettingThatCarriesOnly() {
        statesRefused("""{
            "mode":{"values":["a","b"],"setting":{"title":"Mode","labels":["A","B"]}},
            "shape":{"values":["round","square"],"setting":{"title":"Shape","labels":["Round","Square"],
                "only":{"state":"mode","value":"a","label":"Off"}}},
            "icon":{"values":["a","b"],"setting":{"title":"Icon","labels":["A","B"],
                "only":{"state":"shape","value":"round","label":"Off"}}}
        }""", "states.icon.setting.only.state", "shape", "only of its own")
    }

    @Test fun settingOnlyLabelIsAFixedText() {
        val base = """{"shape":{"values":["round","square"],"setting":{"title":"Shape","labels":["Round","Square"]}},
            "icon":{"values":["a","b"],"setting":{"title":"Icon","labels":["A","B"],"only":%s}}}"""
        statesRefused(base.format("""{"state":"shape","value":"round","label":"@missing"}"""),
            "states.icon.setting.only.label", "no string")
        statesRefused(base.format("""{"state":"shape","value":"round","label":""}"""),
            "states.icon.setting.only.label", "1-${ThemeFile.MAX_TEXT}")
        statesRefused(base.format("""{"state":"shape","value":"round","label":"${"x".repeat(201)}"}"""),
            "states.icon.setting.only.label", "1-${ThemeFile.MAX_TEXT}")
    }

    @Test fun screenSourceReadsNormalAndLarge() {
        val json = """{"screen":{"from":"screen"}}"""
        assertEquals(listOf("normal", "large"), withStates(json).states.single().values)
        assertEquals("normal", withStates(json).values["screen"])
        assertEquals("large", withStates(json, mapOf("screen" to "large")).values["screen"])
        assertEquals("normal", withStates(json, mapOf("screen" to "huge")).values["screen"])
    }

    @Test fun actionsCannotChangeAStateFromAPlumeSetting() {
        val layout = """{"type":"column","children":[{"component":"apps","width":"fill"},
            {"type":"shape","width":100,"height":100,"label":"x","action":"%s"}]}"""
        for (action in listOf("set:style=colour", "next:style")) {
            val root = classic().put("states", JSONObject("""{"style":{"from":"iconStyle"}}"""))
                .put("layout", JSONObject(layout.format(action)))
            val error = assertThrows(ThemeException::class.java) {
                ThemeFile.parse(root.toString().toByteArray(), "classic", VOCAB)
            }
            assertTrue(error.message.orEmpty().contains("reads a Plume setting"))
        }
    }

    @Test fun duplicateJsonKeysAreRefusedOnTheJvm() {
        val text = """{"schema":1,"schema":1,"id":"classic","name":"Plume Classic",""" +
            """"layout":{"type":"column","children":[{"component":"cards","width":"fill"}]}}"""
        val error = assertThrows(ThemeException::class.java) { read(text) }
        assertTrue(error.message.orEmpty().contains("valid JSON"))
    }

    @Test fun twentySingleMutationsOfClassicNeverCrash() {
        val text = classicBytes.toString(Charsets.UTF_8)
        val random = Random(9)
        val alphabet = "{}[]\":,#9x \\null"
        repeat(20) {
            val at = random.nextInt(text.length)
            val mutated = text.substring(0, at) + alphabet[random.nextInt(alphabet.length)] + text.substring(at + 1)
            try {
                read(mutated)
            } catch (expected: ThemeException) {
                // A rejected mutation is the contract. Anything else is a crash.
            }
        }
    }

    internal companion object {
        // The real value sets, mirroring MainActivity's ROW_SIZES/ROW_ALIGN/CLOCK_SIZES/CLOCK_STYLES/
        // CARDS_ROWS and TopRow.TOP_KEYS (the app constants do not load on the JVM's stub android.jar;
        // T3 wires them through single-sourced). Names are the app's three app-name modes.
        val VOCAB = Vocab(
            topBarKeys = setOf("wifi", "sources", "apps", "system", "plume", "timer", "power", "recents", "screensaver"),
            rowSizes = setOf("standard", "large", "largest"),
            rowAligns = setOf("left", "centre", "right"),
            clockSizes = setOf(38, 48, 60),
            clockFaces = setOf("light", "bold", "serif"),
            cardsRows = setOf("mixed", "title", "stack"),
            names = setOf("focus", "always", "never"),
        )

        fun classicFile(): File = listOf(
            File("src/main/assets/themes/classic/theme.json"),
            File("app/src/main/assets/themes/classic/theme.json"),
        ).first { it.exists() }

        /** The container, spacer, margin and gravity pairs, with one of each component. */
        fun everyRuleLayout(): String = listOf(
            """{"schema":1,"id":"classic","name":"Plume Classic","layout":{"type":"row","id":"everyRule","padding":[8,12,16,20],"children":[""",
            """{"type":"column","height":"fill","weight":2,"margin":[1,2,3,4],"gravity":"center_vertical","children":[""",
            """{"component":"clock","width":200},""",
            """{"component":"apps","items":"column","width":"fill","weight":3}]},
""",
            """{"type":"stack","weight":1,"height":"fill","children":[""",
            """{"type":"column","width":"fill","height":"fill","children":[""",
            """{"component":"topBar","order":["wifi","apps","plume"],"gravity":"end"},""",
            """{"type":"spacer","weight":1},""",
            """{"component":"cards","width":"fill","show":"down","rows":"title","drop":false,"title":false,"margin":[0,0,24,8]},""",
            """{"type":"spacer","height":12}]},
""",
            """{"component":"cue","gravity":"bottom|end"}]},
""" +
            "]}}",
        ).joinToString("")

        /** The clock's own properties on a dp-sized node. */
        fun everyRuleClockLayout(): String =
            """{"schema":1,"id":"classic","name":"Plume Classic","layout":{"type":"column","children":[""" +
                """{"component":"clock","id":"smallClock","size":38,"face":"bold","margin":[0,16,0,0]},""" +
                """{"component":"cards","width":"fill"}]}}"""

        /** The grid pair: a bounded height through weight. */
        fun everyRuleGridLayout(): String =
            """{"schema":1,"id":"classic","name":"Plume Classic","layout":{"type":"column","children":[""" +
                """{"component":"apps","items":"grid","columns":6,"width":"fill","weight":1,"names":"focus"}]}}"""

        /** The row-of-apps pairs: a dp width under a row, and cross-axis gravity. */
        fun everyRuleRowAppsLayout(): String =
            """{"schema":1,"id":"classic","name":"Plume Classic","layout":{"type":"row","children":[""" +
                """{"component":"apps","id":"rowApps","width":700,"rowSize":"largest","align":"right","gravity":"bottom"}]}}"""
    }
}
