package dev.plume.home

import dev.plume.theme.readPack
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * A focused tile or card at the edge of its scroller must not be clipped. The scrollers (HomeBuilder.scroller())
 * bleed 16 dp at the start and end and 24 dp on top, with clipToPadding = false. So for each bundled pack:
 * side reach = width * (grow - 1) / 2 <= 16 dp, and top reach = height * (grow - 1) / 2 + rise <= 24 dp,
 * where rise = focusRise(height, grow, 4 dp, focus.rise, top bleed) (see style() in Tiles.kt).
 *
 * Sizes in dp on the 960x540 dp TV canvas (measured on device):
 *   icon tile, Standard row: width = (box - gap*7) / 8, height 76. Largest: 4 across, height 76 * width / Standard width.
 *     Apps box: classic 864 (the row), rail 300 (a column, one across: width min(300, max) = 207, height 76),
 *     wall 880 (grid of 6 columns: width = (box - gap*5) / 6, height 76). Column and grid tiles stop at
 *     max = a Largest tile on the 864 row, (864 - gap*3) / 4.
 *   banner tile: the same widths, height = width * 9 / 16, lift partLift(lift, BANNER_LIFT).
 *   card: across = fitAcross(box, 180, gap, 4) over the cards box (classic 864, rail 604, wall 880);
 *     width = (box - gap*(across - 1)) / across, height = width / 2, lift partLift(lift, CARD_LIFT).
 *   icon tiles use the pack's lift directly.
 * Gaps and focus values come from each pack's resolved Style (Classic has no style block, so its defaults apply).
 */
class FocusClearanceTest {
    private val themes: File = listOf(
        File("src/main/assets/themes"),
        File("app/src/main/assets/themes"),
    ).first { it.isDirectory }

    private fun styleOf(id: String) = readPack(File(themes, "$id/theme.json").readBytes(), id).style

    private fun check(pack: String, part: String, size: String, w: Float, h: Float, lift: Float, gap: Float, rise: Int) {
        val grow = focusGrow(lift, gap, w, BLEED_SIDE.toFloat())
        val side = w * (grow - 1) / 2
        val riseDp = focusRise(h, grow, CLASSIC_RISE.toFloat(), rise, BLEED_TOP.toFloat())
        // An app being moved rises further, inside the same room.
        val top = h * (grow - 1) / 2 + riseDp + grabRise(h, grow, riseDp, GRAB_RISE.toFloat(), BLEED_TOP.toFloat())
        assertTrue(
            "$pack $part $size: side reach %.2f dp exceeds $BLEED_SIDE dp (w=%.2f, grow=%.4f)".format(side, w, grow),
            side <= minOf(BLEED_SIDE.toFloat(), gap),
        )
        assertTrue(
            "$pack $part $size: top reach %.2f dp exceeds $BLEED_TOP dp (h=%.2f, grow=%.4f, rise=%.2f)".format(top, h, grow, riseDp),
            top <= BLEED_TOP + 0.001f,
        )
    }

    @Test fun classicTilesStayInsideTheScrollerBleed() {
        val s = styleOf("classic")
        val gap = s.space.gridGap
        val g = gap.toFloat()
        val lift = s.focus.lift
        val rise = s.focus.rise
        val bannerLift = partLift(lift, BANNER_LIFT)

        val standardW = (864 - g * 7) / 8
        val largestW = (864 - g * 3) / 4
        val largestH = 76 * largestW / standardW
        check("classic", "icon", "Standard", standardW, 76f, lift, g, rise)
        check("classic", "icon", "Largest", largestW, largestH, lift, g, rise)
        check("classic", "banner", "Standard", standardW, standardW * 9 / 16, bannerLift, g, rise)
        check("classic", "banner", "Largest", largestW, largestW * 9 / 16, bannerLift, g, rise)

        val across = fitAcross(864, 180, gap, 4)
        val cardW = (864 - g * (across - 1)) / across
        check("classic", "card", "across=$across", cardW, cardW / 2, partLift(lift, CARD_LIFT), g, rise)
    }

