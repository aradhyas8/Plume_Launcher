package dev.plume.theme

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/** The theme parts of the file format: strings, states, components, parts, live values and conditions. */
class ValuesTest {
    private val vocab = ThemeFileTest.VOCAB.copy(icons = setOf("timer", "settings"))

    private fun file(layout: String, top: String = "") = """{"schema":1,"id":"t","name":"T",$top"layout":$layout}"""

    private fun parse(layout: String, top: String = "", settings: Map<String, String> = emptyMap(), locale: String = "en") =
        ThemeFile.parse(file(layout, top).toByteArray(), "t", vocab, settings, locale)

    /** A column of [children] and a cards row, so the theme has something that takes focus. */
    private fun col(children: String) = """{"type":"column","children":[$children,{"component":"cards","width":"fill"}]}"""

    private fun refused(layout: String, top: String = "", vararg anchors: String) {
        val text = assertThrows(layout, ThemeException::class.java) { parse(layout, top) }.message.orEmpty()
        for (anchor in anchors) assertTrue("\"$anchor\" in \"$text\"", text.contains(anchor))
    }

    private fun part(pack: Pack, child: Int = 0) = pack.layout.children[child].part!!

    private fun live(map: Map<String, String>): (String) -> String? = { map[it] }

    private val strings = """"strings":{"en":{"t":"Size","a":"Big","b":"Small"}},"""
    private val sizeState = """"states":{"size":{"values":["big","small"],"setting":{"title":"@t","labels":["@a","@b"]}}},"""
    private val tagDef = """"components":{"tag":{"params":["label","size","shown"],""" +
        """"type":"text","text":"x {param.label}","size":"{param.size}","visible":"{param.shown}"}},"""

    @Test fun aTextsFaceAndItsLayoutWeightAreTwoKeys() {
        val node = parse(col("""{"type":"row","width":"fill","children":[{"type":"text","text":"a","face":"bold","weight":1}]}""")).layout.children[0].children[0]
        assertEquals("bold", node.part!!.face)
        assertEquals(1, node.weight)
        refused(col("""{"type":"text","text":"a","weight":"bold"}"""), "", "layout.children[0].weight")
    }

