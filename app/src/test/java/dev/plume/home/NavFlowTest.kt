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
        entry: (String, Int) -> String? = { _, _ -> "$id.entry" },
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

    // The cards stop mirroring WatchRow: [watchStep] for the index, LEFT at the end falls through to the boxes
    // (then the edge keeps focus), RIGHT at the end keeps focus in [step] itself.
    private fun cardsStop(box: Box, count: Int = 4) = stop(
        "cards", box = box,
        step = { v, key ->
            val at = v.removePrefix("cards.").toIntOrNull() ?: -1
            val to = watchStep(at, key, count)
            when {
                to >= 0 -> "cards.$to"
                key == KeyEvent.KEYCODE_DPAD_RIGHT && at in 0 until count -> v
                else -> null
            }
        },
        edge = { v, key -> if (key == KeyEvent.KEYCODE_DPAD_DOWN || key == KeyEvent.KEYCODE_DPAD_LEFT) v else null },
    )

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

    @Test fun aGridsLastTileLeavesFromTheGridsEnd() {
        // One app under a bar that ends a little further than the grid does: Right stays, by the grid's own edge.
        val grid = stop("apps", box = Box(64, 349, 1816, 645), edge = { v, _ -> v })
        val src = onFirstTile.toEndOf(grid.box())
        assertEquals("topBar.entry", navFlow(listOf(grid, topBar), "apps.0", KeyEvent.KEYCODE_DPAD_RIGHT, srcBox = onFirstTile).view)
        assertEquals("apps.0", navFlow(listOf(grid, topBar), "apps.0", KeyEvent.KEYCODE_DPAD_RIGHT, srcBox = src).view)
        // What stands beside the grid is still reached.
        val side = stop("side", box = Box(1840, 349, 1900, 645))
        assertEquals("side.entry", navFlow(listOf(grid, topBar, side), "apps.0", KeyEvent.KEYCODE_DPAD_RIGHT, srcBox = src).view)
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
            entry = { _, _ -> "apps.last" },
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
        val overlay = stop("overlay", box = cardsBox, entry = { _, _ -> "overlay.1" })
        val apps = stop(APPS_ID, box = appsBox, entry = { _, _ -> "apps.last" })
        val nav = navFlow(
            listOf(apps, cards, topBar, overlay), "overlay.1", KeyEvent.KEYCODE_DPAD_UP, srcBox = Box(96, 703, 536, 805),
            revealed = overlay, revealedFrom = APPS_ID, hidden = null,
        )
        assertTrue(nav is Nav.Unreveal<*>)
        assertEquals("apps.last", nav.view)
    }

    @Test fun ruleThreeTheBoxThatLiesThatWayIsEnteredByItsOwnRuleOfTheComponentLeaving() {
        var seen = ""
        val cards = stop("cards", box = cardsBox, entry = { from, _ -> seen = from; if (from == APPS_ID) "cards.title" else "cards.1" })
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
        val hidden = stop("cards", box = null, entry = { _, _ -> "cards.1" })
        val nav = navFlow(listOf(apps, hidden, topBar), "apps.1", KeyEvent.KEYCODE_DPAD_DOWN, srcBox = onFirstTile, hidden = hidden)
        assertTrue(nav is Nav.Reveal<*>)
        assertSame(hidden, (nav as Nav.Reveal<*>).stop)
        assertEquals("cards.1", nav.view)
    }

    @Test fun ruleThreeComesBeforeRuleFourSoAVisibleBoxWins() {
        val hidden = stop("cards", box = null, entry = { _, _ -> "cards.1" })
        val nav = navFlow(listOf(apps, cards, topBar), "apps.1", KeyEvent.KEYCODE_DPAD_DOWN, srcBox = onFirstTile, hidden = hidden)
        assertTrue(nav is Nav.Focus<*>)
        assertEquals("cards.entry", nav.view)
    }

    @Test fun ruleFiveTheComponentsOwnEdgeMovesFocus() {
        val apps = stop("apps", box = appsBox, edge = { _, key -> if (key == KeyEvent.KEYCODE_DPAD_RIGHT) "apps.edge" else null })
        // Nothing lies right of the last tile, so the component's own edge rule takes the key.
        val nav = navFlow(listOf(apps, stop("cards"), topBar), "apps.8", KeyEvent.KEYCODE_DPAD_RIGHT, srcBox = onLastTile)
        assertTrue(nav is Nav.Focus<*>)
        assertEquals("apps.edge", nav.view)
    }

    @Test fun ruleThreeBeatsTheComponentsOwnEdge() {
        // A panel to the right of the row gets Right before the component's own edge rule (plan §4.5, Edges).
        val side = stop("side", box = Box(1900, 397, 2100, 549), entry = { _, _ -> "side.1" })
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
        val cards = stop("cards", box = cardsBox, entry = { from, _ -> if (from == APPS_ID) "cards.title" else "cards.card" })
        val nav = navFlow(listOf(apps, cards, topBar), "apps.1", KeyEvent.KEYCODE_DPAD_DOWN, srcBox = onFirstTile)
        assertEquals("cards.title", nav.view)
    }

    @Test fun q4TheCardsRowLandsOnACardFromTheTopBar() {
        // By title mode too, but entered from anywhere else the title is skipped, so the top bar drops onto a card.
        val cards = stop("cards", box = cardsBox, entry = { from, _ -> if (from == APPS_ID) "cards.title" else "cards.card" })
        val nav = navFlow(listOf(cards, topBar), "topBar.1", KeyEvent.KEYCODE_DPAD_DOWN, srcBox = onFirstIcon)
        assertEquals("cards.card", nav.view)
    }

    // The cards entry as WatchRow writes it: Down from the apps lands on the title, any other way in lands on a card.
    private fun cardsEnteredByKey(box: Box) = stop("cards", box = box, entry = { from, key ->
        if (from == APPS_ID && key == KeyEvent.KEYCODE_DPAD_DOWN) "cards.title" else "cards.0"
    })

    @Test fun q4SideBySideAppsEnterACardWithRight() {
        // Rail: the apps column is left of the cards, so Right from a tile lands on a card, not the title.
        val railAppsBox = Box(56, 178, 656, 1024)
        val railApps = stop("apps", box = railAppsBox)
        val nav = navFlow(
            listOf(railApps, cardsEnteredByKey(Box(624, 660, 1896, 1072)), topBar),
            "apps.1", KeyEvent.KEYCODE_DPAD_RIGHT, srcBox = Box(96, 397, 616, 549),
        )
        assertEquals("cards.0", nav.view)
    }

    @Test fun q4StackedAppsEnterTheTitleWithDown() {
        // Classic and Wall: the apps lie above the cards, so Down from a tile still lands on the title.
        val nav = navFlow(listOf(apps, cardsEnteredByKey(cardsBox), topBar), "apps.1", KeyEvent.KEYCODE_DPAD_DOWN, srcBox = onFirstTile)
        assertEquals("cards.title", nav.view)
    }

    @Test fun q4AppsToTheRightOfTheCardsEnterACardWithLeft() {
        // Apps lie right of the cards: Left from a tile is not Down, so it lands on a card, not the title.
        val rightApps = stop("apps", box = Box(1040, 178, 1900, 1024))
        val nav = navFlow(
            listOf(rightApps, cardsEnteredByKey(Box(56, 660, 1000, 1072)), topBar),
            "apps.1", KeyEvent.KEYCODE_DPAD_LEFT, srcBox = Box(1100, 397, 1320, 549),
        )
        assertEquals("cards.0", nav.view)
    }

    @Test fun leftFromFirstCardStaysOnCardInClassic() {
        // Classic boxes: nothing lies left of the first card, so rule 3 finds no box and the edge (rule 5) keeps focus.
        val nav = navFlow(listOf(apps, cardsStop(cardsBox), topBar), "cards.0", KeyEvent.KEYCODE_DPAD_LEFT, srcBox = Box(96, 703, 536, 805))
        assertTrue(nav is Nav.Focus<*>)
        assertEquals("cards.0", nav.view)
    }

    @Test fun leftFromFirstCardReachesAppsInRail() {
        // Rail boxes: the apps column lies left of the cards, so Left at the row's end falls through to rule 3's geometry.
        val railApps = stop("apps", box = Box(56, 178, 656, 1024))
        val railTopBar = stop("topBar", box = Box(1440, 48, 1864, 120))
        val railCards = cardsStop(Box(624, 660, 1896, 1072))
        val nav = navFlow(listOf(railApps, railCards, railTopBar), "cards.0", KeyEvent.KEYCODE_DPAD_LEFT, srcBox = Box(672, 724, 1086, 930))
        assertTrue(nav is Nav.Focus<*>)
        assertEquals("apps.entry", nav.view)
    }

    @Test fun leftFromFirstCardStaysOnCardInWallWhenRevealed() {
        // Wall boxes with the cards revealed over the apps: no box lies left of the first card, so the edge keeps focus.
        val wallApps = stop("apps", box = Box(80, 183, 1840, 1040))
        val wallTopBar = stop("topBar", box = Box(1416, 48, 1840, 120))
        val wallCards = cardsStop(Box(64, 739, 1856, 1048))
        val nav = navFlow(
            listOf(wallApps, wallCards, wallTopBar), "cards.0", KeyEvent.KEYCODE_DPAD_LEFT, srcBox = Box(96, 771, 510, 977),
            revealed = wallCards, revealedFrom = APPS_ID,
        )
        assertTrue(nav is Nav.Focus<*>)
        assertEquals("cards.0", nav.view)
    }

    @Test fun rightFromLastCardStaysOnCard() {
        // Unchanged: Right at the row's end keeps focus in the row's own step, so the top bar up right cannot take it.
        val nav = navFlow(listOf(apps, cardsStop(cardsBox), topBar), "cards.3", KeyEvent.KEYCODE_DPAD_RIGHT, srcBox = Box(1408, 703, 1824, 805))
        assertTrue(nav is Nav.Focus<*>)
        assertEquals("cards.3", nav.view)
    }

    private fun verticalCardsStop(box: Box, count: Int = 4) = stop(
        "cards", box = box,
        step = { v, key ->
            val at = v.removePrefix("cards.").toIntOrNull() ?: -1
            watchStep(at, key, count, vertical = true).takeIf { it >= 0 }?.let { "cards.$it" }
        },
        edge = { v, key -> v.takeIf { focusDir(key) != 0 } },
    )

    @Test fun verticalCardsEnterAndLeaveVerticalBoxes() {
        val vertical = verticalCardsStop(cardsBox)
        assertEquals("apps.entry", navFlow(listOf(apps, vertical, topBar), "cards.0", KeyEvent.KEYCODE_DPAD_UP, srcBox = Box(96, 703, 536, 805)).view)
        assertEquals("cards.1", navFlow(listOf(apps, vertical, topBar), "cards.0", KeyEvent.KEYCODE_DPAD_DOWN, srcBox = Box(96, 703, 536, 805)).view)
        val side = stop("side", box = Box(0, 703, 60, 805), entry = { _, _ -> "side.1" })
        assertEquals("side.1", navFlow(listOf(vertical, side), "cards.1", KeyEvent.KEYCODE_DPAD_LEFT, srcBox = Box(96, 703, 536, 805)).view)
        val below = control("#0", Box(1408, 1100, 1824, 1180))
        assertEquals("#0", navFlow(listOf(apps, vertical, below), "cards.3", KeyEvent.KEYCODE_DPAD_DOWN, srcBox = Box(1408, 703, 1824, 805)).view)
    }

    @Test fun verticalCardEndsStayWhenNoBoxLiesThatWay() {
        val vertical = verticalCardsStop(cardsBox)
        for ((key, at) in listOf(
            KeyEvent.KEYCODE_DPAD_UP to "cards.0",
            KeyEvent.KEYCODE_DPAD_DOWN to "cards.3",
            KeyEvent.KEYCODE_DPAD_LEFT to "cards.1",
            KeyEvent.KEYCODE_DPAD_RIGHT to "cards.1",
        )) {
            val nav = navFlow(listOf(vertical), at, key, srcBox = Box(96, 703, 536, 805))
            assertTrue(nav is Nav.Focus<*>)
            assertEquals(at, nav.view)
        }
    }

    // Cue Down (HomeNav.homeNav): the source is the Cue's box, and only the apps and cards stops are candidates.
    @Test fun cueDownRailPicksTheCardsBelowItBesideTheAppsSidebar() {
        // Rail on the emulator (1080p @320). The apps scroller's whole box, Box(24, 178, 688, 1024), reaches 32 px past
        // its column under the Cue's left edge (its 16 dp focus-lift bleed) and would pick the nearer apps. The stops
        // use the content box, less the scroller's padding, so only the cards lie under the Cue.
        val bleed = stop("apps", box = Box(24, 178, 688, 1024), entry = { _, _ -> "apps.entry" })
        val railApps = stop("apps", box = Box(56, 226, 656, 976), entry = { _, _ -> "apps.entry" })
        val railCards = stop("cards", box = Box(680, 726, 1864, 1024), entry = { _, _ -> "cards.entry" })
        val cue = Box(656, 48, 835, 120)
        assertEquals("apps.entry", navFlow(listOf(bleed, railCards), null, KeyEvent.KEYCODE_DPAD_DOWN, srcBox = cue).view)
        val nav = navFlow(listOf(railApps, railCards), null, KeyEvent.KEYCODE_DPAD_DOWN, srcBox = cue)
        assertTrue(nav is Nav.Focus<*>)
        assertEquals("cards.entry", nav.view)
    }

    @Test fun cueDownStackedClassicLandsOnAppsNotCards() {
        // Classic: the Cue above the apps row, which is above the cards; apps is the nearer box in the beam.
        val cue = Box(860, 60, 1160, 96)
        val nav = navFlow(listOf(apps, cards), null, KeyEvent.KEYCODE_DPAD_DOWN, srcBox = cue)
        assertTrue(nav is Nav.Focus<*>)
        assertEquals("apps.entry", nav.view)
    }

    // A theme's own controls (HomeNav.controlStop): the view's own box, focus enters on it, and a direction key stays on it at the edge.
    private fun control(id: String, box: Box) = stop(id, box = box, entry = { _, _ -> id }, owns = { it == id },
        edge = { v, key -> if (focusDir(key) != 0) v else null })

    @Test fun controlsReachEachOtherByTheirBoxes() {
        val left = control("#0", Box(100, 900, 300, 980))
        val right = control("#1", Box(400, 900, 600, 980))
        val nav = navFlow(listOf(left, right), "#0", KeyEvent.KEYCODE_DPAD_RIGHT, srcBox = Box(100, 900, 300, 980))
        assertTrue(nav is Nav.Focus<*>)
        assertEquals("#1", nav.view)
    }

    @Test fun aControlKeepsFocusWhereNothingLiesThatWay() {
        val only = control("#0", Box(100, 900, 300, 980))
        val nav = navFlow(listOf(apps, only), "#0", KeyEvent.KEYCODE_DPAD_DOWN, srcBox = Box(100, 900, 300, 980))
        assertTrue(nav is Nav.Focus<*>)
        assertEquals("#0", nav.view)
        assertTrue(navFlow(listOf(apps, only), "#0", KeyEvent.KEYCODE_BACK, srcBox = Box(100, 900, 300, 980)) is Nav.None)
    }

    /** A theme's column list at its last item (ItemList.stop): Down finds the control below, and stays without one. */
    @Test fun aListLetsFocusOutAtItsEnd() {
        val at = Box(100, 500, 300, 580)
        val list = stop("list", box = Box(100, 300, 300, 580), entry = { _, _ -> "list.last" }, owns = { it == "list.last" },
            edge = { v, key -> if (key == KeyEvent.KEYCODE_DPAD_DOWN) v else null })
        val below = control("#0", Box(100, 700, 300, 780))
        assertEquals("#0", navFlow(listOf(list, below), "list.last", KeyEvent.KEYCODE_DPAD_DOWN, srcBox = at).view)
        assertEquals("list.last", navFlow(listOf(list), "list.last", KeyEvent.KEYCODE_DPAD_DOWN, srcBox = at).view)
    }

    @Test fun downFromTheAppsReachesAControlBelow() {
        val below = control("#0", Box(600, 700, 900, 780))
        val nav = navFlow(listOf(apps, below), "apps.1", KeyEvent.KEYCODE_DPAD_DOWN, srcBox = onFirstTile)
        assertTrue(nav is Nav.Focus<*>)
        assertEquals("#0", nav.view)
    }

    // No top bar: Cue is a stop of its own, a pill above the apps (Board's layout).
    private val pill = Box(800, 40, 1100, 76)

    @Test fun upFromTheAppsReachesCueWhenItHasItsOwnStop() {
        val nav = navFlow(listOf(apps, cards, stop("cue", box = pill)), "apps.1", KeyEvent.KEYCODE_DPAD_UP, srcBox = Box(850, 397, 1070, 549))
        assertEquals("cue.entry", nav.view)
    }

    @Test fun cueNeverTakesTheKeyWithoutItsStop() {
        assertTrue(navFlow(listOf(apps, cards), "apps.1", KeyEvent.KEYCODE_DPAD_UP, srcBox = Box(850, 397, 1070, 549)) is Nav.None)
    }

    @Test fun cueLeavesDownToTheAppsAndUpToAControlWhenTheOtherStopsAreAsked() {
        val control = control("#0", Box(1500, 20, 1560, 80))
        val others = listOf(apps, cards, control)
        assertEquals("apps.entry", navFlow(others, null, KeyEvent.KEYCODE_DPAD_DOWN, srcBox = pill).view)
        assertEquals("#0", navFlow(others, null, KeyEvent.KEYCODE_DPAD_RIGHT, srcBox = pill).view)
        assertNull(navFlow(others, null, KeyEvent.KEYCODE_DPAD_UP, srcBox = pill).view)
    }

    // An open panel: only its own two controls are stops, wherever the Home behind has something.
    private val panelTop = Box(1400, 300, 1800, 380)
    private val panel = listOf(control("#0", panelTop), control("#1", Box(1400, 400, 1800, 480)))

    @Test fun anOpenPanelMovesBetweenItsOwnControls() {
        assertEquals("#1", panelFlow(panel, "#0", KeyEvent.KEYCODE_DPAD_DOWN, srcBox = panelTop))
    }

    @Test fun anOpenPanelNeverLetsFocusOut() {
        for (key in listOf(KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT))
            assertEquals("#0", panelFlow(panel, "#0", key, srcBox = panelTop))
        assertEquals("nothing in it to focus", "x", panelFlow(emptyList(), "x", KeyEvent.KEYCODE_DPAD_DOWN, srcBox = panelTop))
    }

    @Test fun anOpenPanelLeavesOtherKeysAlone() {
        assertNull(panelFlow(panel, "#0", KeyEvent.KEYCODE_BACK, srcBox = panelTop))
    }

    // A dock sliding in from the right is read live at x 1500 (right of the source) while it is going to rest at x 0 (below it).
    @Test fun goalBoxesPickTheGoalTargetWhereLiveBoxesPickAnother() {
        val src = Box(100, 100, 300, 200)
        val side = stop("side", box = Box(500, 300, 700, 400))
        val dock = stop("dock", box = Box(1500, 300, 1700, 400))
        val live = navFlow(listOf(side, dock), "x", KeyEvent.KEYCODE_DPAD_DOWN, srcBox = src)
        assertEquals("side.entry", live.view) // the dock is still far right, out of the beam
        val goal = navFlow(listOf(side, dock.at(Box(100, 300, 300, 400))), "x", KeyEvent.KEYCODE_DPAD_DOWN, srcBox = src)
        assertEquals("dock.entry", goal.view)
    }

    // The boxes are read on demand: a key the row's own step takes reads none, a key that leaves the row reads each.
    @Test fun aKeyTheRowStepTakesReadsNoBox() {
        var reads = 0
        fun counted(id: String, box: Box, step: (String, Int) -> String? = { _, _ -> null }) =
            Stop<String>(id, { reads++; box }, { _, _ -> "$id.entry" }, { it.startsWith("$id.") }, step, { _, _ -> null })
        val row = counted("apps", appsBox) { _, key -> if (key == KeyEvent.KEYCODE_DPAD_RIGHT) "apps.2" else null }
        val all = listOf(row, counted("cards", cardsBox), counted("topBar", barBox))
        var srcReads = 0
        val src = { srcReads++; onFirstTile }
        assertEquals("apps.2", navFlowOf(all, "apps.1", KeyEvent.KEYCODE_DPAD_RIGHT, src).view)
        assertEquals(0, reads + srcReads)
        assertEquals("cards.entry", navFlowOf(all, "apps.1", KeyEvent.KEYCODE_DPAD_DOWN, src).view)
        assertEquals(1, srcReads)
        assertEquals(3, reads)
    }
}
