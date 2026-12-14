package dev.plume.theme

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Every pack shipped in `assets/themes` must pass the same parser a user's pack does. A pack that fails here
 * would fall back to classic on the TV, so it is a build error, not a runtime one.
 */
class BundledPacksTest {
    private val themes: File = listOf(
        File("src/main/assets/themes"),
        File("app/src/main/assets/themes"),
    ).first { it.isDirectory }

    private fun packs(): List<File> = (themes.listFiles() ?: emptyArray()).filter { it.isDirectory }.sortedBy { it.name }

    @Test fun classicParsesAndItsFolderIsItsId() {
        val dir = packs().single { it.name == "classic" }
        val pack = readPack(File(dir, "theme.json").readBytes(), dir.name)
        assertEquals(dir.name, pack.id)
        assertEquals("Plume Classic", pack.name)
        assertEquals(NodeType.COLUMN, pack.layout.type)
    }

    @Test fun railParsesAndItsFolderIsItsId() {
        val dir = packs().single { it.name == "rail" }
        val pack = readPack(File(dir, "theme.json").readBytes(), dir.name)
        assertEquals(dir.name, pack.id)
        assertEquals("Rail", pack.name)
        assertEquals(NodeType.ROW, pack.layout.type)
        val nodes = mutableListOf<Node>()
        fun walk(node: Node) { nodes += node; node.children.forEach { walk(it) } }
        walk(pack.layout)
        assertTrue("rail must have no locks", nodes.all { it.locks.isEmpty() })
        assertEquals(Items.COLUMN, nodes.single { it.component == Component.APPS }.items)
        // The cue shares the top bar's stack, so it sits in the bar's band, not over the card titles.
        val cueStack = nodes.single { n -> n.children.any { it.component == Component.CUE } }
        assertTrue("rail cue must share the top bar's stack", cueStack.children.any { it.component == Component.TOP_BAR })
    }

    @Test fun wallParsesAndItsFolderIsItsId() {
        val dir = packs().single { it.name == "wall" }
        val pack = readPack(File(dir, "theme.json").readBytes(), dir.name)
        assertEquals(dir.name, pack.id)
        assertEquals("Wall", pack.name)
        assertEquals(NodeType.STACK, pack.layout.type)
        val cards = pack.layout.children.single { it.component == Component.CARDS }
        assertEquals(ShowMode.DOWN, cards.show)
        assertTrue("wall must lock show", Prop.CARDS_SHOW in cards.locks)
        val apps = pack.layout.children.first().children.single { it.component == Component.APPS }
        assertEquals(Items.GRID, apps.items)
        assertEquals(6, apps.columns)
    }

    @Test fun everyBundledPackParses() {
        assertTrue("no bundled packs", packs().isNotEmpty())
        for (dir in packs()) {
            val pack = readPack(File(dir, "theme.json").readBytes(), dir.name)
            assertEquals("${dir.name}: folder and id must match", dir.name, pack.id)
        }
    }

    @Test fun theBundledPacksStayInsideTheAssetBudget() {
        val bytes = packs().sumOf { it.walk().filter { f -> f.isFile }.sumOf { f -> f.length() } }
        assertTrue("assets/themes is $bytes B, over the 8 KB asset budget", bytes <= 8 * 1024)
    }
}
