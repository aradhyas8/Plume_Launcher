package dev.plume.home

import android.view.KeyEvent
import android.view.View
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The AOSP focus rule, on Classic's measured boxes (design/theme-engine-v2-baseline.md §4) and on the shapes rail and
 * wall make (§7.2, §7.3), plus the edge cases §4.5 calls out: overlapping boxes, a box in the beam against one that is
 * nearer, a large box far away against a small one nearby, no candidate and an empty list.
 */
class NextBoxTest {
    // Classic at 1920 x 1080, the boxes T0b measured.
    private val topBar = Box(1400, 54, 1824, 126)
    private val apps = Box(64, 349, 1856, 645)
    private val cards = Box(64, 655, 1856, 1064)
    private val classic = listOf(apps, cards, topBar)

    private val firstTile = Box(96, 397, 316, 549)
    private val lastTile = Box(1636, 397, 1856, 549) // the eighth of eight: the row ends at the screen edge
    private val firstIcon = Box(1400, 54, 1472, 126) // wifi
    private val lastIcon = Box(1752, 54, 1824, 126) // Plume settings
    private val firstCard = Box(96, 703, 536, 805)

    @Test fun anAppTileGoesUpToTheTopBarAndDownToTheCards() {
        assertEquals(topBar, nextBox(classic, firstTile, View.FOCUS_UP))
        assertEquals(cards, nextBox(classic, firstTile, View.FOCUS_DOWN))
    }

    @Test fun aTopIconGoesDownToTheApps() {
        assertEquals(apps, nextBox(classic, lastIcon, View.FOCUS_DOWN))
    }

    @Test fun aTopIconGoesDownToTheCardsWhenTheAppsAreEmpty() {
        assertEquals(cards, nextBox(listOf(cards, topBar), lastIcon, View.FOCUS_DOWN))
    }

    @Test fun aCardGoesUpToTheApps() {
        assertEquals(apps, nextBox(classic, firstCard, View.FOCUS_UP))
    }

    @Test fun nothingLiesLeftOfTheFirstTopIcon() {
        // The apps' viewport ends past the icon's left edge, so it is not to the left of it: the bar's Cue rule takes
        // the key instead (the Cue pill, see TopRow.stop).
        assertNull(nextBox(classic, firstIcon, View.FOCUS_LEFT))
    }

    @Test fun nothingLiesLeftOfTheFirstAppTileOrRightOfTheLast() {
        assertNull(nextBox(classic, firstTile, View.FOCUS_LEFT))
        assertNull(nextBox(classic, lastTile, View.FOCUS_RIGHT))
    }

    @Test fun railStepsRightFromTheAppsColumnIntoTheCards() {
        // §7.2: apps in a column down the left, the bar top right, the cards beside the column.
        val column = Box(24, 180, 324, 1040)
        val bar = Box(1520, 28, 1896, 100)
        val beside = Box(324, 640, 1896, 900)
        val tile = Box(24, 300, 324, 400)
        assertEquals(beside, nextBox(listOf(column, bar, beside), tile, View.FOCUS_RIGHT))
        assertEquals(bar, nextBox(listOf(column, bar, beside), tile, View.FOCUS_UP))
    }

    @Test fun wallGoesDownIntoTheOverlayThatCoversPartOfTheApps() {
        // §7.3: a grid of apps, the cards as a show:"down" overlay along the bottom, overlapping the grid's last row.
        val grid = Box(24, 140, 1896, 900)
        val bar = Box(1400, 40, 1896, 112)
        val overlay = Box(24, 860, 1896, 1040)
        val bottomRowTile = Box(24, 700, 330, 830)
        val topRowTile = Box(24, 160, 330, 290)
        assertEquals(overlay, nextBox(listOf(grid, bar, overlay), bottomRowTile, View.FOCUS_DOWN))
        assertEquals(bar, nextBox(listOf(grid, bar, overlay), topRowTile, View.FOCUS_UP))
        // Up out of the overlay: the grid starts inside it and ends above it, so it is still a candidate.
        assertEquals(grid, nextBox(listOf(grid, bar), overlay, View.FOCUS_UP))
    }

