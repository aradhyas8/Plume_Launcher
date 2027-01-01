package dev.plume.theme

/** The engine state names a theme's own `states` may not use. */
internal enum class EngineState(val jsonName: String) {
    FOCUSED("focused"), SELECTED("selected"), EMPTY("empty"), DARK("dark"), GLASS("glass"), PLACE("place"), PANEL("panel"),
    ;

    companion object {
        fun ofName(name: String): EngineState? = entries.firstOrNull { it.jsonName == name }
    }
}

/**
 * The static shape of a theme file: which keys each kind of node takes, which live values exist,
 * which actions are plain names, and the engine-owned state names. [ThemeFile] reads and checks
 * documents against this one declaration; tests pin its behaviour.
 */
internal object ThemeSchema {
    val TOP_KEYS = setOf("schema", "id", "name", "layout", "style", "strings", "states", "components", "motions", "start")
    val COMMON_KEYS = setOf("type", "component", "id", "children", "width", "height", "weight", "padding", "margin", "gravity")

    private val COMPONENT_KEYS = Component.entries.flatMap { it.keys }.toSet()

    val FOCUS_TAKERS = setOf(Component.APPS, Component.CARDS, Component.TOP_BAR)

    val PART_COMMON = setOf("visible", "alpha", "scale", "x", "y", "clip", "action", "label", "when", "motion", "enter", "exit")
    val PANEL_KEYS = setOf("panel", "inkFrom")
    val STACK_KEYS = PANEL_KEYS + "behindWallpaper"
    val BEHIND_KEYS = setOf("scale", "rise")
    val TEXT_KEYS = setOf("text", "size", "face", "color", "lines", "align", "fit", "spacing")
    val IMAGE_KEYS = setOf("src", "crop", "color", "radius", "blur", "fade", "mask")
    val SHAPE_KEYS = setOf("fill", "radius", "shadow")
    val PROGRESS_KEYS = setOf("value", "shape", "thickness", "color", "track")
    val LIST_KEYS = setOf("source", "controls", "items", "columns", "gap", "item", "layers", "loop")

    /** Every key any node may carry; a node still accepts only [extraKeys] plus [COMMON_KEYS]. */
    val ALL_KEYS: Set<String> = COMMON_KEYS + COMPONENT_KEYS + setOf("lock", "gap") +
        PART_COMMON + STACK_KEYS + TEXT_KEYS + IMAGE_KEYS + SHAPE_KEYS + PROGRESS_KEYS + LIST_KEYS

    val PARTS = setOf(NodeType.TEXT, NodeType.IMAGE, NodeType.SHAPE, NodeType.PROGRESS, NodeType.LIST)

    val MOTION_KEYS = setOf("duration", "ease", "delay", "spring")
    /** What `enter` and `exit` lay over a node's look. */
    val ENTER_KEYS = setOf("alpha", "scale", "x", "y", "clip")
    val LAYER_KEYS = ENTER_KEYS + setOf("visible", "z")
    /** The places an item can have in layers, in steps from the selected one. */
    val PLACES = -8..8

    /** What a `use` may give besides its parameters; they replace the definition's own. */
    val USE_KEYS = listOf("id", "width", "height", "weight", "margin", "gravity")

    val STATE_KEYS = setOf("values", "from", "setting", "focus")
    val SETTING_KEYS = setOf("title", "labels", "help", "icon", "only")
    val ONLY_KEYS = setOf("state", "value", "label")
    val APP_GROUP_KEYS = setOf("id", "title")
    val WHEN_KEYS = setOf("if", "set")

    val STYLE_KEYS = setOf("type", "space", "shape", "focus", "font", "settings", "menus", "allApps")
    val STYLE_FONT_KEYS = setOf("regular", "medium", "bold")
    val STYLE_SETTINGS_KEYS = setOf("view", "ground", "panel", "focus")
    val STYLE_ALL_APPS_KEYS = setOf("view", "item", "columns", "open")
    val STYLE_ALL_APPS_VIEWS = setOf("full", "sheet")
    val STYLE_ALL_APPS_OPEN = setOf("action", "down")
    val STYLE_SETTINGS_VIEWS = setOf("side", "wide")
    val STYLE_SETTINGS_GROUNDS = setOf("plain", "blur")
    val STYLE_SETTINGS_PANELS = setOf("edge", "float")
    val STYLE_SETTINGS_FOCUS = setOf("glass", "solid", "white")
    val STYLE_MENUS = setOf("above", "beside")
    val STYLE_TYPE_KEYS = setOf("dateSize", "weatherSize", "featuredSize", "appsTitleSize", "rowTitleSize", "tileLabelSize")
    val STYLE_SPACE_KEYS = setOf("gridGap", "titleGap")
    val STYLE_SHAPE_KEYS = setOf("tileRadius", "cardRadius")
    val STYLE_FOCUS_KEYS = setOf("lift", "rise", "duration")

