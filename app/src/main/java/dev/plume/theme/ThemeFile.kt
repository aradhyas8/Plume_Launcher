package dev.plume.theme

import dev.plume.ui.Face
import dev.plume.ui.Focus
import dev.plume.ui.Shape
import dev.plume.ui.Space
import dev.plume.ui.Style
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import org.json.JSONTokener

/** A rejected theme. Every failure is this type, so a caller has one failure path. */
internal class ThemeException(message: String) : IllegalArgumentException(message)

/** A parsed pack. [id] must match the pack's folder. */
internal data class Pack(val id: String, val name: String, val layout: Node, val style: Style = Style())

/** The value sets a pack may use, single-sourced from the app's own settings constants. */
internal data class Vocab(
    val topBarKeys: Set<String>,
    val rowSizes: Set<String>,
    val rowAligns: Set<String>,
    val clockSizes: Set<Int>,
    val clockFaces: Set<String>,
    val cardsRows: Set<String>,
    val names: Set<String>,
)

/**
 * Reads a theme document into [Pack]. The document is pure JSON: no code, no asset lookup, no absolute
 * coordinates. A property that is not built is refused with its JSON path, never dropped.
 *
 * Duplicate keys diverge by platform: Android's org.json keeps the last value, the JVM org.json used by
 * the unit tests refuses them. Authors must not rely on duplicates; tests enforce the stricter JVM rule.
 */
internal object ThemeFile {
    const val SCHEMA = 1
    /** A theme file is at most 64 KB. The bundled packs stay under 8 KB in total. */
    const val MAX_FILE = 64 * 1024
    /** org.json has no depth limit, so the document is scanned before it is walked. */
    const val MAX_DEPTH = 8
    const val MAX_NODES = 64
    const val MAX_CHILDREN = 16
    const val MAX_NAME = 64
    const val MAX_DP = 960
    const val MAX_WEIGHT = 100
    const val MAX_GAP = 64
    const val MAX_COLUMNS = 8

    val ID = Regex("[a-z][a-zA-Z0-9-]{0,31}")

    private val TOP_KEYS = setOf("schema", "id", "name", "layout", "style")
    private val COMMON_KEYS = setOf("type", "component", "id", "children", "width", "height", "weight", "padding", "margin", "gravity")
    private val NODE_KEYS = COMMON_KEYS + setOf(
        "size", "face", "order", "items", "columns", "iconSize", "rowSize", "align", "names", "show", "rows", "drop", "title", "view", "lock", "gap",
    )
    private val REQUIRED = setOf(Component.APPS, Component.CARDS, Component.TOP_BAR)

    fun parse(bytes: ByteArray, folder: String, vocab: Vocab): Pack {
        if (bytes.size > MAX_FILE) fail("Theme file is larger than ${MAX_FILE / 1024} KB")
        val text = bytes.toString(Charsets.UTF_8)
        checkDepth(text)
        return Parser(vocab).pack(text, folder)
    }

