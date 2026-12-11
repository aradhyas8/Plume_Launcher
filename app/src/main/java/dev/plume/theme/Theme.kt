package dev.plume.theme

/**
 * A parsed theme pack. Immutable, pure data: no Android type and no behaviour.
 *
 * [options] is the set of preferences the pack reads. A pack that omits an option ignores that preference.
 * [layout] is the Home tree. A theme has no executable code and no absolute coordinates.
 */
internal data class Theme(
    val schema: Int,
    val engine: Int,
    val id: String,
    val name: String,
    val options: Set<Option>,
    val styles: Styles,
    val layout: Node,
)

/** An option a pack may declare. The value is read from the preference key in [pref]. */
internal enum class Option(val key: String, val pref: String) {
    ROW_SIZE("rowSize", "row_size"),
    ROW_ALIGN("rowAlign", "row_align"),
    APP_NAMES("appNames", "names"),
    ROW_SHOW("rowShow", "row_show"),
    CARDS_ROWS("cardsRows", "cards_rows"),
    ROW_DROP("rowDrop", "row_drop"),
    TOP_BAR_ORDER("topBarOrder", "top_bar"),
    CLOCK_SIZE("clockSize", "clock_size"),
    CLOCK_FACE("clockFace", "clock_style"),
    ;

    companion object {
        fun ofKey(key: String): Option? = entries.firstOrNull { it.key == key }
        fun ofPref(pref: String): Option? = entries.firstOrNull { it.pref == pref }
    }
}

internal data class Styles(
    val light: Palette,
    val dark: Palette,
    val type: Face,
    val space: Space,
    val shape: Shape,
    val focus: Focus,
    val glass: Glass,
)

/** One mode's colours. Colours are ARGB ints, exactly as Android's Color.parseColor would return. */
internal data class Palette(
    val ground: Int,
    val text: Int,
    val cardRest: List<Int>,
    val cardLit: List<Int>,
    val rimTop: Int,
    val rimTopLit: Int,
    val rimSide: Int,
    val rimSideLit: Int,
    val sheenTop: Int,
    val sheenBottom: Int,
    val bannerDim: Float,
)

/** Type sizes are sp, as the current code resolves them. Faces are the three the app already supports. */
internal data class Face(
    val clockSize: Int,
    val clockFace: String,
    val dateSize: Int,
    val weatherSize: Int,
    val featuredSize: Int,
    val appsTitleSize: Int,
    val appsTitleFace: String,
    val rowTitleSize: Int,
    val tileLabelSize: Int,
)

internal data class Space(val gridGap: Int, val rowGap: Int)

internal data class Shape(val tileRadius: Int, val cardRadius: Int, val pillRadius: Int, val panelRadius: Int)

internal data class Focus(val lift: Float, val rise: Int, val duration: Int, val sheenAlpha: Float)

/** The numbers a glass pane needs, as the theme document states them (see the home screen's glass spec). */
internal data class GlassSpec(
    val tintRest: Int,
    val tintLit: Int,
    val dim: Float,
    val scrim: Int,
    val radius: Int,
    val lens: Float,
    val grain: Boolean,
    val edge: Int,
    val shade: Int,
)

internal data class Glass(val frosted: GlassSpec, val clear: GlassSpec)

internal enum class NodeType { COLUMN, ROW, GRID, DOCK, SIDEBAR, SPACER }

/** The five component slots. The slot name is also the layout id. */
internal enum class Component(val slot: String) {
    CLOCK("clock"),
    TOP_BAR("topBar"),
    APPS("apps"),
    CARDS("cards"),
    CUE("cue"),
    ;

    companion object {
        fun ofSlot(slot: String): Component? = entries.firstOrNull { it.slot == slot }
    }
}

internal enum class SizeMode { WRAP, FILL }

/** `size`: wrap, fill, or a dp value. */
internal data class Size(val dp: Int? = null, val mode: SizeMode = SizeMode.WRAP) {
    companion object {
        val WRAP = Size()
        val FILL = Size(mode = SizeMode.FILL)
    }
}

internal fun sizeOf(dp: Int) = Size(dp = dp)

internal data class Insets(val top: Int, val start: Int, val bottom: Int, val end: Int) {
    companion object {
        val ZERO = Insets(0, 0, 0, 0)
    }
}

internal enum class Gravity {
    START, END, CENTER,
    TOP_START, TOP_CENTER, TOP_END,
    BOTTOM_START, BOTTOM_CENTER, BOTTOM_END,
    ;

    companion object {
        fun of(value: String): Gravity? = when (value) {
            "start" -> START
            "end" -> END
            "center" -> CENTER
            "top|start" -> TOP_START
            "top|center" -> TOP_CENTER
            "top|end" -> TOP_END
            "bottom|start" -> BOTTOM_START
            "bottom|center" -> BOTTOM_CENTER
            "bottom|end" -> BOTTOM_END
            else -> null
        }
    }
}

internal enum class Anchor { TOP, BOTTOM, START, END, CENTER }

internal enum class Edge { START, END }

internal enum class Items { ROW, COLUMN, GRID }

internal enum class ShowMode { ALWAYS, DOWN, NEVER }

/** `perRow`: a tile count, or a preference key (without the `pref:` prefix). */
internal data class PerRow(val count: Int = 4, val pref: String? = null)

/** `show`: a mode, or a preference key (without the `pref:` prefix). */
internal data class Show(val mode: ShowMode = ShowMode.ALWAYS, val pref: String? = null)

/**
 * One layout node. Exactly one of [type] and [component] is set; [ThemeFile] enforces that.
 * Fields that do not apply to the node kind keep their defaults and are ignored by the builder.
 */
internal data class Node(
    val type: NodeType? = null,
    val component: Component? = null,
    val children: List<Node> = emptyList(),
    val size: Size = Size.WRAP,
    val weight: Float = 0f,
    val padding: Insets = Insets.ZERO,
    val margin: Insets = Insets.ZERO,
    val gravity: Gravity = Gravity.START,
    val anchor: Anchor = Anchor.TOP,
    val edge: Edge = Edge.START,
    val columns: Int = 1,
    val items: Items = Items.ROW,
    val perRow: PerRow = PerRow(),
    val title: Boolean = true,
    val show: Show = Show(),
)