    @Test fun everyRefusalNamesItsPath() {
        val text = """{"type":"text","text":"a"""
        val manyControls = List(13) { "\"openTimer\"" }.joinToString(",")
        val cases = listOf(
            // text, image, shape, progress
            """{"type":"text"}""" to listOf("Missing layout.children[0].text"),
            "$text\",\"size\":7}" to listOf("layout.children[0].size"),
            "$text\",\"color\":\"#12\"}" to listOf("layout.children[0].color"),
            "$text\",\"src\":\"x\"}" to listOf("layout.children[0].src is not a property of a text"),
            "$text\",\"children\":[]}" to listOf("children: a text has none"),
            "$text\",\"padding\":1}" to listOf("padding: a text is not a container"),
            "$text\",\"lines\":7}" to listOf("lines must be 1-6"),
            """{"type":"image"}""" to listOf("Missing layout.children[0].src"),
            """{"type":"image","src":"icon:nope"}""" to listOf("unknown icon"),
            """{"type":"image","src":"Pic.png"}""" to listOf("layout.children[0].src must be"),
            """{"type":"image","src":"a.png","color":"none","crop":"stretch"}""" to listOf("crop"),
            """{"type":"image","src":"{item.icon}"}""" to listOf("only for inside an item"),
            """{"type":"shape","fill":"none"}""" to listOf("fill cannot be \"none\""),
            """{"type":"shape","fill":["#000000"]}""" to listOf("needs 2-3 colours"),
            """{"type":"shape","shadow":25}""" to listOf("shadow must be 0-24"),
            """{"type":"progress"}""" to listOf("Missing layout.children[0].value"),
            """{"type":"progress","value":2}""" to listOf("value"),
            """{"type":"progress","value":"{clock.time}"}""" to listOf("one live number"),
            """{"type":"progress","value":0.5,"thickness":0}""" to listOf("thickness must be 1-32"),
            // live values
            "$text {weather.icon}\"}" to listOf("a picture, it goes only in src"),
            "$text {zzz}\"}" to listOf("{zzz} is not a live value"),
            "$text {item.name}\"}" to listOf("only for inside an item"),
            // list
            """{"type":"list","source":"inputs"}""" to listOf("Missing layout.children[0].item"),
            """{"type":"list","item":{"type":"stack","children":[$text"}]}}""" to listOf("Missing layout.children[0].source"),
            """{"type":"list","source":"inputs","controls":["openTimer"],"item":{"type":"stack","children":[$text"}]}}""" to listOf("controls is only allowed"),
            """{"type":"list","source":"controls","item":{"type":"stack","children":[$text"}]}}""" to listOf("Missing layout.children[0].controls"),
            """{"type":"list","source":"controls","controls":["set"],"item":{"type":"stack","children":[$text"}]}}""" to listOf("controls[0]"),
            """{"type":"list","source":"controls","controls":["next"],"item":{"type":"stack","children":[$text"}]}}""" to listOf("controls[0]"),
            """{"type":"list","source":"controls","controls":[$manyControls],"item":{"type":"stack","children":[$text"}]}}""" to listOf("needs 1-12 actions"),
            """{"type":"list","source":"controls","controls":["openTimer","openTimer"],"item":{"type":"stack","children":[$text"}]}}""" to listOf("repeats an action"),
            """{"type":"list","source":"inputs","items":"grid","item":{"type":"stack","children":[$text"}]}}""" to listOf("columns is required"),
            """{"type":"list","source":"inputs","items":"column","columns":2,"item":{"type":"stack","children":[$text"}]}}""" to listOf("columns is only allowed"),
            """{"type":"list","source":"inputs","action":"openTimer","item":{"type":"stack","children":[$text"}]}}""" to listOf("not a property of a list"),
            // actions and controls
            "$text\",\"action\":\"boom\"}" to listOf("layout.children[0].action is not an action"),
            """{"type":"shape","action":"openTimer"}""" to listOf("needs a label or a text"),
            """{"type":"row","action":"openTimer","children":[{"type":"shape","action":"openTimer","label":"x"}],"label":"y"}""" to listOf("a control inside a control"),
            "$text\",\"action\":\"set:nope=a\"}" to listOf("no state \"nope\""),
            // looks and conditions
            "$text\",\"alpha\":2}" to listOf("alpha"),
            "$text\",\"x\":1000}" to listOf("layout.children[0].x"),
            "$text\",\"when\":[{\"if\":{\"zzz\":\"a\"},\"set\":{\"alpha\":0.5}}]}" to listOf("when[0].if.zzz is not a state or a live value"),
            "$text\",\"when\":[{\"if\":{\"focused\":true},\"set\":{\"alpha\":0.5}}]}" to listOf("only a control or an item can have focus"),
            "$text\",\"when\":[{\"if\":{\"dark\":true},\"set\":{\"size\":9}}]}" to listOf("when[0].set.size cannot change"),
            "$text\",\"when\":[{\"if\":{\"dark\":\"maybe\"},\"set\":{\"alpha\":0.5}}]}" to listOf("true or false"),
            "$text\",\"when\":[{\"if\":{},\"set\":{\"alpha\":0.5}}]}" to listOf("needs 1-4 tests"),
            "$text\",\"when\":[{\"if\":{\"dark\":true,\"glass\":\"off\",\"timer.left\":\"x\",\"apps.count\":\"1\",\"network.connected\":\"true\"},\"set\":{\"alpha\":0.5}}]}" to listOf("when[0].if needs 1-4 tests"),
            """{"type":"spacer","weight":1,"when":[{"if":{"dark":true},"set":{"alpha":0.5}}]}""" to listOf("only settings can be tested"),
            "$text\",\"when\":[" + List(17) { """{"if":{"dark":true},"set":{"alpha":0.5}}""" }.joinToString(",") + "]}" to listOf("more than 16 entries"),
            // use
            """{"use":"ghost"}""" to listOf("no component \"ghost\""),
        )
        for ((child, anchors) in cases) refused(col(child), "", *anchors.toTypedArray())
    }

