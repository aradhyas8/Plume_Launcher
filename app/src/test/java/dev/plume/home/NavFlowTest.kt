package dev.plume.home

import android.view.KeyEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * §4.5's five rules in order, on fake stops: a stop on strings needs no Android framework, so the flow that decides
 * where a key goes can be tested here, away from a TV.
 */
class NavFlowTest {
    // Shared geometry, roughly Classic: the bar on top, the apps in the middle, the cards below.
    private val barBox = Box(1400, 54, 1824, 126)
    private val appsBox = Box(64, 349, 1856, 645)
    private val cardsBox = Box(64, 655, 1856, 1064)

    private fun stop(
        id: String,
        box: Box? = null,
        entry: (String) -> String? = { "$id.entry" },
        owns: (String) -> Boolean = { it.startsWith("$id.") },
        step: (String, Int) -> String? = { _, _ -> null },
        edge: (String, Int) -> String? = { _, _ -> null },
    ) = Stop(id, { box }, entry, owns, step, edge)

    private val apps = stop("apps", box = appsBox)
    private val cards = stop("cards", box = cardsBox)
    private val topBar = stop("topBar", box = barBox)
    private val stops = listOf(apps, cards, topBar)
    private val onFirstTile = Box(96, 397, 316, 549)
    private val onLastTile = Box(1636, 397, 1856, 549)
    private val onFirstIcon = Box(1400, 54, 1472, 126)

    @Test fun ruleOneTheComponentsOwnStepWins() {
        val apps = stop("apps", box = appsBox, step = { _, key -> if (key == KeyEvent.KEYCODE_DPAD_RIGHT) "apps.2" else null })
        val nav = navFlow(listOf(apps, cards, topBar), "apps.1", KeyEvent.KEYCODE_DPAD_RIGHT, srcBox = onFirstTile)
        assertTrue(nav is Nav.Focus<*>)
        assertEquals("apps.2", nav.view)
    }

    @Test fun ruleThreeWouldPickTheBarUpRightWithoutTheRowsStep() {
        // The cards' own box is out of the candidate set, so from the first card the top bar is all that lies right.
        val nav = navFlow(stops, "cards.1", KeyEvent.KEYCODE_DPAD_RIGHT, srcBox = Box(96, 703, 536, 805))
        assertEquals("topBar.entry", nav.view)
    }

    @Test fun ruleOneStepsAlongTheRowBeforeThatBar() {
        // The next card is beside it in the row but is not a box: the row's own step takes Right before the geometry.
        val cards = stop("cards", box = cardsBox, step = { _, key -> if (key == KeyEvent.KEYCODE_DPAD_RIGHT) "cards.2" else null })
        val nav = navFlow(listOf(apps, cards, topBar), "cards.1", KeyEvent.KEYCODE_DPAD_RIGHT, srcBox = Box(96, 703, 536, 805))
        assertTrue(nav is Nav.Focus<*>)
        assertEquals("cards.2", nav.view)
    }

    @Test fun ruleOneKeepsTheRowsEndsSoTheBarCannotTakeThem() {
        // At the last card the row keeps focus, as the ladder did: the bar up right of it must not take the Right.
        val cards = stop("cards", box = cardsBox, step = { _, key -> if (key == KeyEvent.KEYCODE_DPAD_RIGHT) "cards.stay" else null })
        val nav = navFlow(listOf(apps, cards, topBar), "cards.4", KeyEvent.KEYCODE_DPAD_RIGHT, srcBox = Box(96, 703, 536, 805))
        assertTrue(nav is Nav.Focus<*>)
        assertEquals("cards.stay", nav.view)
    }

    @Test fun ruleOneComesBeforeRuleTwo() {
        // Up out of a revealed component would go back where it came from, but the component's own step comes first.
        val cards = stop(
            "cards", box = cardsBox,
            entry = { "apps.last" },
            step = { _, key -> if (key == KeyEvent.KEYCODE_DPAD_UP) "cards.title" else null },
        )
        val nav = navFlow(
            listOf(apps, cards, topBar), "cards.1", KeyEvent.KEYCODE_DPAD_UP, srcBox = Box(96, 703, 536, 805),
            revealed = cards, revealedFrom = APPS_ID,
        )
        assertTrue(nav is Nav.Focus<*>)
        assertEquals("cards.title", nav.view)
    }

    @Test fun ruleTwoUpOutOfARevealedComponentGoesBackWhereItCameFrom() {
        // The overlay's own entry names its inside; the component it was revealed from owns where focus returns (§4.5 rule 2).
        val overlay = stop("overlay", box = cardsBox, entry = { "overlay.1" })
        val apps = stop(APPS_ID, box = appsBox, entry = { "apps.last" })
        val nav = navFlow(
            listOf(apps, cards, topBar, overlay), "overlay.1", KeyEvent.KEYCODE_DPAD_UP, srcBox = Box(96, 703, 536, 805),
            revealed = overlay, revealedFrom = APPS_ID, hidden = null,
        )
        assertTrue(nav is Nav.Unreveal<*>)
        assertEquals("apps.last", nav.view)
    }