    @Test fun railTilesStayInsideTheScrollerBleed() {
        val s = styleOf("rail")
        val gap = s.space.gridGap
        val g = gap.toFloat()
        val lift = s.focus.lift
        val rise = s.focus.rise

        // Rail's apps are one column, its 300 dp box capped at a Largest tile.
        val colW = itemWidth(300, 1, gap, (REF_ROW_DP - gap * (LARGEST_TILES - 1)) / LARGEST_TILES, 0).toFloat()
        check("rail", "icon", "column", colW, 76f, lift, g, rise)
        check("rail", "banner", "column", colW, colW * 9 / 16, partLift(lift, BANNER_LIFT), g, rise)

        val across = fitAcross(604, 180, gap, 4)
        val cardW = (604 - g * (across - 1)) / across
        check("rail", "card", "across=$across", cardW, cardW / 2, partLift(lift, CARD_LIFT), g, rise)
    }

    @Test fun wallTilesStayInsideTheScrollerBleed() {
        val s = styleOf("wall")
        val gap = s.space.gridGap
        val g = gap.toFloat()
        val lift = s.focus.lift
        val rise = s.focus.rise

        val gridW = (880 - g * 5) / 6
        check("wall", "icon", "grid6", gridW, 76f, lift, g, rise)
        check("wall", "banner", "grid6", gridW, gridW * 9 / 16, partLift(lift, BANNER_LIFT), g, rise)

        val across = fitAcross(880, 180, gap, 4)
        val cardW = (880 - g * (across - 1)) / across
        check("wall", "card", "across=$across", cardW, cardW / 2, partLift(lift, CARD_LIFT), g, rise)
    }

    /** The caps hold for any style the parser accepts, not just the bundled packs. */
    @Test fun extremeStylesStayInsideTheScrollerBleed() {
        // Real shapes: Standard and Largest icon tiles, a Rail column tile and banner, a card.
        for ((w, h) in listOf(94f to 76f, 204f to 165f, 244f to 76f, 244f to 137f, 204f to 102f)) {
            check("extreme", "gap 32 lift 1.25 rise 16", "${w}x$h", w, h, 1.25f, 32f, 16)
            check("extreme", "gap 0 lift 1.0 rise 0", "${w}x$h", w, h, 1f, 0f, 0)
        }
    }

    /** An app being moved stands clear of a selected one: the largest tile still has room for the whole extra rise. */
    @Test fun aMovedAppRisesFurtherThanASelectedOne() {
        val (w, h) = 204f to 165f
        val grow = focusGrow(1.08f, 16f, w, BLEED_SIDE.toFloat())
        val rise = focusRise(h, grow, CLASSIC_RISE.toFloat(), CLASSIC_RISE, BLEED_TOP.toFloat())
        assertEquals(GRAB_RISE.toFloat(), grabRise(h, grow, rise, GRAB_RISE.toFloat(), BLEED_TOP.toFloat()), 0.001f)
        assertEquals("no room, no rise", 0f, grabRise(h, grow, rise, GRAB_RISE.toFloat(), 0f), 0.001f)
    }

    /** A focused card stops below its row title, even at the smallest titleGap (8) and the largest rise. */
    @Test fun cardsStayBelowTheTitleGap() {
        val (w, h) = 204f to 102f
        val grow = focusGrow(partLift(1.25f, CARD_LIFT), 32f, w, BLEED_SIDE.toFloat())
        val top = h * (grow - 1) / 2 + focusRise(h, grow, CLASSIC_RISE.toFloat(), 16, 8f)
        assertTrue("card top reach %.2f dp exceeds the 8 dp title gap".format(top), top <= 8f)
    }

    @Test fun aRowCardGivesUpHeightOnlyForTheRoomItsLiftNeeds() {
        val reach = { h: Float -> h * 0.1f + 6 }
        assertEquals("Enough room", 164, fitCard(164, 200, 76, reach))
        val h = fitCard(164, 160, 76, reach)
        assertTrue("$h and its lift do not fit", h + reach(h.toFloat()) <= 160)
        assertTrue("$h is shorter than it has to be", h + 1 + reach(h + 1f) > 160)
        assertEquals("Never under the least", 76, fitCard(164, 40, 76, reach))
    }
}
