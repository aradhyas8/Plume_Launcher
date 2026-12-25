package dev.plume.home

import dev.plume.ui.Look

/** One megabyte of baked bitmaps. */
internal const val BAKED_BUDGET = 1 shl 20

/**
 * The key of a baked bitmap: the look's revision, the corner radius, and every colour the pixels are drawn with. Two
 * different colours never share a bitmap, so a palette or a theme change bakes new pixels instead of drawing an old one.
 */
private fun bakedKey(kind: String, rev: Int, radius: Int, vararg values: Int) =
    kind + " L" + rev + " r" + radius + values.joinToString("") { " " + it.toUInt().toString(16) }

/** The light over a card or a tile: the look's sheen. */
internal fun sheenKey(look: Look, rev: Int, radius: Int) =
    bakedKey("sheen", rev, radius, look.sheenTop, look.sheenBottom)

/** A tile's card, at rest or [lit]. */
internal fun cardBakeKey(look: Look, rev: Int, radius: Int, lit: Boolean) =
    bakedKey(
        "card", rev, radius, if (lit) 1 else 0,
        if (lit) look.cardLitTop else look.cardRestTop, if (lit) look.cardLitBottom else look.cardRestBottom,
    )

/** The dark rimmed card: glass or a hairline rim, see-through or [solid]. */
internal fun rimBakeKey(look: Look, rev: Int, radius: Int, lit: Boolean, solid: Boolean, frosted: Boolean) = bakedKey(
    "rim", rev, radius, if (lit) 1 else 0, if (solid) 1 else 0, if (frosted) 1 else 0,
    look.rimTop, look.rimTopLit, look.rimSide, look.rimSideLit, look.glass.tile(lit),
    if (lit) look.cardLitTop else look.cardRestTop, if (lit) look.cardLitBottom else look.cardRestBottom,
)
