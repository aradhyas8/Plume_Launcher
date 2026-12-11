package dev.plume.home

import org.junit.Assert.assertEquals
import org.junit.Test

class WatchTest {
    private fun prog(title: String, pkg: String, image: String? = "img/$title", intent: String? = "open/$title") =
        Prog(title, "", 0, image, intent, pkg)

    private fun source(key: String, kind: ShowRows.Kind = ShowRows.Kind.OTHER) = ShowRows.Source(key, "Title $key", kind)

    /** Newest first: the first row gets the highest sort key. */
    private fun rows(vararg p: Prog) = p.mapIndexed { i, it -> (100L - i) to it }

    @Test fun sourcesAreOrderedWatchNextThenContinueThenOtherAndEmptyOnesAreLeftOut() {
        val cards = splitCards(listOf(
            source("plex", ShowRows.Kind.OTHER) to rows(prog("p1", "plex")),
            source("empty", ShowRows.Kind.CONTINUE) to emptyList(),
            source("stremio", ShowRows.Kind.CONTINUE) to rows(prog("s1", "stremio")),
            source("watchnext", ShowRows.Kind.WATCH_NEXT) to rows(prog("w1", "netflix")),
        ), emptySet(), null)
        assertEquals(listOf("watchnext", "stremio", "plex"), cards.sources.map { it.key })
        assertEquals(listOf("Title watchnext", "Title stremio", "Title plex"), cards.sources.map { it.title })
        assertEquals("watchnext", cards.current?.key)
        assertEquals(listOf("w1"), cards.list.map { it.title })
    }

    @Test fun theSavedSourceIsOnShowUnlessItIsGone() {
        val sources = listOf(source("watchnext", ShowRows.Kind.WATCH_NEXT) to rows(prog("w1", "netflix")),
            source("plex") to rows(prog("p1", "plex")))
        assertEquals("plex", splitCards(sources, emptySet(), "plex").current?.key)
        assertEquals("Title plex", splitCards(sources, emptySet(), "plex").current?.title)
        assertEquals("watchnext", splitCards(sources, emptySet(), "gone").current?.key)
    }

    @Test fun turnedOffAppsAndRepeatsAreLeftOut() {
        val cards = splitCards(listOf(source("watchnext", ShowRows.Kind.WATCH_NEXT) to rows(
            prog("a", "netflix"), prog("b", "off.app"), prog("a again", "netflix", intent = "open/a"),
            prog("c", "netflix", intent = null), prog("c", "disney", intent = null),
        )), setOf("off.app"), null)
        assertEquals(listOf("a", "c"), cards.list.map { it.title })
    }

    @Test fun eachAppGetsThreePlacesUpFrontAndARowHoldsTwentyCards() {
        val many = (1..25).map { prog("n$it", "netflix") } + prog("d1", "disney")
        val cards = splitCards(listOf(source("watchnext", ShowRows.Kind.WATCH_NEXT) to rows(*many.toTypedArray())), emptySet(), null)
        assertEquals(20, cards.list.size)
        assertEquals(listOf("n1", "n2", "n3", "d1", "n4"), cards.list.take(5).map { it.title })
    }

    @Test fun aSourceWhoseAppsAreAllOffIsLeftOut() {
        val cards = splitCards(listOf(source("watchnext", ShowRows.Kind.WATCH_NEXT) to rows(prog("w1", "netflix")),
            source("plex") to rows(prog("p1", "plex"))), setOf("plex"), null)
        assertEquals(listOf("watchnext"), cards.sources.map { it.key })
    }

    @Test fun theFirstFourPostersOfTheOtherSourcesLoadAheadUpToEight() {
        fun four(key: String) = source(key) to rows(*(1..6).map { prog("$key$it", key) }.toTypedArray())
        val cards = splitCards(listOf(source("watchnext", ShowRows.Kind.WATCH_NEXT) to rows(prog("w1", "netflix")), four("x"), four("y"), four("z")), emptySet(), null)
        assertEquals(listOf("img/x1", "img/x2", "img/x3", "img/x4", "img/y1", "img/y2", "img/y3", "img/y4"), cards.ahead)
    }

    @Test fun postersWithoutAnImageAreSkippedAhead() {
        val cards = splitCards(listOf(source("watchnext", ShowRows.Kind.WATCH_NEXT) to rows(prog("w1", "netflix")),
            source("x") to rows(prog("x1", "x", image = null), prog("x2", "x"))), emptySet(), null)
        assertEquals(listOf("img/x2"), cards.ahead)
    }
}
