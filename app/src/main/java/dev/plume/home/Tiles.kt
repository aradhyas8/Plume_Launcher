package dev.plume.home

/** The icon styles, in the order the setting steps through them. */
internal val ICON_STYLE_KEYS = listOf("mono", "colour", "banner", "bannermono")

/** Banner and Monochrome banner: the row shows the apps' own pictures in 16:9 tiles. */
internal fun isBannerStyle(style: String) = style.startsWith("banner")

/** The style a stored choice means. Before styles, Colour was an on/off setting ([oldColour]): it decides until a style is picked. */
internal fun iconStyleOf(stored: String?, oldColour: Boolean) =
    stored?.takeIf { it in ICON_STYLE_KEYS } ?: if (oldColour) "colour" else "mono"
