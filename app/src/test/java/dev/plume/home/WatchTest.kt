package dev.plume.home

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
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

    @Test fun watchNextIsLeftOutWhenAllItsAppsAreOff() {
        val cards = splitCards(listOf(source("watchnext", ShowRows.Kind.WATCH_NEXT) to rows(prog("w1", "netflix")),
            source("plex") to rows(prog("p1", "plex"))), setOf("netflix"), null)
        assertEquals(listOf("plex"), cards.sources.map { it.key })
    }

    @Test fun anAppTurnedOffForWatchNextKeepsItsChannelsInSplitRows() {
        // #326: From apps is about Watch Next; a channel has its own switch.
        val sources = listOf(source("watchnext", ShowRows.Kind.WATCH_NEXT) to rows(prog("w1", "netflix"), prog("w2", "plex")),
            source("stremio", ShowRows.Kind.CONTINUE) to rows(prog("s1", "stremio")),
            source("plex") to rows(prog("p1", "plex"), prog("p2", "plex")))
        val off = setOf("plex", "stremio")
        assertEquals(listOf("watchnext", "stremio", "plex"), splitCards(sources, off, null).sources.map { it.key })
        assertEquals(listOf("w1"), splitCards(sources, off, null).list.map { it.title })
        assertEquals(listOf("s1"), splitCards(sources, off, "stremio").list.map { it.title })
        assertEquals(listOf("p1", "p2"), splitCards(sources, off, "plex").list.map { it.title })
    }

    @Test fun anAppTurnedOffForWatchNextKeepsItsChannelsInTheMixedRow() {
        val watchNext = rows(prog("w1", "netflix"), prog("same", "plex"), prog("w2", "plex"))
        val channel = listOf(50L to prog("same", "plex"), 40L to prog("p1", "plex"))
        assertEquals(listOf("w1", "same", "w2", "p1"), mixedCards(watchNext, channel, emptySet()).map { it.title })
        // The show that is also in Watch Next stays: the channel lists it too.
        assertEquals(listOf("w1", "same", "p1"), mixedCards(watchNext, channel, setOf("plex")).map { it.title })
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

    @Test fun aShowHasStartedOnlyWhenItsProgressIsAboveZero() {
        assertNull(Prog("new", "", 0, null, null, null).share)
        assertEquals(0.5f, Prog("started", "", 50, null, null, null).share!!, 0f)
    }
}