    @Test fun topLevelRefusals() {
        val text = """{"type":"text","text":"@nope"}"""
        refused(col(text), "", "no string \"nope\"")
        refused(col("""{"type":"text","text":"a"}"""), """"strings":{"fr":{"a":"b"}},""", "strings needs \"en\"")
        refused(col("""{"type":"text","text":"a"}"""), """"strings":{"en":{"a":"b"},"fr":{"c":"d"}},""", "strings.fr.c is not in \"en\"")
        refused(col(text.replace("@nope", "a")), """"strings":{"en":{"a":"b"},"fr_FR":{"a":"c"}},""", "strings.fr_FR is not a language tag")
        refused(col(text.replace("@nope", "a")), """"strings":{"en":{"Bad":"b"}},""", "strings.en.Bad: the name must match")
        refused(col(text.replace("@nope", "a")), """"strings":{"en":{"a":""}},""", "strings.en.a must be 1-200 characters")
        for ((states, anchor) in listOf(
            """"states":{"focused":{"values":["a","b"]}},""" to "belongs to the engine",
            """"states":{"s":{"values":["a"]}},""" to "needs 2-12 values",
            """"states":{"s":{"values":["a","Bad"]}},""" to "states.s.values[1]",
            """"states":{"s":{"values":["a","a"]}},""" to "repeats a value",
            """"states":{"s":{"values":["a","b"],"setting":{"title":"T","labels":["x"]}}},""" to "one label per value",
            """"states":{"s":{"values":["a","b"],"setting":{"labels":["A","B"]}}},""" to "Missing states.s.setting.title",
            """"states":{"s":{"values":["a","b"],"setting":{"title":"T"}}},""" to "Missing states.s.setting.labels",
        )) refused(col(text.replace("@nope", "a")), states, anchor)
        // Definitions: ids, params, a root with none of type, component or use, a node count that only expansion reaches.
        refused(col("""{"use":"d"}"""), """"components":{"d":{"type":"column","id":"x","children":[{"type":"spacer","weight":1}]}},""", "components.d.id")
        refused(col("""{"use":"d"}"""), """"components":{"d":{"params":["width"],"type":"text","text":"a"}},""", "params[0]")
        refused(col("""{"use":"d"}"""), """"components":{"d":{"text":"a"}},""", "components.d needs exactly one")
        refused(col("""{"use":"d"}"""), """"components":{"d":{"type":"text","text":"a","bogus":1}},""", "Unknown key components.d.bogus")
        refused("""{"type":"column","children":[{"type":"text","text":"a"}]}""", "", "action or a list")
        refused(col("""{"type":"text","text":"a","action":"nextShowList"}""").replace("""{"component":"cards","width":"fill"}""", """{"component":"clock"},{"component":"apps","width":"fill"}"""),
            "", "needs the cards component")
    }

    @Test fun stateAndDefinitionLimitsAreRefused() {
        val ok = """{"type":"text","text":"a"}"""
        val manyStates = List(25) { "\"s$it\":{\"values\":[\"a\",\"b\"]}" }.joinToString(",")
        refused(col(ok), """"states":{$manyStates},""", "more than 24 entries")
        val manySettings = List(13) { "\"s$it\":{\"values\":[\"a\",\"b\"],\"setting\":{\"title\":\"T\",\"labels\":[\"A\",\"B\"]}}" }.joinToString(",")
        refused(col(ok), """"states":{$manySettings},""", "More than 12 states are settings")
        val manyValues = List(13) { "\"v$it\"" }.joinToString(",")
        refused(col(ok), """"states":{"s":{"values":[$manyValues]}},""", "needs 2-12 values")
        val manyDefs = List(65) { "\"d$it\":{\"type\":\"text\",\"text\":\"a\"}" }.joinToString(",")
        refused(col(ok), """"components":{$manyDefs},""", "more than 64 definitions")
        val manyParams = List(17) { "\"p$it\"" }.joinToString(",")
        refused(col(ok), """"components":{"d":{"params":[$manyParams],"type":"text","text":"a"}},""", "more than 16 names")
    }

