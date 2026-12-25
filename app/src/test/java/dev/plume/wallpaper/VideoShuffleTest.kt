package dev.plume.wallpaper

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.random.Random

class VideoShuffleTest {
    @Test fun roundCoversEveryItemOnceAndAvoidsImmediateRepeat() {
        val deck = ShuffleDeck<String>(Random(7))
        val items = listOf("a", "b", "c", "d")
        deck.reset(items)
        val firstRound = (0 until items.size).mapNotNull { deck.next() }
        assertEquals(items.toSet(), firstRound.toSet())
        assertEquals(items.size, firstRound.size)

        deck.reset(items)
        val secondRound = (0 until items.size).mapNotNull { deck.next() }
        assertEquals(items.toSet(), secondRound.toSet())
        assertTrue("first of next round must differ from last of previous", secondRound.first() != firstRound.last())
    }

    @Test fun singleItemRoundStillReturnsIt() {
        val deck = ShuffleDeck<String>(Random(1))
        deck.reset(listOf("only"))
        assertEquals("only", deck.next())
        deck.reset(listOf("only"))
        assertEquals("only", deck.next())
    }

    @Test fun removeAndEmptyDeckReturnNull() {
        val deck = ShuffleDeck<String>(Random(2))
        deck.reset(listOf("a", "b"))
        deck.remove("a")
        deck.remove("b")
        assertNull(deck.next())
    }

    @Test fun catalogFilesAreExistingDedupedCatalogEntriesOnly() {
        val dir = File("build/tmp/video-shuffle-test").apply { deleteRecursively(); mkdirs() }
        File(dir, "one.mp4").writeText("x")
        File(dir, "two.mp4").writeText("x")
        File(dir, "own.mp4").writeText("x")
        File(dir, "missing.mp4").apply { writeText("x"); delete() }
        val scenes = listOf(
            VideoScene("s", "c", "One", "one.mp4", "https://example/1"),
            VideoScene("s", "c", "One again", "one.mp4", "https://example/2"),
            VideoScene("s", "c", "Two", "two.mp4", "https://example/3"),
            VideoScene("s", "c", "Missing", "missing.mp4", "https://example/4"),
        )
        val files = shuffleCatalogFiles(scenes, dir)
        assertEquals(listOf("one.mp4", "two.mp4"), files.map { it.name })
    }
}
