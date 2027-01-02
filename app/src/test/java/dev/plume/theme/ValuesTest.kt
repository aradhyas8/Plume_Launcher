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

    @Test fun aTextTakesASecondSmallerSize() {
        val text = { more: String -> col("""{"type":"text","text":"a","lines":2,$more}""") }
        assertNull(part(parse(text(""""size":40"""))).small)
        part(parse(text(""""size":[240,8]"""))).let { assertEquals(listOf(240, 8, 2), listOf(it.size, it.small, it.lines)) }
        for ((size, anchor) in listOf("[40]" to "size needs [large, small]", "[40,30,20]" to "size needs [large, small]", "[20,40]" to "size: the first size must be the larger one",
            "[20,20]" to "size: the first size must be the larger one", "[241,20]" to "size[0] must be 8-240", "[20,7]" to "size[1] must be 8-240",
            "[20,9.5]" to "size[1] must be a whole number", "\"big\"" to "size must be a whole number")) refused(text(""""size":$size"""), "", "layout.children[0].$anchor")
        refused(text(""""size":[40,20],"fit":"scroll""""), "", "layout.children[0].fit cannot be \"scroll\"")
        val pack = parse(text(""""size":40,"when":[{"if":{"size":"small"},"set":{"size":[30,20]}}]"""), strings + sizeState, mapOf("size" to "small"))
        assertEquals(30 to 20, part(pack).run { size to small })
        refused(text(""""size":40,"when":[{"if":{"dark":true},"set":{"size":[30,20]}}]"""), "", "when[0].set.size cannot change")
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

    private fun area(values: String, more: String = "") = """"states":{"area":{"values":[$values],"focus":true$more}},"""

    @Test fun aStateFollowsFocusBetweenNodes() {
        val layout = { more: String -> """{"type":"row","children":[{"type":"column","id":"side","children":[$go]$more},{"type":"text","id":"go","text":"Go","action":"openTimer"},
            {"type":"text","id":"plain","text":"a","when":[{"if":{"area":"cards"},"set":{"alpha":0}}]},{"type":"stack","id":"inner","weight":1,"children":[{"component":"cards","width":"fill",
            "item":{"type":"stack","id":"card","width":9,"children":[{"type":"text","text":"a"}]}},{"type":"list","id":"dots","source":"inputs","item":$box}]}]}""" }
        val pack = parse(layout(""), area(""""cards","side","go","inner","dots""""))
        assertTrue(pack.states.single().focus)
        assertEquals(mapOf("area" to "cards"), pack.values)
        assertEquals(mapOf("area" to "cards"), part(pack, 2).whens.single().tests)
        assertFalse(parse(layout(""), """"states":{"area":{"values":["cards","b"],"focus":false}},""").states.single().focus)
        for (id in listOf("nope", "plain", "card", "row", "apps")) refused(layout(""), area(""""cards","$id""""), "states.area.values[1]: no component, control, list", "\"$id\"")
        refused(layout(""), area(""""cards","side"""").replace("true", "1"), "states.area.focus must be a boolean")
        refused(layout(""), area(""""cards","side"""", ""","setting":{"title":"T","labels":["a","b"]}"""), "states.area.focus: a state that follows focus cannot be a setting")
        for (action in listOf("set:area=side", "next:area")) refused(layout("").replace("openTimer", action), area(""""cards","side""""), "layout.children[1].action: the state \"area\" follows focus")
        refused(layout("").replace("\"area\":\"cards\"", "\"area\":\"zzz\""), area(""""cards","side""""), "if.area must be one of")
    }

    @Test fun aStateMayFollowFocusToWhatASettingLeavesOut() {
        val hidden = { set: String -> """"when":[{"if":{"size":"small"},"set":{$set}}]""" }
        val layout = """{"type":"stack","children":[{"component":"cards","width":"fill"},
            {"type":"column","id":"side","children":[$go,{"use":"bar"},{"type":"row","id":"deep","children":[$go]}],${hidden(""""visible":false""")}}]}"""
        val top = strings + """"components":{"bar":{"type":"stack","children":[{"component":"topBar"}]}},"states":{"size":{"values":["big","small"],"setting":{"title":"@t","labels":["@a","@b"]}},
            "area":{"values":["cards","side","deep","topBar"],"focus":true}},"""
        ThemeFile.check(file(layout, top).toByteArray(), "t", vocab)
        assertEquals(1, parse(layout, top, mapOf("size" to "small")).layout.children.size)
        refused(layout, top.replace("\"deep\"", "\"gone\""), "states.area.values[2]")
    }

    @Test(timeout = 5000) fun aPartLeftOutWithDefinitionsUsedTwiceEachIsReadOnce() {
        val defs = (0 until 40).joinToString(",") { """"d$it":{"type":"row","children":[{"use":"d${it + 1}"},{"use":"d${it + 1}"}]}""" } + ""","d40":{"component":"topBar"}"""
        val layout = """{"type":"stack","children":[{"component":"cards","width":"fill"},{"type":"row","visible":false,"children":[{"use":"d0"}]}]}"""
        assertEquals(1, parse(layout, """"components":{$defs},"states":{"area":{"values":["cards","topBar"],"focus":true}},""").layout.children.size)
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
        // One item: 13 nodes pass, 14 do not.
        val item = { n: Int -> """{"type":"column","children":[${List(n) { """{"type":"text","text":"{item.name}"}""" }.joinToString(",")}]}""" }
        val apps = { n: Int -> """{"component":"apps","items":"column","width":"fill","weight":1,"item":${item(n)}}""" }
        parse(col(apps(12)))
        refused(col(apps(13)), "", "An item has more than 13 nodes")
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

    @Test fun aContainerCanCutItsCorners() {
        val box = { radius: String -> """{"type":"stack",$radius"children":[{"type":"text","text":"a"}]}""" }
        assertEquals(20, parse(col(box(""""radius":20,"""))).layout.children[0].part!!.radius)
        assertNull("a plain container stays without a part", parse(col(box(""))).layout.children[0].part)
        refused(col(box(""""radius":481,""")), "", "layout.children[0].radius must be 0-480")
        refused(col("""{"component":"apps","width":"fill","item":${box(""""radius":20,""")}}"""), "", "item.radius: an item's outermost node")
        parse(col("""{"type":"row","radius":12,"children":[{"type":"text","text":"a"}]}"""))
        parse(col("""{"type":"column","radius":12,"children":[{"type":"text","text":"a"}]}"""))
        parse(col("""{"component":"apps","width":"fill","item":{"type":"stack","children":[${box(""""radius":20,""")}]}}"""))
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

    @Test fun menusInputNamesAndStartedShowsAreLiveValues() {
        val text = parse(col("""{"type":"text","text":"{menu.open} {inputs.names}","when":[{"if":{"menu.open":true},"set":{"alpha":0.5}}]}"""))
        val template = part(text).base.text!!
        assertEquals(listOf("menu.open", "inputs.names"), template.live)
        assertEquals("true HDMI 1, HDMI 2", template.render(live(mapOf("menu.open" to "true", "inputs.names" to "HDMI 1, HDMI 2"))))
        assertNull(template.render(live(mapOf("menu.open" to "true"))))
        assertEquals(mapOf("menu.open" to "true"), part(text).whens.single().tests)
        val showItem = """{"type":"text","text":"{item.started}","when":[{"if":{"item.started":"true"},"set":{"alpha":0.5}}]}"""
        val cardsItem = parse(cards(""""title":false""", showItem)).layout.children[0].item!!
        assertEquals(listOf("item.started"), cardsItem.part!!.base.text!!.live)
        assertEquals(mapOf("item.started" to "true"), cardsItem.part!!.whens.single().tests)
        parse(dots("", showItem))
        refused(col("""{"type":"text","text":"{item.started}"}"""), "", "only for inside an item")
        refused(col("""{"component":"apps","width":"fill","item":{"type":"text","text":"{item.started}"}}"""), "", "only for inside an item of cards or shows")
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

    @Test fun timerActionsReadBackAndStayOutOfControlLists() {
        fun action(text: String) = part(parse(col("""{"type":"text","text":"Go","action":"$text"}"""))).action
        assertEquals(Action(Act.START_TIMER, value = "5"), action("startTimer:5"))
        assertEquals(Action(Act.START_TIMER, value = "600"), action("startTimer:600"))
        assertEquals(Action(Act.ADD_TIMER, value = "1"), action("addTimer:1"))
        assertEquals(Action(Act.ADD_TIMER, value = "60"), action("addTimer:60"))
        assertEquals(Action(Act.TOGGLE_TIMER), action("toggleTimer"))
        assertEquals(Action(Act.STOP_TIMER), action("stopTimer"))
        assertEquals(Action(Act.CUSTOM_TIMER), action("customTimer"))
        for (bad in listOf("startTimer", "startTimer:0", "startTimer:601", "startTimer:5.0", "startTimer:", "addTimer:0", "addTimer:61", "addTimer:-1", "addTimer:x")) {
            refused(col("""{"type":"text","text":"Go","action":"$bad"}"""), "", "layout.children[0].action")
        }
        for (name in listOf("toggleTimer", "stopTimer", "customTimer", "startTimer:5", "addTimer:5")) {
            refused(col("""{"type":"list","source":"controls","controls":["$name"],"item":{"type":"stack","children":[{"type":"text","text":"a"}]}}"""), "", "controls[0]")
        }
    }

    @Test fun musicIsLiveAndItsActionsStayOutOfControlLists() {
        val pack = parse(col(
            """{"type":"row","children":[
                {"type":"text","text":"{media.title} {media.artist} {media.state} {media.progress}","when":[{"if":{"media.state":"playing"},"set":{"alpha":0.5}}]},
                {"type":"image","src":"{media.cover}"},
                {"type":"progress","value":"{media.progress}"}]}""",
        ))
        val row = pack.layout.children[0]
        val text = row.children[0].part!!
        assertEquals(listOf("media.title", "media.artist", "media.state", "media.progress"), text.base.text!!.live)
        assertEquals(mapOf("media.state" to "playing"), text.whens.single().tests)
        assertEquals(listOf("media.cover"), row.children[1].part!!.base.src!!.live)
        assertEquals(listOf("media.progress"), row.children[2].part!!.base.value!!.live)
        refused(col("""{"type":"text","text":"{media.cover}"}"""), "", "a picture, it goes only in src")
        refused(col("""{"type":"progress","value":"{media.title}"}"""), "", "one live number")
        refused(col("""{"type":"text","text":"{media.unknown}"}"""), "", "not a live value")
        fun action(text: String) = part(parse(col("""{"type":"text","text":"Go","action":"$text"}"""))).action
        assertEquals(Action(Act.TOGGLE_MEDIA), action("toggleMedia"))
        assertEquals(Action(Act.PREVIOUS_MEDIA), action("previousMedia"))
        assertEquals(Action(Act.NEXT_MEDIA), action("nextMedia"))
        for (name in listOf("toggleMedia", "previousMedia", "nextMedia")) {
            refused(col("""{"type":"list","source":"controls","controls":["$name"],"item":{"type":"stack","children":[{"type":"text","text":"a"}]}}"""), "", "controls[0]")
        }
    }

    @Test fun timerStateIsALiveValue() {
        val pack = parse(col("""{"type":"text","text":"{timer.state}","when":[{"if":{"timer.state":"running"},"set":{"alpha":0.5}}]}"""))
        assertEquals(listOf("timer.state"), part(pack).base.text!!.live)
        assertEquals(mapOf("timer.state" to "running"), part(pack).whens.single().tests)
    }

    // ---- motion, layers, shows, baked pictures, panels ----

    /** As [col] with apps, for a theme without cards. */
    private fun noCards(children: String) = """{"type":"column","children":[$children,{"component":"apps","width":"fill"}]}"""

    /** A stack of [children] and a cards row, where a panel may stand. */
    private fun stack(children: String) = """{"type":"stack","children":[$children,{"component":"cards","width":"fill"}]}"""

    private val box = """{"type":"stack","width":100,"height":"fill","children":[{"type":"text","text":"{item.name}"}]}"""
    private val go = """{"type":"text","text":"Go","action":"close"}"""

    private fun cards(more: String, item: String = box) = """{"type":"column","children":[{"component":"cards","width":"fill","item":$item,$more}]}"""

    private fun dots(more: String, item: String = box) = col("""{"type":"list","source":"shows","item":$item,$more}""")

    @Test fun motionTakesAnObjectOrAName() {
        val top = """"motions":{"soft":{"spring":12,"delay":40},"slow":{"duration":600,"ease":"inOut"}},"""
        val motion = { json: String -> part(parse(col("""{"type":"shape","motion":$json}"""), top)).motion }
        for ((json, want) in listOf(
            "{}" to Motion(),
            "\"soft\"" to Motion(spring = 12f, delay = 40),
            "\"slow\"" to Motion(600, Ease.IN_OUT),
            """{"ease":"linear"}""" to Motion(ease = Ease.LINEAR),
            """{"ease":"in"}""" to Motion(ease = Ease.IN),
            """{"duration":2000,"ease":[0.2,-1,1,2],"delay":2000}""" to Motion(2000, Ease(.2f, -1f, 1f, 2f), 2000),
        )) assertEquals(json, want, motion(json))
        // On a container and on a list it is the node's own.
        assertEquals(Motion(), part(parse(col("""{"type":"row","motion":{},"children":[{"type":"shape"}]}"""))).motion)
        assertEquals(Motion(), part(parse(col("""{"type":"list","source":"inputs","motion":{},"item":$box}"""))).motion)
        val at = "layout.children[0].motion"
        for ((json, anchor) in listOf(
            "\"nope\"" to "$at: no motion \"nope\"", "3" to "$at must be a motion", """{"duration":2001}""" to "$at.duration must be 0-2000",
            """{"delay":-1}""" to "$at.delay must be 0-2000", """{"spring":1}""" to "$at.spring must be", """{"spring":41}""" to "$at.spring must be",
            """{"spring":9,"duration":1}""" to "$at.duration is not allowed with a spring", """{"spring":9,"ease":"in"}""" to "$at.ease is not allowed",
            """{"ease":"bounce"}""" to "$at.ease must be", """{"ease":[0,0,1]}""" to "$at.ease must be", """{"ease":[2,0,1,1]}""" to "$at.ease[0]",
            """{"ease":[0,0,1,3]}""" to "$at.ease[3]", """{"speed":1}""" to "Unknown key $at.speed",
        )) refused(col("""{"type":"shape","motion":$json}"""), top, anchor)
        refused(col("""{"type":"spacer","weight":1,"motion":{}}"""), "", "motion is not a property of a container")
        refused(noCards("""{"component":"clock","motion":{}}"""), "", "motion is not a property of clock")
        refused(cards(""""motion":{}"""), "", "motion is only allowed when items is \"layers\"")
        val ok = col("""{"type":"shape"}""")
        refused(ok, """"motions":{"a":{"spring":0}},""", "motions.a.spring")
        refused(ok, """"motions":{"A":{}},""", "motions.A: the name must match")
        refused(ok, """"motions":{"a":"soft"},""", "motions.a must be an object")
        refused(ok, """"motions":{${List(17) { "\"m$it\":{}" }.joinToString(",")}},""", "motions has more than 16")
    }

    @Test fun enterExitAndClipAreLooks() {
        val both = part(parse(col("""{"type":"shape","enter":{"alpha":0,"y":20},"exit":{"clip":[0,0,1,0]}}""")))
        assertEquals(Change(alpha = 0f, y = 20), both.enter)
        assertEquals(Change(clip = Edges(0f, 0f, 1f, 0f)), both.exit)
        val clip = part(parse(col("""{"type":"shape","clip":[0.7,0.1,0.3,0.9],"when":[{"if":{"dark":true},"set":{"clip":[0,0,0,0.5]}}]}""")))
        assertEquals(Edges(.7f, .1f, .3f, .9f), clip.base.clip)
        assertEquals(Edges(0f, 0f, 0f, .5f), clip.whens.applyTo(clip.base, live(mapOf("dark" to "true"))).clip)
        val at = "layout.children[0]"
        for ((keys, anchor) in listOf(
            """"enter":{}""" to "$at.enter is empty", """"enter":"fade"""" to "$at.enter must be an object",
            """"exit":{"color":"ink"}""" to "Unknown key $at.exit.color", """"enter":{"alpha":2}""" to "$at.enter.alpha",
            """"clip":[0,0,0]""" to "$at.clip needs [top, start, bottom, end]", """"clip":[0,0,0,2]""" to "$at.clip[3]",
            """"clip":[0.6,0,0.6,0]""" to "$at.clip cuts more", """"clip":[0,0.6,0,0.6]""" to "$at.clip cuts more",
        )) refused(col("""{"type":"shape",$keys}"""), "", anchor)
        refused(col("""{"type":"spacer","weight":1,"enter":{"alpha":0}}"""), "", "enter is not a property of a container")
        refused(cards(""""enter":{"alpha":0}"""), "", "enter is not a property of cards")
        refused(cards(""""title":false""", box.replace("\"children\"", "\"exit\":{\"alpha\":0},\"children\"")), "", "item.exit: an item's outermost node")
        parse(cards(""""title":false""", box.replace("\"text\":\"{", "\"enter\":{\"alpha\":0},\"text\":\"{")))
    }

    @Test fun layersReadBackOnCardsAndLists() {
        val places = """"items":"layers","loop":true,"motion":{"spring":8},"layers":{"-1":{"visible":false,"x":-90},"1":{"x":90,"scale":0.8,"z":-3},"2":{"alpha":0}}"""
        val want = Layers(mapOf(
            0 to Layer(Change()), -1 to Layer(Change(visible = false, x = -90)), 1 to Layer(Change(x = 90, scale = .8f), -3), 2 to Layer(Change(alpha = 0f)),
        ), true, Motion(spring = 8f))
        val cards = parse(cards(places)).layout.children[0]
        assertEquals(want, cards.layers)
        assertEquals(Items.LAYERS, cards.items)
        val list = parse(dots(places)).layout.children[0]
        assertEquals(want, list.layers)
        assertNull(list.part!!.motion) // it is the items'
        // `place` as a number and as text.
        val placed = box.replace("\"text\":\"{", "\"when\":[{\"if\":{\"place\":1},\"set\":{\"alpha\":0}},{\"if\":{\"place\":\"-1\"},\"set\":{\"alpha\":0}}],\"text\":\"{")
        val whens = parse(cards(places, placed)).layout.children[0].item!!.children[0].part!!.whens
        assertEquals(listOf("1", "-1"), whens.map { it.tests["place"] })
        refused(cards(""""title":true""", placed), "", "if.place: only inside an item of layers")
        refused(cards(places, placed.replace(":1}", ":9}")), "", "if.place must be a whole number -8..8")
        refused(cards(places, placed.replace("\"-1\"", "\"next\"")), "", "if.place must be a whole number -8..8")
        val at = "layout.children[0]"
        for ((layers, anchor) in listOf(
            "{}" to "$at.layers needs 1-9 places", "{${(-5..4).joinToString(",") { "\"$it\":{}" }}}" to "$at.layers needs 1-9 places",
            """{"9":{}}""" to "$at.layers.9 is not a place", """{"+1":{}}""" to "$at.layers.+1 is not a place", """{"2":{}}""" to "$at.layers leaves out a place",
            """{"-1":{},"1":{},"3":{}}""" to "$at.layers leaves out a place", """{"1":{"z":17}}""" to "$at.layers.1.z must be -16..16",
            """{"1":{"fill":"ink"}}""" to "Unknown key $at.layers.1.fill", """{"0":{"visible":false}}""" to "$at.layers.0.visible", """{"1":3}""" to "$at.layers.1 must be an object",
        )) for (layout in listOf(cards(""""items":"layers","layers":$layers"""), dots(""""items":"layers","layers":$layers"""))) refused(layout, "", anchor)
        refused(cards(""""items":"layers""""), "", "Missing $at.layers")
        refused(cards(""""items":"layers","layers":{"0":{}}""", """{"type":"text","text":"a","width":10}"""), "", "item.height must be a dp value")
        refused(cards(""""items":"layers","layers":{"0":{}}""", """{"type":"text","text":"a","height":10}"""), "", "item.width must be a dp value")
        refused(col("").replace("[,", "[").replace("\"width\":\"fill\"", "\"width\":\"fill\",\"items\":\"layers\",\"layers\":{\"0\":{}}"), "", "Missing layout.children[0].item")
        refused(cards(""""layers":{"0":{}}"""), "", "layers is only allowed when items is \"layers\"")
        refused(dots(""""loop":true"""), "", "loop is only allowed when items is \"layers\"")
        refused(dots(""""items":"layers","layers":{"0":{}},"gap":4"""), "", "gap is not allowed when items is \"layers\"")
        refused(cards(""""items":"grid""""), "", "items must be row or layers")
        refused(noCards("""{"type":"shape"}""").replace("\"component\":\"apps\"", "\"component\":\"apps\",\"items\":\"layers\""), "", "items must be row, column or grid")
    }

    @Test fun aLiveConditionChangesTheCoverAndNothingElseOfCards() {
        val page = """"states":{"page":{"values":["shows","apps"]}},"""
        val cards = { more: String -> """{"type":"column","children":[{"component":"cards","width":"fill",$more}]}""" }
        val node = parse(cards(""""cover":"picture","coverCrop":"fit","when":[{"if":{"page":"apps"},"set":{"cover":"none"}},
            {"if":{"glass":"clear","shows.count":"0"},"set":{"cover":"wallpaperBlur"}}]"""), page).layout.children[0]
        fun cover(vararg now: Pair<String, String>) = node.covers.applyTo(Change(cover = node.cover)) { now.toMap()[it] }.cover
        assertEquals("picture", cover("page" to "shows"))
        assertEquals("none", cover("page" to "apps"))
        assertEquals("wallpaperBlur", cover("page" to "apps", "glass" to "clear", "shows.count" to "0"))
        assertEquals("fit", node.coverCrop)
        assertTrue(node.custom)
        // A setting that comes after a live entry still has the last word.
        val both = parse(cards(""""cover":"blur","when":[{"if":{"dark":true},"set":{"cover":"none"}},{"if":{"size":"small"},"set":{"cover":"picture"}}]"""),
            strings + sizeState, mapOf("size" to "small")).layout.children[0]
        assertEquals("picture", both.covers.applyTo(Change(cover = both.cover)) { if (it == "dark") "true" else null }.cover)
        refused(cards(""""when":[{"if":{"dark":true},"set":{"visible":false}}]"""), "", "when: only cover can change")
        refused(cards(""""when":[{"if":{"dark":true},"set":{"title":false}}]"""), "", "title cannot change while the theme runs")
        refused(cards(""""when":[{"if":{"dark":true},"set":{"cover":"dim"}}]"""), "", "when[0].set.cover has an unknown value")
        refused(cards(""""when":[{"if":{"focused":true},"set":{"cover":"blur"}}]"""), "", "only a control or an item can have focus")
        refused(cards(""""coverCrop":"whole""""), "", "coverCrop has an unknown value")
        refused(col("""{"component":"clock","when":[{"if":{"dark":true},"set":{"cover":"blur"}}]}"""), "", "cover cannot change while the theme runs")
    }

    @Test fun cardsTakeAVerticalAxisInLayers() {
        val layers = """"items":"layers","layers":{"0":{},"1":{"y":80}}"""
        assertNull(parse(cards(layers)).layout.children[0].axis)
        assertEquals("horizontal", parse(cards("""$layers,"axis":"horizontal"""")).layout.children[0].axis)
        assertEquals("vertical", parse(cards("""$layers,"axis":"vertical"""")).layout.children[0].axis)
        refused(cards("""$layers,"axis":"sideways""""), "", "axis has an unknown value")
        refused(cards(""""axis":"vertical"""", box), "", "axis is only allowed when items is \"layers\"")
        refused(cards("""$layers,"axis":"vertical","when":[{"if":{"dark":true},"set":{"axis":"horizontal"}}]"""), "", "axis cannot change while the theme runs")
        refused(cards("""$layers,"axis":"vertical","show":"down""""), "", "axis cannot be \"vertical\" with show \"down\"")
        parse(cards("""$layers,"axis":"horizontal","show":"down""""))
        refused(dots("""$layers,"axis":"vertical""""), "", "axis is not a property of a list")
    }

    @Test fun cardsTakeAnItemAndACover() {
        val item = """{"type":"column","width":200,"height":120,"children":[{"type":"image","src":"{item.picture}"},{"type":"image","src":"{item.icon}"},
            {"type":"text","text":"{item.name} {item.episode} {item.left}"},{"type":"progress","value":"{item.progress}"}]}"""
        val cards = parse(cards(""""items":"row","cover":"blur"""", item)).layout.children[0]
        assertEquals(4, cards.item!!.children.size)
        assertEquals("blur", cards.cover)
        parse(dots(""""items":"column"""", item)) // a list of shows has the same values
        refused(cards(""""cover":"dark""""), "", "cover has an unknown value")
        refused(cards(""""view":"carousel""""), "", "view cannot be \"carousel\" with an item")
        refused(cards(""""title":true""", """{"type":"image","src":"{item.banner}"}"""), "", "{item.banner} is only for an app")
        for (part in listOf("""{"type":"text","text":"{item.left}"}""", """{"type":"image","src":"{item.picture}"}""", """{"type":"progress","value":"{item.progress}"}""")) {
            refused(col("""{"component":"apps","width":"fill","item":$part}"""), "", "only for inside an item of cards or shows")
            refused(col(part), "", "only for inside an item")
        }
    }

    @Test fun whatIsAboutShowsNeedsTheCards() {
        val at = "layout.children[0]"
        for ((node, anchor) in listOf(
            """{"type":"text","text":"{show.name}, {show.episode}, {show.left}"}""" to "$at.text: {show.name} needs the cards component",
            """{"type":"text","text":"{shows.selected}/{shows.count}"}""" to "$at.text: {shows.selected} needs",
            """{"type":"text","text":"{lists.selected}/{lists.count}"}""" to "$at.text: {lists.selected} needs",
            """{"type":"progress","value":"{show.progress}"}""" to "$at.value: {show.progress} needs",
            """{"type":"image","src":"{show.picture}"}""" to "$at.src: {show.picture} needs", """{"type":"image","src":"{show.icon}"}""" to "$at.src: {show.icon} needs",
            """{"type":"shape","when":[{"if":{"shows.count":"0"},"set":{"alpha":0}}]}""" to "$at.when[0].if.shows.count: {shows.count} needs",
            """{"type":"list","source":"shows","item":$box}""" to "$at.source \"shows\" needs", """{"type":"list","source":"showLists","item":$box}""" to "$at.source \"showLists\" needs",
        )) {
            parse(col(node))
            refused(noCards(node), "", anchor)
        }
        parse(noCards("""{"type":"text","text":"{apps.row}","when":[{"if":{"apps.row":"0"},"set":{"alpha":0}}]}"""))
        refused(col("""{"type":"text","text":"{show.progress}"}"""), "", "{show.progress} is a number, it goes only in value")
        refused(col("""{"type":"text","text":"{show.picture}"}"""), "", "a picture, it goes only in src")
        refused("""{"type":"column","children":[{"type":"list","source":"shows","item":$box}]}""", "", "an action or a list") // it takes no focus
        refused(dots(""""controls":["openTimer"]"""), "", "controls is only allowed")
    }

    @Test fun accentIsATone() {
        val pack = parse(col("""{"type":"shape","fill":"accent"},{"type":"progress","value":0.5,"color":"accent","track":"accent"}"""))
        assertEquals(Fill.Plain(Tone.Accent), part(pack).base.fill)
        assertEquals(Tone.Accent, part(pack, 1).base.color)
        assertEquals(Tone.Accent, part(pack, 1).track)
        refused(col("""{"type":"shape","fill":["accent","#000000"]}"""), "", "layout.children[0].fill[0]")
    }

    @Test fun picturesAreBlurredFadedAndMaskedWithinLimits() {
        val image = { src: String, more: String -> """{"type":"image","src":"$src",$more}""" }
        val part = part(parse(col(image("a.png", """"blur":25,"fade":[1,0,1,0.5],"mask":"m.webp""""))))
        assertEquals(25, part.blur)
        assertEquals(Edges(1f, 0f, 1f, .5f), part.fade) // the sides may overlap
        assertEquals("m.webp", part.mask)
        val at = "layout.children[0]"
        for ((node, anchor) in listOf(
            image("a.png", """"blur":26""") to "$at.blur must be 1-25", image("a.png", """"blur":0""") to "$at.blur must be 1-25",
            image("a.png", """"fade":[0,0,0]""") to "$at.fade needs", image("a.png", """"fade":[0,0,0,2]""") to "$at.fade[3]",
            image("a.png", """"mask":"icon:timer"""") to "$at.mask must be a .webp or .png file", image("icon:timer", """"blur":4""") to "$at.blur is only for a picture",
            image("{show.icon}", """"mask":"m.png"""") to "$at.mask is only for a picture", image("{weather.icon}", """"fade":[0,0,1,0]""") to "$at.fade is only for a picture",
            image("a.png", """"blur":4,"when":[{"if":{"dark":true},"set":{"src":"icon:timer"}}]""") to "$at.blur is only for a picture",
            """{"type":"shape","blur":4}""" to "$at.blur is not a property of a shape",
        )) refused(col(node), "", anchor)
        val many = { n: Int, src: String -> List(n) { image(src, """"blur":4""") }.joinToString(",") }
        parse(col(many(6, "{show.picture}")))
        refused(col(many(7, "a.png")), "", "more than 6 pictures")
        val item = { n: Int -> cards(""""title":true""", """{"type":"stack","children":[${many(n, "{item.picture}")}]}""") }
        parse(item(2))
        refused(item(3), "", "an item has more than 2 pictures")
        // A show's picture over the whole screen counts as a file there.
        val full = { src: String -> image(src, """"width":"fill","height":"fill"""") }
        parse(stack("${full("a.png")},${full("{show.picture}")}"))
        refused(stack("${full("a.png")},${full("{show.picture}")},${full("{show.picture}")}"), "", "More than 2 pictures")
    }

    @Test fun theBarAndTheSettingsHaveTheirOwnLooksAndLiveValues() {
        val bar = { more: String -> col("""{"component":"topBar"$more}""") }
        assertNull(parse(bar("")).layout.children[0].focus)
        assertEquals("solid", parse(bar(""","focus":"solid"""")).layout.children[0].focus)
        refused(bar(""","focus":"disc""""), "", "focus has an unknown value")
        val settings = { json: String -> parse(bar(""), """"style":{"settings":$json},""") }
        assertFalse(settings("""{"view":"wide"}""").blurSettings)
        settings("""{"view":"wide","ground":"blur"}""").let { assertTrue(it.wideSettings && it.blurSettings) }
        refused(bar(""), """"style":{"settings":{"ground":"blur"}},""", "style.settings.ground: \"blur\" is only for view \"wide\"")
        settings("""{"view":"wide"}""").let { assertFalse(it.floatSettings); assertEquals("glass", it.settingsFocus) }
        settings("""{"view":"wide","panel":"float","focus":"solid"}""").let { assertTrue(it.floatSettings); assertEquals("solid", it.settingsFocus) }
        assertEquals("glass", settings("""{"focus":"glass"}""").settingsFocus)
        assertEquals("solid", settings("""{"focus":"solid"}""").settingsFocus)
        assertEquals("white", settings("""{"focus":"white"}""").settingsFocus)
        refused(bar(""), """"style":{"settings":{"panel":"float"}},""", "style.settings.panel: \"float\" is only for view \"wide\"")
        refused(bar(""), """"style":{"settings":{"focus":"ring"}},""", "focus has an unknown value")
        refused(bar(""), """"style":{"settings":{"focus":"black"}},""", "focus has an unknown value")
        val state = { more: String -> """"states":{"size":{"values":["big","small"],"setting":{"title":"Size","labels":["Big","Small"]$more}}},""" }
        parse(bar(""), state(""","help":"How big","icon":"timer"""")).states.single().let { assertEquals("How big", it.help); assertEquals("timer", it.icon) }
        parse(bar(""), state("")).states.single().let { assertNull(it.help); assertNull(it.icon) }
        refused(bar(""), state(""","icon":"nope""""), "states.size.setting.icon: no icon \"nope\"")
        refused(bar(""), """"style":{"settings":{"view":"wide","ground":"dim"}},""", "ground has an unknown value")
        val text = parse(col("""{"type":"text","text":"{topBar.name}","when":[{"if":{"topBar.focused":"none","cue.state":"alert","settings.area":"clock"},"set":{"alpha":0.5}}]}"""))
        assertEquals(setOf("topBar.focused", "cue.state", "settings.area"), part(text).whens.single().tests.keys)
    }

    @Test fun holdMenusCanStandBesideTheHeldItem() {
        assertFalse(parse(col(go)).besideMenus)
        assertFalse(parse(col(go), """"style":{"menus":"above"},""").besideMenus)
        assertTrue(parse(col(go), """"style":{"menus":"beside"},""").besideMenus)
        refused(col(go), """"style":{"menus":"left"},""", "style.menus has an unknown value")
        refused(col(go), """"style":{"menu":"beside"},""", "Unknown key style.menu")
    }

    @Test fun allAppsMayBeASheetWithItsOwnItems() {
        val plain = """{"type":"column","children":[{"component":"topBar"}]}"""
        val allApps = { json: String -> parse(plain, """"style":{"allApps":$json},""") }
        allApps("""{}""").let { assertFalse(it.sheetApps || it.downApps || it.custom); assertNull(it.drawerItem); assertNull(it.drawerColumns) }
        allApps("""{"view":"full"}""").let { assertFalse(it.sheetApps) }
        allApps("""{"open":"down"}""").let { assertTrue(it.downApps && !it.sheetApps) }
        allApps("""{"view":"sheet","columns":3}""").let { assertTrue(it.sheetApps); assertEquals(3, it.drawerColumns); assertNull(it.drawerItem) }
        refused(plain, """"style":{"allApps":{"view":"tall"}},""", "style.allApps.view has an unknown value")
        refused(plain, """"style":{"allApps":{"open":"up"}},""", "style.allApps.open has an unknown value")
        val defs = """"components":{"tile":{"type":"stack","children":[{"type":"text","text":"{item.name}"}]}},"""
        val byUse = parse(plain, defs + """"style":{"allApps":{"view":"sheet","item":{"use":"tile"}}},""")
        assertTrue(byUse.sheetApps && byUse.custom)
        assertEquals(1, byUse.drawerItem!!.children.size)
        refused(plain, """"style":{"allApps":{"columns":2}},""", "style.allApps.columns is only allowed with item or view \"sheet\"")
        refused(plain, """"style":{"allApps":{"columns":9}},""", "style.allApps.columns must be 1-8")
        refused(plain, """"style":{"allApps":{"item":1}},""", "style.allApps.item must be an object")
        refused(plain, """"style":{"allApps":{"item":{"component":"nope"}}},""", "style.allApps.item.component is unknown")
        refused(plain, """"style":{"allApps":{"size":1}},""", "Unknown key style.allApps.size")
        refused(plain, """"style":{"allApps":{"item":{"type":"text","text":"{show.name}"}}},""", "needs the cards component")
        // An item of its own needs parts, even when the layout has none.
        val itemOnly = parse(plain, defs + """"style":{"allApps":{"item":{"use":"tile"}}},""")
        assertTrue(itemOnly.custom)
        // Its item has the same limit as an app item: 13 nodes pass, 14 do not.
        val chain = { n: Int ->
            List(n) { """{"type":"stack","children":[""" }.joinToString("") + """{"type":"text","text":"{item.name}"}""" + "]}".repeat(n)
        }
        val appsItem = { n: Int -> parse(col("""{"component":"apps","width":"fill","item":${chain(n)}}""")) }
        val drawerItem = { n: Int -> parse(plain, """"style":{"allApps":{"item":${chain(n)}}},""") }
        for (n in 1..12) { appsItem(n); drawerItem(n) }
        refused(col("""{"component":"apps","width":"fill","item":${chain(13)}}"""), "", "An item has more than 13 nodes")
        refused(plain, """"style":{"allApps":{"item":${chain(13)}}},""", "An item has more than 13 nodes")
    }

    @Test fun aContainerMayTakeItsInkFromAnotherNode() {
        val tree = { from: String -> col("""{"id":"day","type":"text","text":"{clock.date}"},{"type":"row","inkFrom":"$from","children":[{"type":"text","text":"{clock.time}"}]}""") }
        assertEquals("day", parse(tree("day")).layout.children[1].part!!.inkFrom)
        refused(tree("night"), "", "layout.children[1].inkFrom: no node outside an item has the id \"night\"")
        refused(cards(""""title":true""", """{"type":"stack","inkFrom":"day","children":[{"type":"shape"}]}"""), "", "inkFrom is not allowed in an item")
    }

    @Test fun oneStackMayBeBehindTheWallpaper() {
        val behind = """{"type":"stack","behindWallpaper":true,"children":[{"type":"shape"}]}"""
        assertTrue(part(parse(col(behind))).behind)
        assertNull(parse(col(behind.replace("true", "false"))).layout.children[0].part)
        refused(col("$behind,$behind"), "", "layout.children[1].behindWallpaper: only one")
        refused(col(behind.replace("stack", "row")), "", "behindWallpaper is not a property of a container")
        refused(cards(""""title":true""", behind), "", "behindWallpaper is not allowed in an item")
        refused(stack("""{"type":"shape"}""").replace("{\"type\":\"stack\"", "{\"type\":\"stack\",\"behindWallpaper\":true"), "", "behindWallpaper is not allowed at the root")
    }

    @Test fun theStackBehindTheWallpaperMayFitTheLand() {
        val stack = { value: String -> col("""{"type":"stack","behindWallpaper":$value,"children":[{"type":"shape"}]}""") }
        assertNull(part(parse(stack("true"))).behindFit)
        part(parse(stack("""{"scale":[0.7,1.2],"rise":24}"""))).let { assertTrue(it.behind); assertEquals(BehindFit(.7f, 1.2f, 24), it.behindFit) }
        assertEquals(BehindFit(rise = 10), part(parse(stack("""{"rise":10}"""))).behindFit)
        for ((value, anchor) in listOf("""{"size":1}""" to "Unknown key layout.children[0].behindWallpaper.size", """{"scale":0.8}""" to "scale needs [smallest, largest]",
            """{"scale":[1,0.8]}""" to "scale: the first must be the smaller one", """{"scale":[0.4,1]}""" to "scale[0] must be a number from 0.5 to 2.0",
            """{"rise":241}""" to "rise must be 0-240", "1" to "behindWallpaper must be")) refused(stack(value), "", anchor)
    }

    @Test fun panelsOpenByName() {
        val panel = { name: String, more: String, inside: String -> """{"type":"column","panel":"$name"$more,"children":[$inside]}""" }
        // The test and the action come before the panel they name.
        val pack = parse(stack("""{"type":"text","text":"More","action":"open:more","when":[{"if":{"panel":"more"},"set":{"alpha":0}},{"if":{"panel":"none"},"set":{"alpha":1}}]},
            ${panel("more", ""","enter":{"alpha":0},"motion":{}""", go)},${panel("lists", "", """{"type":"list","source":"inputs","item":$box}""")}"""))
        assertEquals(Action(Act.OPEN, "more"), part(pack).action)
        assertEquals("more", part(pack, 1).panel)
        assertEquals(Action(Act.CLOSE), pack.layout.children[1].children[0].part!!.action)
        for ((layout, anchor) in listOf(
            stack("""{"type":"text","text":"a","action":"open:more"}""") to "layout.children[0].action: no panel \"more\"",
            stack("""{"type":"shape","when":[{"if":{"panel":"more"},"set":{"alpha":0}}]}""") to "when[0].if.panel: no panel \"more\"",
            stack("""{"type":"text","text":"a","action":"open"}""") to "action is not an action",
            stack("""{"type":"list","source":"controls","controls":["close"],"item":$box}""") to "controls[0]",
            stack(panel("none", "", go)) to "panel must match", stack(panel("Big", "", go)) to "panel must match",
            col(panel("a", "", go)) to "panel is only allowed on a child of a stack",
            stack(panel("a", "", """{"type":"stack","children":[${panel("b", "", go)}]}""")) to "panel is not allowed inside",
            stack("""{"type":"stack","label":"x","action":"close","children":[${panel("a", "", go)}]}""") to "panel is not allowed inside",
            cards(""""title":true""", panel("a", "", """{"type":"text","text":"a"}""")) to "panel is not allowed inside",
            stack("${panel("a", "", go)},${panel("a", "", go)}") to "panel repeats \"a\"", stack(panel("a", ""","visible":true""", go)) to "layout.children[0].visible",
            stack(panel("a", ""","when":[{"if":{"dark":true},"set":{"visible":false}}]""", go)) to "layout.children[0].visible",
            stack(panel("a", "", """{"type":"shape"}""")) to "a panel needs a control or a list",
            stack(panel("a", "", """{"type":"list","source":"shows","item":$box}""")) to "a panel needs a control or a list",
            stack(panel("a", "", """$go,{"component":"clock"}""")) to "a panel holds no component",
            stack("""{"type":"shape","panel":"a"}""") to "panel is not a property of a shape",
            stack(List(9) { panel("p$it", "", go) }.joinToString(",")) to "more than 8 panels",
            // What is in a panel does not make a Home that can be used.
            """{"type":"stack","children":[${panel("a", "", go)}]}""" to "an action or a list",
        )) refused(layout, "", anchor)
        refused(stack(List(8) { p -> panel("p$p", "", "$go," + List(3) { """{"type":"row","children":[${List(8) { """{"type":"shape","fill":"ink"}""" }.joinToString(",")}]}""" }.joinToString(",")) }.joinToString(",")),
            "", "more than 200")
        for (name in listOf("place", "panel")) refused(col(go), """"states":{"$name":{"values":["a","b"]}},""", "belongs to the engine")
    }

    @Test fun appsGroupsParseOnlyOnARowWithNoPagedOrAll() {
        val groups = """[{"id":"watch","title":"@t"},{"id":"kids","title":"@a"}]"""
        val apps = { more: String -> col("""{"component":"apps","width":"fill",$more}""") }
        val pack = parse(apps(""""groups":$groups"""), strings + sizeState)
        assertEquals(listOf(AppGroup("watch", "Size"), AppGroup("kids", "Big")), pack.layout.children[0].groups)
        val whened = { value: String -> parse(apps(""""when":[{"if":{"size":"small"},"set":{"groups":$groups}}]"""), strings + sizeState, mapOf("size" to value)) }
        assertEquals(2, whened("small").layout.children[0].groups.size)
        assertTrue(whened("big").layout.children[0].groups.isEmpty())
        for ((more, anchor) in listOf(
            """"groups":[{"id":"watch","title":"Watch"}]""" to "needs 2-6 groups",
            """"groups":${List(7) { """{"id":"g$it","title":"G"}""" }.joinToString(",", "[", "]")}""" to "needs 2-6 groups",
            """"groups":[{"id":"a","title":"A"},{"id":"a","title":"B"}]""" to "repeats \"a\"",
            """"groups":[{"id":"Bad","title":"A"},{"id":"b","title":"B"}]""" to "groups[0].id must match",
            """"groups":[{"id":"a"},{"id":"b","title":"B"}]""" to "Missing layout.children[0].groups[0].title",
            """"groups":[{"id":"a","title":"A","x":1},{"id":"b","title":"B"}]""" to "Unknown key layout.children[0].groups[0].x",
            """"groups":[{"id":"a","title":"@nope"},{"id":"b","title":"B"}]""" to "no string \"nope\"",
            """"items":"column","height":200,"groups":$groups""" to "groups is only allowed when items is \"row\"",
            """"paged":true,"groups":$groups""" to "groups is not allowed with paged",
            """"all":true,"groups":$groups""" to "groups is not allowed with all",
        )) refused(apps(more), strings + sizeState, anchor)
    }

    @Test fun appsArePagedAndHomeHasAStart() {
        val apps = { more: String -> """{"type":"stack","children":[{"component":"apps","width":"fill",$more},{"type":"text","id":"go","text":"Go","action":"openTimer"},
            {"type":"column","panel":"p","children":[{"type":"text","id":"hidden","text":"a","action":"close"}]},{"type":"text","id":"plain","text":"a"}]}""" }
        assertTrue(parse(apps(""""paged":true""")).layout.children[0].paged)
        refused(apps(""""items":"column","height":200,"paged":true"""), "", "layout.children[0].paged is only allowed when items is \"row\"")
        refused(cards(""""paged":true"""), "", "paged is not a property of cards")
        assertNull(parse(apps(""""paged":false""")).start)
        for (id in listOf("apps", "go")) assertEquals(id, parse(apps(""""names":"always""""), """"start":"$id",""").start)
        for (id in listOf("nope", "plain", "hidden", "cards")) refused(apps(""""names":"always""""), """"start":"$id",""", "start: \"$id\" is not the id")
        assertEquals("dots", parse(col("""{"type":"list","id":"dots","source":"inputs","item":$box}"""), """"start":"dots",""").start)
        refused(dots(""""id":"dots""""), """"start":"dots",""", "start: \"dots\"")
        val wide = { view: String -> parse(col(go), """"style":{"settings":{$view}},""").wideSettings }
        assertTrue(wide(""""view":"wide""""))
        assertFalse(wide(""""view":"side""""))
        assertFalse(wide(""))
        refused(col(go), """"style":{"settings":{"view":"full"}},""", "style.settings.view has an unknown value")
        refused(col(go), """"style":{"settings":{"size":1}},""", "Unknown key style.settings.size")
    }

    @Test fun parametersReachInsideMotionLooksAndLayers() {
        val defs = """"motions":{"soft":{"spring":9}},"components":{
            "chip":{"params":["wait","from","name"],"type":"row","motion":{"delay":"{param.wait}"},"enter":{"x":"{param.from}","clip":[0,"{param.wait}",0,0]},
                "children":[{"type":"shape","motion":"{param.name}"}]},
            "deck":{"params":["step","at"],"component":"cards","width":"fill","items":"layers","layers":{"1":{"x":"{param.step}"}},
                "item":{"type":"text","text":"a","width":9,"height":9,"when":[{"if":{"place":"{param.at}"},"set":{"alpha":0}}]}}},"""
        val pack = parse("""{"type":"column","children":[{"use":"chip","wait":1,"from":-30,"name":"soft"},{"use":"deck","step":50,"at":1}]}""", defs)
        assertEquals(Motion(delay = 1), part(pack).motion)
        assertEquals(Change(x = -30, clip = Edges(0f, 1f, 0f, 0f)), part(pack).enter)
        assertEquals(Motion(spring = 9f), pack.layout.children[0].children[0].part!!.motion)
        assertEquals(50, pack.layout.children[1].layers!!.places.getValue(1).look.x)
        assertEquals(mapOf("place" to "1"), pack.layout.children[1].item!!.part!!.whens.single().tests)
        refused(col("""{"use":"chip","wait":9000,"from":1,"name":"soft"}"""), defs, """layout.children[0] (component "chip").motion.delay""")
        // A definition nobody uses is checked inside its motion, looks and layers too.
        for ((body, anchor) in listOf(
            """"motion":{"speed":1}""" to "motion.speed", """"motion":3""" to "motion must be an object", """"enter":{"size":1}""" to "enter.size",
            """"exit":1""" to "exit must be an object", """"layers":{"1":{"zz":1}}""" to "layers.1.zz",
            """"when":[{"if":{"dark":true},"set":{"motion":{"speed":1}}}]""" to "when[0].set.motion.speed",
        )) refused(col(go), """"components":{"d":{"type":"list",$body}},""", "components.d.$anchor")
    }

    @Test fun aSettingChangesMotionLayersAndPictures() {
        val small = { set: String -> """"when":[{"if":{"size":"small"},"set":{$set}}]""" }
        val layout = """{"type":"stack","children":[
            {"type":"image","src":"a.png","motion":{"spring":9},"enter":{"alpha":0},${small(""""motion":{"duration":0},"enter":{"y":4},"blur":8,"clip":[0,0,0.5,0]""")}},
            {"component":"cards","width":"fill","item":$box,${small(""""items":"layers","layers":{"1":{"x":9}},"loop":true,"cover":"picture","motion":{}""")}},
            {"component":"apps","width":"fill",${small(""""paged":true""")}},
            {"type":"text","text":"{show.name}","when":[{"if":{"size":"small","panel":"p"},"set":{"alpha":0}}]},
            {"type":"stack","children":[$go],${small(""""panel":"p"""")}}]}"""
        val big = parse(layout, strings + sizeState) // the test on the panel is dropped with it
        assertEquals(Motion(spring = 9f), part(big).motion)
        assertNull(big.layout.children[1].layers)
        val pack = parse(layout, strings + sizeState, mapOf("size" to "small"))
        assertEquals(Motion(0), part(pack).motion)
        assertEquals(Change(y = 4), part(pack).enter)
        assertEquals(8, part(pack).blur)
        assertEquals(Edges(0f, 0f, .5f, 0f), part(pack).base.clip)
        val cards = pack.layout.children[1]
        assertEquals(setOf(0, 1), cards.layers!!.places.keys)
        assertTrue(cards.layers!!.loop)
        assertEquals("picture", cards.cover)
        assertTrue(pack.layout.children[2].paged)
        assertEquals("p", part(pack, 4).panel)
    }

    @Test fun shippedThemesBuildNoParts() {
        val themes = ThemeFileTest.classicFile().parentFile.parentFile.listFiles()!!.filter { it.isDirectory }
        assertTrue(themes.size >= 4)
        for (dir in themes) {
            val pack = readPack(java.io.File(dir, "theme.json").readBytes(), dir.name)
            if (dir.name == "classic") {
                assertTrue("classic uses its own parts", pack.custom)
                assertTrue("classic has settings", pack.states.count { it.title != null } == 7)
                continue
            }
            assertFalse(dir.name, pack.custom)
            assertTrue(dir.name, pack.states.isEmpty())
            fun check(node: Node) {
                assertNull(node.part)
                assertNull(node.item)
                assertNull(node.layers)
                assertNull(node.cover)
                assertFalse(node.paged)
                node.children.forEach(::check)
            }
            check(pack.layout)
        }
    }
}
