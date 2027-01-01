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
        assertEquals(NodeType.STACK, pack.layout.type)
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
        val apps = nodes.single { it.component == Component.APPS }
        assertEquals(Items.COLUMN, apps.items)
        assertEquals(64, apps.iconSize)
        assertEquals("always", apps.names)
        // The sidebar is a fixed 212 dp: 8 inset + 64 tile + 16 gap + 112 name + 12 trailing.
        assertEquals(212, nodes.single { n -> n.children.any { it.component == Component.APPS } }.width.dp)
        // The cue sits in the top bar's band, its own stack just before the bar, so it never covers the card titles
        // and keeps the same gap to the bar whichever icons are shown.
        val cueStack = nodes.single { n -> n.children.any { it.component == Component.CUE } }
        val band = nodes.single { n -> cueStack in n.children }
        assertEquals(NodeType.ROW, band.type)
        assertEquals(Component.TOP_BAR, band.children[band.children.indexOf(cueStack) + 1].component)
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
        val files = packs().flatMap { it.walk().filter { f -> f.isFile }.toList() }
        val (classic, others) = files.filter { it.extension == "json" }.partition { it.parentFile.name == "classic" }
        assertTrue("Classic is ${classic.sumOf { it.length() }} B, over 60 KB", classic.sumOf { it.length() } <= 60 * 1024)
        assertTrue("the other themes are ${others.sumOf { it.length() }} B, over 8 KB", others.sumOf { it.length() } <= 8 * 1024)
        // Each preview picture (themes/<id>/preview.webp) has its own budget.
        for (f in files.filter { it.name == "preview.webp" }) assertTrue("${f.parentFile.name}/preview.webp is ${f.length()} B, over 8 KB", f.length() <= 8 * 1024)
    }

    @Test fun everyBundledPackHasAPreview() {
        for (dir in packs()) assertTrue("${dir.name} has no preview.webp", File(dir, "preview.webp").isFile)
    }
}