    @Test fun parametersTakeRawValuesTextOrAreRefused() {
        val pack = parse(col("""{"use":"tag","label":"hi","size":20,"shown":true,"id":"mine","margin":4}"""), tagDef)
        val text = pack.layout.children[0]
        assertEquals("mine", text.name)
        assertTrue(text.fixedId)
        assertEquals(20, text.part!!.size)
        assertEquals(listOf(Piece.Fixed("x hi")), text.part!!.base.text!!.pieces)
        assertEquals(Insets(4, 4, 4, 4), text.margin)
        // A false raw boolean leaves the node out.
        assertEquals(1, parse(col("""{"use":"tag","label":"hi","size":20,"shown":false}"""), tagDef).layout.children.size)
        refused(col("""{"use":"tag","label":"hi","size":20}"""), tagDef, "parameter \"shown\"", "missing")
        refused(col("""{"use":"tag","label":"hi","size":20,"shown":true,"more":1}"""), tagDef, "more is not a parameter")
        refused(col("""{"use":"tag","label":["a"],"size":20,"shown":true}"""), tagDef, "must be a string, number or boolean")
    }

    @Test fun errorsInsideAComponentNameBothPlaces() {
        refused(col("""{"use":"tag","label":"hi","size":300,"shown":true}"""), tagDef,
            """layout.children[0] (component "tag").size""")
    }

    @Test fun aCycleIsRefusedAndShown() {
        val defs = """"components":{"a":{"use":"b"},"b":{"use":"a"}},"""
        refused(col("""{"use":"a"}"""), defs, "components: a > b > a")
        val inside = """"components":{"a":{"type":"column","children":[{"use":"a"}]}},"""
        refused(col("""{"use":"a"}"""), inside, "components: a > a")
    }

    @Test fun expansionLimitsAreCounted() {
        val defs = """"components":{"leaf":{"type":"spacer","weight":1},"box":{"type":"column","children":[""" +
            List(14) { """{"use":"leaf"}""" }.joinToString(",") + """]}},"""
        val boxes = { n: Int -> col(List(n) { """{"use":"box"}""" }.joinToString(",")) }
        parse(boxes(12), defs) // 1 + 12 * 15 + cards = 182
        refused(boxes(14), defs, "more than 200")
        // One item: 12 nodes pass, 13 do not.
        val item = { n: Int -> """{"type":"column","children":[${List(n) { """{"type":"text","text":"{item.name}"}""" }.joinToString(",")}]}""" }
        val apps = { n: Int -> """{"component":"apps","items":"column","width":"fill","weight":1,"item":${item(n)}}""" }
        parse(col(apps(11)))
        refused(col(apps(12)), "", "An item has more than 12 nodes")
        // Glass: 6 shapes outside an item, 1 inside.
        val shapes = { n: Int -> col(List(n) { """{"type":"shape"}""" }.joinToString(",")) }
        parse(shapes(6))
        refused(shapes(7), "", "more than 6 glass")
        refused(col("""{"component":"apps","width":"fill","item":{"type":"stack","children":[{"type":"shape"},{"type":"shape"}]}}"""), "", "An item has more than 1 glass")
        // Pictures that fill both sides.
        val full = """{"type":"image","src":"a.png","width":"fill","height":"fill"}"""
        parse("""{"type":"stack","children":[$full,$full,{"component":"cards","width":"fill"}]}""")
        refused("""{"type":"stack","children":[$full,$full,$full,{"component":"cards","width":"fill"}]}""", "", "More than 2 pictures")
        // View depth.
        val chain = { n: Int -> List(n) { """{"type":"column","children":[""" }.joinToString("") + """{"component":"cards","width":"fill"}""" + "]}".repeat(n) }
        parse(chain(15))
        refused(chain(16), "", "nested deeper than 16")
    }

