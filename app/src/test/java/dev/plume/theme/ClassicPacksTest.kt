package dev.plume.theme

import java.io.File
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The shipped Classic theme keeps its home and its settings in every combination. */
class ClassicPacksTest {
    private val bytes by lazy {
        listOf(File("src/main/assets/themes/classic/theme.json"), File("app/src/main/assets/themes/classic/theme.json"))
            .first { it.exists() }.readBytes()
    }
    private val vocab = ThemeFileTest.VOCAB

    private fun parse(settings: Map<String, String> = emptyMap(), locale: String = "en", icon: String = "mono", size: String = "standard") =
        ThemeFile.parse(bytes, "classic", vocab, settings, locale, shared = mapOf("iconStyle" to icon, "rowSize" to size))

    private fun nodes(node: Node, out: MutableList<Node> = mutableListOf()): List<Node> {
        out += node
        node.children.forEach { nodes(it, out) }
        return out
    }

    private val settings = listOf("layout", "rows", "shape", "spacing", "focus", "clockLook", "clockPos")
    private val sizes = listOf("standard", "large", "largest")
    private val icons = listOf("mono", "colour", "banner", "bannermono")
    private fun used(vararg chosen: Pair<String, String>, icon: String = "mono", size: String = "standard") =
        parse(chosen.toMap(), icon = icon, size = size).usedSettings

    @Test fun classicMeetsItsLimitsAndChecks() {
        val pack = ThemeFile.check(bytes, "classic", vocab)
        assertEquals(7, pack.states.count { it.title != null })
        assertEquals(settings.toSet(), pack.states.filter { it.title != null }.map { it.name }.toSet())
        assertEquals(mapOf("icons" to "iconStyle", "size" to "rowSize", "clockSize" to "clockSize"),
            pack.states.filter { it.from != null }.associate { it.name to it.from })
    }

