package dev.plume.ui

import dev.plume.theme.Theme
import java.util.Objects

internal const val DARK_TEXT = 0xFFF5F5F5.toInt()
internal const val DARK_TEXT_2 = 0xFF7A7A7A.toInt() // values, unfocused rows, supporting text
internal const val DARK_BG = 0xFF000000.toInt() // home ground, settings panel, inset boxes

/** Type sizes in sp: the clock, the lines under it, and the row titles. */
internal data class Face(
    val clockSize: Int = 48, val dateSize: Int = 15, val weatherSize: Int = 15, val featuredSize: Int = 15,
    val appsTitleSize: Int = 15, val rowTitleSize: Int = 14, val tileLabelSize: Int = 13,
    val clockFace: String = "light", val appsTitleFace: String = "medium",
)

/** Gaps in dp: between tiles, and between rows. */
internal data class Space(val gridGap: Int = 16, val rowGap: Int = 10)

/** Corners in dp. */
internal data class Shape(val tileRadius: Int = 8, val cardRadius: Int = 8, val pillRadius: Int = 24, val panelRadius: Int = 22)

/** Focus motion: the lift factor, the rise in dp, the duration in ms and the sheen's alpha. */
internal data class Focus(val lift: Float = 1.08f, val rise: Int = 4, val duration: Long = 160, val sheenAlpha: Float = 0.25f)

/**
 * Everything a style changes: the palette, the type, the gaps, the corners and focus motion. [lookOf] resolves one
 * Look per applied style; the rows read it instead of loose fields. One immutable instance, so [equals] can tell two
 * applied styles apart by every value, colours included.
 */
internal data class Look(
    val dark: Boolean,
    val glass: GlassLook,
    val fg: Int,
    val ground: Int,
    val cardRest: IntArray,
    val cardLit: IntArray,
    val rimTop: Int,
    val rimSide: Int,
    val rimTopLit: Int,
    val rimSideLit: Int,
    val sheenTop: Int,
    val sheenBottom: Int,
    val bannerDim: Float,
    val type: Face = Face(),
    val space: Space = Space(),
    val shape: Shape = Shape(),
    val focus: Focus = Focus(),
) {
    private val glassy get() = glass.active != null

    /** The settings' ink ladder: [fg] at alpha [a]. */
    fun ink(a: Float) = (fg and 0xFFFFFF) or ((a * 255).toInt() shl 24)
    fun restInk() = ink(if (dark) (if (glassy) .9f else .82f) else (if (glassy) .86f else .8f))
    fun valueInk(focused: Boolean = false) =
        if (focused) ink(if (dark) .85f else .8f) else ink(if (glassy) (if (dark) .68f else .64f) else .56f)
    fun focusInk() = if (dark) 0xFFFFFFFF.toInt() else fg
    fun iconInk(focused: Boolean) = if (focused) focusInk() else ink(if (dark) (if (glassy) .8f else .7f) else .65f)

    /** Supporting text: lighter over glass, the same grey in light mode. */
    val text2 get() = if (glassy) 0xFFCCCCCC.toInt() else DARK_TEXT_2

    override fun equals(other: Any?) = other is Look && other.dark == dark && other.glass == glass && other.fg == fg &&
        other.ground == ground && other.cardRest.contentEquals(cardRest) && other.cardLit.contentEquals(cardLit) &&
        other.rimTop == rimTop && other.rimSide == rimSide && other.rimTopLit == rimTopLit && other.rimSideLit == rimSideLit &&
        other.sheenTop == sheenTop && other.sheenBottom == sheenBottom && other.bannerDim == bannerDim &&
        other.type == type && other.space == space && other.shape == shape && other.focus == focus

    override fun hashCode() = Objects.hash(dark, glass, fg, ground, cardRest.contentHashCode(), cardLit.contentHashCode(),
        rimTop, rimSide, rimTopLit, rimSideLit, sheenTop, sheenBottom, bannerDim, type, space, shape, focus)
}

/**
 * The one place a style's values are resolved: the mode and the glass on the screen give the palette, and the rest is
 * the theme's own type, gaps, corners and focus. Light with no glass before the first theme applies.
 */
internal fun lookOf(theme: Theme?, dark: Boolean, glass: GlassLook = GlassLook(null, false, Backdrop.PLAIN)): Look {
    // The glass carries the mode it was resolved for: its tints depend on it, and a look must not mix two modes.
    val g = glass.copy(dark = dark, specs = theme?.styles?.glass)
    val styles = theme?.styles
    val palette = if (dark) styles?.dark else styles?.light
    val lightGlass = !dark && g.active != null
    return Look(
        dark = dark,
        glass = g,
        fg = palette?.text ?: if (dark) DARK_TEXT else 0xFF111214.toInt(),
        ground = palette?.ground ?: if (dark) DARK_BG else 0xFFF3F5F7.toInt(),
        // Without glass the cards are nearly solid, so Off looks clearly different from glass: dark ones are rimCard()s
        // at 90%, light ones grey at 94%, and focus lifts them to 95% and 100%.
        // Over a blur the light tiles need less colour of their own (43% at rest, 75% selected; Clear is lighter).
        cardRest = if (lightGlass) IntArray(2) { g.tile(lit = false) } else palette?.cardRest?.toIntArray()
            ?: if (dark) intArrayOf(0xE60B0B0B.toInt(), 0xE6040404.toInt()) else intArrayOf(0xF0E2E5E9.toInt(), 0xF0D8DCE1.toInt()),
        cardLit = if (lightGlass) IntArray(2) { g.tile(lit = true) } else palette?.cardLit?.toIntArray()
            ?: if (dark) intArrayOf(0xF2141414.toInt(), 0xF2070707.toInt()) else intArrayOf(-1, -1),
        // Dark mode reads as cards because their edge catches light, brightest along the top: white at 9%, 4%, 22% and 9%.
        rimTop = palette?.rimTop ?: 0x17FFFFFF, rimSide = palette?.rimSide ?: 0x0AFFFFFF,
        rimTopLit = palette?.rimTopLit ?: 0x38FFFFFF, rimSideLit = palette?.rimSideLit ?: 0x17FFFFFF,
        sheenTop = palette?.sheenTop ?: 0x40FFFFFF, sheenBottom = palette?.sheenBottom ?: 0x00FFFFFF,
        bannerDim = palette?.bannerDim ?: 0.3f,
        type = styles?.type?.let { Face(it.clockSize, it.dateSize, it.weatherSize, it.featuredSize,
            it.appsTitleSize, it.rowTitleSize, it.tileLabelSize, it.clockFace, it.appsTitleFace) } ?: Face(),
        space = styles?.space?.let { Space(it.gridGap, it.rowGap) } ?: Space(),
        shape = styles?.shape?.let { Shape(it.tileRadius, it.cardRadius, it.pillRadius, it.panelRadius) } ?: Shape(),
        focus = styles?.focus?.let { Focus(it.lift, it.rise, it.duration.toLong(), it.sheenAlpha) } ?: Focus(),
    )
}