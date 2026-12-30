package dev.plume.theme

import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemeStoreTest {
    private val vocab = ThemeFileTest.VOCAB
    private val classicBytes by lazy { ThemeFileTest.classicFile().readBytes() }
    private val railBytes = """
        {"schema":1,"id":"rail","name":"Rail","layout":{
            "type":"column","children":[{"component":"apps","width":"fill"}]
        }}
    """.trimIndent().encodeToByteArray()

    private fun readClassic(id: String): ByteArray? = classicBytes.takeIf { id == CLASSIC_PACK }

    @Test fun classicPackLoadsBundled() {
        val fallback = readThemeFallback(CLASSIC_PACK, vocab, ::readClassic, emptyMap(), "en", emptyMap())
        assertEquals(CLASSIC_PACK, fallback.pack?.id)
        assertNull(fallback.reason)
    }

    @Test fun validSelectionLoadsWithoutReadingClassic() {
        val fallback = readThemeFallback("rail", vocab, { id ->
            assertEquals("rail", id)
            railBytes
        }, emptyMap(), "en", emptyMap())
        assertEquals("rail", fallback.pack?.id)
        assertNull(fallback.reason)
    }

    @Test fun missingSelectionCanBeRetried() {
        val missing = readThemeFallback("rail", vocab, ::readClassic, emptyMap(), "en", emptyMap())
        assertNull(missing.pack)
        assertTrue(missing.reason.orEmpty(), "is missing" in missing.reason.orEmpty())

        val retry = readThemeFallback("rail", vocab, { id ->
            assertEquals("rail", id)
            railBytes
        }, emptyMap(), "en", emptyMap())
        assertEquals("rail", retry.pack?.id)
        assertNull(retry.reason)
    }

    @Test fun invalidIdIsRejectedBeforeReading() {
        var reads = 0
        val fallback = readThemeFallback("../rail", vocab, { reads++; classicBytes }, emptyMap(), "en", emptyMap())
        assertNull(fallback.pack)
        assertTrue(fallback.reason.orEmpty(), "is not a valid id" in fallback.reason.orEmpty())
        assertEquals(0, reads)
    }

    @Test fun unreadableSelectionReportsReadFailure() {
        val fallback = readThemeFallback("rail", vocab, { id ->
            if (id == "rail") throw IOException("test read failure")
            readClassic(id)
        }, emptyMap(), "en", emptyMap())
        assertNull(fallback.pack)
        assertTrue(fallback.reason.orEmpty(), "is unreadable: test read failure" in fallback.reason.orEmpty())
    }

    @Test fun invalidSelectionReportsInvalid() {
        val fallback = readThemeFallback("rail", vocab, { id ->
            // A valid document with the wrong ID is still invalid for this folder.
            assertEquals("rail", id)
            classicBytes
        }, emptyMap(), "en", emptyMap())
        assertNull(fallback.pack)
        assertTrue(fallback.reason.orEmpty(), "is invalid" in fallback.reason.orEmpty())
    }

    @Test fun readingOnePackDoesNotTryClassic() {
        val reads = mutableListOf<String>()
        val fallback = readThemeFallback("rail", vocab, { id ->
            reads.add(id)
            null
        }, emptyMap(), "en", emptyMap())
        assertNull(fallback.pack)
        assertTrue(fallback.reason.orEmpty(), "is missing" in fallback.reason.orEmpty())
        assertEquals(setOf("rail"), reads.toSet())
    }

    @Test fun classicFailureIsReported() {
        val reads = mutableListOf<String>()
        val fallback = readThemeFallback(CLASSIC_PACK, vocab, { id ->
            reads.add(id)
            null
        }, emptyMap(), "en", emptyMap())
        assertEquals(CLASSIC_PACK, reads.toSet().single())
        assertNull(fallback.pack)
        assertTrue(fallback.reason.orEmpty(), "is missing" in fallback.reason.orEmpty())
    }

    @Test fun failedSelectionDoesNotFallBackToClassic() {
        val reads = mutableListOf<String>()
        val fallback = readThemeFallback("rail", vocab, { id ->
            reads.add(id)
            if (id == CLASSIC_PACK) throw IOException("test read failure")
            null
        }, emptyMap(), "en", emptyMap())
        assertEquals(setOf("rail"), reads.toSet())
        assertNull(fallback.pack)
        assertTrue(fallback.reason.orEmpty(), "\"rail\" is missing" in fallback.reason.orEmpty())
    }

    @Test fun crashGuardNeverCountsClassic() {
        for (stored in listOf(null, "", "  ", CLASSIC_PACK)) {
            for (fails in listOf(0, 1, 99)) {
                val guard = themeGuard(stored, fails)
                assertEquals(CLASSIC_PACK, guard.pack)
                assertNull(guard.fails)
                assertTrue(guard.fellBack.not())
            }
        }
    }

    @Test fun crashGuardCountsConsecutiveNonClassicStarts() {
        assertEquals(ThemeGuard("rail", 1, false), themeGuard("rail", 0))
        assertEquals(ThemeGuard("rail", 2, false), themeGuard("rail", 1))
        assertEquals(ThemeGuard("rail", 1, false), themeGuard("rail", -3))
    }

    @Test fun crashGuardFallsBackToClassicAfterRepeatedFailures() {
        for (fails in listOf(2, 3, 99)) {
            val guard = themeGuard("rail", fails)
            assertEquals(CLASSIC_PACK, guard.pack)
            assertEquals(0, guard.fails)
            assertTrue(guard.fellBack)
        }
    }

    // ---- crashes after the first frame ----
    private val t0 = 1_000_000_000L
    private val ten = THEME_CRASH_WINDOW_MS

    @Test fun oneCrashStoresARecordAndKeepsTheTheme() {
        assertEquals(ThemeCrash("rail|$t0", false), themeCrash(null, "rail", t0))
    }

    @Test fun twoCrashesInsideTheWindowReachTheLimit() {
        assertEquals(ThemeCrash(null, true), themeCrash("rail|$t0", "rail", t0 + ten))
        assertEquals(ThemeCrash(null, true), themeCrash("rail|$t0", "rail", t0 + 1))
    }

    @Test fun twoCrashesOutsideTheWindowCountAsOne() {
        assertEquals(ThemeCrash("rail|${t0 + ten + 1}", false), themeCrash("rail|$t0", "rail", t0 + ten + 1))
    }

    @Test fun aCrashOfAnotherPackIsNotAnEarlierCrash() {
        assertEquals(ThemeCrash("wall|${t0 + 5}", false), themeCrash("rail|$t0", "wall", t0 + 5))
    }

    @Test fun classicNeverCounts() {
        assertNull(themeCrash(null, CLASSIC_PACK, t0))
        assertNull(themeCrash("classic|$t0", CLASSIC_PACK, t0 + 1))
    }

    @Test fun brokenOrFutureRecordsCountAsNoEarlierCrash() {
        for (bad in listOf("", "rail", "rail|", "rail|x", "rail|1|2", "|$t0")) {
            assertEquals(ThemeCrash("rail|$t0", false), themeCrash(bad, "rail", t0))
        }
        // The clock went back: the stored time is in the future.
        assertEquals(ThemeCrash("rail|$t0", false), themeCrash("rail|${t0 + 1}", "rail", t0))
    }

    @Test fun afterTheFallbackTheRecordIsGoneSoTheNextCrashIsTheFirst() {
        val limit = themeCrash("rail|$t0", "rail", t0 + 1)
        assertNull(limit?.record)
        assertEquals(ThemeCrash("rail|${t0 + 2}", false), themeCrash(limit?.record, "rail", t0 + 2))
    }

    @Test fun choosingAPackDropsTheRecordOfAnotherPack() {
        assertEquals("rail|$t0", themeCrashFor("rail|$t0", "rail"))
        assertNull(themeCrashFor("rail|$t0", "wall"))
        assertNull(themeCrashFor("rail|$t0", null))
        assertNull(themeCrashFor(null, "rail"))
    }
}
