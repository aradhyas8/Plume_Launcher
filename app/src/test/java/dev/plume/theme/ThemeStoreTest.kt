package dev.plume.theme

import java.io.File
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemeStoreTest {
    private val classicBytes by lazy {
        listOf(
            File("src/main/assets/themes/classic/theme.json"),
            File("app/src/main/assets/themes/classic/theme.json"),
        ).first { it.exists() }.readBytes()
    }

    /** Only the bundled pack exists; every other id reads as missing unless a test overrides it. */
    private fun read(id: String): ByteArray? = classicBytes.takeIf { id == CLASSIC_PACK }

    @Test fun noStoredPackLoadsClassic() {
        val load = loadThemePack(null, ::read)
        assertEquals(CLASSIC_PACK, load.pack)
        assertEquals(CLASSIC_PACK, load.theme?.id)
        assertNull(load.reason)
    }

    @Test fun unknownPackFallsBackToClassicAndReportsWhy() {
        val load = loadThemePack("missing", ::read)
        assertEquals(CLASSIC_PACK, load.pack)
        assertEquals(CLASSIC_PACK, load.theme?.id)
        assertTrue(load.reason.orEmpty(), "missing" in load.reason.orEmpty())
    }

    @Test fun invalidPackFallsBackToClassicWithoutThrowing() {
        val bad = JSONObject(classicBytes.toString(Charsets.UTF_8)).apply {
            put("id", "broken")
            getJSONObject("styles").getJSONObject("palette").getJSONObject("light").put("ground", "#12345")
        }.toString().toByteArray()
        val load = loadThemePack("broken") { if (it == "broken") bad else classicBytes }
        assertEquals(CLASSIC_PACK, load.pack)
        assertEquals(CLASSIC_PACK, load.theme?.id)
        assertNotNull(load.reason)
        assertTrue(load.reason.orEmpty(), "broken" in load.reason.orEmpty())
    }

    @Test fun selectingAMissingPackDoesNotReadAFallback() {
        val reads = mutableListOf<String>()
        val (theme, reason) = readPack("missing") { id -> reads.add(id); read(id) }
        assertEquals(listOf("missing"), reads)
        assertNull(theme)
        assertTrue(reason.orEmpty().contains("is missing"))
    }

    @Test fun storedPackSurvivesAReadWriteRoundTrip() {
        val prefs = mutableMapOf<String, String>()
        assertEquals(CLASSIC_PACK, themePack { prefs[it] })
        setThemePack({ prefs[THEME_PACK] = it }, "rail")
        assertEquals("rail", themePack { prefs[it] })
        assertEquals("rail", prefs[THEME_PACK])
    }
}