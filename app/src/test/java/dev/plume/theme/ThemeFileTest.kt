package dev.plume.theme

import java.io.File
import kotlin.random.Random
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemeFileTest {
    private val classicBytes by lazy {
        listOf(
            File("src/main/assets/themes/classic/theme.json"),
            File("app/src/main/assets/themes/classic/theme.json"),
        ).first { it.exists() }.readBytes()
    }

    private fun classic() = JSONObject(classicBytes.toString(Charsets.UTF_8))

    private fun parse(json: JSONObject, folder: String = "classic"): Parsed =
        ThemeFile.parse(json.toString(), folder)

    private fun withLayout(layout: String): JSONObject = classic().put("layout", JSONObject(layout))

    private fun rejects(json: JSONObject, folder: String = "classic") {
        assertThrows(ThemeException::class.java) { parse(json, folder) }
    }

    private fun rejectsLayout(layout: String) = rejects(withLayout(layout))

    private fun layoutOf(parsed: Parsed) = parsed.theme.layout

    @Test fun classicPackParsesToTodaysHome() {
        val parsed = ThemeFile.parse(classicBytes, "classic")
        val theme = parsed.theme
        assertEquals(0, parsed.dropped)
        assertEquals(1, theme.schema)
        assertEquals(1, theme.engine)
        assertEquals("classic", theme.id)
        assertEquals("Plume Classic", theme.name)
        assertEquals(Option.entries.toSet(), theme.options)

        val root = theme.layout
        assertEquals(NodeType.COLUMN, root.type)
        assertEquals(Insets(27, 48, 32, 48), root.padding)
        assertEquals(4, root.children.size)

        val dock = root.children[0]
        assertEquals(NodeType.DOCK, dock.type)
        assertEquals(Anchor.TOP, dock.anchor)
        assertEquals(Size.WRAP, dock.size)
        assertEquals(listOf(Component.CLOCK, Component.TOP_BAR, Component.CUE), dock.children.map { it.component })
        assertEquals(Gravity.START, dock.children[0].gravity)
        assertEquals(Gravity.END, dock.children[1].gravity)
        assertEquals(Gravity.TOP_CENTER, dock.children[2].gravity)

        assertEquals(NodeType.SPACER, root.children[1].type)
        assertEquals(1f, root.children[1].weight, 0f)

        val apps = root.children[2]
        assertEquals(Component.APPS, apps.component)
        assertEquals(Items.ROW, apps.items)
        assertEquals(PerRow(pref = "row_size"), apps.perRow)

        val cards = root.children[3]
        assertEquals(Component.CARDS, cards.component)
        assertEquals(PerRow(count = 4), cards.perRow)
        assertEquals(Show(ShowMode.ALWAYS, "row_show"), cards.show)
        assertTrue(cards.title)

        val light = theme.styles.light
        assertEquals(0xFFF3F5F7.toInt(), light.ground)
        assertEquals(0xFF111214.toInt(), light.text)
        assertEquals(listOf(0xF0E2E5E9.toInt(), 0xF0D8DCE1.toInt()), light.cardRest)
        assertEquals(0x17FFFFFF, light.rimTop)
        assertEquals(0.3f, light.bannerDim, 0f)

        val face = theme.styles.type
        assertEquals(48, face.clockSize)
        assertEquals("light", face.clockFace)
        assertEquals("medium", face.appsTitleFace)
        assertEquals(13, face.tileLabelSize)
        assertEquals(Space(16, 10), theme.styles.space)
        assertEquals(Shape(8, 8, 24, 22), theme.styles.shape)
        assertEquals(1.08f, theme.styles.focus.lift, 0f)
        assertEquals(160, theme.styles.focus.duration)

        assertEquals(56, theme.styles.glass.frosted.tintRest)
        assertTrue(theme.styles.glass.frosted.grain)
        assertEquals(1.1f, theme.styles.glass.clear.lens, 0f)
        assertFalse(theme.styles.glass.clear.grain)
        assertEquals(38, theme.styles.glass.clear.shade)
    }

    @Test fun eightDigitColoursKeepTheirAlpha() {
        val json = classic()
        json.getJSONObject("styles").getJSONObject("palette").getJSONObject("light").put("ground", "#80112233")
        assertEquals(0x80112233.toInt(), parse(json).theme.styles.light.ground)
    }

    @Test fun railShapedLayoutReadsSidebarDockAndWeights() {
        val parsed = parse(withLayout("""
            {"type":"row","padding":[24,28,28,28],"children":[
              {"type":"sidebar","edge":"start","size":300,"children":[
                {"component":"clock","size":"wrap"},
                {"component":"apps","items":"column","weight":1}]},
              {"type":"column","weight":1,"children":[
                {"type":"dock","anchor":"top","size":"wrap","children":[
                  {"component":"topBar","gravity":"start"}]},
                {"type":"spacer","weight":1},
                {"component":"cards","items":"row","perRow":3,"title":true},
                {"type":"spacer","size":12},
                {"type":"dock","anchor":"bottom","size":"wrap","children":[
                  {"component":"cue","gravity":"end"}]}]}]}
        """.trimIndent()))
        val root = layoutOf(parsed)
        assertEquals(NodeType.ROW, root.type)
        val rail = root.children[0]
        assertEquals(NodeType.SIDEBAR, rail.type)
        assertEquals(Edge.START, rail.edge)
        assertEquals(sizeOf(300), rail.size)
        assertEquals(Items.COLUMN, rail.children[1].items)
        assertEquals(1f, rail.children[1].weight, 0f)
        val main = root.children[1]
        assertEquals(1f, main.weight, 0f)
        assertEquals(Anchor.BOTTOM, main.children[4].anchor)
        assertEquals(Gravity.END, main.children[4].children[0].gravity)
        assertEquals(PerRow(count = 3), main.children[2].perRow)
    }

    @Test fun wallShapedLayoutReadsGridAndDown() {
        val parsed = parse(withLayout("""
            {"type":"column","padding":[24,40,24,40],"children":[
              {"type":"dock","anchor":"top","size":"wrap","children":[
                {"component":"clock","gravity":"start"},
                {"component":"topBar","gravity":"end"},
                {"component":"cue","gravity":"top|center"}]},
              {"component":"apps","items":"grid","perRow":6,"weight":1},
              {"component":"cards","items":"row","perRow":6,"title":true,"show":"down"}]}
        """.trimIndent()))
        val root = layoutOf(parsed)
        assertEquals(Items.GRID, root.children[1].items)
        assertEquals(PerRow(count = 6), root.children[1].perRow)
        assertEquals(1f, root.children[1].weight, 0f)
        assertEquals(Show(ShowMode.DOWN), root.children[2].show)
        assertEquals(PerRow(count = 6), root.children[2].perRow)
    }

    @Test fun defaultsFillInForOmittedOptionalFields() {
        val parsed = parse(withLayout("""{"type":"column","children":[{"component":"clock"}]}"""))
        val clock = layoutOf(parsed).children[0]
        assertEquals(Size.WRAP, clock.size)
        assertEquals(0f, clock.weight, 0f)
        assertEquals(Insets.ZERO, clock.padding)
        assertEquals(Insets.ZERO, clock.margin)
        assertEquals(Gravity.START, clock.gravity)
        val cards = parse(withLayout("""{"type":"column","children":[{"component":"cards"}]}"""))
            .theme.layout.children[0]
        assertEquals(Items.ROW, cards.items)
        assertEquals(PerRow(), cards.perRow)
        assertTrue(cards.title)
        assertEquals(Show(), cards.show)
    }

    @Test fun anUnknownContainerDropsItsSubtreeAndIsCounted() {
        val parsed = parse(withLayout("""
            {"type":"column","children":[
              {"type":"mystery","children":[{"component":"apps"}]},
              {"component":"clock"}]}
        """.trimIndent()))
        assertEquals(1, parsed.dropped)
        assertEquals(listOf(Component.CLOCK), layoutOf(parsed).children.map { it.component })
    }

    @Test fun unknownTopLevelAndLayoutKeysAreIgnored() {
        val json = classic().put("future", JSONObject().put("a", 1))
        val layout = json.getJSONObject("layout").put("futureField", true)
        layout.getJSONArray("children").getJSONObject(0).put("futureField", true)
        parse(json)
    }

    @Test fun emptyOptionsAreLegalWhenNothingUsesAPref() {
        val json = classic().put("options", JSONArray())
        json.put("layout", JSONObject("""{"type":"column","children":[{"component":"clock"}]}"""))
        assertEquals(emptySet<Option>(), parse(json).theme.options)
    }

    @Test fun schemaAndEngineMustBeUnderstood() {
        rejects(classic().put("schema", 2))
        rejects(classic().put("schema", 0))
        rejects(classic().put("engine", 2))
        rejects(classic().also { it.remove("engine") })
        rejects(classic().also { it.remove("schema") })
    }

    @Test fun idsNamesAndOptionsAreChecked() {
        rejects(classic().put("id", "Classic"))
        rejects(classic().put("id", "classic"), folder = "rail")
        rejects(classic().put("name", ""))
        rejects(classic().put("name", "x".repeat(65)))
        rejects(classic().put("options", JSONArray().put("unknownOption")))
        rejects(classic().put("options", JSONArray().put("rowSize").put("rowSize")))
    }

    @Test fun everyTopLevelKeyIsRequired() {
        for (key in listOf("schema", "engine", "id", "name", "options", "styles", "layout")) {
            rejects(classic().also { it.remove(key) })
        }
    }

    @Test fun malformedJsonIsAThemeException() {
        for (text in listOf("", "{", "[]", "{\"schema\":1}", "{} {}", "{\"schema\":1}{\"engine\":1}")) {
            assertThrows(ThemeException::class.java) { ThemeFile.parse(text, "classic") }
        }
    }

    @Test fun coloursMustBeRgbOrArgb() {
        for (bad in listOf("#12345", "FFFFFF", "#GGGGGG", "#1234567")) {
            val json = classic()
            json.getJSONObject("styles").getJSONObject("palette").getJSONObject("light").put("text", bad)
            rejects(json)
        }
        rejects(classic().put("name", 12))
    }

    @Test fun styleNumbersMustBeInRange() {
        fun style(block: String, key: String, value: Any): JSONObject {
            val json = classic()
            json.getJSONObject("styles").getJSONObject(block).put(key, value)
            return json
        }
        rejects(style("type", "clockSize", 0))
        rejects(style("type", "clockSize", "48"))
        rejects(style("type", "clockFace", "rounded"))
        rejects(style("type", "appsTitleFace", "serif"))
        rejects(style("space", "gridGap", -1))
        rejects(style("shape", "tileRadius", 961))
        rejects(style("focus", "lift", 0.1))
        rejects(style("focus", "duration", 1001))
        rejects(style("focus", "sheenAlpha", 1.5))

        val json = classic()
        json.getJSONObject("styles").getJSONObject("glass").getJSONObject("frosted").put("dim", 2)
        rejects(json)
        val grain = classic()
        grain.getJSONObject("styles").getJSONObject("glass").getJSONObject("clear").put("grain", "yes")
        rejects(grain)
    }

    @Test fun aNodeNeedsExactlyOneOfTypeAndComponent() {
        rejectsLayout("""{"type":"column","children":[{"type":"row","component":"clock"}]}""")
        rejectsLayout("""{"type":"column","children":[{}]}""")
        rejectsLayout("""{"type":"column","children":[{"type":""}]}""")
    }

    @Test fun unknownComponentIsAnErrorAndUnknownTypeIsADrop() {
        rejectsLayout("""{"type":"column","children":[{"component":"banner"}]}""")
        val parsed = parse(withLayout("""{"type":"column","children":[{"type":"wrapped"},{"component":"clock"}]}"""))
        assertEquals(1, parsed.dropped)
        assertEquals(1, layoutOf(parsed).children.size)
    }

    @Test fun aContainerNeedsChildrenAndALeafCannotHaveThem() {
        rejectsLayout("""{"type":"column"}""")
        rejectsLayout("""{"type":"column","children":[]}""")
        rejectsLayout("""{"type":"column","children":[{"component":"clock","children":[{"component":"apps"}]}]}""")
        rejectsLayout("""{"type":"column","children":[{"type":"spacer","children":[{"component":"clock"}]}]}""")
    }

    @Test fun aContainerAboveSixteenChildrenIsRejected() {
        val children = (0 until 17).joinToString(",") { "{\"type\":\"spacer\"}" }
        rejectsLayout("""{"type":"column","children":[$children]}""")
    }

    @Test fun moreThanSixtyFourNodesIsRejected() {
        val root = JSONObject().put("type", "column")
        val columns = JSONArray()
        repeat(8) {
            val column = JSONObject().put("type", "column")
            val leaves = JSONArray()
            repeat(7) { leaves.put(JSONObject().put("type", "spacer")) }
            column.put("children", leaves)
            columns.put(column)
        }
        root.put("children", columns)
        rejects(classic().put("layout", root))
    }

    @Test fun componentsAppearAtMostOnce() {
        rejectsLayout("""{"type":"column","children":[{"component":"clock"},{"component":"clock"}]}""")
        rejectsLayout("""{"type":"column","children":[{"type":"dock","children":[{"component":"cue"}]},{"component":"clock"},{"type":"dock","children":[{"component":"cue"}]}]}""")
    }

    @Test fun cueMustSitInADock() {
        rejectsLayout("""{"type":"column","children":[{"component":"clock"},{"component":"cue"}]}""")
        rejectsLayout("""{"type":"row","children":[{"component":"clock"},{"component":"cue"}]}""")
        rejectsLayout("""{"type":"grid","children":[{"component":"clock"},{"component":"cue"}]}""")
        rejectsLayout("""{"type":"sidebar","children":[{"component":"clock"},{"component":"cue"}]}""")
        rejectsLayout("""{"component":"cue"}""")
    }

    @Test fun aThemeNeedsOneFocusableComponent() {
        rejectsLayout("""{"type":"dock","children":[{"component":"cue"}]}""")
    }

    @Test fun prefValuesNeedTheirOption() {
        val json = classic()
        val options = JSONArray()
        for (i in 0 until json.getJSONArray("options").length()) {
            val option = json.getJSONArray("options").getString(i)
            if (option != "rowSize" && option != "rowShow") options.put(option)
        }
        json.put("options", options)
        rejects(json)
    }

    @Test fun prefValuesAreLimitedToTheirField() {
        rejectsLayout("""{"type":"column","children":[{"component":"apps","perRow":"pref:row_show"},{"component":"clock"}]}""")
        rejectsLayout("""{"type":"column","children":[{"component":"cards","show":"pref:row_size"},{"component":"clock"}]}""")
        rejectsLayout("""{"type":"column","children":[{"component":"apps","perRow":"pref:names"},{"component":"clock"}]}""")
    }

    @Test fun itemModesAndCountsAreChecked() {
        rejectsLayout("""{"type":"column","children":[{"component":"cards","items":"column"},{"component":"clock"}]}""")
        rejectsLayout("""{"type":"column","children":[{"component":"apps","items":"stack"},{"component":"clock"}]}""")
        rejectsLayout("""{"type":"column","children":[{"component":"apps","perRow":0},{"component":"clock"}]}""")
        rejectsLayout("""{"type":"column","children":[{"component":"apps","perRow":9},{"component":"clock"}]}""")
        rejectsLayout("""{"type":"column","children":[{"component":"cards","show":"sometimes"},{"component":"clock"}]}""")
    }

    @Test fun sizesInsetsWeightsAndGridValuesAreBounded() {
        rejectsLayout("""{"type":"column","children":[{"component":"clock","size":961}]}""")
        rejectsLayout("""{"type":"column","children":[{"component":"clock","size":null}]}""")
        rejectsLayout("""{"type":"column","children":[{"component":"clock","padding":[1,2,3]}]}""")
        rejectsLayout("""{"type":"column","children":[{"component":"clock","margin":[1,2,3,4,5]}]}""")
        rejectsLayout("""{"type":"column","children":[{"component":"clock","padding":[0,0,0,-1]}]}""")
        rejectsLayout("""{"type":"column","children":[{"component":"clock","weight":101}]}""")
        rejectsLayout("""{"type":"column","children":[{"component":"clock","gravity":"up"}]}""")
        rejectsLayout("""{"type":"column","children":[{"type":"dock","anchor":"left","children":[{"component":"clock"}]}]}""")
        rejectsLayout("""{"type":"row","children":[{"type":"sidebar","edge":"top","children":[{"component":"clock"}]}]}""")
        rejectsLayout("""{"type":"column","children":[{"type":"grid","columns":9,"children":[{"component":"clock"}]}]}""")
        rejectsLayout("""{"type":"column","children":[{"type":"grid","columns":0,"children":[{"component":"clock"}]}]}""")
    }

    @Test fun aDocumentNestedDeeperThanEightIsRejectedBeforeParsing() {
        val deep = "{".repeat(9) + "\"a\":1" + "}".repeat(9)
        assertThrows(ThemeException::class.java) { ThemeFile.parse(deep, "classic") }
    }

    @Test fun aFileOverSixtyFourKilobytesIsRejected() {
        val bytes = ByteArray(ThemeRules.MAX_FILE + 1) { ' '.code.toByte() }
        assertThrows(ThemeException::class.java) { ThemeFile.parse(bytes, "classic") }
    }

    @Test fun twentySingleMutationsOfClassicNeverCrash() {
        val text = classicBytes.toString(Charsets.UTF_8)
        val random = Random(9)
        val alphabet = "{}[]\":,#9x \\null"
        repeat(20) { index ->
            val at = random.nextInt(text.length)
            val mutated = text.substring(0, at) + alphabet[random.nextInt(alphabet.length)] + text.substring(at + 1)
            try {
                ThemeFile.parse(mutated, "classic")
            } catch (expected: ThemeException) {
                // A rejected mutation is the contract. Anything else is a crash.
            }
        }
    }

    @Test fun aConstructedThemeIsValidatedNotTrusted() {
        val theme = parse(classic()).theme
        assertThrows(ThemeException::class.java) {
            ThemeRules.validate(theme.copy(name = ""), "classic")
        }
        assertThrows(ThemeException::class.java) {
            ThemeRules.validate(theme.copy(layout = theme.layout.copy(type = NodeType.SPACER)), "classic")
        }
    }
}