    @Test fun aBoxThatStartsInsideTheSourceAndEndsPastItIsACandidate() {
        val src = Box(900, 500, 1100, 560)
        val across = Box(880, 540, 1080, 700)
        assertEquals(across, nextBox(listOf(across), src, View.FOCUS_DOWN))
        val over = Box(900, 400, 1100, 520)
        assertEquals(over, nextBox(listOf(over), src, View.FOCUS_UP))
    }

    @Test fun aLargeBoxFarAwayDoesNotBeatASmallOneNearby() {
        val src = Box(900, 500, 1000, 600)
        val near = Box(900, 620, 940, 660) // 20 below, 30 across: the key's own column
        val far = Box(0, 700, 1920, 760) // a whole row further down, the width of the screen
        assertEquals(near, nextBox(listOf(far, near), src, View.FOCUS_DOWN))
    }

    @Test fun aBoxInTheBeamWinsOverOneThatIsNearerButBesideIt() {
        val src = Box(100, 100, 200, 200)
        val inBeam = Box(110, 220, 190, 300) // 20 below, straight under the source
        val beside = Box(900, 215, 1000, 600) // starts 5 further up, but far to the right
        assertEquals(inBeam, nextBox(listOf(beside, inBeam), src, View.FOCUS_DOWN))
    }

    @Test fun aBoxInTheSidewaysBeamWinsOverOneThatIsNearerButOffTheBeam() {
        val src = Box(100, 100, 200, 200)
        val inBeam = Box(220, 110, 300, 190) // 20 right, straight across the source
        val offBeam = Box(210, 40, 260, 95) // 10 right and higher up, so nearer by the weighted distance
        assertEquals(inBeam, nextBox(listOf(offBeam, inBeam), src, View.FOCUS_RIGHT))
        assertEquals(inBeam, nextBox(listOf(inBeam, offBeam), src, View.FOCUS_RIGHT))
    }

    @Test fun twoBoxesInTheBeamAtTheSameDistanceKeepTheFirst() {
        val src = Box(900, 500, 1000, 600)
        val left = Box(880, 650, 980, 700)
        val right = Box(920, 650, 1020, 700)
        assertEquals(left, nextBox(listOf(left, right), src, View.FOCUS_DOWN))
    }

    @Test fun aViewClippedOutsideItsViewportYieldsNullSoTheViewportCanStandIn() {
        // The scroll glide can leave the focused tile entirely outside its scroller for a moment; the clip must say
        // so (null), and homeNav then stands the viewport in as the source (HomeNav.kt, §4.5 Boxes).
        val viewport = Box(64, 349, 1856, 645)
        val offscreen = Box(2100, 397, 2320, 549)
        assertNull(offscreen.clipped(viewport))
        val partly = Box(1700, 397, 1900, 549)
        assertEquals(Box(1700, 397, 1856, 549), partly.clipped(viewport))
    }

    @Test fun railCueLiesLeftOfTheFirstTopIconNotRight() {
        // 1080p at 320 dp, measured: the Cue sits left of the bar, so it is the way Left goes from the first icon.
        val railIcon = Box(1400, 48, 1472, 120)
        val railCue = Box(656, 48, 835, 120)
        assertTrue(liesToward(KeyEvent.KEYCODE_DPAD_LEFT, railIcon, railCue))
        assertFalse(liesToward(KeyEvent.KEYCODE_DPAD_RIGHT, railIcon, railCue))
    }

    @Test fun classicCueLiesLeftOfTheFirstTopIcon() {
        val cue = Box(860, 60, 1160, 96)
        assertTrue(liesToward(KeyEvent.KEYCODE_DPAD_LEFT, firstIcon, cue))
    }

    @Test fun cueRightOfTheBarLiesRightOfTheLastTopIcon() {
        val cue = Box(1600, 54, 1800, 126)
        val last = Box(1500, 54, 1572, 126)
        assertTrue(liesToward(KeyEvent.KEYCODE_DPAD_RIGHT, last, cue))
        assertFalse(liesToward(KeyEvent.KEYCODE_DPAD_LEFT, last, cue))
    }

    @Test fun nothingThatWayAndNoBoxesAtAllGiveNull() {
        val src = Box(900, 500, 1000, 600)
        val above = Box(880, 300, 1080, 400)
        assertNull(nextBox(listOf(above), src, View.FOCUS_DOWN))
        assertNull(nextBox(emptyList(), src, View.FOCUS_DOWN))
    }
}
