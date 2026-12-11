package dev.plume.theme

/**
 * The closed rules and limits of a theme document. The parser reads values and calls this validator before a
 * [Theme] leaves [ThemeFile]. Keeping the rule checks here makes them usable on a constructed model in tests.
 */
internal object ThemeRules {
    const val SCHEMA = 1
    const val ENGINE = 1

    /** A theme file is at most 64 KB. Three bundled packs stay under 32 KB in total. */
    const val MAX_FILE = 64 * 1024

    /** org.json has no depth limit, so the document is scanned before it is walked. */
    const val MAX_DEPTH = 8

    const val MAX_NODES = 64
    const val MAX_CHILDREN = 16
    const val MAX_NAME = 64

    /** Level 1 ships JSON only; these two apply from S11, when a pack can carry images. */
    const val MAX_ASSETS = 32
    const val MAX_IMAGE = 1024

    const val MAX_DP = 960
    const val MAX_WEIGHT = 100
    const val MAX_COLUMNS = 8
    const val MAX_PER_ROW = 8
    const val MAX_TEXT = 200
    const val MAX_DURATION = 1000

    val ID = Regex("[a-z0-9-]{1,32}")
    val COLOR = Regex("#(?:[0-9A-Fa-f]{6}|[0-9A-Fa-f]{8})")
    val CLOCK_FACES = setOf("light", "bold", "serif")
    val TITLE_FACES = setOf("light", "medium", "bold")

    private val focusable = setOf(Component.CLOCK, Component.TOP_BAR, Component.APPS, Component.CARDS)

    fun validate(theme: Theme, folder: String) {
        if (theme.schema != SCHEMA) fail("Unsupported schema ${theme.schema}")
        if (theme.engine != ENGINE) fail("Theme needs a newer Plume (engine ${theme.engine})")
        if (!ID.matches(theme.id)) fail("Invalid theme id")
        if (theme.id != folder) fail("Theme id \"${theme.id}\" does not match its folder \"$folder\"")
        if (theme.name.length !in 1..MAX_NAME) fail("Theme name must be 1-$MAX_NAME characters")
        validateStyles(theme.styles)

        var nodes = 0
        var hasFocusable = false
        val seen = HashSet<Component>()
        fun walk(node: Node, parent: NodeType?) {
            nodes++
            if (nodes > MAX_NODES) fail("Theme has more than $MAX_NODES layout nodes")
            val type = node.type
            val component = node.component
            if ((type == null) == (component == null)) fail("A layout node needs exactly one of type or component")
            if (type != null && type != NodeType.SPACER) {
                if (node.children.size !in 1..MAX_CHILDREN) fail("A container needs 1-$MAX_CHILDREN children")
            } else if (node.children.isNotEmpty()) {
                fail("A component or spacer cannot have children")
            }
            if (component != null) {
                if (!seen.add(component)) fail("Component \"${component.slot}\" appears more than once")
                if (component == Component.CUE && parent != NodeType.DOCK) fail("The cue component must sit in a dock")
                if (component in focusable) hasFocusable = true
                if (component == Component.APPS) checkPref(node.perRow.pref, Option.ROW_SIZE, theme, "perRow")
                if (component == Component.CARDS) {
                    checkPref(node.perRow.pref, Option.ROW_SIZE, theme, "perRow")
                    checkPref(node.show.pref, Option.ROW_SHOW, theme, "show")
                }
            }
            for (child in node.children) walk(child, type)
        }
        walk(theme.layout, null)
        if (!hasFocusable) fail("Theme has no usable component")
    }

    private fun checkPref(pref: String?, option: Option, theme: Theme, field: String) {
        if (pref == null) return
        if (pref != option.pref) fail("$field does not support \"pref:$pref\"")
        if (option !in theme.options) fail("$field \"pref:$pref\" needs option \"${option.key}\"")
    }

    private fun validateStyles(styles: Styles) {
        palette(styles.light, "styles.palette.light")
        palette(styles.dark, "styles.palette.dark")
        styles.type.run {
            text(clockSize, "type.clockSize")
            if (clockFace !in CLOCK_FACES) fail("type.clockFace must be ${CLOCK_FACES.joinToString(", ")}")
            text(dateSize, "type.dateSize")
            text(weatherSize, "type.weatherSize")
            text(featuredSize, "type.featuredSize")
            text(appsTitleSize, "type.appsTitleSize")
            if (appsTitleFace !in TITLE_FACES) fail("type.appsTitleFace must be ${TITLE_FACES.joinToString(", ")}")
            text(rowTitleSize, "type.rowTitleSize")
            text(tileLabelSize, "type.tileLabelSize")
        }
        styles.space.run {
            dp(gridGap, "space.gridGap")
            dp(rowGap, "space.rowGap")
        }
        styles.shape.run {
            dp(tileRadius, "shape.tileRadius")
            dp(cardRadius, "shape.cardRadius")
            dp(pillRadius, "shape.pillRadius")
            dp(panelRadius, "shape.panelRadius")
        }
        styles.focus.run {
            if (!lift.isFinite() || lift !in 0.5f..3f) fail("focus.lift must be between 0.5 and 3")
            dp(rise, "focus.rise")
            if (duration !in 0..MAX_DURATION) fail("focus.duration must be 0-$MAX_DURATION")
            if (!sheenAlpha.isFinite() || sheenAlpha !in 0f..1f) fail("focus.sheenAlpha must be between 0 and 1")
        }
        glass(styles.glass.frosted, "glass.frosted")
        glass(styles.glass.clear, "glass.clear")
    }

    private fun palette(p: Palette, path: String) {
        if (p.cardRest.size != 2 || p.cardLit.size != 2) fail("$path.cardRest and cardLit need exactly two colours")
        if (!p.bannerDim.isFinite() || p.bannerDim !in 0f..1f) fail("$path.bannerDim must be between 0 and 1")
    }

    private fun glass(g: GlassSpec, path: String) {
        alpha(g.tintRest, "$path.tintRest")
        alpha(g.tintLit, "$path.tintLit")
        if (!g.dim.isFinite() || g.dim !in 0f..1f) fail("$path.dim must be between 0 and 1")
        alpha(g.scrim, "$path.scrim")
        if (g.radius !in 0..96) fail("$path.radius must be 0-96")
        if (!g.lens.isFinite() || g.lens !in 0f..3f) fail("$path.lens must be between 0 and 3")
        alpha(g.edge, "$path.edge")
        alpha(g.shade, "$path.shade")
    }

    private fun text(value: Int, path: String) {
        if (value !in 1..MAX_TEXT) fail("$path must be 1-$MAX_TEXT")
    }

    private fun dp(value: Int, path: String) {
        if (value !in 0..MAX_DP) fail("$path must be 0-$MAX_DP")
    }

    private fun alpha(value: Int, path: String) {
        if (value !in 0..255) fail("$path must be 0-255")
    }

    private fun fail(message: String): Nothing = throw ThemeException(message)
}