    @Test fun defaultClassicKeepsTheHomeAndAddsTheControlButton() {
        val pack = parse()
        val root = pack.layout
        assertEquals(NodeType.STACK, root.type)
        assertEquals(8, root.children.size)
        assertEquals(listOf(null, null, null, "control", "music", "timer", "inputs", null), root.children.map { it.part?.panel })

        val column = root.children[0]
        assertEquals(NodeType.COLUMN, column.type)
        assertEquals(Insets(27, 48, 32, 48), column.padding)
        assertEquals(Size.FILL, column.width)
        assertEquals(Size.FILL, column.height)
        assertEquals(2, column.children.size)

        val header = column.children[0]
        assertEquals("header", header.name)
        assertTrue(header.part!!.whens.any { it.tests == mapOf("panel" to "control") && it.set.alpha == 0f })
        assertTrue(header.part!!.whens.any { it.tests == mapOf("panel" to "music") && it.set.alpha == 0f })
        assertTrue(header.part!!.whens.any { it.tests == mapOf("panel" to "timer") && it.set.alpha == 0f })
        assertTrue(header.part!!.whens.any { it.tests == mapOf("panel" to "inputs") && it.set.alpha == 0f })

        val all = nodes(root)
        val topBar = all.single { it.component == Component.TOP_BAR }
        assertNotNull(topBar)
        val clock = all.single { it.component == Component.CLOCK }
        assertNotNull(clock)
        val row = all.single { n -> n.type == NodeType.ROW && n.children.any { it.component == Component.CLOCK } }
        assertEquals(listOf(1, null), row.children.map { it.weight })
        assertEquals(Component.CLOCK, row.children[0].component)
        val cluster = row.children[1]
        assertEquals(NodeType.ROW, cluster.type)
        assertEquals(8, cluster.gap)
        assertEquals(Component.TOP_BAR, cluster.children[0].component)
        val disc = cluster.children[1]
        assertEquals(36, disc.width.dp)
        assertEquals(36, disc.height.dp)
        assertEquals(Action(Act.OPEN, "control"), disc.part!!.action)
        assertEquals("Control centre", disc.part!!.label!!.render { null })

        // Body: the old spacer, apps row and cards sit in the Classic branch.
        val body = column.children[1]
        assertEquals(3, body.children.size)
        val spacer = body.children[0]
        assertEquals(NodeType.SPACER, spacer.type)
        assertEquals(1, spacer.weight)
        val apps = body.children[1]
        assertEquals(Component.APPS, apps.component)
        assertEquals(Items.ROW, apps.items)
        assertEquals(Size.FILL, apps.width)
        assertEquals(listOf("watch", "music", "games"), apps.groups.map { it.id })
        assertEquals(listOf("Watch", "Music", "Games"), apps.groups.map { it.title })
        val cards = body.children[2]
        assertEquals(Component.CARDS, cards.component)
        assertEquals(Size.FILL, cards.width)
        assertEquals(null, cards.title)

        // Cue keeps its Home place in its own stack, last child of the root.
        val cueStack = root.children.last()
        assertEquals(NodeType.STACK, cueStack.type)
        assertEquals(Size.FILL, cueStack.width)
        assertEquals(78, cueStack.height.dp)
        assertEquals(Insets(27, 48, 0, 48), cueStack.margin)
        val cue = cueStack.children.single { it.component == Component.CUE }
        assertEquals(Gravity(Horizontal.CENTER_HORIZONTAL, Vertical.TOP), cue.gravity)
        val moves = cueStack.part!!.whens.filter { it.tests["cue.state"] == "alert" }
        assertEquals(4, moves.size)
        assertTrue(moves.all { it.set.alpha == 1f && it.set.x == -330 && it.set.y == 99 })

        // One background behind the four pages, so it stays while they change; the clock has its own crossfade stack.
        assertEquals(32, root.children[1].part!!.radius)
        assertEquals(setOf("control", "music", "timer", "inputs"), root.children[1].part!!.whens.map { it.tests["panel"] }.toSet())
        assertEquals(setOf("control", "music", "timer", "inputs"), root.children[2].part!!.whens.map { it.tests["panel"] }.toSet())
        assertTrue(root.children[2].part!!.whens.all { it.set.visible == true })
        assertEquals(Insets(32, 0, 0, 0), root.children[2].padding)
        assertEquals(2, root.children[2].children.size)
        assertTrue(root.children[2].children.all { it.type == NodeType.TEXT })
        for (panel in root.children.subList(1, 7)) {
            assertEquals(228, panel.height.dp)
            assertEquals(-32, panel.part!!.base.y)
        }
        assertEquals(16, pack.style.space.gridGap)
        assertEquals(12, pack.style.shape.tileRadius)
        assertEquals(12, pack.style.shape.cardRadius)
    }

    @Test fun thePanelsShareOneGlassShape() {
        val pack = parse()
        var glass = 0
        var panels = 0
        fun walk(n: Node) {
            if (n.part?.panel != null) panels++
            if (n.type == NodeType.SHAPE) {
                val fills = listOfNotNull(n.part?.base?.fill) + n.part?.whens.orEmpty().mapNotNull { it.set.fill }
                if (Fill.Glass in fills) glass++
            }
            n.children.forEach(::walk)
        }
        walk(pack.layout)
        assertEquals(1, glass)
        assertEquals(4, panels)
    }

    /** Every pair of values, the rest at their start: `when` entries test at most a few settings at once. */
    @Test fun everyPairOfValuesHasOneClockAndOneAppsRow() {
        val values = parse().states.filter { it.title != null }.associate { it.name to it.values }
        val picks = values.flatMap { (name, all) -> all.map { name to it } }
        for (size in sizes) for (icon in icons) for ((i, a) in picks.withIndex()) for (b in picks.drop(i)) {
            val chosen = mapOf(a, b)
            val home = nodes(parse(chosen, icon = icon, size = size).layout.children[0])
            val clocks = home.count { it.component == Component.CLOCK || it.part?.base?.text?.live?.contains("clock.time") == true }
            assertEquals("$chosen $icon $size: clocks", 1, clocks)
            assertEquals("$chosen $icon $size: apps", 1, home.count { it.component == Component.APPS })
        }
    }