    @Test fun ruleThreeTheBoxThatLiesThatWayIsEnteredByItsOwnRuleOfTheComponentLeaving() {
        var seen = ""
        val cards = stop("cards", box = cardsBox, entry = { from -> seen = from; if (from == APPS_ID) "cards.title" else "cards.1" })
        val nav = navFlow(listOf(apps, cards, topBar), "apps.1", KeyEvent.KEYCODE_DPAD_DOWN, srcBox = onFirstTile)
        assertEquals(APPS_ID, seen) // Q4: the cards row reads which component focus is leaving
        assertEquals("cards.title", nav.view)
    }

    @Test fun ruleThreeNeverPicksTheComponentTheFocusIsIn() {
        // Only the apps row has a box; the focus is already inside it, so there is nothing for the key to reach.
        val nav = navFlow(listOf(apps, stop("cards"), topBar), "apps.1", KeyEvent.KEYCODE_DPAD_DOWN, srcBox = onFirstTile)
        assertTrue(nav is Nav.None)
        assertNull(nav.view)
    }

    @Test fun ruleThreeIsSkippedWhenThereIsNoBoxForTheFocusedView() {
        val nav = navFlow(stops, "apps.1", KeyEvent.KEYCODE_DPAD_DOWN, srcBox = null)
        assertTrue(nav is Nav.None)
    }

    @Test fun ruleFourDownRevealsAHiddenComponent() {
        val hidden = stop("cards", box = null, entry = { "cards.1" })
        val nav = navFlow(listOf(apps, hidden, topBar), "apps.1", KeyEvent.KEYCODE_DPAD_DOWN, srcBox = onFirstTile, hidden = hidden)
        assertTrue(nav is Nav.Reveal<*>)
        assertSame(hidden, (nav as Nav.Reveal<*>).stop)
        assertEquals("cards.1", nav.view)
    }

    @Test fun ruleThreeComesBeforeRuleFourSoAVisibleBoxWins() {
        val hidden = stop("cards", box = null, entry = { "cards.1" })
        val nav = navFlow(listOf(apps, cards, topBar), "apps.1", KeyEvent.KEYCODE_DPAD_DOWN, srcBox = onFirstTile, hidden = hidden)
        assertTrue(nav is Nav.Focus<*>)
        assertEquals("cards.entry", nav.view)
    }

    @Test fun ruleFiveTheComponentsOwnEdgeMovesFocus() {
        val apps = stop("apps", box = appsBox, edge = { _, key -> if (key == KeyEvent.KEYCODE_DPAD_RIGHT) "apps.first" else null })
        // Nothing lies right of the last tile, so the row's own edge rule takes the key and wraps.
        val nav = navFlow(listOf(apps, stop("cards"), topBar), "apps.8", KeyEvent.KEYCODE_DPAD_RIGHT, srcBox = onLastTile)
        assertTrue(nav is Nav.Focus<*>)
        assertEquals("apps.first", nav.view)
    }

    @Test fun ruleThreeBeatsTheAppsRowsRightEdgeWrap() {
        // A panel to the right of the row gets Right before the row's own wrap (plan §4.5, Edges).
        val side = stop("side", box = Box(1900, 397, 2100, 549), entry = { "side.1" })
        val nav = navFlow(listOf(apps, stop("cards"), topBar, side), "apps.8", KeyEvent.KEYCODE_DPAD_RIGHT, srcBox = onLastTile)
        assertTrue(nav is Nav.Focus<*>)
        assertEquals("side.1", nav.view)
    }

    @Test fun nothingThatClaimsTheKeyIsLeftToAndroid() {
        val nav = navFlow(stops, "apps.1", KeyEvent.KEYCODE_DPAD_LEFT, srcBox = onFirstTile)
        assertTrue(nav is Nav.None)
        assertNull(nav.view)
    }

    @Test fun nothingInTheRowsAtAllLeavesTheKeyToAndroid() {
        val nav = navFlow(stops, null, KeyEvent.KEYCODE_DPAD_DOWN)
        assertTrue(nav is Nav.None)
    }

    @Test fun q4TheCardsRowLandsOnItsTitleFromTheAppsRow() {
        // By title mode: the title can take focus, so entering from the apps row lands on it.
        val cards = stop("cards", box = cardsBox, entry = { from -> if (from == APPS_ID) "cards.title" else "cards.card" })
        val nav = navFlow(listOf(apps, cards, topBar), "apps.1", KeyEvent.KEYCODE_DPAD_DOWN, srcBox = onFirstTile)
        assertEquals("cards.title", nav.view)
    }

    @Test fun q4TheCardsRowLandsOnACardFromTheTopBar() {
        // By title mode too, but entered from anywhere else the title is skipped, so the top bar drops onto a card.
        val cards = stop("cards", box = cardsBox, entry = { from -> if (from == APPS_ID) "cards.title" else "cards.card" })
        val nav = navFlow(listOf(cards, topBar), "topBar.1", KeyEvent.KEYCODE_DPAD_DOWN, srcBox = onFirstIcon)
        assertEquals("cards.card", nav.view)
    }
}
