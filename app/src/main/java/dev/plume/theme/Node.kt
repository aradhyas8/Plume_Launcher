package dev.plume.theme

/** The four layout primitives. A spacer takes space in its parent; the other three hold children. */
internal enum class NodeType {
    ROW, COLUMN, STACK, SPACER, TEXT, IMAGE, SHAPE, PROGRESS, LIST,
    ;

    /** The JSON value, since an enum constant is `TOP_BAR` but its component is `topBar`. */
    val storedName: String
        get() = when (this) {
            ROW -> "row"
            COLUMN -> "column"
            STACK -> "stack"
            SPACER -> "spacer"
            TEXT -> "text"
            IMAGE -> "image"
            SHAPE -> "shape"
            PROGRESS -> "progress"
            LIST -> "list"
        }

    companion object {
        fun ofStoredName(name: String): NodeType? = entries.firstOrNull { it.storedName == name }
    }
}

/** The five components a theme may place. [keys] are its own properties beyond the common node keys. */
internal enum class Component(val keys: Set<String>) {
    CLOCK(setOf("size", "face")),
    TOP_BAR(setOf("order", "focus")),
    APPS(setOf("items", "columns", "iconSize", "rowSize", "maxRows", "align", "names", "item", "paged", "all", "groups")),
    CARDS(setOf("show", "rows", "drop", "title", "view", "item", "items", "layers", "loop", "motion", "cover", "coverCrop", "axis")),
    CUE(emptySet()),
    ;

    /** The JSON value, which is also the default instance id. */
    val storedName: String
        get() = when (this) {
            CLOCK -> "clock"
            TOP_BAR -> "topBar"
            APPS -> "apps"
            CARDS -> "cards"
            CUE -> "cue"
        }

    companion object {
        fun ofStoredName(name: String): Component? = entries.firstOrNull { it.storedName == name }
    }
}

/** How `apps`, a `list` and `cards` lay out their items. [LAYERS]: a list or cards only, see [Layers]. */
internal enum class Items(val storedName: String) {
    ROW("row"), COLUMN("column"), GRID("grid"), LAYERS("layers"),
    ;

    companion object {
        fun ofStoredName(name: String): Items? = entries.firstOrNull { it.storedName == name }
    }
}

/** When the `cards` component is shown. */
internal enum class ShowMode(val storedName: String) {
    ALWAYS("always"), DOWN("down"), NEVER("never"),
    ;

    companion object {
        fun ofStoredName(name: String): ShowMode? = entries.firstOrNull { it.storedName == name }
    }
}

internal enum class SizeMode { WRAP, FILL }

/** A width or height: wrap, fill, or a dp value. */
internal data class Size(val dp: Int? = null, val mode: SizeMode = SizeMode.WRAP) {
    companion object {
        val WRAP = Size()
        val FILL = Size(mode = SizeMode.FILL)
    }
}

/** A fixed size in dp. */
internal fun sizeOf(dp: Int) = Size(dp = dp)

/** Four sides in dp; start and end follow the layout direction. */
internal data class Insets(val top: Int, val start: Int, val bottom: Int, val end: Int) {
    companion object {
        val ZERO = Insets(0, 0, 0, 0)
    }
}

internal enum class Horizontal { START, END, CENTER_HORIZONTAL }
internal enum class Vertical { TOP, BOTTOM, CENTER_VERTICAL }

/** `start`, `end` and `center_horizontal` set the horizontal side; `center` sets both. */
internal data class Gravity(val horizontal: Horizontal? = null, val vertical: Vertical? = null)

/**
 * One node of a theme's layout tree. Exactly one of [type] and [component] is set. [ThemeFile] refuses every
 * property that is not valid for the node or its parent, so a built tree holds only what the renderer builds.
 * [name] is the node's id: the theme's own id if it gave one, else the type or component name.
 */
internal data class Node(
    val type: NodeType? = null,
    val component: Component? = null,
    val name: String = "",
    val children: List<Node> = emptyList(),
    val width: Size = Size.WRAP,
    val height: Size = Size.WRAP,
    val weight: Int? = null,
    val padding: Insets? = null,
    val gap: Int? = null,
    val margin: Insets? = null,
    val gravity: Gravity? = null,
    val clockSize: Int? = null,
    val clockFace: String? = null,
    val order: List<String>? = null,
    /** Top bar only: "solid" puts the focused icon on a disc of the bar's text colour; null: "glass", Plume's own. */
    val focus: String? = null,
    val items: Items? = null,
    /** Grid columns, or [AUTO_COLUMNS]: as many as fit the box at the home row's tile size. */
    val columns: Int? = null,
    /** Column only: each app is one line, a square tile of this many dp with its name beside it. */
    val iconSize: Int? = null,
    val rowSize: String? = null,
    /** Apps only: with [paged], how many rows of apps Home draws: "all", "1", "2", "3" or "4". */
    val maxRows: String? = null,
    val align: String? = null,
    val names: String? = null,
    val show: ShowMode? = null,
    val rows: String? = null,
    val drop: Boolean? = null,
    val title: Boolean? = null,
    /** Cards only: "row" (null) or "carousel". Theme-only, no user pref. */
    val view: String? = null,
    val parent: NodeType? = null,
    val locks: Set<Prop> = emptySet(),
    /** Set on a node that uses theme parts; null on the shipped themes' nodes. */
    val part: Part? = null,
    /** `apps`, `cards` and `list`: the author's look of one item. */
    val item: Node? = null,
    /** `cards` and `list` with [Items.LAYERS]. */
    val layers: Layers? = null,
    /** Cards only: what stands in for the wallpaper: the selected show's "picture" or its "blur", "wallpaperBlur", or "none" (null). */
    val cover: String? = null,
    /** Cards only: the live conditions that change [cover]. */
    val covers: List<When> = emptyList(),
    /** Cards only: "fit" shows a cover's whole picture, over its own blur; null: "fill", it is cut to the screen. */
    val coverCrop: String? = null,
    /** Layered cards only: "vertical" steps with Up and Down; null is "horizontal", the ordinary row. */
    val axis: String? = null,
    /** Apps in a row only: one row as wide as the box shows, and Up and Down turn to the next. */
    val paged: Boolean = false,
    /** Apps only: after the apps kept on Home come all others that All apps lists, by name. */
    val all: Boolean = false,
    /** Apps row only: the named groups Home can show, in their order. */
    val groups: List<AppGroup> = emptyList(),
    /** The theme gave this node's id (else [name] is a default). */
    val fixedId: Boolean = false,
) {
    /** This node or one below it uses a part, an item or a live condition. */
    val custom: Boolean get() = part != null || item != null || covers.isNotEmpty() || children.any { it.custom }
}