    /** Counts `{` outside strings; org.json would recurse without a bound. Arrays are not counted: the
     * packs nest arrays deeper than objects, and a runaway array still ends in the caught StackOverflowError. */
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
                '{' -> {
                    depth++
                    if (depth > MAX_DEPTH) fail("Theme is nested deeper than $MAX_DEPTH")
                }
                '}' -> depth--
            }
        }
    }

    private class Parser(private val vocab: Vocab) {
        /** Explicit ids and the components seen so far, with the path of the first use. */
        private val ids = HashMap<String, String>()
        private val components = HashSet<Component>()

        fun pack(text: String, folder: String): Pack {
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
            keys(root, "", TOP_KEYS)

            val schema = integer(required(root, "schema", "schema"), "schema")
            when {
                schema > SCHEMA -> fail("Theme needs a newer Plume (schema $schema)")
                schema < SCHEMA -> fail("Unsupported schema $schema")
            }
            val id = string(required(root, "id", "id"), "id")
            if (!ID.matches(id)) fail("id must match ${ID.pattern}")
            if (id != folder) fail("Theme id \"$id\" does not match its folder \"$folder\"")
            val name = string(required(root, "name", "name"), "name")
            if (name.length !in 1..MAX_NAME) fail("name must be 1-$MAX_NAME characters")
            val layout = required(root, "layout", "layout") as? JSONObject ?: fail("layout must be an object")
            if (countNodes(layout) > MAX_NODES) fail("Theme has more than $MAX_NODES layout nodes")
            val tree = node(layout, "layout.", null, root = true)
            var down = 0
            walk(tree) { each -> if (each.show == ShowMode.DOWN) down++ }
            if (down > 1) fail("At most one component may use show \"down\"")
            if (components.none { it in REQUIRED }) fail("Theme needs at least one of apps, cards or topBar")
            val style = given(root, "style", "style")?.let { readStyle(objectAt(it, "style")) } ?: Style()
            return Pack(id, name, tree, style)
        }

        private fun objectAt(raw: Any, path: String) = raw as? JSONObject ?: fail("$path must be an object")

        private fun readStyle(json: JSONObject): Style {
            keys(json, "style.", setOf("type", "space", "shape", "focus"))
            fun group(key: String, vararg allowed: String): JSONObject {
                val path = "style.$key"
                val group = given(json, key, path)?.let { objectAt(it, path) } ?: JSONObject()
                keys(group, "$path.", allowed.toSet())
                return group
            }
            fun JSONObject.clamped(group: String, key: String, default: Int, range: IntRange): Int {
                val path = "style.$group.$key"
                return given(this, key, path)?.let { integer(it, path).coerceIn(range) } ?: default
            }
            val type = group("type", "dateSize", "weatherSize", "featuredSize", "appsTitleSize", "rowTitleSize", "tileLabelSize")
            val space = group("space", "gridGap", "titleGap")
            val shape = group("shape", "tileRadius", "cardRadius")
            val focus = group("focus", "lift", "rise", "duration")
            fun sp(key: String, default: Int) = type.clamped("type", key, default, 8..48)
            val liftPath = "style.focus.lift"
            val lift = given(focus, "lift", liftPath)?.let {
                val value = (it as? Number)?.toDouble()?.takeIf(Double::isFinite) ?: fail("$liftPath must be a number")
                value.coerceIn(1.0, 1.25).toFloat()
            }
            return Style(
                type = Face().run {
                    Face(sp("dateSize", dateSize), sp("weatherSize", weatherSize), sp("featuredSize", featuredSize),
                        sp("appsTitleSize", appsTitleSize), sp("rowTitleSize", rowTitleSize), sp("tileLabelSize", tileLabelSize))
                },
                space = Space().run {
                    Space(space.clamped("space", "gridGap", gridGap, 0..32), space.clamped("space", "titleGap", titleGap, 8..32))
                },
                shape = Shape().run {
                    Shape(shape.clamped("shape", "tileRadius", tileRadius, 0..32), shape.clamped("shape", "cardRadius", cardRadius, 0..32))
                },
                focus = Focus().run {
                    Focus(lift ?: this.lift, focus.clamped("focus", "rise", rise, 0..16),
                        focus.clamped("focus", "duration", duration.toInt(), 0..500).toLong())
                },
            )
        }

        /** Reads one node. [key] is the path with a trailing dot, empty for the root. */
        private fun node(json: JSONObject, key: String, parent: NodeType?, root: Boolean): Node {
            val path = if (root) "layout" else key.trimEnd('.')
            keys(json, key)
            val hasType = present(json, "type")
            val hasComponent = present(json, "component")
            if (hasType == hasComponent) fail("$path needs exactly one of type or component")
            val type = if (hasType) {
                val value = string(required(json, "type", "${key}type"), "${key}type")
                NodeType.ofStoredName(value) ?: fail("${key}type is unknown")
            } else {
                null
            }
            val component = if (hasComponent) {
                val value = string(required(json, "component", "${key}component"), "${key}component")
                Component.ofStoredName(value) ?: fail("${key}component is unknown")
            } else {
                null
            }
            if (root && (component != null || type == NodeType.SPACER)) fail("layout.root must be a row, column or stack")
            // Containers and spacers take none of the component properties: an unknown key is refused above,
            // a known one that belongs to a component is refused here, never dropped.
            if (type != null) {
                for (other in json.keys()) {
                    if (other == "gap" && (type == NodeType.ROW || type == NodeType.COLUMN)) continue
                    if (other in NODE_KEYS && other !in COMMON_KEYS) fail("$key$other is not a property of a container")
                }
            }
            if (type == NodeType.SPACER && parent == NodeType.STACK) fail("$path is a spacer in a stack")
            val name = if (present(json, "id")) {
                string(required(json, "id", "${key}id"), "${key}id").also { value ->
                    if (!ID.matches(value)) fail("${key}id must match ${ID.pattern}")
                }
            } else when {
                type != null -> type.storedName
                else -> component!!.storedName
            }
            if (component != null && !components.add(component)) fail("component \"${component.storedName}\" appears more than once")
            // An explicit id must be unique, and so must a component's resolved one (its default is its type
            // name); two unnamed columns both default to "column", so container defaults do not participate.
            if (present(json, "id") || component != null) {
                ids[name]?.let { first -> fail("id \"$name\" is used twice, at $first and at $path") }
                ids[name] = path
            }
            val width = size(json, "width", "${key}width")
            val height = size(json, "height", "${key}height")
            val weight = if (present(json, "weight")) weight(required(json, "weight", "${key}weight"), "${key}weight") else null
            val padding = if (present(json, "padding")) insets(required(json, "padding", "${key}padding"), "${key}padding") else null
            val margin = if (present(json, "margin")) insets(required(json, "margin", "${key}margin"), "${key}margin") else null
            val gravity = if (present(json, "gravity")) gravity(required(json, "gravity", "${key}gravity"), "${key}gravity") else null
            // Only a row or column takes gap; the loop above refuses it on a stack, a spacer and every component.
            val gap = if (type == NodeType.ROW || type == NodeType.COLUMN) {
                given(json, "gap", "${key}gap")?.let { integer(it, "${key}gap").also { value -> if (value !in 0..MAX_GAP) fail("${key}gap must be 0-$MAX_GAP") } }
            } else {
                null
            }
            if (root) {
                for (property in listOf("width", "height", "margin", "weight", "gravity")) {
                    if (present(json, property)) fail("layout.$property is not allowed at the root")
                }
            }
            if (weight != null && parent != NodeType.ROW && parent != NodeType.COLUMN) {
                fail("${key}weight is only allowed under a row or column")
            }
            gravity?.let { checkGravity(it, "${key}gravity", parent) }
            // A child of a row or column never fills the main axis: that is what weight is for. A spacer's
            // own rule names the dp size it needs, so it is judged there instead.
            if (!root && type != NodeType.SPACER) {
                if (parent == NodeType.ROW && width == Size.FILL) fail("${key}width must not be \"fill\" in a row: use weight")
                if (parent == NodeType.COLUMN && height == Size.FILL) fail("${key}height must not be \"fill\" in a column: use weight")
            }
            // With a weight the engine sets the main-axis size to 0, so the theme may not give one at all:
            // omitted is the only accepted form, an explicit "wrap" (or dp, or fill) is refused too.
            if (weight != null && parent == NodeType.ROW && present(json, "width")) fail("${key}width is given with a weight, which sets it to 0")
            if (weight != null && parent == NodeType.COLUMN && present(json, "height")) fail("${key}height is given with a weight, which sets it to 0")

            if (type == NodeType.SPACER) {
                if (present(json, "children")) fail("${key}children: a spacer has none")
                if (padding != null) fail("${key}padding: a spacer is not a container")
                if (weight == null && mainDp(parent, width, height) == null) {
                    fail("$path: a spacer needs a weight, or a dp width in a row or dp height in a column")
                }
                if (weight != null && mainDp(parent, width, height) != null) {
                    fail("$path: a spacer with a weight takes no dp size, the weight sets it to 0")
                }
                if (weight != null && ((parent == NodeType.ROW && width == Size.FILL) || (parent == NodeType.COLUMN && height == Size.FILL))) {
                    fail("$path: a spacer with a weight takes no fill size, the weight sets it to 0")
                }
                return Node(type, name = name, width = width, height = height, weight = weight, margin = margin, gravity = gravity)
            }
            if (type != null) {
                return Node(
                    type, name = name, children = children(json, key, type), width = width, height = height, weight = weight,
                    padding = padding, margin = margin, gravity = gravity, gap = gap,
                )
            }

            if (present(json, "children")) fail("${key}children: a component has none")
            if (padding != null) fail("${key}padding: a component is not a container")
            val allowed = when (component!!) {
                Component.CLOCK -> setOf("size", "face")
                Component.TOP_BAR -> setOf("order")
                Component.APPS -> setOf("items", "columns", "iconSize", "rowSize", "align", "names")
                Component.CARDS -> setOf("show", "rows", "drop", "title", "view")
                Component.CUE -> emptySet()
            }
            for (other in json.keys()) {
                if (other in NODE_KEYS && other !in COMMON_KEYS && other !in allowed && other != "lock") {
                    fail("${key}$other is not a property of ${component.storedName}")
                }
            }
            val built = Node(
                component = component, name = name, width = width, height = height, weight = weight,
                margin = margin, gravity = gravity, parent = parent,
            )
            val configured = when (component) {
                Component.CLOCK -> built.copy(
                    clockSize = clockSize(json, "${key}size"),
                    clockFace = clockFace(json, "${key}face"),
                )
                Component.TOP_BAR -> built.copy(order = given(json, "order", "${key}order")?.let {
                    order(it, "${key}order").also { keys -> if ("plume" !in keys) fail("${key}order must keep \"plume\"") }
                })
                Component.APPS -> apps(json, key, parent, built)
                Component.CARDS -> cards(json, key, parent, built)
                Component.CUE -> {
                    if (parent != NodeType.STACK) fail("$path is a cue outside a stack")
                    built
                }
            }
            val locks = given(json, "lock", "${key}lock") ?: return configured
            val array = locks as? JSONArray ?: fail("${key}lock must be an array of property names")
            val result = mutableSetOf<Prop>()
            for (i in 0 until array.length()) {
                val lockPath = "${key}lock[$i]"
                val name = string(array.opt(i), lockPath)
                val prop = Prop.entries.firstOrNull { it.jsonKey == name && it.appliesTo(configured) }
                    ?: fail("$lockPath is not a user setting for ${component.storedName}")
                if (prop.themeValue(configured) == null) fail("$lockPath requires ${key}$name to be set")
                if (!result.add(prop)) fail("$lockPath repeats \"$name\"")
            }
            return configured.copy(locks = result)
        }

        private fun apps(json: JSONObject, key: String, parent: NodeType?, node: Node): Node {
            val items = given(json, "items", "${key}items")?.let {
                val value = string(it, "${key}items")
                Items.ofStoredName(value) ?: fail("${key}items is unknown")
            } ?: Items.ROW
            val columns = given(json, "columns", "${key}columns")?.let {
                if (items != Items.GRID) fail("${key}columns is only allowed when items is \"grid\"")
                columnCount(it, "${key}columns")
            }
            if (items == Items.GRID && columns == null) fail("${key}columns is required when items is \"grid\"")
            val iconSize = given(json, "iconSize", "${key}iconSize")?.let {
                if (items != Items.COLUMN) fail("${key}iconSize is only allowed when items is \"column\"")
                integer(it, "${key}iconSize").also { size -> if (size !in ICON_SIZES) fail("${key}iconSize must be ${ICON_SIZES.first}-${ICON_SIZES.last}") }
            }
            if (items != Items.ROW) {
                val rowSizeOk = items == Items.COLUMN && iconSize != null
                for (property in listOf("rowSize", "align")) {
                    if (present(json, property) && !(property == "rowSize" && rowSizeOk))
                        fail("$key$property is only allowed when items is \"row\"" + if (property == "rowSize") " or an icon-size column" else "")
                }
            }
            val result = node.copy(
                items = items,
                columns = columns,
                iconSize = iconSize,
                rowSize = given(json, "rowSize", "${key}rowSize")?.let { choice(it, "${key}rowSize", vocab.rowSizes) },
                align = given(json, "align", "${key}align")?.let { choice(it, "${key}align", vocab.rowAligns) },
                names = given(json, "names", "${key}names")?.let { choice(it, "${key}names", vocab.names) },
            )
            if (items == Items.ROW) {
                // A weight under a row bounds the rendered width (the engine sets 0 + weight), so it
                // counts like fill/dp here; explicit width with a weight is refused in node() above.
                if (result.width == Size.WRAP && !(parent == NodeType.ROW && result.weight != null)) {
                    fail("${key}width must be \"fill\" or a dp value: a wrapped row never scrolls")
                }
            } else if (parent != NodeType.STACK && !result.height.bounded(parent, result.weight)) {
                fail("${key}height must be bounded: a dp value, a weight in a column, or \"fill\" in a row")
            }
            return result
        }

        private fun cards(json: JSONObject, key: String, parent: NodeType?, node: Node): Node {
            val drop = given(json, "drop", "${key}drop")?.let { bool(it, "${key}drop") }
            if (drop != null && parent != NodeType.ROW && parent != NodeType.COLUMN) fail("${key}drop needs a row or column parent")
            // As in apps(): a weight under a row bounds the rendered width.
            if (node.width == Size.WRAP && !(parent == NodeType.ROW && node.weight != null)) {
                fail("${key}width must be \"fill\" or a dp value: a wrapped row never scrolls")
            }
            return node.copy(
                show = given(json, "show", "${key}show")?.let {
                    val value = string(it, "${key}show")
                    ShowMode.ofStoredName(value) ?: fail("${key}show is unknown")
                },
                rows = given(json, "rows", "${key}rows")?.let { choice(it, "${key}rows", vocab.cardsRows) },
                drop = drop,
                title = given(json, "title", "${key}title")?.let { bool(it, "${key}title") },
                view = given(json, "view", "${key}view")?.let { choice(it, "${key}view", setOf("row", "carousel")) },
            )
        }

        /** A container's children: 1-16 objects, judged against the container. */
        private fun children(json: JSONObject, key: String, parent: NodeType): List<Node> {
            val array = required(json, "children", "${key}children") as? JSONArray ?: fail("${key}children must be an array")
            if (array.length() !in 1..MAX_CHILDREN) fail("${key}children needs 1-$MAX_CHILDREN nodes")
            val result = ArrayList<Node>(array.length())
            for (i in 0 until array.length()) {
                val child = array.opt(i)
                if (child !is JSONObject) fail("${key}children[$i] must be an object")
                result.add(node(child, "${key}children[$i].", parent, root = false))
            }
            return result
        }

        private fun walk(node: Node, visit: (Node) -> Unit) {
            visit(node)
            for (child in node.children) walk(child, visit)
        }

        /** Counts every object under the layout, so a huge tree is refused before it is walked. */
        private fun countNodes(json: JSONObject): Int {
            var count = 1
            val array = json.opt("children")
            if (array is JSONArray) {
                for (i in 0 until array.length()) {
                    val child = array.opt(i)
                    if (child is JSONObject) count += countNodes(child)
                }
            }
            return count
        }

        private fun keys(json: JSONObject, key: String, allowed: Set<String> = NODE_KEYS) {
            for (name in json.keys()) {
                if (name !in allowed) fail(if (key.isEmpty()) "Unknown key \"$name\"" else "Unknown key $key$name")
            }
        }

        private fun clockSize(json: JSONObject, path: String): Int? = given(json, "size", path)?.let {
            integer(it, path).also { value -> if (value !in vocab.clockSizes) fail("$path must be one of ${vocab.clockSizes.sorted()}") }
        }

        private fun clockFace(json: JSONObject, path: String): String? = given(json, "face", path)?.let {
            string(it, path).also { value -> if (value !in vocab.clockFaces) fail("$path must be one of ${vocab.clockFaces.sorted()}") }
        }

        private fun size(json: JSONObject, key: String, path: String): Size {
            if (!json.has(key)) return Size.WRAP
            val raw = value(json.opt(key))
            if (raw !is String) return sizeOf(dp(raw, path))
            return when (raw) {
                "wrap" -> Size.WRAP
                "fill" -> Size.FILL
                else -> fail("$path must be \"wrap\", \"fill\" or a dp value 0-$MAX_DP")
            }
        }

        private fun insets(raw: Any?, path: String): Insets {
            if (raw !is JSONArray) return dp(raw, path).let { Insets(it, it, it, it) }
            if (raw.length() != 4) fail("$path needs [top, start, bottom, end]")
            return Insets(
                dp(raw.get(0), "$path[0]"), dp(raw.get(1), "$path[1]"),
                dp(raw.get(2), "$path[2]"), dp(raw.get(3), "$path[3]"),
            )
        }

        private fun gravity(raw: Any?, path: String): Gravity {
            val text = string(raw, path)
            var horizontal: Horizontal? = null
            var vertical: Vertical? = null
            for (token in text.split('|')) {
                when (token) {
                    "start" -> horizontal = one(horizontal, Horizontal.START, path)
                    "end" -> horizontal = one(horizontal, Horizontal.END, path)
                    "center_horizontal" -> horizontal = one(horizontal, Horizontal.CENTER_HORIZONTAL, path)
                    "top" -> vertical = one(vertical, Vertical.TOP, path)
                    "bottom" -> vertical = one(vertical, Vertical.BOTTOM, path)
                    "center_vertical" -> vertical = one(vertical, Vertical.CENTER_VERTICAL, path)
                    "center" -> {
                        horizontal = one(horizontal, Horizontal.CENTER_HORIZONTAL, path)
                        vertical = one(vertical, Vertical.CENTER_VERTICAL, path)
                    }
                    else -> fail("$path has an unknown gravity \"$token\"")
                }
            }
            return Gravity(horizontal, vertical)
        }

        private fun <T> one(current: T?, next: T, path: String): T =
            if (current != null) fail("$path sets an axis more than once") else next

        /** A row ignores main-axis gravity and a column ignores cross-axis gravity, so a wrong axis is refused. */
        private fun checkGravity(gravity: Gravity, path: String, parent: NodeType?) {
            when (parent) {
                NodeType.ROW -> if (gravity.horizontal != null) fail("$path: under a row only top, bottom or center_vertical is allowed")
                NodeType.COLUMN -> if (gravity.vertical != null) fail("$path: under a column only start, end or center_horizontal is allowed")
                NodeType.STACK -> Unit
                else -> fail("$path is not allowed on the root")
            }
        }

        private fun choice(raw: Any?, path: String, allowed: Set<String>): String {
            val value = string(raw, path)
            if (value !in allowed) fail("$path has an unknown value \"$value\"")
            return value
        }

        /** A fixed column count 1-[MAX_COLUMNS], or the string "auto" ([AUTO_COLUMNS]). */
        private fun columnCount(raw: Any?, path: String): Int {
            val message = "$path must be 1-$MAX_COLUMNS or \"auto\""
            if (raw == "auto") return AUTO_COLUMNS
            if (raw is String) fail(message)
            return integer(raw, path).also { if (it !in 1..MAX_COLUMNS) fail(message) }
        }

        private fun weight(raw: Any?, path: String): Int = integer(raw, path).also {
            if (it !in 1..MAX_WEIGHT) fail("$path must be 1-$MAX_WEIGHT")
        }

        private fun dp(raw: Any?, path: String): Int = integer(raw, path).also {
            if (it !in 0..MAX_DP) fail("$path must be 0-$MAX_DP")
        }

        private fun integer(raw: Any?, path: String): Int {
            val number = raw as? Number ?: fail("$path must be a whole number")
            val double = number.toDouble()
            if (!double.isFinite() || double % 1.0 != 0.0 || double < Int.MIN_VALUE || double > Int.MAX_VALUE) {
                fail("$path must be a whole number")
            }
            return double.toInt()
        }

        private fun bool(raw: Any?, path: String): Boolean = raw as? Boolean ?: fail("$path must be a boolean")

        private fun string(raw: Any?, path: String): String = raw as? String ?: fail("$path must be a string")

        private fun order(raw: Any?, path: String): List<String> {
            val array = raw as? JSONArray ?: fail("$path must be an array of keys")
            val result = LinkedHashSet<String>(array.length())
            for (i in 0 until array.length()) {
                val key = string(array.get(i), "$path[$i]")
                if (key !in vocab.topBarKeys) fail("$path[$i] has an unknown key \"$key\"")
                if (!result.add(key)) fail("$path[$i] repeats \"$key\"")
            }
            return result.toList()
        }

        private fun required(json: JSONObject, key: String, path: String): Any {
            if (!json.has(key)) fail("Missing $path")
            return value(json.opt(key)) ?: fail("$path must not be null")
        }

        private fun opt(json: JSONObject, key: String): Any? = if (json.has(key)) value(json.opt(key)) else null

        /** A present value; an explicit null is a wrong type, not an absent property. */
        private fun given(json: JSONObject, key: String, path: String): Any? = if (json.has(key)) required(json, key, path) else null

        private fun present(json: JSONObject, key: String): Boolean = json.has(key)

        private fun value(raw: Any?): Any? = if (raw === JSONObject.NULL) null else raw
    }

    /** The dp size a spacer needs on its parent's main axis, or null. */
    private fun mainDp(parent: NodeType?, width: Size, height: Size): Int? = when (parent) {
        NodeType.ROW -> width.dp
        NodeType.COLUMN -> height.dp
        else -> null
    }

    /** A dp height, a cross-axis fill, or a weight in a column bounds a scroller. */
    private fun Size.bounded(parent: NodeType?, weight: Int?): Boolean =
        dp != null || this == Size.FILL || (parent == NodeType.COLUMN && weight != null)

    private fun fail(message: String): Nothing = throw ThemeException(message)
}
