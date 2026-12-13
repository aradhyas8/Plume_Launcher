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
