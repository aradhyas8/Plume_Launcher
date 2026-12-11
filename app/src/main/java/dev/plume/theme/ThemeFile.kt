package dev.plume.theme

import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import org.json.JSONTokener

/** A rejected theme. Every validation failure is this type, so a caller has one failure path. */
internal class ThemeException(message: String) : IllegalArgumentException(message)

/** A parsed pack plus the count of subtrees that used an unknown container type. */
internal data class Parsed(val theme: Theme, val dropped: Int)

/**
 * Reads a Level 1 theme document into [Theme]. The document is pure JSON: no code, no asset lookup and no
 * absolute coordinates. Reads are checked by [ThemeRules] before a theme is returned, so a caller never sees a
 * half-valid pack.
 */
internal object ThemeFile {
    /** Older schemas are migrated in memory before parsing. Schema 1 is current, so the chain is empty. */
    private val migrations: Map<Int, (JSONObject) -> Unit> = emptyMap()

    fun parse(bytes: ByteArray, folder: String): Parsed {
        if (bytes.size > ThemeRules.MAX_FILE) fail("Theme file is larger than 64 KB")
        val text = bytes.toString(Charsets.UTF_8)
        checkDepth(text)
        val root = try {
            val tokener = JSONTokener(text)
            val value = tokener.nextValue()
            if (value !is JSONObject || tokener.nextClean() != '\u0000') fail("Theme is not one JSON object")
            value
        } catch (e: JSONException) {
            fail("Theme is not valid JSON")
        } catch (e: StackOverflowError) {
            fail("Theme is too deeply nested")
        }
        val parser = Parser(root)
        val theme = parser.theme(folder)
        ThemeRules.validate(theme, folder)
        return Parsed(theme, parser.dropped)
    }

    fun parse(text: String, folder: String): Parsed = parse(text.toByteArray(Charsets.UTF_8), folder)

    /** Counts `{` and `[` outside strings. org.json would recurse without a bound. */
    private fun checkDepth(text: String) {
        var depth = 0
        var quoted = false
        var escaped = false
        for (c in text) {
            if (quoted) {
                if (escaped) escaped = false
                else if (c == '\\') escaped = true
                else if (c == '"') quoted = false
            } else when (c) {
                '"' -> quoted = true
                '{', '[' -> {
                    depth++
                    if (depth > ThemeRules.MAX_DEPTH) fail("Theme is nested deeper than ${ThemeRules.MAX_DEPTH}")
                }
                '}', ']' -> depth--
            }
        }
    }

    private class Parser(private val root: JSONObject) {
        var dropped = 0
            private set

        fun theme(folder: String): Theme {
            val schema = schema()
            val engine = integer(root, "engine", "engine")
            if (engine != ThemeRules.ENGINE) fail("Theme needs a newer Plume (engine $engine)")
            val id = string(root, "id", "id")
            val name = string(root, "name", "name")
            if (name.length !in 1..ThemeRules.MAX_NAME) fail("Theme name must be 1-${ThemeRules.MAX_NAME} characters")
            val options = options(array(root, "options", "options"))
            val styles = styles(obj(root, "styles", "styles"))
            val layoutJson = obj(root, "layout", "layout")
            if (countNodes(layoutJson) > ThemeRules.MAX_NODES) fail("Theme has more than ${ThemeRules.MAX_NODES} layout nodes")
            val layout = node(layoutJson, "layout", null) ?: fail("Theme has no usable layout")
            return Theme(schema, engine, id, name, options, styles, layout)
        }

        private fun schema(): Int {
            var value = integer(root, "schema", "schema")
            if (value > ThemeRules.SCHEMA) fail("Theme needs a newer Plume (schema $value)")
            while (value < ThemeRules.SCHEMA) {
                val step = migrations[value] ?: fail("Unsupported schema $value")
                step(root)
                value++
            }
            return value
        }