    @Test fun anItemHoldsNoComponentListOrControl() {
        val text = """{"type":"text","text":"{item.name}"}"""
        val apps = { item: String -> col("""{"component":"apps","width":"fill","item":$item}""") }
        refused(apps("""{"component":"clock"}"""), "", "an item holds no component or list")
        refused(apps("""{"type":"list","source":"inputs","item":$text}"""), "", "an item holds no component or list")
        refused(apps("""{"type":"stack","action":"openTimer","children":[$text]}"""), "", "an item is itself the control")
        refused(col("""{"component":"apps","items":"column","iconSize":64,"width":"fill","weight":1,"item":$text}"""), "", "not allowed with iconSize")
        val pack = parse(apps(text))
        assertTrue(pack.custom)
        assertEquals("text", pack.layout.children[0].item!!.name)
    }

    @Test fun conditionsApplyInOrderAndNeedEveryTest() {
        val pack = parse(col("""{"type":"text","text":"a","when":[
            {"if":{"dark":true},"set":{"text":"b","alpha":0.5}},
            {"if":{"dark":true,"glass":"clear"},"set":{"text":"c"}},
            {"if":{"glass":"clear","dark":false},"set":{"text":"d"}}]}"""))
        val part = part(pack)
        assertEquals(3, part.whens.size)
        val text = { values: Map<String, String> -> part.whens.applyTo(part.base, live(values)).text!!.render { null } }
        assertEquals("a", text(mapOf("dark" to "false")))
        assertEquals("b", text(mapOf("dark" to "true", "glass" to "off")))
        assertEquals("c", text(mapOf("dark" to "true", "glass" to "clear"))) // the later entry wins
        assertEquals("d", text(mapOf("dark" to "false", "glass" to "clear")))
        assertEquals(0.5f, part.whens.applyTo(part.base, live(mapOf("dark" to "true"))).alpha)
        assertNull(part.whens.applyTo(part.base, live(emptyMap())).alpha)
    }

    @Test fun settingsStayInOrderAroundLiveEntries() {
        val layout = col(listOf(
            """{"type":"text","text":"A","when":[
                {"if":{"dark":true},"set":{"color":"#ff0000"}},
                {"if":{"size":"small"},"set":{"color":"#00ff00"}}]}""",
            """{"type":"text","text":"E","when":[
                {"if":{"size":"small"},"set":{"color":"#0000ff"}},
                {"if":{"dark":true},"set":{"color":"#ff0000"}}]}""",
            """{"type":"text","text":"B","when":[
                {"if":{"size":"small"},"set":{"text":"small"}},
                {"if":{"dark":true},"set":{"text":"dark"}}]}""",
            """{"type":"text","text":"C","when":[
                {"if":{"dark":true},"set":{"text":"dark"}},
                {"if":{"size":"small"},"set":{"text":"small"}}]}""",
            """{"type":"shape","when":[
                {"if":{"size":"small"},"set":{"fill":"#111111"}},
                {"if":{"dark":true},"set":{"fill":"#222222"}}]}""",
            """{"type":"shape","when":[
                {"if":{"dark":true},"set":{"fill":"#222222"}},
                {"if":{"size":"small"},"set":{"fill":"#111111"}}]}""",
        ).joinToString(","))
        val small = parse(layout, strings + sizeState, mapOf("size" to "small"))
        val dark = live(mapOf("dark" to "true"))
        fun look(index: Int) = part(small, index).let { it.whens.applyTo(it.base, dark) }
        fun text(index: Int) = look(index).text!!.render { null }
        assertEquals(Tone.Fixed(0xFF00ff00.toInt()), look(0).color) // the later setting wins over the live entry
        assertEquals(Tone.Fixed(0xFFff0000.toInt()), look(1).color)
        assertEquals("dark", text(2))
        assertEquals("small", text(3))
        assertEquals(Fill.Plain(Tone.Fixed(0xFF222222.toInt())), look(4).fill)
        assertEquals(Fill.Plain(Tone.Fixed(0xFF111111.toInt())), look(5).fill)
    }