    /** The row's own settings, in every combination: what each layout promises however many apps there are. */
    @Test fun everyLayoutKeepsItsShapeAtEveryTileSize() {
        val values = parse().states.filter { it.title != null }.associate { it.name to it.values }
        for (layout in values.getValue("layout")) for (rows in values.getValue("rows")) for (shape in values.getValue("shape"))
            for (spacing in values.getValue("spacing")) for (focus in values.getValue("focus")) for (icon in icons) for (size in sizes) {
                val at = "$layout $rows $shape $spacing $focus $icon $size"
                val pack = parse(mapOf("layout" to layout, "rows" to rows, "shape" to shape, "spacing" to spacing, "focus" to focus), icon = icon, size = size)
                val apps = nodes(pack.layout).single { it.component == Component.APPS }
                val gap = pack.style.space.gridGap
                val tile = apps.item?.width?.dp
                val banner = icon.startsWith("banner")
                // Two rows only where both fit over the shows: Standard tiles, or banners up to Large.
                val two = layout == "appsOnly" || layout == "classic" && rows == "two" && (size == "standard" || banner && size == "large")
                assertEquals(at, if (two) Items.GRID else Items.ROW, apps.items)
                if (two) {
                    assertTrue(at, apps.columns!! in 4..9)
                    if (tile != null) assertTrue("$at: the columns fit", apps.columns!! * (tile + gap) - gap <= 864)
                }
                if (layout != "centred") continue
                // The box holds whole tiles and stands in the middle, so the row stays centred when it scrolls.
                val box = apps.width.dp!!
                assertEquals("$at: whole tiles", 0, (box + gap) % (tile!! + gap))
                assertTrue("$at: narrower than a full row", box < 864 - tile)
                assertEquals(at, Horizontal.CENTER_HORIZONTAL, apps.gravity?.horizontal)
                assertEquals(at, "centre", apps.align)
            }
    }

    @Test fun settingsOnlyShowWhenTheyApplyToTheLayout() {
        // Icon style and Size show wherever there is an apps row, so they are not the theme's to hide.
        val always = setOf("layout", "shape", "spacing", "focus")
        val plume = setOf("icons", "size")
        val clock = setOf("clockLook", "clockPos")
        assertEquals(always + clock + "rows", used() - plume)
        for (layout in listOf("showsFirst", "wallpaper", "appsOnly")) assertEquals(layout, always + clock, used("layout" to layout) - plume)
        assertEquals(always + "clockSize", used("layout" to "split") - plume)
        assertEquals(always, used("layout" to "centred") - plume)
        // Clock size: the clock component has its own; One line reads it, Huge has one size.
        assertTrue("clockSize" in used("clockLook" to "line"))
        assertTrue("clockSize" !in used("clockLook" to "huge"))
        // Banners have no tile shape and no focus plate.
        for (layout in parse().states.single { it.name == "layout" }.values) for (size in sizes)
            assertTrue("$layout $size", used("layout" to layout, icon = "banner", size = size).none { it == "shape" || it == "focus" })
        // Rows shows where two fit.
        assertTrue("rows" !in used(size = "large"))
        assertTrue("rows" in used(icon = "banner", size = "large"))
        assertTrue("rows" !in used(icon = "banner", size = "largest"))
    }

    @Test fun everyLanguageHasEveryString() {
        val text = bytes.toString(Charsets.UTF_8)
        val en = JSONObject(text).getJSONObject("strings").getJSONObject("en").keys().asSequence().toSet()
        val titles = mapOf(
            "en" to "Home layout", "ar" to "تخطيط الشاشة الرئيسية", "es" to "Diseño de inicio", "fr" to "Disposition d'accueil",
            "it" to "Layout Home", "pt-BR" to "Layout da tela inicial", "tr" to "Ana ekran düzeni",
        )
        val all = JSONObject(text).getJSONObject("strings")
        for ((tag, title) in titles) {
            assertEquals("strings.$tag", en, all.getJSONObject(tag).keys().asSequence().toSet())
            val pack = parse(locale = tag)
            assertEquals(tag, title, pack.states.single { it.name == "layout" }.title)
        }
    }
}