    val TEXT_FACES = setOf("light", "normal", "medium", "bold")
    val TEXT_ALIGNS = setOf("start", "center", "end")
    val TEXT_FITS = setOf("ellipsis", "scroll")
    val IMAGE_CROPS = setOf("fill", "fit")
    val PROGRESS_SHAPES = setOf("bar", "ring")
    val CARDS_VIEWS = setOf("row", "carousel")
    val CARDS_COVERS = setOf("none", "picture", "blur", "wallpaperBlur")
    /** `apps.maxRows`: how many rows of a paged apps row Home draws. */
    val APP_ROWS = setOf("all", "1", "2", "3", "4")
    val CARDS_AXES = setOf("horizontal", "vertical")
    /** The only property of a component that a live condition may change. */
    val CARDS_LIVE = setOf("cover")
    val TOP_BAR_FOCUS = setOf("glass", "solid")
    val GLASS_VALUES = setOf("off", "frosted", "clear")

    /** Names that belong to the engine, so a theme's state may not use them. */
    val ENGINE_STATES: Set<String> = EngineState.entries.map { it.jsonName }.toSet()

    /** Keys a `when` set may not change while the file is read. */
    val NOT_SETTABLE = setOf("id", "use", "type", "component", "children", "item", "lock", "when", "params")

    /** The look keys any part may change while the theme runs. */
    val LIVE_LOOK = setOf("visible", "alpha", "scale", "x", "y", "clip")

    val LIVE_TEXT = setOf(
        "clock.time", "clock.date", "clock.hour1", "clock.hour2", "clock.minute1", "clock.minute2",
        "weather.temp", "weather.text", "timer.left", "timer.progress", "timer.running", "timer.state", "network.connected",
        "media.title", "media.artist", "media.state", "media.progress",
        "apps.count", "apps.selected", "inputs.count", "inputs.selected", "inputs.names", "controls.count", "controls.selected", "item.name",
        "item.episode", "item.left", "item.started", "show.name", "show.episode", "show.left", "shows.count", "shows.selected",
        "lists.count", "lists.selected", "lists.last", "apps.row", "topBar.focused", "topBar.name", "cue.state", "settings.area", "menu.open",
    )
    val LIVE_PICTURES = setOf("weather.icon", "network.icon", "media.cover", "item.icon", "item.banner", "item.picture", "show.icon", "show.picture")
    val LIVE_NUMBERS = setOf("timer.progress", "media.progress", "item.progress", "show.progress")
    /** What only a show has. */
    val SHOW_ITEM = setOf("item.episode", "item.left", "item.started", "item.progress", "item.picture")
    /** The live pictures that are a photo or a poster, not an icon. */
    val LIVE_PHOTOS = setOf("media.cover", "item.picture", "show.picture", "item.banner")

    /** The timer actions, for a node's action only; never in a control list. */
    val TIMER_ACTS = setOf(Act.START_TIMER, Act.ADD_TIMER, Act.TOGGLE_TIMER, Act.STOP_TIMER, Act.CUSTOM_TIMER)
    /** The music actions, for a node's action only; never in a control list. */
    val MEDIA_ACTS = setOf(Act.TOGGLE_MEDIA, Act.PREVIOUS_MEDIA, Act.NEXT_MEDIA)
    /** Actions that are a name alone. */
    val PLAIN_ACTS = Act.entries - setOf(Act.SET, Act.NEXT, Act.OPEN) - TIMER_ACTS - MEDIA_ACTS
    /** Actions a control list can run: plain names except close. */
    val CONTROL_ACTS = PLAIN_ACTS - Act.CLOSE

    /** The extra keys a node of [type] or [component] accepts besides [COMMON_KEYS]. */
    fun extraKeys(type: NodeType?, component: Component?): Set<String> = when (type) {
        null -> component!!.keys + setOf("lock", "visible", "when")
        NodeType.SPACER -> setOf("visible", "when")
        NodeType.ROW, NodeType.COLUMN -> PART_COMMON + PANEL_KEYS + "gap" + "radius"
        NodeType.STACK -> PART_COMMON + STACK_KEYS + "radius"
        NodeType.TEXT -> PART_COMMON + TEXT_KEYS
        NodeType.IMAGE -> PART_COMMON + IMAGE_KEYS
        NodeType.SHAPE -> PART_COMMON + SHAPE_KEYS
        NodeType.PROGRESS -> PART_COMMON + PROGRESS_KEYS
        NodeType.LIST -> PART_COMMON + LIST_KEYS - "action"
    }

    /** The look keys a part of [type] may change while the theme runs. */
    fun liveKeys(type: NodeType?): Set<String> = when (type) {
        NodeType.TEXT -> setOf("text", "color")
        NodeType.IMAGE -> setOf("src", "color")
        NodeType.SHAPE -> setOf("fill")
        NodeType.PROGRESS -> setOf("value", "color")
        else -> emptySet()
    }
}
