package dev.plume.ui

internal const val DARK_TEXT = 0xFFF5F5F5.toInt()
internal const val DARK_TEXT_2 = 0xFF7A7A7A.toInt() // values, unfocused rows, supporting text
internal const val DARK_BG = 0xFF000000.toInt() // home ground, settings panel, inset boxes
internal const val LIGHT_PANEL = 0xFFDCDFE4.toInt() // the settings panel in light mode with glass off: grey, so the white focused row shows

/** Type sizes in sp: the lines under the clock, and the row titles. The clock's own size and face stay with its prefs. */
internal data class Face(
    val dateSize: Int = 15, val weatherSize: Int = 15, val featuredSize: Int = 15,
    val appsTitleSize: Int = 15, val rowTitleSize: Int = 14, val tileLabelSize: Int = 13,
)

/** Gaps in dp: between tiles, and from the Continue watching title to its cards (the visible space, not the box). */
internal data class Space(val gridGap: Int = 16, val titleGap: Int = 16)

/** Corners in dp. */
internal data class Shape(val tileRadius: Int = 8, val cardRadius: Int = 8)

/** Focus motion: the lift factor, the rise in dp and the duration in ms. */
internal data class Focus(val lift: Float = 1.08f, val rise: Int = 4, val duration: Long = 160)

/** Defaults for the pack's optional size and motion settings. */
internal data class Style(
    val type: Face = Face(),
    val space: Space = Space(),
    val shape: Shape = Shape(),
    val focus: Focus = Focus(),
    /** Font files of the theme by face name: regular, medium and bold. */
    val fonts: Map<String, String> = emptyMap(),
)

/**
 * Everything a style changes: the palette, the type, the gaps, the corners and focus motion. [lookOf] resolves one
 * Look per applied style; the rows read it instead of loose fields. Card gradients are two colours each, so the
 * data class equality compares every value, colours included.
 */
internal data class Look(
    val dark: Boolean,
    val glass: GlassLook,
    val fg: Int,
    val ground: Int,
    val cardRestTop: Int,
    val cardRestBottom: Int,
    val cardLitTop: Int,
    val cardLitBottom: Int,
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
}

/** The dark plate of a `style.settings.focus` "solid" row in light mode. */
internal const val SOLID_DARK_PLATE = 0xFF1D1F23.toInt()

/** The plate of a named settings row in focus, and the ink on it. */
internal data class FocusPlate(val color: Int, val look: Look)

/**
 * The plate and ink of a named settings row in focus for `style.settings.focus`: "solid" is the opposite of the mode,
 * "white" is a white plate with dark ink in both modes, and "glass" is null.
 */
internal fun focusPlate(focus: String, dark: Boolean, glass: GlassLook, style: Style): FocusPlate? {
    if (focus != "solid" && focus != "white") return null
    val white = focus == "white" || dark
    return FocusPlate(if (white) 0xFFFFFFFF.toInt() else SOLID_DARK_PLATE, lookOf(!white, glass, style))
}

/**
 * The one place a style's values are resolved: the mode and the glass on the screen give the palette, and the rest is
 * the theme's own type, gaps, corners and focus. Light with no glass before the first theme applies.
 */
internal fun lookOf(
    dark: Boolean,
    glass: GlassLook = GlassLook(null, false, Backdrop.PLAIN),
    style: Style = Style(),
): Look {
    // The glass carries the mode it was resolved for: its tints depend on it, and a look must not mix two modes.
    val g = glass.copy(dark = dark)
    // Without glass the cards are nearly solid, so Off looks clearly different from glass: dark ones are rimCard()s
    // at 90%, light ones grey at 94%, and focus lifts them to 95% and 100%.
    // Over a blur the light tiles need less colour of their own (43% at rest, 75% selected; Clear is lighter).
    val rest = if (dark) 0xE60B0B0B.toInt() to 0xE6040404.toInt()
        else if (g.active != null) g.tile(lit = false) to g.tile(lit = false)
        else 0xF0E2E5E9.toInt() to 0xF0D8DCE1.toInt()
    val lit = if (dark) 0xF2141414.toInt() to 0xF2070707.toInt()
        else if (g.active != null) g.tile(lit = true) to g.tile(lit = true)
        else 0xFFFFFFFF.toInt() to 0xFFFFFFFF.toInt()
    return Look(
        dark = dark,
        glass = g,
        fg = if (dark) DARK_TEXT else 0xFF111214.toInt(),
        ground = if (dark) DARK_BG else 0xFFF3F5F7.toInt(),
        cardRestTop = rest.first, cardRestBottom = rest.second,
        cardLitTop = lit.first, cardLitBottom = lit.second,
        // Dark mode reads as cards because their edge catches light, brightest along the top: white at 9%, 4%, 22% and 9%.
        rimTop = 0x17FFFFFF, rimSide = 0x0AFFFFFF, rimTopLit = 0x38FFFFFF, rimSideLit = 0x17FFFFFF,
        sheenTop = 0x40FFFFFF, sheenBottom = 0x00FFFFFF,
        bannerDim = 0.3f, // black laid over a colour banner at rest, so the selected one stands out
        type = style.type, space = style.space, shape = style.shape, focus = style.focus,
    )
}