    @Test fun aHiddenNodeIsStillDroppedWhenSettingsHideIt() {
        val layout = col(listOf(
            """{"type":"text","text":"A","visible":false,"when":[{"if":{"size":"small"},"set":{"visible":false,"color":"#ff0000"}}]}""",
            """{"type":"text","text":"B","when":[{"if":{"size":"small"},"set":{"visible":false}}]}""",
        ).joinToString(","))
        val small = parse(layout, strings + sizeState, mapOf("size" to "small"))
        assertEquals(listOf("cards"), small.layout.children.map { it.name })
        val big = parse(layout, strings + sizeState)
        assertEquals(listOf("text", "cards"), big.layout.children.map { it.name })
    }

    @Test fun settingVisibleStaysInOrderWithALiveVisibleEntry() {
        val layout = col(listOf(
            """{"type":"text","text":"A","when":[
                {"if":{"dark":true},"set":{"visible":true}},
                {"if":{"size":"small"},"set":{"visible":false}}]}""",
        ).joinToString(","))
        val small = parse(layout, strings + sizeState, mapOf("size" to "small"))
        val smallPart = part(small)
        assertFalse(smallPart.whens.applyTo(smallPart.base, live(mapOf("dark" to "true"))).visible!!)
        val big = parse(layout, strings + sizeState)
        val bigPart = part(big)
        assertNull(bigPart.whens.applyTo(bigPart.base, live(emptyMap())).visible)
        assertTrue(bigPart.whens.applyTo(bigPart.base, live(mapOf("dark" to "true"))).visible!!)
    }

    @Test fun settingsDecideSizesAndSwapWholeParts() {
        val layout = col(
            """{"type":"text","text":"A","size":40,"when":[{"if":{"size":"small"},"set":{"size":10}}]},
               {"type":"text","text":"Big","visible":false,"when":[{"if":{"size":"big"},"set":{"visible":true}}]},
               {"type":"text","text":"Mixed","when":[{"if":{"size":"small","dark":true},"set":{"alpha":0.5}}]}""",
        )
        val top = strings + sizeState
        val big = parse(layout, top)
        assertEquals(40, part(big).size)
        assertEquals(listOf("Big", "Mixed"), big.layout.children.dropLast(1).drop(1).map { (it.part!!.base.text!!.pieces[0] as Piece.Fixed).text })
        assertTrue(part(big, 2).whens.isEmpty()) // size is big: the mixed entry is dropped
        val small = parse(layout, top, mapOf("size" to "small"))
        assertEquals(10, part(small).size)
        assertEquals(3, small.layout.children.size) // the hidden one is left out: A, Mixed, cards
        assertEquals(listOf(Pair("dark", "true")), part(small, 1).whens.single().tests.toList()) // the setting test is gone
        assertEquals(mapOf("size" to "small"), small.values)
        assertEquals(State("size", listOf("big", "small"), "Size", listOf("Big", "Small")), small.states.single())
        // An unknown setting or value is ignored.
        assertEquals("big", parse(layout, top, mapOf("size" to "huge", "other" to "x")).values["size"])
    }

