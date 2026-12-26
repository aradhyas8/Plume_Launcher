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

    @Test fun absentOrBlankSelectionLoadsBundledClassic() {
        for (stored in listOf(null, "", "  ")) {
            val load = loadThemePack(stored, vocab, ::readClassic)
            assertEquals(CLASSIC_PACK, load.pack)
            assertEquals(CLASSIC_PACK, load.theme?.id)
            assertNull(load.reason)
        }
    }

    @Test fun validSelectionLoadsWithoutReadingClassic() {
        val load = loadThemePack("rail", vocab) { id ->
            assertEquals("rail", id)
            railBytes
        }
        assertEquals("rail", load.pack)
        assertEquals("rail", load.theme?.id)
        assertNull(load.reason)
    }

    @Test fun missingSelectionFallsBackAndStoredIdCanBeRetried() {
        val prefs = mapOf(THEME_PACK to "rail")
        val fallback = loadThemePack(prefs[THEME_PACK], vocab, ::readClassic)
        assertClassicFallback(fallback, "is missing")

        val retry = loadThemePack(prefs[THEME_PACK], vocab) { id ->
            assertEquals("rail", id)
            railBytes
        }
        assertEquals("rail", retry.theme?.id)
        assertNull(retry.reason)
    }

    @Test fun invalidIdIsRejectedBeforeReading() {
        val load = loadThemePack("../rail", vocab) { id ->
            assertEquals(CLASSIC_PACK, id)
            classicBytes
        }
        assertClassicFallback(load, "is not a valid id")
    }

    @Test fun unreadableSelectionFallsBackToClassic() {
        val load = loadThemePack("rail", vocab) { id ->
            if (id == "rail") throw IOException("test read failure")
            readClassic(id)
        }
        assertClassicFallback(load, "is unreadable: test read failure")
    }

    @Test fun invalidSelectionFallsBackToClassic() {
        val load = loadThemePack("rail", vocab) { id ->
            // A valid document with the wrong ID is still invalid for this folder.
            assertTrue(id == "rail" || id == CLASSIC_PACK)
            classicBytes
        }
        assertClassicFallback(load, "is invalid")
    }

    @Test fun readingOnePackDoesNotTryClassic() {
        val (pack, reason) = readPack("rail", vocab) { id ->
            assertEquals("rail", id)
            null
        }
        assertNull(pack)
        assertTrue(reason.orEmpty(), "is missing" in reason.orEmpty())
    }

    @Test fun classicFailureIsReturnedWithoutRetryingIt() {
        val reads = mutableListOf<String>()
        val load = loadThemePack(CLASSIC_PACK, vocab) { id ->
            reads.add(id)
            null
        }
        assertEquals(listOf(CLASSIC_PACK), reads)
        assertEquals(CLASSIC_PACK, load.pack)
        assertNull(load.theme)
        assertTrue(load.reason.orEmpty(), "is missing" in load.reason.orEmpty())
    }

    @Test fun failedFallbackReportsBothFailures() {
        val reads = mutableListOf<String>()
        val load = loadThemePack("rail", vocab) { id ->
            reads.add(id)
            if (id == CLASSIC_PACK) throw IOException("test read failure")
            null
        }
        assertEquals(listOf("rail", CLASSIC_PACK), reads)
        assertEquals(CLASSIC_PACK, load.pack)
        assertNull(load.theme)
        val reason = load.reason.orEmpty()
        assertTrue(reason, "\"rail\" is missing" in reason)
        assertTrue(reason, "\"classic\" is unreadable: test read failure" in reason)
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

    private fun assertClassicFallback(load: ThemeLoad, expectedReason: String) {
        assertEquals(CLASSIC_PACK, load.pack)
        assertEquals(CLASSIC_PACK, load.theme?.id)
        assertTrue(load.reason.orEmpty(), expectedReason in load.reason.orEmpty())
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
