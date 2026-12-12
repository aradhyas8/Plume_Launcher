package dev.plume.theme

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Every pack shipped in `assets/themes` must pass the same parser and validator a user's pack does.
 * A pack that fails here would fall back to classic on the TV, so it is a build error, not a runtime one.
 */
class BundledPacksTest {
    private val themes: File = listOf(
        File("src/main/assets/themes"),
        File("app/src/main/assets/themes"),
    ).first { it.isDirectory }

    private fun packs(): List<File> = (themes.listFiles() ?: emptyArray()).filter { it.isDirectory }.sortedBy { it.name }

    @Test fun everyBundledPackParses() {
        for (dir in packs()) {
            val bytes = File(dir, "theme.json").readBytes()
            val parsed = ThemeFile.parse(bytes, dir.name)
            assertEquals("${dir.name}: folder and id must match", dir.name, parsed.theme.id)
            assertEquals("${dir.name}: nothing may be dropped", 0, parsed.dropped)
            assertTrue("${dir.name}: a pack needs a focusable component",
                parsed.theme.layout.hasFocusable())
        }
    }

    @Test fun theBundledPacksStayInsideTheAssetBudget() {
        val bytes = packs().sumOf { it.walk().filter { f -> f.isFile }.sumOf { f -> f.length() } }
        assertTrue("assets/themes is $bytes B, over the 32 KB asset budget", bytes <= 32 * 1024)
    }

    /** classic and rail are the two the plan ships in this release; wall waits on the vertical-scroll fix. */
    @Test fun classicAndRailArePresent() {
        assertEquals(listOf("classic", "rail"), packs().map { it.name })
    }

    /** The wall pack is kept beside the plan, so it cannot rot silently while it is held back. */
    @Test fun theHeldBackWallPackStillParses() {
        val file = listOf(File("design/theme-packs/wall.json"), File("../design/theme-packs/wall.json"), File("app/../design/theme-packs/wall.json")).first { it.exists() }
        val parsed = ThemeFile.parse(file.readBytes(), "wall")
        assertEquals(0, parsed.dropped)
        assertTrue(parsed.theme.layout.hasFocusable())
    }

    private fun Node.hasFocusable(): Boolean =
        component in FOCUSABLE || children.any { it.hasFocusable() }

    private companion object {
        val FOCUSABLE = setOf(Component.CLOCK, Component.TOP_BAR, Component.APPS, Component.CARDS)
    }
}
