package dev.plume.theme

import java.io.File
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemePickerTest {
    private val classicBytes by lazy {
        listOf(
            File("src/main/assets/themes/classic/theme.json"),
            File("app/src/main/assets/themes/classic/theme.json"),
        ).first { it.exists() }.readBytes()
    }

    @Test fun listsBundledPacksAndSkipsMissingDirectories() {
        val packs = themePacks(listOf("missing", "classic")) { id -> classicBytes.takeIf { id == CLASSIC_PACK } }

        assertEquals(listOf(CLASSIC_PACK), packs.map { it.id })
        assertEquals("Plume Classic", packs.single().name)
        assertTrue(packs.single().valid)
    }

    @Test fun listsInvalidPackButRefusesIt() {
        val broken = JSONObject(classicBytes.toString(Charsets.UTF_8)).apply {
            put("id", "broken")
            getJSONObject("styles").getJSONObject("palette").getJSONObject("light").put("ground", "#12345")
        }.toString().toByteArray()
        val packs = themePacks(listOf("classic", "broken")) { if (it == "broken") broken else classicBytes }

        val invalid = packs.single { it.id == "broken" }
        assertFalse(invalid.valid)
        assertTrue(invalid.reason.orEmpty().isNotEmpty())
        assertEquals(null, selectableThemePack("broken", packs))
        assertEquals(CLASSIC_PACK, selectableThemePack(CLASSIC_PACK, packs)?.id)
    }
}