/** What a node has beyond layout. Null on a node that uses none of it, so the shipped themes' trees are as before. */
internal data class Part(
    val base: Change = Change(), val whens: List<When> = emptyList(), val action: Action? = null, val label: Template? = null,
    val size: Int = Defaults.TEXT_SIZE, val face: String = Defaults.TEXT_FACE, val lines: Int = Defaults.TEXT_LINES,
    /** Letter spacing in em: -0.1 to 0.2. */
    val spacing: Float = Defaults.TEXT_SPACING,
    val align: String = Defaults.TEXT_ALIGN, val fit: String = Defaults.TEXT_FIT,
    /** `size: [large, small]`: the size of a text that does not fit on one line in [size]; null: one size. */
    val small: Int? = null,
    val crop: String = Defaults.IMAGE_CROP, val radius: Int? = null, val shadow: Int = Defaults.SHAPE_SHADOW,
    val shape: String = Defaults.PROGRESS_SHAPE, val thickness: Int = Defaults.PROGRESS_THICKNESS, val track: Tone? = null,
    val source: Source? = null, val controls: List<Act> = emptyList(),
    val motion: Motion? = null,
    /** The look a node comes from when it appears, and goes to when it leaves ([exit] null: [enter]). */
    val enter: Change? = null, val exit: Change? = null,
    /** Baked into an image's bitmap: blur strength, how far each side fades to nothing, a file whose alpha cuts it. */
    val blur: Int? = null, val fade: Edges? = null, val mask: String? = null,
    /** A stack drawn behind the wallpaper's foreground, when the wallpaper has a clear one. */
    val behind: Boolean = false,
    /** Only with [behind]; null: the stack stays as the layout has it. */
    val behindFit: BehindFit? = null,
    /** A container over Home that `open:<name>` shows. */
    val panel: String? = null,
    /** A container: the ink of all in it is the one measured behind the node with this id. */
    val inkFrom: String? = null,
)

/** The component properties that also have global user preferences. */
internal enum class Prop(val component: Component, val jsonKey: String, val prefKey: String, val classic: String) {
    CLOCK_SIZE(Component.CLOCK, "size", "clock_size", "48"),
    CLOCK_FACE(Component.CLOCK, "face", "clock_style", "light"),
    TOP_ORDER(Component.TOP_BAR, "order", "top_bar", "wifi,sources,apps,system,plume,timer"),
    ROW_SIZE(Component.APPS, "rowSize", "row_size", "standard"),
    APP_ROWS(Component.APPS, "maxRows", "app_rows", "all"),
    ROW_ALIGN(Component.APPS, "align", "row_align", "left"),
    NAMES(Component.APPS, "names", "names", "focus"),
    CARDS_SHOW(Component.CARDS, "show", "row_show", "always"),
    CARDS_ROWS(Component.CARDS, "rows", "cards_rows", "mixed"),
    CARDS_DROP(Component.CARDS, "drop", "row_drop", "false");

    fun themeValue(node: Node?) = when (this) {
        CLOCK_SIZE -> node?.clockSize?.toString()
        CLOCK_FACE -> node?.clockFace
        TOP_ORDER -> node?.order?.joinToString(",")
        ROW_SIZE -> node?.rowSize
        APP_ROWS -> node?.maxRows
        ROW_ALIGN -> node?.align
        NAMES -> node?.names
        CARDS_SHOW -> node?.show?.storedName
        CARDS_ROWS -> node?.rows
        CARDS_DROP -> node?.drop?.toString()
    }

    fun appliesTo(node: Node?): Boolean = node != null && node.component == component && when (this) {
        ROW_SIZE -> node.items == Items.ROW || node.items == null || (node.items == Items.COLUMN && node.iconSize != null)
        APP_ROWS -> node.paged
        ROW_ALIGN -> node.items == Items.ROW || node.items == null
        CARDS_DROP -> node.parent == NodeType.ROW || node.parent == NodeType.COLUMN
        else -> true
    }
}

/** One app group a theme names: its [id] and its translated [title]. */
internal data class AppGroup(val id: String, val title: String)

/** The square tile sizes `apps.iconSize` accepts, in dp. */
val ICON_SIZES = 32..128

/** `"columns": "auto"` in a theme file: the grid fits as many columns as its box holds. */
const val AUTO_COLUMNS = 0