        private fun options(array: JSONArray): Set<Option> {
            val result = LinkedHashSet<Option>()
            for (i in 0 until array.length()) {
                val key = array.opt(i) as? String ?: fail("options[$i] must be a string")
                val option = Option.ofKey(key) ?: fail("Unknown option \"$key\"")
                if (!result.add(option)) fail("Duplicate option \"$key\"")
            }
            return result
        }

        private fun styles(json: JSONObject): Styles {
            val palette = obj(json, "palette", "styles.palette")
            return Styles(
                light = palette(obj(palette, "light", "styles.palette.light"), "styles.palette.light"),
                dark = palette(obj(palette, "dark", "styles.palette.dark"), "styles.palette.dark"),
                type = face(obj(json, "type", "styles.type")),
                space = space(obj(json, "space", "styles.space")),
                shape = shape(obj(json, "shape", "styles.shape")),
                focus = focus(obj(json, "focus", "styles.focus")),
                glass = glass(obj(json, "glass", "styles.glass")),
            )
        }

        private fun palette(json: JSONObject, path: String) = Palette(
            ground = colour(json, "ground", "$path.ground"),
            text = colour(json, "text", "$path.text"),
            cardRest = colours(json, "cardRest", "$path.cardRest"),
            cardLit = colours(json, "cardLit", "$path.cardLit"),
            rimTop = colour(json, "rimTop", "$path.rimTop"),
            rimTopLit = colour(json, "rimTopLit", "$path.rimTopLit"),
            rimSide = colour(json, "rimSide", "$path.rimSide"),
            rimSideLit = colour(json, "rimSideLit", "$path.rimSideLit"),
            sheenTop = colour(json, "sheenTop", "$path.sheenTop"),
            sheenBottom = colour(json, "sheenBottom", "$path.sheenBottom"),
            bannerDim = float(json, "bannerDim", "$path.bannerDim"),
        )

        private fun face(json: JSONObject) = Face(
            clockSize = integer(json, "clockSize", "type.clockSize"),
            clockFace = string(json, "clockFace", "type.clockFace"),
            dateSize = integer(json, "dateSize", "type.dateSize"),
            weatherSize = integer(json, "weatherSize", "type.weatherSize"),
            featuredSize = integer(json, "featuredSize", "type.featuredSize"),
            appsTitleSize = integer(json, "appsTitleSize", "type.appsTitleSize"),
            appsTitleFace = string(json, "appsTitleFace", "type.appsTitleFace"),
            rowTitleSize = integer(json, "rowTitleSize", "type.rowTitleSize"),
            tileLabelSize = integer(json, "tileLabelSize", "type.tileLabelSize"),
        )

        private fun space(json: JSONObject) = Space(
            gridGap = integer(json, "gridGap", "space.gridGap"),
            rowGap = integer(json, "rowGap", "space.rowGap"),
        )

        private fun shape(json: JSONObject) = Shape(
            tileRadius = integer(json, "tileRadius", "shape.tileRadius"),
            cardRadius = integer(json, "cardRadius", "shape.cardRadius"),
            pillRadius = integer(json, "pillRadius", "shape.pillRadius"),
            panelRadius = integer(json, "panelRadius", "shape.panelRadius"),
        )

        private fun focus(json: JSONObject) = Focus(
            lift = float(json, "lift", "focus.lift"),
            rise = integer(json, "rise", "focus.rise"),
            duration = integer(json, "duration", "focus.duration"),
            sheenAlpha = float(json, "sheenAlpha", "focus.sheenAlpha"),
        )

        private fun glass(json: JSONObject) = Glass(
            frosted = glassSpec(obj(json, "frosted", "glass.frosted"), "glass.frosted"),
            clear = glassSpec(obj(json, "clear", "glass.clear"), "glass.clear"),
        )

