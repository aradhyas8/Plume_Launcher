package dev.plume.theme

import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemePickerTest {
    private val vocab = ThemeFileTest.VOCAB
    private val classicBytes by lazy { ThemeFileTest.classicFile().readBytes() }
    private val railBytes = """
        {"schema":1,"id":"rail","name":"Rail","layout":{
            "type":"column","children":[{"component":"apps","width":"fill"}]
        }}
    """.trimIndent().encodeToByteArray()

    private fun packs() = themePacks(listOf("rail", "classic", "gone", "broken"), vocab) { id ->
        when (id) {
            CLASSIC_PACK -> classicBytes
            "rail" -> railBytes
            "broken" -> """{"schema":1,"id":"broken"}""".encodeToByteArray()
            else -> null
        }
    }

    @Test fun listingParsesValidPacksAndNamesInvalidOnes() {
        val packs = packs()
        assertEquals(listOf("broken", "classic", "rail"), packs.map { it.id }) // sorted, missing folder skipped
        assertEquals("Plume Classic", packs.first { it.id == CLASSIC_PACK }.name)
        assertTrue(packs.first { it.id == "broken" }.valid.not())
        assertTrue(packs.first { it.id == "broken" }.reason.orEmpty().isNotBlank())
    }

    @Test fun unreadablePackIsListedInvalidNotThrown() {
        val packs = themePacks(listOf("rail"), vocab) { throw IOException("test read failure") }
        assertEquals(1, packs.size)
        assertTrue(packs[0].valid.not())
        assertTrue(packs[0].reason.orEmpty(), "test read failure" in packs[0].reason.orEmpty())
    }

    @Test fun aThemeThatDoesNotReadIsListedFromItsOlderRelease() {
        val releases = mutableListOf("broken".encodeToByteArray(), "{}".encodeToByteArray(), railBytes)
        val pack = themePacks(listOf("rail"), vocab, { releases.removeAt(0); true }) { releases[0] }.single()
        assertTrue(pack.reason.orEmpty(), pack.valid)
        assertEquals("Rail", pack.name)
    }
}