    @Test fun aHiddenPartCountsNoComponent() {
        val twoClocks = col(
            """{"component":"clock","visible":false,"when":[{"if":{"size":"big"},"set":{"visible":true}}]},
               {"component":"clock","id":"c2","visible":false,"when":[{"if":{"size":"small"},"set":{"visible":true}}]}""",
        )
        parse(twoClocks, strings + sizeState)
        parse(twoClocks, strings + sizeState, mapOf("size" to "small"))
    }

    @Test fun checkFindsAFaultBehindAnotherSettingValue() {
        val layout = col("""{"type":"text","text":"A","when":[{"if":{"size":"small"},"set":{"size":999}}]}""")
        val bytes = file(layout, strings + sizeState).toByteArray()
        ThemeFile.parse(bytes, "t", vocab) // the start value is fine
        val error = assertThrows(ThemeException::class.java) { ThemeFile.check(bytes, "t", vocab) }
        assertTrue(error.message.orEmpty().contains("size"))
    }

    @Test fun stringsFallBackFromTagToLanguageToEnglish() {
        val top = """"strings":{"en":{"hi":"Hello","bye":"Bye"},"fr":{"hi":"Salut"},"fr-CA":{"hi":"Allo"}},"""
        val hi = { locale: String -> (part(parse(col("""{"type":"text","text":"@hi"}"""), top, locale = locale)).base.text!!.pieces[0] as Piece.Fixed).text }
        assertEquals("Allo", hi("fr-CA"))
        assertEquals("Allo", hi("fr_CA"))
        assertEquals("Salut", hi("fr-BE"))
        assertEquals("Hello", hi("de"))
        assertEquals("Bye", (part(parse(col("""{"type":"text","text":"@bye"}"""), top, locale = "fr")).base.text!!.pieces[0] as Piece.Fixed).text)
    }

    @Test fun templatesRenderLiveValuesAndReportMissingOnes() {
        val pack = parse(col("""{"type":"text","text":"{timer.left} left, {apps.count} apps"}"""))
        val template = part(pack).base.text!!
        assertEquals(listOf("timer.left", "apps.count"), template.live)
        assertEquals("5:00 left, 3 apps", template.render(live(mapOf("timer.left" to "5:00", "apps.count" to "3"))))
        assertNull(template.render(live(mapOf("apps.count" to "3"))))
    }

    @Test fun controlsListsAndItemsReadBack() {
        val pack = parse(
            col(
                """{"type":"row","action":"set:size=small","children":[{"type":"text","text":"Go"}]},
                   {"type":"list","source":"controls","controls":["openTimer","nextShowList"],"items":"grid","columns":2,"gap":8,
                    "item":{"type":"stack","children":[{"type":"image","src":"{item.icon}"},{"type":"text","text":"{item.name}"}]}}""",
            ),
            strings + sizeState,
        )
        val row = pack.layout.children[0]
        assertEquals(Action(Act.SET, "size", "small"), row.part!!.action)
        val list = pack.layout.children[1]
        assertEquals(Source.CONTROLS, list.part!!.source)
        assertEquals(listOf(Act.TIMER, Act.NEXT_SHOWS), list.part!!.controls)
        assertEquals(Items.GRID, list.items)
        assertEquals(2, list.columns)
        assertEquals(8, list.gap)
        assertEquals(2, list.item!!.children.size)
        assertFalse(list.item!!.fixedId)
    }

    @Test fun shippedThemesBuildNoParts() {
        val themes = ThemeFileTest.classicFile().parentFile.parentFile.listFiles()!!.filter { it.isDirectory }
        assertTrue(themes.size >= 4)
        for (dir in themes) {
            val pack = readPack(java.io.File(dir, "theme.json").readBytes(), dir.name)
            assertFalse(dir.name, pack.custom)
            assertTrue(dir.name, pack.states.isEmpty())
            fun check(node: Node) {
                assertNull(node.part)
                assertNull(node.item)
                node.children.forEach(::check)
            }
            check(pack.layout)
        }
    }
}