        private fun glassSpec(json: JSONObject, path: String) = GlassSpec(
            tintRest = integer(json, "tintRest", "$path.tintRest"),
            tintLit = integer(json, "tintLit", "$path.tintLit"),
            dim = float(json, "dim", "$path.dim"),
            scrim = integer(json, "scrim", "$path.scrim"),
            radius = integer(json, "radius", "$path.radius"),
            lens = float(json, "lens", "$path.lens"),
            grain = bool(json, "grain", "$path.grain"),
            edge = integer(json, "edge", "$path.edge"),
            shade = integer(json, "shade", "$path.shade"),
        )

        /**
         * Reads one node. An unknown container `type` drops that subtree and increments [dropped]. A container
         * left without children because every child was dropped is dropped too. An unknown component is an error.
         */
        private fun node(json: JSONObject, path: String, parent: NodeType?): Node? {
            val hasType = present(json, "type")
            val hasComponent = present(json, "component")
            if (hasType == hasComponent) fail("$path needs exactly one of type or component")
            if (hasComponent) {
                val slot = string(json, "component", "$path.component")
                val component = Component.ofSlot(slot) ?: fail("Unknown component \"$slot\"")
                if (present(json, "children")) fail("$path cannot have children")
                return Node(
                    component = component,
                    size = size(json, "$path.size"),
                    weight = weight(json, "$path.weight"),
                    padding = insets(json, "padding", "$path.padding"),
                    margin = insets(json, "margin", "$path.margin"),
                    gravity = gravity(json, "$path.gravity"),
                    items = when (component) {
                        Component.APPS, Component.CARDS -> items(json, component, "$path.items")
                        else -> Items.ROW
                    },
                    perRow = when (component) {
                        Component.APPS, Component.CARDS -> perRow(json, "$path.perRow")
                        else -> PerRow()
                    },
                    title = if (component == Component.CARDS) boolOr(json, "title", true, "$path.title") else true,
                    show = if (component == Component.CARDS) show(json, "$path.show") else Show(),
                )
            }

            val type = when (val name = string(json, "type", "$path.type")) {
                "column" -> NodeType.COLUMN
                "row" -> NodeType.ROW
                "grid" -> NodeType.GRID
                "dock" -> NodeType.DOCK
                "sidebar" -> NodeType.SIDEBAR
                "spacer" -> NodeType.SPACER
                else -> {
                    dropped++
                    return null
                }
            }
            if (type == NodeType.SPACER) {
                if (present(json, "children")) fail("$path cannot have children")
                return Node(
                    type = type,
                    size = size(json, "$path.size"),
                    weight = weight(json, "$path.weight"),
                    margin = insets(json, "margin", "$path.margin"),
                )
            }

            val array = array(json, "children", "$path.children")
            if (array.length() !in 1..ThemeRules.MAX_CHILDREN) {
                fail("$path.children needs 1-${ThemeRules.MAX_CHILDREN} nodes")
            }
            val children = ArrayList<Node>(array.length())
            for (i in 0 until array.length()) {
                val child = node(obj(array, i, "$path.children[$i]"), "$path.children[$i]", type)
                if (child != null) children.add(child)
            }
            if (children.isEmpty()) return null
            return Node(
                type = type,
                children = children,
                size = size(json, "$path.size"),
                weight = weight(json, "$path.weight"),
                padding = insets(json, "padding", "$path.padding"),
                margin = insets(json, "margin", "$path.margin"),
                gravity = gravity(json, "$path.gravity"),
                anchor = if (type == NodeType.DOCK) anchor(json, "$path.anchor") else Anchor.TOP,
                edge = if (type == NodeType.SIDEBAR) edge(json, "$path.edge") else Edge.START,
                columns = if (type == NodeType.GRID) columns(json, "$path.columns") else 1,
            )
        }

        /** Counts every object in the layout tree, including subtrees that an unknown type will drop. */
        private fun countNodes(json: JSONObject): Int {
            var count = 1
            val children = json.opt("children")
            if (children is JSONArray) {
                for (i in 0 until children.length()) {
                    val child = children.opt(i)
                    if (child is JSONObject) count += countNodes(child)
                }
            }
            return count
        }

        private fun size(json: JSONObject, path: String): Size {
            if (!present(json, "size")) return Size.WRAP
            return when (val value = json.get("size")) {
                is String -> when (value) {
                    "wrap" -> Size.WRAP
                    "fill" -> Size.FILL
                    else -> fail("$path must be a dp value, \"wrap\" or \"fill\"")
                }
                else -> Size(dp = intValue(value, path).also { if (it !in 0..ThemeRules.MAX_DP) fail("$path must be 0-${ThemeRules.MAX_DP}") })
            }
        }

        private fun weight(json: JSONObject, path: String): Float {
            if (!present(json, "weight")) return 0f
            val value = floatValue(json.get("weight"), path)
            if (value !in 0f..ThemeRules.MAX_WEIGHT.toFloat()) fail("$path must be 0-${ThemeRules.MAX_WEIGHT}")
            return value
        }

        private fun insets(json: JSONObject, key: String, path: String): Insets {
            if (!present(json, key)) return Insets.ZERO
            val array = array(json, key, path)
            if (array.length() != 4) fail("$path needs [top, start, bottom, end]")
            val values = IntArray(4) { i ->
                intValue(array.get(i), "$path[$i]").also { if (it !in 0..ThemeRules.MAX_DP) fail("$path[$i] must be 0-${ThemeRules.MAX_DP}") }
            }
            return Insets(values[0], values[1], values[2], values[3])
        }

        private fun gravity(json: JSONObject, path: String): Gravity {
            if (!present(json, "gravity")) return Gravity.START
            val value = string(json, "gravity", path)
            return Gravity.of(value) ?: fail("$path has an unknown gravity \"$value\"")
        }

        private fun anchor(json: JSONObject, path: String): Anchor {
            if (!present(json, "anchor")) return Anchor.TOP
            return when (val value = string(json, "anchor", path)) {
                "top" -> Anchor.TOP
                "bottom" -> Anchor.BOTTOM
                "start" -> Anchor.START
                "end" -> Anchor.END
                "center" -> Anchor.CENTER
                else -> fail("$path has an unknown anchor \"$value\"")
            }
        }

        private fun edge(json: JSONObject, path: String): Edge {
            if (!present(json, "edge")) return Edge.START
            return when (val value = string(json, "edge", path)) {
                "start" -> Edge.START
                "end" -> Edge.END
                else -> fail("$path has an unknown edge \"$value\"")
            }
        }

        private fun columns(json: JSONObject, path: String): Int {
            if (!present(json, "columns")) return 1
            val value = integer(json, "columns", path)
            if (value !in 1..ThemeRules.MAX_COLUMNS) fail("$path must be 1-${ThemeRules.MAX_COLUMNS}")
            return value
        }

        private fun items(json: JSONObject, component: Component, path: String): Items {
            if (!present(json, "items")) return Items.ROW
            return when (val value = string(json, "items", path)) {
                "row" -> Items.ROW
                "column" -> if (component == Component.APPS) Items.COLUMN else fail("$path only supports \"row\"")
                "grid" -> if (component == Component.APPS) Items.GRID else fail("$path only supports \"row\"")
                else -> fail("$path has an unknown value \"$value\"")
            }
        }

        private fun perRow(json: JSONObject, path: String): PerRow {
            if (!present(json, "perRow")) return PerRow()
            return when (val value = json.get("perRow")) {
                is Number -> {
                    val count = intValue(value, path)
                    if (count !in 1..ThemeRules.MAX_PER_ROW) fail("$path must be 1-${ThemeRules.MAX_PER_ROW}")
                    PerRow(count = count)
                }
                is String -> {
                    val pref = pref(value, path)
                    if (pref != Option.ROW_SIZE.pref) fail("$path only supports \"pref:${Option.ROW_SIZE.pref}\"")
                    PerRow(pref = pref)
                }
                else -> fail("$path must be a count or a pref: value")
            }
        }

        private fun show(json: JSONObject, path: String): Show {
            if (!present(json, "show")) return Show()
            return when (val value = string(json, "show", path)) {
                "always" -> Show(ShowMode.ALWAYS)
                "down" -> Show(ShowMode.DOWN)
                "never" -> Show(ShowMode.NEVER)
                else -> {
                    val pref = pref(value, path)
                    if (pref != Option.ROW_SHOW.pref) fail("$path only supports \"pref:${Option.ROW_SHOW.pref}\"")
                    Show(ShowMode.ALWAYS, pref)
                }
            }
        }

        private fun pref(value: String, path: String): String {
            if (!value.startsWith("pref:")) fail("$path has an unknown value \"$value\"")
            val pref = value.removePrefix("pref:")
            if (pref.isEmpty()) fail("$path names an empty preference")
            return pref
        }

        private fun colours(json: JSONObject, key: String, path: String): List<Int> {
            val array = array(json, key, path)
            if (array.length() != 2) fail("$path needs exactly two colours")
            return List(2) { colour(array.get(it), "$path[$it]") }
        }

        private fun colour(json: JSONObject, key: String, path: String): Int = colour(required(json, key, path), path)

        private fun colour(value: Any?, path: String): Int {
            val text = value as? String ?: fail("$path must be a colour")
            if (!ThemeRules.COLOR.matches(text)) fail("$path must be #RRGGBB or #AARRGGBB")
            val hex = text.substring(1)
            val parsed = hex.toLong(16)
            return (if (hex.length == 6) parsed or 0xFF000000L else parsed).toInt()
        }

        private fun bool(json: JSONObject, key: String, path: String): Boolean =
            required(json, key, path) as? Boolean ?: fail("$path must be a boolean")

        private fun boolOr(json: JSONObject, key: String, default: Boolean, path: String): Boolean =
            if (present(json, key)) bool(json, key, path) else default

        private fun integer(json: JSONObject, key: String, path: String): Int = intValue(required(json, key, path), path)

        private fun intValue(value: Any?, path: String): Int {
            val number = value as? Number ?: fail("$path must be a whole number")
            val double = number.toDouble()
            if (!double.isFinite() || double % 1.0 != 0.0 || double < Int.MIN_VALUE || double > Int.MAX_VALUE) {
                fail("$path must be a whole number")
            }
            return double.toInt()
        }

        private fun float(json: JSONObject, key: String, path: String): Float = floatValue(required(json, key, path), path)

        private fun floatValue(value: Any?, path: String): Float {
            val number = value as? Number ?: fail("$path must be a number")
            val float = number.toFloat()
            if (!float.isFinite()) fail("$path must be a finite number")
            return float
        }

        private fun obj(parent: JSONObject, key: String, path: String): JSONObject =
            parent.opt(key) as? JSONObject ?: fail("Missing or invalid $path")

        private fun obj(array: JSONArray, index: Int, path: String): JSONObject =
            array.opt(index) as? JSONObject ?: fail("$path must be an object")

        private fun array(parent: JSONObject, key: String, path: String): JSONArray =
            parent.opt(key) as? JSONArray ?: fail("Missing or invalid $path")

        private fun string(parent: JSONObject, key: String, path: String): String =
            required(parent, key, path) as? String ?: fail("$path must be a string")

        private fun required(parent: JSONObject, key: String, path: String): Any {
            if (!parent.has(key)) fail("Missing $path")
            val value = parent.opt(key)
            if (value === JSONObject.NULL) fail("$path must not be null")
            return value!!
        }

        private fun present(json: JSONObject, key: String): Boolean = json.has(key)
    }

    private fun fail(message: String): Nothing = throw ThemeException(message)
}