package dev.plume.theme

import dev.plume.settings.sharedSource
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
internal data class Pack(
    val id: String, val name: String, val layout: Node, val style: Style = Style(),
    val states: List<State> = emptyList(),
    /** Every state's value now: settings as chosen, the rest at their start value. */
    val values: Map<String, String> = emptyMap(),
    /** Settings that change how the current layout tree is built; a setting not used here has no row in Theme settings. */
    val usedSettings: Set<String> = emptySet(),
    /** The id of the component, control or list focus starts on; null: the usual order. */
    val start: String? = null,
    /** Plume settings beside a small live Home, not over its side. */
    val wideSettings: Boolean = false,
    /** Only with [wideSettings]: the wallpaper, blurred, stands behind the small Home, not the plain ground. */
    val blurSettings: Boolean = false,
    /** Only with [wideSettings]: the panel floats with round corners, and the row in focus is explained under the small Home. */
    val floatSettings: Boolean = false,
    /** `style.settings.focus`: `glass`, `solid` or `white`. */
    val settingsFocus: String = "glass",
    /** Hold menus stand beside the held item ([dev.plume.home.menuBeside]), not over its start edge. */
    val besideMenus: Boolean = false,
    /** All apps is drawn as a floating sheet. */
    val sheetApps: Boolean = false,
    /** All apps draws each entry with this node; null: the usual tile. */
    val drawerItem: Node? = null,
    /** All apps columns; null: as many as fit. */
    val drawerColumns: Int? = null,
    /** Down on the last line of apps opens All apps, and Up at its top closes it. */
    val downApps: Boolean = false,
) {
    /** Any node has a part or an item. */
    val custom: Boolean = layout.custom || drawerItem != null
}

/** The value sets a pack may use, single-sourced from the app's own settings constants. */
internal data class Vocab(
    val topBarKeys: Set<String>,
    val rowSizes: Set<String>,
    val rowAligns: Set<String>,
    val clockSizes: Set<Int>,
    val clockFaces: Set<String>,
    val cardsRows: Set<String>,
    val names: Set<String>,
    val icons: Set<String> = emptySet(),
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
    /** A theme file is at most 64 KB. Classic stays under 60 KB, the others under 8 KB in total. */
    const val MAX_FILE = 64 * 1024
    /** org.json has no depth limit, so the document is scanned before it is walked. */
    const val MAX_DEPTH = 24
    /** Nodes outside items, counted after components are expanded. */
    const val MAX_NODES = 200
    const val MAX_ITEM_NODES = 13
    /** Nested Views after expansion. */
    const val MAX_VIEW_DEPTH = 16
    const val MAX_GLASS = 6
    const val MAX_ITEM_GLASS = 1
    const val MAX_FILE_IMAGES = 2
    /** Pictures with a blur, fade or mask: each is a bitmap of its own. */
    const val MAX_BAKED = 6
    const val MAX_ITEM_BAKED = 2
    const val MAX_MOTIONS = 16
    const val MAX_PANELS = 8
    const val MAX_DEFS = 64
    const val MAX_PARAMS = 16
    const val MAX_STATES = 24
    const val MAX_SETTINGS = 12
    const val MAX_WHEN = 16
    const val MAX_CHILDREN = 16
    const val MAX_NAME = 64
    const val MAX_TEXT = 200
    const val MAX_DP = 960
    const val MAX_WEIGHT = 100
    const val MAX_GAP = 64
    const val MAX_COLUMNS = 8
    /** How far a stack behind the wallpaper may move up. */
    const val MAX_RISE = 240
    /** For a fixed grid of apps: "auto" and All apps stop at [MAX_COLUMNS]. */
    const val MAX_APP_COLUMNS = 10

    val ID = Regex("[a-z][a-zA-Z0-9-]{0,31}")

    private val LANG = Regex("[a-z]{2,3}(-[A-Za-z0-9]{2,8})*")
    private val LIVE_REF = Regex("\\{([^{}]*)\\}")
    private val PARAM_REF = Regex("\\{param\\.([^{}]*)\\}")
    internal val FILE = Regex("[a-z0-9_-]{1,64}\\.(webp|png)")
    internal val FONT = Regex("[a-z0-9_-]{1,64}\\.ttf")
    private val HEX = Regex("#([0-9a-fA-F]{6}|[0-9a-fA-F]{8})")

    fun parse(
        bytes: ByteArray, folder: String, vocab: Vocab, settings: Map<String, String> = emptyMap(), locale: String = "en",
        shared: Map<String, String> = emptyMap(),
    ): Pack {
        if (bytes.size > MAX_FILE) fail("Theme file is larger than ${MAX_FILE / 1024} KB")
        val text = bytes.toString(Charsets.UTF_8)
        checkDepth(text)
        return Parser(vocab, settings, locale.replace('_', '-'), shared).pack(text, folder)
    }

    /**
     * Reads the file with the start values, each other value of each theme setting, and each other value of each
     * `from` state alone; throws at the first fault. For tests and tools; linear in the settings and `from` values.
     */
    fun check(bytes: ByteArray, folder: String, vocab: Vocab): Pack {
        val base = parse(bytes, folder, vocab)
        for (state in base.states) {
            if (state.title != null) for (value in state.values.drop(1)) {
                parse(bytes, folder, vocab, mapOf(state.name to value))
            }
            val source = state.from ?: continue
            for (value in state.values.drop(1)) {
                parse(bytes, folder, vocab, shared = mapOf(source to value))
            }
        }
        return base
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

    private class Parser(
        private val vocab: Vocab, private val settings: Map<String, String>, private val locale: String,
        private val shared: Map<String, String>,
    ) {
        /** Explicit ids and the components seen so far, with the path of the first use. */
        private val ids = HashMap<String, String>()
        private val components = HashSet<Component>()
        private var strings: Map<String, Map<String, String>> = emptyMap()
        private var states: List<State> = emptyList()
        private var values: Map<String, String> = emptyMap()
        private val usedSettings = LinkedHashSet<String>()
        private var defs: Map<String, Def> = emptyMap()
        /** The definitions being expanded around the node being read, outermost first. */
        private val expanding = ArrayList<String>()
        private var nodes = 0
        private var itemNodes = 0
        private var glass = 0
        private var itemGlass = 0
        private var fileImages = 0
        private var baked = 0
        private var itemBaked = 0
        private var inItem = false
        /** The item is a show: of `cards`, or of a list of `shows`. */
        private var inShow = false
        private var inLayers = false
        private var inPanel = false
        private var inControl = false
        private var focusable = false
        private var behind = false
        private var motions: Map<String, Motion> = emptyMap()
        private val panels = HashSet<String>()
        /** Panels named by an action or a test, with the message when there is none: a panel may come later in the file. */
        private val panelRefs = ArrayList<Pair<String, String>>()
        private val itemIds = HashSet<String>()
        /** The ids `inkFrom` names, with what to say when there is none. */
        private val inkRefs = ArrayList<Pair<String, String>>()
        /** The first thing that is about the shows of `cards`. */
        private var needsCards: String? = null
        /** Ids focus can start on. */
        private val starts = HashSet<String>()
        /** Ids of nodes outside items that can have focus in them, those a setting leaves out too. */
        private val focusIds = HashSet<String>()
        private val leftDefs = HashSet<Def>() // read once each: definitions can use others twice, and those again

        /** A component definition: [body] is the node without its `params`. */
        private class Def(val params: List<String>, val body: JSONObject)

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
            keys(root, "", ThemeSchema.TOP_KEYS)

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
            strings = readStrings(root)
            states = readStates(root)
            // Only a setting takes a saved value, and a state with `from` takes Plume's setting; an unknown one is ignored (the start value stays).
            values = states.associate { s ->
                val chosen = if (s.from != null) shared[s.from] else settings[s.name]?.takeIf { s.title != null }
                s.name to (chosen?.takeIf { it in s.values } ?: s.values[0])
            }
            motions = readMotions(root)
            defs = readDefs(root)
            validateDefs()
            val layout = required(root, "layout", "layout") as? JSONObject ?: fail("layout must be an object")
            val tree = node(layout, "layout.", null, root = true, depth = 1) ?: fail("layout cannot be hidden")
            var down = 0
            walk(tree) { each -> if (each.show == ShowMode.DOWN) down++ }
            if (down > 1) fail("At most one component may use show \"down\"")
            if (!focusable) fail("Theme needs at least one of apps, cards or topBar, an action or a list")
            val styles = given(root, "style", "style")?.let { objectAt(it, "style") } ?: JSONObject()
            val drawer = given(styles, "allApps", "style.allApps")?.let { objectAt(it, "style.allApps") } ?: JSONObject()
            keys(drawer, "style.allApps.", ThemeSchema.STYLE_ALL_APPS_KEYS)
            val allAppsItem = given(drawer, "item", "style.allApps.item")?.let { item(it, "style.allApps.", 2) }
            needsCards?.let { if (Component.CARDS !in components) fail("$it needs the cards component") }
            panelRefs.firstOrNull { it.first !in panels }?.let { fail(it.second) }
            inkRefs.firstOrNull { it.first !in ids || it.first in itemIds }?.let { fail(it.second) }
            for (state in states) if (state.focus) state.values.forEachIndexed { i, node ->
                if (node !in focusIds) fail("states.${state.name}.values[$i]: no component, control, list, row, column or stack outside an item has the id \"$node\"")
            }
            val start = given(root, "start", "start")?.let { string(it, "start") }
            if (start != null && start !in starts) fail("start: \"$start\" is not the id of a component, control or list that takes focus")
            val style = readStyle(styles)
            val room = given(styles, "settings", "style.settings")?.let { objectAt(it, "style.settings") } ?: JSONObject()
            keys(room, "style.settings.", ThemeSchema.STYLE_SETTINGS_KEYS)
            val wide = given(room, "view", "style.settings.view")?.let { choice(it, "style.settings.view", ThemeSchema.STYLE_SETTINGS_VIEWS) } == "wide"
            val blur = given(room, "ground", "style.settings.ground")?.let { choice(it, "style.settings.ground", ThemeSchema.STYLE_SETTINGS_GROUNDS) } == "blur"
            if (blur && !wide) fail("style.settings.ground: \"blur\" is only for view \"wide\"")
            val float = given(room, "panel", "style.settings.panel")?.let { choice(it, "style.settings.panel", ThemeSchema.STYLE_SETTINGS_PANELS) } == "float"
            if (float && !wide) fail("style.settings.panel: \"float\" is only for view \"wide\"")
            val focus = given(room, "focus", "style.settings.focus")?.let { choice(it, "style.settings.focus", ThemeSchema.STYLE_SETTINGS_FOCUS) } ?: "glass"
            val beside = given(styles, "menus", "style.menus")?.let { choice(it, "style.menus", ThemeSchema.STYLE_MENUS) } == "beside"
            val sheet = given(drawer, "view", "style.allApps.view")?.let { choice(it, "style.allApps.view", ThemeSchema.STYLE_ALL_APPS_VIEWS) } == "sheet"
            val drawerColumns = given(drawer, "columns", "style.allApps.columns")?.let {
                integer(it, "style.allApps.columns").also { n -> if (n !in 1..MAX_COLUMNS) fail("style.allApps.columns must be 1-$MAX_COLUMNS") }
            }
            if (drawerColumns != null && !sheet && allAppsItem == null) fail("style.allApps.columns is only allowed with item or view \"sheet\"")
            val opensDown = given(drawer, "open", "style.allApps.open")?.let { choice(it, "style.allApps.open", ThemeSchema.STYLE_ALL_APPS_OPEN) } == "down"
            return Pack(id, name, tree, style, states, values, usedSettings = usedSettings.toSet(), start = start, wideSettings = wide, blurSettings = blur, floatSettings = float, settingsFocus = focus,
                besideMenus = beside, sheetApps = sheet, drawerItem = allAppsItem, drawerColumns = drawerColumns, downApps = opensDown)
        }

        // ---- motion and looks ----

        private fun readMotions(root: JSONObject): Map<String, Motion> {
            val all = given(root, "motions", "motions")?.let { objectAt(it, "motions") } ?: return emptyMap()
            if (all.length() > MAX_MOTIONS) fail("motions has more than $MAX_MOTIONS entries")
            return all.keys().asSequence().associateWith { name ->
                val path = "motions.$name"
                if (!ID.matches(name)) fail("$path: the name must match ${ID.pattern}")
                motion(objectAt(required(all, name, path), path), path)
            }
        }

        /** A motion, or the name of one of the theme's. */
        private fun motion(raw: Any, path: String): Motion {
            if (raw is String) return motions[raw] ?: fail("$path: no motion \"$raw\"")
            val json = raw as? JSONObject ?: fail("$path must be a motion or the name of one")
            keys(json, "$path.", ThemeSchema.MOTION_KEYS)
            fun ms(key: String) = given(json, key, "$path.$key")?.let { integer(it, "$path.$key").also { v -> if (v !in 0..2000) fail("$path.$key must be 0-2000") } }
            val spring = given(json, "spring", "$path.spring")?.let { number(it, "$path.spring", 2.0, 40.0).toFloat() }
            if (spring != null) for (k in listOf("duration", "ease")) if (present(json, k)) fail("$path.$k is not allowed with a spring")
            return Motion(ms("duration"), given(json, "ease", "$path.ease")?.let { ease(it, "$path.ease") } ?: Ease.OUT, ms("delay") ?: 0, spring)
        }

        private fun ease(raw: Any, path: String): Ease = when (raw) {
            "linear" -> Ease.LINEAR
            "in" -> Ease.IN
            "out" -> Ease.OUT
            "inOut" -> Ease.IN_OUT
            else -> {
                if (raw !is JSONArray || raw.length() != 4) fail("$path must be linear, in, out, inOut or [x1, y1, x2, y2]")
                fun at(i: Int, low: Double, high: Double) = number(raw.get(i), "$path[$i]", low, high).toFloat()
                Ease(at(0, 0.0, 1.0), at(1, -1.0, 2.0), at(2, 0.0, 1.0), at(3, -1.0, 2.0))
            }
        }

        /** `[top, start, bottom, end]`, each 0-1. */
        private fun edges(raw: Any, path: String): Edges {
            if (raw !is JSONArray || raw.length() != 4) fail("$path needs [top, start, bottom, end]")
            fun at(i: Int) = number(raw.get(i), "$path[$i]", 0.0, 1.0).toFloat()
            return Edges(at(0), at(1), at(2), at(3))
        }

        private fun clip(raw: Any, path: String): Edges = edges(raw, path).also {
            // A little more than 1, for decimals that do not add up exactly.
            if (it.top + it.bottom > 1.0001f || it.start + it.end > 1.0001f) fail("$path cuts more than the whole node")
        }

        /** The look that `enter` or `exit` ([name]) lays over the node's own. */
        private fun edgeLook(json: JSONObject, key: String, name: String): Change? {
            val over = given(json, name, "$key$name")?.let { checkedObject(it, "$key$name", ThemeSchema.ENTER_KEYS) } ?: return null
            if (over.length() == 0) fail("$key$name is empty")
            return look(over, "$key$name.", visible = true)
        }

        /** `layers` and what goes with it, for a list or cards; null when its [items] is something else. */
        private fun layers(json: JSONObject, key: String, items: Items?, item: Node?): Layers? {
            if (items != Items.LAYERS) {
                for (k in listOf("layers", "loop", "axis")) if (present(json, k)) fail("$key$k is only allowed when items is \"layers\"")
                return null
            }
            if (item == null) fail("Missing ${key}item")
            if (item.width == Size.WRAP) fail("${key}item.width must be a dp value or \"fill\" in layers")
            if (item.height == Size.WRAP) fail("${key}item.height must be a dp value or \"fill\" in layers")
            val path = "${key}layers"
            val all = objectAt(required(json, "layers", path), path)
            if (all.length() !in 1..9) fail("$path needs 1-9 places")
            val places = HashMap<Int, Layer>()
            for (name in all.keys()) {
                val at = "$path.$name"
                val place = name.toIntOrNull()?.takeIf { it in ThemeSchema.PLACES && it.toString() == name } ?: fail("$at is not a place from ${ThemeSchema.PLACES.first} to ${ThemeSchema.PLACES.last}")
                val one = checkedObject(required(all, name, at), at, ThemeSchema.LAYER_KEYS)
                val visible = given(one, "visible", "$at.visible")?.let { bool(it, "$at.visible") } ?: true
                if (place == 0 && !visible) fail("$at.visible: the selected item is always shown")
                val z = given(one, "z", "$at.z")?.let { integer(it, "$at.z").also { v -> if (v !in -16..16) fail("$at.z must be -16..16") } }
                places[place] = Layer(look(one, "$at.", visible), z)
            }
            if (0 !in places) places[0] = Layer(Change())
            if (places.keys.max() - places.keys.min() + 1 != places.size) fail("$path leaves out a place between its first, 0 and its last")
            return Layers(
                places, given(json, "loop", "${key}loop")?.let { bool(it, "${key}loop") } ?: false,
                given(json, "motion", "${key}motion")?.let { motion(it, "${key}motion") },
            )
        }

        // ---- strings, states, component definitions ----

        private fun readStrings(root: JSONObject): Map<String, Map<String, String>> {
            val all = given(root, "strings", "strings")?.let { objectAt(it, "strings") } ?: return emptyMap()
            if (!all.has("en")) fail("strings needs \"en\"")
            val result = LinkedHashMap<String, Map<String, String>>()
            for (lang in all.keys()) {
                if (!LANG.matches(lang)) fail("strings.$lang is not a language tag")
                val texts = objectAt(required(all, lang, "strings.$lang"), "strings.$lang")
                val one = LinkedHashMap<String, String>()
                for (key in texts.keys()) {
                    val path = "strings.$lang.$key"
                    if (!ID.matches(key)) fail("$path: the name must match ${ID.pattern}")
                    val text = string(required(texts, key, path), path)
                    if (text.length !in 1..MAX_TEXT) fail("$path must be 1-$MAX_TEXT characters")
                    one[key] = text
                }
                result[lang] = one
            }
            for ((lang, texts) in result) for (key in texts.keys) {
                if (key !in result.getValue("en")) fail("strings.$lang.$key is not in \"en\"")
            }
            return result
        }

        /** The text of string [name]: the exact language tag, then the language alone, then "en". */
        private fun lookup(name: String): String? =
            listOf(locale, locale.substringBefore('-'), "en").firstNotNullOfOrNull { strings[it]?.get(name) }

        /** A text property: `@name` is a string of the theme, anything else is itself. */
        private fun resolve(text: String, path: String): String =
            if (text.startsWith("@")) lookup(text.substring(1)) ?: fail("$path: no string \"${text.substring(1)}\"") else text

        private fun readStates(root: JSONObject): List<State> {
            val all = given(root, "states", "states")?.let { objectAt(it, "states") } ?: return emptyList()
            if (all.length() > MAX_STATES) fail("states has more than $MAX_STATES entries")
            val result = ArrayList<State>()
            val sources = HashSet<String>()
            for (name in all.keys()) {
                val path = "states.$name"
                if (!ID.matches(name)) fail("$path: the name must match ${ID.pattern}")
                if (name in ThemeSchema.ENGINE_STATES) fail("$path: \"$name\" belongs to the engine")
                val json = objectAt(required(all, name, path), path)
                keys(json, "$path.", ThemeSchema.STATE_KEYS)
                val from = given(json, "from", "$path.from")?.let { string(it, "$path.from") }
                if (from != null) {
                    if (present(json, "values")) fail("$path.from: a state from Plume's settings cannot have values")
                    if (present(json, "setting")) fail("$path.from: a state from Plume's settings cannot be a setting")
                    if (present(json, "focus")) fail("$path.from: a state from Plume's settings cannot follow focus")
                    val list = sharedSource(from)?.values ?: fail("$path.from has an unknown source \"$from\"")
                    if (!sources.add(from)) fail("$path.from repeats the source \"$from\"")
                    result.add(State(name, list, from = from))
                    continue
                }
                val array = required(json, "values", "$path.values") as? JSONArray ?: fail("$path.values must be an array")
                if (array.length() !in 2..12) fail("$path.values needs 2-12 values")
                val list = (0 until array.length()).map { i ->
                    string(array.get(i), "$path.values[$i]").also { if (!ID.matches(it)) fail("$path.values[$i] must match ${ID.pattern}") }
                }
                if (list.toSet().size != list.size) fail("$path.values repeats a value")
                val setting = given(json, "setting", "$path.setting")?.let { objectAt(it, "$path.setting") }
                val focus = given(json, "focus", "$path.focus")?.let { bool(it, "$path.focus") } ?: false
                if (focus && setting != null) fail("$path.focus: a state that follows focus cannot be a setting")
                if (setting == null) {
                    result.add(State(name, list, focus = focus))
                    continue
                }
                keys(setting, "$path.setting.", ThemeSchema.SETTING_KEYS)
                if (result.count { it.title != null } >= MAX_SETTINGS) fail("More than $MAX_SETTINGS states are settings")
                val labels = required(setting, "labels", "$path.setting.labels") as? JSONArray ?: fail("$path.setting.labels must be an array")
                if (labels.length() != list.size) fail("$path.setting.labels needs one label per value")
                val only = given(setting, "only", "$path.setting.only")?.let { raw ->
                    val at = "$path.setting.only"
                    val obj = checkedObject(raw, at, ThemeSchema.ONLY_KEYS)
                    Only(
                        string(required(obj, "state", "$at.state"), "$at.state"),
                        string(required(obj, "value", "$at.value"), "$at.value"),
                        plain(required(obj, "label", "$at.label"), "$at.label"), // read for older theme files; the row is just left out
                    )
                }
                result.add(State(
                    name, list, plain(required(setting, "title", "$path.setting.title"), "$path.setting.title"),
                    (0 until labels.length()).map { plain(labels.get(it), "$path.setting.labels[$it]") },
                    help = given(setting, "help", "$path.setting.help")?.let { plain(it, "$path.setting.help") },
                    icon = given(setting, "icon", "$path.setting.icon")?.let { string(it, "$path.setting.icon") }?.also { if (it !in vocab.icons) fail("$path.setting.icon: no icon \"$it\"") },
                    only = only,
                ))
            }
            for (state in result) {
                val only = state.only ?: continue
                val path = "states.${state.name}.setting.only"
                val other = result.firstOrNull { it.name == only.state } ?: fail("$path.state: no state \"${only.state}\"")
                if (other === state) fail("$path.state: a setting cannot depend on itself")
                if (other.title == null) fail("$path.state: \"${only.state}\" is not a setting")
                if (other.only != null) fail("$path.state: \"${only.state}\" has an only of its own")
                if (only.value !in other.values) fail("$path.value must be one of ${other.values}")
            }
            return result
        }

        /** A fixed text (no live values) of 1-[MAX_TEXT] characters, `@name` allowed. */
        private fun plain(raw: Any?, path: String): String =
            resolve(string(raw, path), path).also { if (it.length !in 1..MAX_TEXT) fail("$path must be 1-$MAX_TEXT characters") }

        private fun readDefs(root: JSONObject): Map<String, Def> {
            val all = given(root, "components", "components")?.let { objectAt(it, "components") } ?: return emptyMap()
            if (all.length() > MAX_DEFS) fail("components has more than $MAX_DEFS definitions")
            val result = LinkedHashMap<String, Def>()
            for (name in all.keys()) {
                val path = "components.$name"
                if (!ID.matches(name)) fail("$path: the name must match ${ID.pattern}")
                val json = objectAt(required(all, name, path), path)
                val array = given(json, "params", "$path.params")?.let { it as? JSONArray ?: fail("$path.params must be an array") }
                if ((array?.length() ?: 0) > MAX_PARAMS) fail("$path.params has more than $MAX_PARAMS names")
                val params = (0 until (array?.length() ?: 0)).map { i ->
                    string(array!!.get(i), "$path.params[$i]").also {
                        if (!ID.matches(it) || it in ThemeSchema.USE_KEYS || it == "use") fail("$path.params[$i] is not a usable parameter name")
                    }
                }
                if (params.toSet().size != params.size) fail("$path.params repeats a name")
                if (listOf("type", "component", "use").count { json.has(it) } != 1) fail("$path needs exactly one of type, component or use")
                val body = JSONObject()
                for (key in json.keys()) if (key != "params") body.put(key, json.get(key))
                noId(body, path)
                result[name] = Def(params, body)
            }
            return result
        }

        /** The id of a definition's node would repeat at each use, so the use gives it. */
        private fun noId(json: Any?, path: String) {
            when (json) {
                is JSONObject -> for (key in json.keys()) {
                    if (key == "id") fail("$path.id: a definition has no id, the use gives it")
                    noId(json.get(key), "$path.$key")
                }
                is JSONArray -> for (i in 0 until json.length()) noId(json.get(i), "$path[$i]")
            }
        }

        /** Validates every definition, used or not, without expanding it or counting its nodes. */
        private fun validateDefs() {
            val done = HashSet<String>()
            for (name in defs.keys.sorted()) validateDef(name, done)
        }

        private fun validateDef(name: String, done: MutableSet<String>) {
            if (name in done) return
            checkCycle(name)
            expanding.add(name)
            try {
                // Values that depend on parameters are checked when the definition is used; here only keys, kinds and the use graph are checked.
                validateNode(defs.getValue(name).body, "components.$name", done)
            } finally {
                expanding.removeAt(expanding.size - 1)
            }
            done.add(name)
        }

        private fun validateNode(json: JSONObject, path: String, done: MutableSet<String>) {
            val key = "$path."
            if (json.has("use")) {
                val name = string(required(json, "use", "${key}use"), "${key}use")
                val def = defs[name] ?: fail("${key}use: no component \"$name\"")
                checkCycle(name)
                useArgs(json, key, name, def)
                validateDef(name, done)
                return
            }
            keys(json, key, ThemeSchema.ALL_KEYS)
            validateLooks(json, key)
            val hasType = present(json, "type")
            val hasComponent = present(json, "component")
            if (hasType == hasComponent) fail("$path needs exactly one of type or component")
            if (hasType) {
                val value = string(required(json, "type", "${key}type"), "${key}type")
                NodeType.ofStoredName(value) ?: fail("${key}type is unknown")
            } else {
                val value = string(required(json, "component", "${key}component"), "${key}component")
                Component.ofStoredName(value) ?: fail("${key}component is unknown")
            }
            whenArray(json, key)?.let { array ->
                for (i in 0 until array.length()) {
                    val entry = whenEntry(array, i, key)
                    checkSetKeys(entry.set, entry.at)
                    validateLooks(entry.set, "${entry.at}.set.")
                }
            }
            given(json, "children", "${key}children")?.let { raw ->
                val array = raw as? JSONArray ?: fail("${key}children must be an array")
                for (i in 0 until array.length()) {
                    val child = array.opt(i)
                    if (child !is JSONObject) fail("${key}children[$i] must be an object")
                    validateNode(child, "${key}children[$i]", done)
                }
            }
            given(json, "item", "${key}item")?.let { raw ->
                val child = raw as? JSONObject ?: fail("${key}item must be an object")
                validateNode(child, "${key}item", done)
            }
        }

        /** One checked `when` entry: its tests and set, and the JSON path of the entry. */
        private class WhenEntry(val tests: JSONObject, val set: JSONObject, val at: String)

        private fun whenArray(json: JSONObject, key: String): JSONArray? =
            given(json, "when", "${key}when")?.let { it as? JSONArray ?: fail("${key}when must be an array") }

        /** Checks the object shape of `when` entry [i]; its tests and set are returned unread. */
        private fun whenEntry(array: JSONArray, i: Int, key: String): WhenEntry {
            val at = "${key}when[$i]"
            val entry = array.opt(i) as? JSONObject ?: fail("$at must be an object")
            keys(entry, "$at.", ThemeSchema.WHEN_KEYS)
            val tests = required(entry, "if", "$at.if") as? JSONObject ?: fail("$at.if must be an object")
            if (tests.length() !in 1..4) fail("$at.if needs 1-4 tests")
            val set = required(entry, "set", "$at.set") as? JSONObject ?: fail("$at.set must be an object")
            if (set.length() == 0) fail("$at.set is empty")
            return WhenEntry(tests, set, at)
        }

        /** Refuses keys a `when` set may not name, in file order; [allowed] narrows it to a style group's keys. */
        private fun checkSetKeys(set: JSONObject, at: String, allowed: Set<String>? = null) {
            for (k in set.keys()) {
                if (allowed != null) {
                    if (k !in allowed) fail("Unknown key $at.set.$k")
                } else {
                    if (k !in ThemeSchema.ALL_KEYS) fail("Unknown key $at.set.$k")
                    if (k in ThemeSchema.NOT_SETTABLE) fail("$at.set.$k cannot be set")
                }
            }
        }

        /** A look object at [path] that carries only [allowed] keys. */
        private fun checkedObject(raw: Any, path: String, allowed: Set<String>): JSONObject =
            objectAt(raw, path).also { keys(it, "$path.", allowed) }

        /** The keys inside a definition's motion, enter, exit and layers. */
        private fun validateLooks(json: JSONObject, key: String) {
            given(json, "motion", "${key}motion")?.let { if (it !is String) checkedObject(it, "${key}motion", ThemeSchema.MOTION_KEYS) }
            for (k in listOf("enter", "exit")) given(json, k, "$key$k")?.let { checkedObject(it, "$key$k", ThemeSchema.ENTER_KEYS) }
            val places = given(json, "layers", "${key}layers")?.let { objectAt(it, "${key}layers") } ?: return
            for (place in places.keys()) {
                val at = "${key}layers.$place"
                checkedObject(required(places, place, at), at, ThemeSchema.LAYER_KEYS)
            }
        }

        private fun checkCycle(name: String) {
            if (name in expanding) fail("components: ${(expanding.dropWhile { it != name } + name).joinToString(" > ")}")
        }

        /** The arguments of a `use`, refusing unknown, missing or badly typed parameters. */
        private fun useArgs(json: JSONObject, key: String, name: String, def: Def): Map<String, Any> {
            val args = HashMap<String, Any>()
            for (other in json.keys()) {
                if (other == "use" || other in ThemeSchema.USE_KEYS) continue
                if (other !in def.params) fail("$key$other is not a parameter of component \"$name\"")
                val value = required(json, other, "$key$other")
                if (value !is String && value !is Number && value !is Boolean) fail("$key$other must be a string, number or boolean")
                args[other] = value
            }
            for (param in def.params) if (param !in args) fail("${key}use: parameter \"$param\" of component \"$name\" is missing")
            return args
        }

        /** Replaces a `use` by a copy of its definition with the parameters filled in; returns it and its error path. */
        private fun expand(start: JSONObject, at: String): Pair<JSONObject, String> {
            var json = start
            var key = at
            while (json.has("use")) {
                val name = string(required(json, "use", "${key}use"), "${key}use")
                val def = defs[name] ?: fail("${key}use: no component \"$name\"")
                checkCycle(name)
                val args = useArgs(json, key, name, def)
                expanding.add(name)
                val copy = substitute(def.body, args, key) as JSONObject
                for (own in ThemeSchema.USE_KEYS) if (json.has(own)) copy.put(own, json.get(own))
                json = copy
                key = key.trimEnd('.') + " (component \"$name\")."
            }
            return json to key
        }

        /** A copy of [value] with `{param.x}` replaced: a string that is only that takes the raw value. */
        private fun substitute(value: Any?, args: Map<String, Any>, key: String): Any? = when (value) {
            is JSONObject -> JSONObject().also { out -> for (k in value.keys()) out.put(k, substitute(value.get(k), args, key)) }
            is JSONArray -> JSONArray().also { out -> for (i in 0 until value.length()) out.put(substitute(value.get(i), args, key)) }
            is String -> {
                fun arg(name: String) = args[name] ?: fail("${key.trimEnd('.')}: no parameter \"$name\"")
                PARAM_REF.matchEntire(value)?.let { arg(it.groupValues[1]) } ?: PARAM_REF.replace(value) { arg(it.groupValues[1]).toString() }
            }
            else -> value
        }

        private fun objectAt(raw: Any, path: String) = raw as? JSONObject ?: fail("$path must be an object")

        private fun readStyle(json: JSONObject): Style {
            keys(json, "style.", ThemeSchema.STYLE_KEYS)
            fun group(key: String, allowed: Set<String>, whenable: Boolean = false): JSONObject {
                val path = "style.$key"
                val group = given(json, key, path)?.let { objectAt(it, path) } ?: JSONObject()
                keys(group, "$path.", if (whenable) allowed + "when" else allowed)
                if (!whenable) return group
                val result = settle(group, "$path.", null, null, allowed)
                usedSettings += result.third
                return result.first
            }
            fun JSONObject.clamped(group: String, key: String, default: Int, range: IntRange): Int {
                val path = "style.$group.$key"
                return given(this, key, path)?.let { integer(it, path).coerceIn(range) } ?: default
            }
            val type = group("type", ThemeSchema.STYLE_TYPE_KEYS)
            val space = group("space", ThemeSchema.STYLE_SPACE_KEYS, whenable = true)
            val shape = group("shape", ThemeSchema.STYLE_SHAPE_KEYS, whenable = true)
            val focus = group("focus", ThemeSchema.STYLE_FOCUS_KEYS, whenable = true)
            val fontGiven = given(json, "font", "style.font")
            val font = group("font", ThemeSchema.STYLE_FONT_KEYS)
            if (fontGiven != null && font.length() == 0) fail("style.font must name a font file")
            val fonts = font.keys().asSequence().associateWith { key ->
                val path = "style.font.$key"
                string(font.get(key), path).also { if (!FONT.matches(it)) fail("$path must match ${FONT.pattern}") }
            }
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
                fonts = fonts,
            )
        }

        // ---- nodes ----

        /** Reads one node, or null when the theme leaves it out. [key] is the path with a trailing dot, empty for the root. */
        private fun node(raw: JSONObject, key: String, parent: NodeType?, root: Boolean, depth: Int): Node? {
            val mark = expanding.size
            try {
                return read(raw, key, parent, root, depth)
            } finally {
                while (expanding.size > mark) expanding.removeAt(expanding.size - 1)
            }
        }

        private fun read(raw: JSONObject, at: String, parent: NodeType?, root: Boolean, depth: Int): Node? {
            val (expanded, key) = expand(raw, at)
            val path = key.trimEnd('.')
            if (depth > MAX_VIEW_DEPTH) fail("$path is nested deeper than $MAX_VIEW_DEPTH")
            keys(expanded, key, ThemeSchema.ALL_KEYS)
            val hasType = present(expanded, "type")
            val hasComponent = present(expanded, "component")
            if (hasType == hasComponent) fail("$path needs exactly one of type or component")
            val type = if (hasType) {
                val value = string(required(expanded, "type", "${key}type"), "${key}type")
                NodeType.ofStoredName(value) ?: fail("${key}type is unknown")
            } else {
                null
            }
            val component = if (hasComponent) {
                val value = string(required(expanded, "component", "${key}component"), "${key}component")
                Component.ofStoredName(value) ?: fail("${key}component is unknown")
            } else {
                null
            }
            if (root && (component != null || type == NodeType.SPACER)) fail("layout.root must be a row, column or stack")
            if (inItem && (component != null || type == NodeType.LIST)) fail("$path: an item holds no component or list")
            // A setting's entries are decided now and merged; what is left changes the built View.
            val (json, lives, used) = settle(expanded, key, type, component)
            // Even a node a start value hides can count a setting: another value may show it (Board's art).
            usedSettings += used
            val panel = given(json, "panel", "${key}panel")?.let { string(it, "${key}panel") }
            if (panel != null && (present(json, "visible") || lives.any { it.set.visible != null })) fail("${key}visible: only open:$panel shows a panel")
            val visible = given(json, "visible", "${key}visible")?.let { bool(it, "${key}visible") } ?: true
            if (!visible && lives.none { it.set.visible != null }) {
                if (root) fail("layout cannot be hidden")
                if (!inItem) leftOut(json)
                return null
            }
            if (component == Component.CARDS) {
                if (lives.any { it.set != Change(cover = it.set.cover) }) fail("${key}when: only cover can change while the theme runs")
            } else if (lives.isNotEmpty() && (type == null || type == NodeType.SPACER)) fail("${key}when: here only settings can be tested")
            if (inItem) {
                if (++itemNodes > MAX_ITEM_NODES) fail("An item has more than $MAX_ITEM_NODES nodes")
            } else if (++nodes > MAX_NODES) {
                fail("Theme has more than $MAX_NODES layout nodes")
            }
            // Containers and spacers take none of the component properties: an unknown key is refused above,
            // a known one that belongs to somewhere else is refused here, never dropped.
            val extra = ThemeSchema.extraKeys(type, component)
            for (other in json.keys()) {
                if (other in ThemeSchema.COMMON_KEYS || other in extra) continue
                fail("$key$other is not a property of " + when (type) {
                    null -> component!!.storedName
                    NodeType.ROW, NodeType.COLUMN, NodeType.STACK, NodeType.SPACER -> "a container"
                    else -> "a ${type.storedName}"
                })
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
                if (inItem) itemIds.add(name)
            }
            val holds = type != NodeType.SPACER && type !in ThemeSchema.PARTS || type == NodeType.LIST || present(json, "action")
            if (!inItem && holds && (present(json, "id") || component != null)) focusIds.add(name)
            val width = size(json, "width", "${key}width")
            val height = size(json, "height", "${key}height")
            val weight = if (present(json, "weight")) weight(required(json, "weight", "${key}weight"), "${key}weight") else null
            val padding = if (present(json, "padding")) insets(required(json, "padding", "${key}padding"), "${key}padding") else null
            val margin = if (present(json, "margin")) insets(required(json, "margin", "${key}margin"), "${key}margin") else null
            val gravity = if (present(json, "gravity")) gravity(required(json, "gravity", "${key}gravity"), "${key}gravity") else null
            // Only a row or column takes gap here (a list reads its own); the loop above refuses it elsewhere.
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
            val fixedId = present(json, "id")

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
                return Node(type, name = name, width = width, height = height, weight = weight, margin = margin, gravity = gravity, fixedId = fixedId)
            }
            if (type != null) {
                val action = given(json, "action", "${key}action")?.let { action(it, "${key}action") }
                if (action != null) {
                    if (inItem) fail("${key}action: an item is itself the control")
                    if (inControl) fail("${key}action: a control inside a control")
                    focusable = true
                    if (fixedId && !inPanel) starts.add(name)
                }
                val label = given(json, "label", "${key}label")?.let { template(plain(it, "${key}label"), "${key}label") }
                val look = look(json, key, visible)
                val motion = given(json, "motion", "${key}motion")?.let { motion(it, "${key}motion") }
                val enter = edgeLook(json, key, "enter")
                val exit = edgeLook(json, key, "exit")
                if (inItem && itemNodes == 1 && (enter != null || exit != null)) {
                    fail("$key${if (enter != null) "enter" else "exit"}: an item's outermost node comes and goes with its list")
                }
                val radius = given(json, "radius", "${key}radius")?.let { integer(it, "${key}radius").also { v -> if (v !in 0..480) fail("${key}radius must be 0-480") } }
                if (radius != null && inItem && itemNodes == 1) fail("${key}radius: an item's outermost node takes none")
                val inkFrom = given(json, "inkFrom", "${key}inkFrom")?.let { string(it, "${key}inkFrom") }
                if (inkFrom != null) {
                    if (inItem) fail("${key}inkFrom is not allowed in an item")
                    inkRefs.add(inkFrom to "${key}inkFrom: no node outside an item has the id \"$inkFrom\"")
                }
                val behindRaw = given(json, "behindWallpaper", "${key}behindWallpaper")
                val behindFit = (behindRaw as? JSONObject)?.let { behindFit(it, "${key}behindWallpaper") }
                val back = behindFit != null || behindRaw?.let { bool(it, "${key}behindWallpaper") } ?: false
                if (back) {
                    if (inItem || root) fail("${key}behindWallpaper is not allowed ${if (root) "at the root" else "in an item"}")
                    if (behind) fail("${key}behindWallpaper: only one stack may be behind the wallpaper")
                    behind = true
                }
                // Only a node that uses a part key gets a Part, so the shipped themes' trees stay as they were.
                var part = if (type in ThemeSchema.PARTS || look != Change() || action != null || label != null || lives.isNotEmpty() ||
                    motion != null || enter != null || exit != null || back || panel != null || radius != null || inkFrom != null
                ) {
                    Part(base = look, whens = lives, action = action, label = label, motion = motion, enter = enter, exit = exit, radius = radius, behind = back, behindFit = behindFit, panel = panel, inkFrom = inkFrom)
                } else {
                    null
                }
                var built = Node(
                    type, name = name, width = width, height = height, weight = weight, padding = padding, margin = margin,
                    gravity = gravity, gap = gap, fixedId = fixedId,
                )
                if (type in ThemeSchema.PARTS) {
                    if (present(json, "children")) fail("${key}children: a ${type.storedName} has none")
                    if (padding != null) fail("${key}padding: a ${type.storedName} is not a container")
                    val (more, node) = readPart(json, key, type, part!!, built, depth)
                    part = more
                    built = node
                    checkGlass(more, type)
                    if (type == NodeType.IMAGE) checkPicture(more, key, full = width == Size.FILL && height == Size.FILL)
                } else {
                    val was = inControl
                    val focus = focusable
                    if (panel != null) {
                        checkPanel(panel, "${key}panel", parent)
                        inPanel = true
                        focusable = false
                    }
                    inControl = was || action != null
                    built = built.copy(children = children(json, key, type, depth))
                    inControl = was
                    if (panel != null) {
                        if (!focusable) fail("$path: a panel needs a control or a list inside")
                        inPanel = false
                        focusable = focus // Home needs something to focus outside its panels, or none could be opened
                    }
                }
                if (action != null && label == null && !hasText(built)) fail("${key}action needs a label or a text inside")
                return built.copy(part = part)
            }

            if (present(json, "children")) fail("${key}children: a component has none")
            if (padding != null) fail("${key}padding: a component is not a container")
            if (inControl) fail("$path: a control inside a control")
            if (inPanel) fail("$path: a panel holds no component")
            if (component in ThemeSchema.FOCUS_TAKERS) {
                focusable = true
                starts.add(name)
            }
            val built = Node(
                component = component, name = name, width = width, height = height, weight = weight,
                margin = margin, gravity = gravity, parent = parent, fixedId = fixedId,
            )
            val configured = when (component!!) {
                Component.CLOCK -> built.copy(
                    clockSize = clockSize(json, "${key}size"),
                    clockFace = clockFace(json, "${key}face"),
                )
                Component.TOP_BAR -> built.copy(order = given(json, "order", "${key}order")?.let {
                    order(it, "${key}order").also { keys -> if ("plume" !in keys) fail("${key}order must keep \"plume\"") }
                }, focus = given(json, "focus", "${key}focus")?.let { choice(it, "${key}focus", ThemeSchema.TOP_BAR_FOCUS) })
                Component.APPS -> apps(json, key, parent, built, depth)
                Component.CARDS -> cards(json, key, parent, built, depth).copy(covers = lives)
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

        private fun behindFit(json: JSONObject, path: String): BehindFit {
            keys(json, "$path.", ThemeSchema.BEHIND_KEYS)
            val scale = given(json, "scale", "$path.scale")?.let { raw ->
                if (raw !is JSONArray || raw.length() != 2) fail("$path.scale needs [smallest, largest]")
                List(2) { i -> number(raw.get(i), "$path.scale[$i]", 0.5, 2.0).toFloat() }.also { if (it[0] > it[1]) fail("$path.scale: the first must be the smaller one") }
            } ?: listOf(1f, 1f)
            val rise = given(json, "rise", "$path.rise")?.let { integer(it, "$path.rise").also { v -> if (v !in 0..MAX_RISE) fail("$path.rise must be 0-$MAX_RISE") } } ?: 0
            return BehindFit(scale[0], scale[1], rise)
        }

        /** Keeps the ids in [json], which a setting leaves out: a state that follows focus may name them all the same. */
        private fun leftOut(json: Any?) {
            when (json) {
                is JSONObject -> {
                    (json.opt("id") ?: json.opt("component"))?.let { focusIds.add(it.toString()) }
                    defs[json.opt("use") as? String]?.takeIf { leftDefs.add(it) }?.let { leftOut(it.body) }
                    leftOut(json.opt("children"))
                }
                is JSONArray -> for (i in 0 until json.length()) leftOut(json.opt(i))
            }
        }

        private fun hasText(node: Node): Boolean = node.type == NodeType.TEXT || node.children.any(::hasText)

        private fun isFile(src: Template): Boolean = (src.pieces.single() as? Piece.Fixed)?.text?.startsWith("icon:") == false

        /** The limits of an image, and that its blur, fade and mask have a picture whatever a condition shows. */
        private fun checkPicture(part: Part, key: String, full: Boolean) {
            val sources = (part.whens.map { it.set.src } + part.base.src).filterNotNull()
            if (full && sources.any { isFile(it) || "show.picture" in it.live } && ++fileImages > MAX_FILE_IMAGES) {
                fail("More than $MAX_FILE_IMAGES pictures fill the width and the height")
            }
            val name = if (part.blur != null) "blur" else if (part.fade != null) "fade" else if (part.mask != null) "mask" else return
            if (sources.any { src -> !isFile(src) && src.live.none { it in ThemeSchema.LIVE_PHOTOS } }) fail("$key$name is only for a picture, not an icon")
            if (inItem) {
                if (++itemBaked > MAX_ITEM_BAKED) fail("$key$name: an item has more than $MAX_ITEM_BAKED pictures with a blur, fade or mask")
            } else if (++baked > MAX_BAKED) {
                fail("$key$name: the theme has more than $MAX_BAKED pictures with a blur, fade or mask")
            }
        }

        private fun checkPanel(name: String, path: String, parent: NodeType?) {
            if (!ID.matches(name) || name == "none") fail("$path must match ${ID.pattern} and not be \"none\"")
            if (inItem || inControl || inPanel) fail("$path is not allowed inside an item, a control or a panel")
            if (parent != NodeType.STACK) fail("$path is only allowed on a child of a stack")
            if (!panels.add(name)) fail("$path repeats \"$name\"")
            if (panels.size > MAX_PANELS) fail("$path: the theme has more than $MAX_PANELS panels")
        }

        private fun checkGlass(part: Part, type: NodeType) {
            if (type != NodeType.SHAPE) return
            val fills = listOf(part.base.fill) + part.whens.map { it.set.fill }
            if (fills.none { it == Fill.Glass }) return
            if (inItem) {
                if (++itemGlass > MAX_ITEM_GLASS) fail("An item has more than $MAX_ITEM_GLASS glass shape")
            } else if (++glass > MAX_GLASS) {
                fail("Theme has more than $MAX_GLASS glass shapes")
            }
        }

        /** The alpha, scale, x, y and clip the theme gave; `visible` only when false (a live entry can show the node again). */
        private fun look(json: JSONObject, key: String, visible: Boolean) = Change(
            visible = if (visible) null else false,
            alpha = given(json, "alpha", "${key}alpha")?.let { number(it, "${key}alpha", 0.0, 1.0).toFloat() },
            scale = given(json, "scale", "${key}scale")?.let { number(it, "${key}scale", 0.5, 2.0).toFloat() },
            x = given(json, "x", "${key}x")?.let { offset(it, "${key}x") },
            y = given(json, "y", "${key}y")?.let { offset(it, "${key}y") },
            clip = given(json, "clip", "${key}clip")?.let { clip(it, "${key}clip") },
        )

        private fun offset(raw: Any?, path: String) = integer(raw, path).also { if (it !in -MAX_DP..MAX_DP) fail("$path must be -$MAX_DP..$MAX_DP") }

        /** The keys of a text, image, shape, progress or list; returns the part with them and the node with its list keys. */
        private fun readPart(json: JSONObject, key: String, type: NodeType, part: Part, node: Node, depth: Int): Pair<Part, Node> {
            fun <T> opt(name: String, read: (Any) -> T): T? = given(json, name, "$key$name")?.let(read)
            fun need(name: String): Any = required(json, name, "$key$name")
            fun int(name: String, range: IntRange, default: Int) =
                opt(name) { integer(it, "$key$name").also { v -> if (v !in range) fail("$key$name must be ${range.first}-${range.last}") } } ?: default
            fun pick(name: String, allowed: Set<String>, default: String) = opt(name) { choice(it, "$key$name", allowed) } ?: default
            val base = part.base
            val sizes = if (type == NodeType.TEXT) opt("size") { it as? JSONArray }?.let { twoSizes(it, "${key}size") } else null
            if (sizes != null && opt("fit") { it } == "scroll") fail("${key}fit cannot be \"scroll\" with two sizes")
            return when (type) {
                NodeType.TEXT -> part.copy(
                    base = base.copy(
                        text = template(plain(need("text"), "${key}text"), "${key}text"),
                        color = opt("color") { tone(it, "${key}color") } ?: Tone.Ink,
                    ),
                    size = sizes?.first ?: int("size", 8..240, Defaults.TEXT_SIZE),
                    small = sizes?.second,
                    face = pick("face", ThemeSchema.TEXT_FACES, Defaults.TEXT_FACE),
                    spacing = opt("spacing") { number(it, "${key}spacing", -0.1, 0.2).toFloat() } ?: Defaults.TEXT_SPACING,
                    lines = int("lines", 1..6, Defaults.TEXT_LINES),
                    align = pick("align", ThemeSchema.TEXT_ALIGNS, Defaults.TEXT_ALIGN),
                    fit = pick("fit", ThemeSchema.TEXT_FITS, Defaults.TEXT_FIT),
                ) to node
                NodeType.IMAGE -> part.copy(
                    base = base.copy(src = src(need("src"), "${key}src"), color = opt("color") { tone(it, "${key}color", none = true) }),
                    crop = pick("crop", ThemeSchema.IMAGE_CROPS, Defaults.IMAGE_CROP),
                    blur = opt("blur") { integer(it, "${key}blur").also { v -> if (v !in 1..25) fail("${key}blur must be 1-25") } },
                    fade = opt("fade") { edges(it, "${key}fade") },
                    mask = opt("mask") { string(it, "${key}mask").also { v -> if (!FILE.matches(v)) fail("${key}mask must be a .webp or .png file") } },
                ) to node
                NodeType.SHAPE -> part.copy(
                    base = base.copy(fill = opt("fill") { fill(it, "${key}fill") } ?: Fill.Glass),
                    shadow = int("shadow", 0..24, Defaults.SHAPE_SHADOW),
                ) to node
                NodeType.PROGRESS -> part.copy(
                    base = base.copy(value = number(need("value"), "${key}value"), color = opt("color") { tone(it, "${key}color") } ?: Tone.Ink),
                    shape = pick("shape", ThemeSchema.PROGRESS_SHAPES, Defaults.PROGRESS_SHAPE),
                    thickness = int("thickness", 1..32, Defaults.PROGRESS_THICKNESS),
                    track = opt("track") { tone(it, "${key}track") },
                ) to node
                else -> list(json, key, part, node, depth)
            }
        }

        /** `[large, small]`, the two sizes of a text. */
        private fun twoSizes(raw: JSONArray, path: String): Pair<Int, Int> {
            if (raw.length() != 2) fail("$path needs [large, small]")
            fun at(i: Int) = integer(raw.get(i), "$path[$i]").also { if (it !in 8..240) fail("$path[$i] must be 8-240") }
            return (at(0) to at(1)).also { (large, small) -> if (large <= small) fail("$path: the first size must be the larger one") }
        }

        private fun list(json: JSONObject, key: String, part: Part, node: Node, depth: Int): Pair<Part, Node> {
            val source = Source.entries.firstOrNull { it.storedName == string(required(json, "source", "${key}source"), "${key}source") }
                ?: fail("${key}source is unknown")
            val controls = given(json, "controls", "${key}controls")?.let { raw ->
                if (source != Source.CONTROLS) fail("${key}controls is only allowed when source is \"controls\"")
                val array = raw as? JSONArray ?: fail("${key}controls must be an array of actions")
                if (array.length() !in 1..12) fail("${key}controls needs 1-12 actions")
                (0 until array.length()).map { i ->
                    val name = string(array.get(i), "${key}controls[$i]")
                    ThemeSchema.CONTROL_ACTS.firstOrNull { it.storedName == name }
                        ?: fail("${key}controls[$i] is not an action a control list can run")
                }.also { acts ->
                    if (acts.toSet().size != acts.size) fail("${key}controls repeats an action")
                    if (Act.NEXT_SHOWS in acts) needCards("The action nextShowList")
                }
            }
            if (source == Source.CONTROLS && controls == null) fail("Missing ${key}controls")
            if (source == Source.SHOWS || source == Source.LISTS) needCards("${key}source \"${source.storedName}\"")
            val items = given(json, "items", "${key}items")?.let { Items.ofStoredName(string(it, "${key}items")) ?: fail("${key}items is unknown") }
                ?: Items.ofStoredName(Defaults.LIST_ITEMS)!!
            val columns = given(json, "columns", "${key}columns")?.let {
                if (items != Items.GRID) fail("${key}columns is only allowed when items is \"grid\"")
                integer(it, "${key}columns").also { n -> if (n !in 1..MAX_COLUMNS) fail("${key}columns must be 1-$MAX_COLUMNS") }
            }
            if (items == Items.GRID && columns == null) fail("${key}columns is required when items is \"grid\"")
            if (items == Items.LAYERS && present(json, "gap")) fail("${key}gap is not allowed when items is \"layers\"")
            val gap = given(json, "gap", "${key}gap")?.let { integer(it, "${key}gap").also { n -> if (n !in 0..MAX_GAP) fail("${key}gap must be 0-$MAX_GAP") } }
                ?: Defaults.LIST_GAP
            if (inControl) fail("${key.trimEnd('.')}: a list inside a control")
            if (source != Source.SHOWS) { // that one only follows the cards
                focusable = true
                if (node.fixedId && !inPanel) starts.add(node.name)
            }
            val item = item(required(json, "item", "${key}item"), key, depth, show = source == Source.SHOWS, layers = items == Items.LAYERS)
            val layers = layers(json, key, items, item)
            // In layers the motion is the items', not the list's own.
            return part.copy(source = source, controls = controls ?: emptyList(), motion = part.motion.takeIf { layers == null }) to
                node.copy(items = items, columns = columns, gap = gap, item = item, layers = layers)
        }

        /** The author's look of one list entry. It is the control, so it holds no action and no list. */
        private fun item(raw: Any, key: String, depth: Int, show: Boolean = false, layers: Boolean = false): Node {
            val json = raw as? JSONObject ?: fail("${key}item must be an object")
            inItem = true
            inShow = show
            inLayers = layers
            itemNodes = 0
            itemGlass = 0
            itemBaked = 0
            val was = inControl
            inControl = false
            val result = node(json, "${key}item.", NodeType.STACK, false, depth + 1) ?: fail("${key}item cannot be hidden")
            inItem = false
            inShow = false
            inLayers = false
            inControl = was
            return result
        }

        /**
         * Decides the `when` entries that test settings now. An entry with only settings, all true, merges its `set`
         * into the node; one with a false setting is dropped; the tests left in the others change the built View.
         * With [allowed], the keys of a style group, only settings can be tested and only those keys set.
         */
        private fun settle(
            json: JSONObject, key: String, type: NodeType?, component: Component?,
            allowed: Set<String>? = null,
        ): Triple<JSONObject, List<When>, Set<String>> {
            val array = whenArray(json, key) ?: return Triple(json, emptyList(), emptySet())
            val own = if (component == Component.CARDS) ThemeSchema.CARDS_LIVE else ThemeSchema.liveKeys(type)
            if (array.length() > MAX_WHEN) fail("${key}when has more than $MAX_WHEN entries")
            val control = json.has("action") || inControl || inItem
            val isSetting = { name: String -> states.any { it.name == name && (it.title != null || it.from != null) } }
            val used = LinkedHashSet<String>()
            var out = json
            val lives = ArrayList<When>()
            var liveSetsVisible = false
            for (i in 0 until array.length()) {
                val entry = whenEntry(array, i, key)
                val tests = entry.tests
                val set = entry.set
                val at = entry.at
                if (allowed != null) checkSetKeys(set, at, allowed)
                val wanted = LinkedHashMap<String, String>()
                for (name in tests.keys()) {
                    val value = test(name, tests.opt(name), "$at.if.$name", type, control)
                    if (allowed != null && !isSetting(name)) fail("$at.if.$name: only settings and states from Plume's settings can be tested here")
                    wanted[name] = value
                }
                // A setting only applies while the other settings in the same condition hold.
                val settingTests = wanted.keys.filter(isSetting)
                for (name in settingTests) {
                    if (settingTests.all { it == name || values[it] == wanted[it] } && states.any { it.name == name && it.title != null }) used += name
                }
                if (!wanted.all { (name, value) -> !isSetting(name) || values[name] == value }) continue
                val rest = wanted.filterKeys { !isSetting(it) }
                for ((name, value) in rest) { // only now: a setting that drops the entry may leave out what it is about too
                    aboutShows(name, "$at.if.$name")
                    if (name == "panel" && value != "none") panelRefs.add(value to "$at.if.panel: no panel \"$value\"")
                }
                if (rest.isEmpty()) {
                    if (out === json) out = JSONObject().also { copy -> for (k in json.keys()) copy.put(k, json.get(k)) }
                    if (allowed == null) checkSetKeys(set, at)
                    for (k in set.keys()) out.put(k, set.get(k))
                    if (type != null && type != NodeType.SPACER || component == Component.CARDS && lives.isNotEmpty()) {
                        val live = JSONObject()
                        for (k in set.keys()) {
                            if (k in own || type != null && (k in ThemeSchema.LIVE_LOOK && (k != "visible" || liveSetsVisible))) live.put(k, set.get(k))
                        }
                        if (live.length() > 0) lives.add(When(emptyMap(), change(live, "$at.set", type, own)))
                    }
                } else {
                    val live = change(set, "$at.set", type, own)
                    if (live.visible != null) liveSetsVisible = true
                    lives.add(When(rest, live))
                }
            }
            return Triple(out, lives, used)
        }

        private fun test(name: String, raw: Any?, path: String, type: NodeType?, control: Boolean): String {
            val wanted = when (raw) {
                is Boolean -> raw.toString()
                is String -> raw
                is Number -> if (name == EngineState.PLACE.jsonName) integer(raw, path).toString() else fail("$path must be a string or a boolean")
                else -> fail("$path must be a string or a boolean")
            }
            val state = states.firstOrNull { it.name == name }
            fun flag() {
                if (wanted != "true" && wanted != "false") fail("$path must be true or false")
            }
            when {
                state != null -> if (wanted !in state.values) fail("$path must be one of ${state.values}")
                else -> when (EngineState.ofName(name)) {
                    EngineState.FOCUSED -> { flag(); if (!control) fail("$path: only a control or an item can have focus") }
                    EngineState.SELECTED -> { flag(); if (!inItem) fail("$path: only inside an item") }
                    EngineState.EMPTY -> { flag(); if (type != NodeType.LIST) fail("$path: only on a list") }
                    EngineState.DARK -> flag()
                    EngineState.GLASS -> if (wanted !in ThemeSchema.GLASS_VALUES) fail("$path must be off, frosted or clear")
                    EngineState.PLACE -> {
                        if (!inLayers) fail("$path: only inside an item of layers")
                        if (ThemeSchema.PLACES.none { it.toString() == wanted }) fail("$path must be a whole number ${ThemeSchema.PLACES.first}..${ThemeSchema.PLACES.last}")
                    }
                    EngineState.PANEL -> Unit // its name is looked up at the end
                    null -> if (name in ThemeSchema.LIVE_TEXT) inPlace(name, path) else fail("$path is not a state or a live value")
                }
            }
            return wanted
        }

        /** What a live entry sets; only what the node's type has. */
        private fun change(set: JSONObject, path: String, type: NodeType?, own: Set<String>): Change {
            for (k in set.keys()) if (k !in own && k !in ThemeSchema.LIVE_LOOK) fail("$path.$k cannot change while the theme runs")
            fun at(k: String) = given(set, k, "$path.$k")
            return Change(
                text = at("text")?.let { template(plain(it, "$path.text"), "$path.text") },
                src = at("src")?.let { src(it, "$path.src") },
                value = at("value")?.let { number(it, "$path.value") },
                color = at("color")?.let { tone(it, "$path.color", none = type == NodeType.IMAGE) },
                fill = at("fill")?.let { fill(it, "$path.fill") },
                visible = at("visible")?.let { bool(it, "$path.visible") },
                alpha = at("alpha")?.let { number(it, "$path.alpha", 0.0, 1.0).toFloat() },
                scale = at("scale")?.let { number(it, "$path.scale", 0.5, 2.0).toFloat() },
                x = at("x")?.let { offset(it, "$path.x") },
                y = at("y")?.let { offset(it, "$path.y") },
                clip = at("clip")?.let { clip(it, "$path.clip") },
                cover = at("cover")?.let { choice(it, "$path.cover", ThemeSchema.CARDS_COVERS) },
            )
        }

        // ---- texts, colours, actions ----

        /** Refuses an `item.` value where the item, if any, has none. */
        private fun inPlace(name: String, path: String) {
            if (name.startsWith("item.") && !inItem) fail("$path: {$name} is only for inside an item")
            if (name in ThemeSchema.SHOW_ITEM && !inShow) fail("$path: {$name} is only for inside an item of cards or shows")
            if (name == "item.banner" && inShow) fail("$path: {$name} is only for an app")
        }

        private fun aboutShows(name: String, path: String) {
            if (name.startsWith("show.") || name.startsWith("shows.") || name.startsWith("lists.")) needCards("$path: {$name}")
        }

        private fun needCards(what: String) {
            if (needsCards == null) needsCards = what
        }

        /** The live value [name], shown at [path]. */
        private fun live(name: String, path: String): Piece.Live {
            inPlace(name, path)
            aboutShows(name, path)
            return Piece.Live(name)
        }

        /** Text with `{live}` values: a picture name goes only in src, a number only in value. */
        private fun template(text: String, path: String): Template {
            val pieces = ArrayList<Piece>()
            var last = 0
            for (m in LIVE_REF.findAll(text)) {
                val name = m.groupValues[1]
                when {
                    name in ThemeSchema.LIVE_PICTURES -> fail("$path: {$name} is a picture, it goes only in src")
                    name in ThemeSchema.LIVE_NUMBERS && name !in ThemeSchema.LIVE_TEXT -> fail("$path: {$name} is a number, it goes only in value")
                    name !in ThemeSchema.LIVE_TEXT -> fail("$path: {$name} is not a live value")
                }
                if (m.range.first > last) pieces.add(Piece.Fixed(text.substring(last, m.range.first)))
                pieces.add(live(name, path))
                last = m.range.last + 1
            }
            if (last < text.length) pieces.add(Piece.Fixed(text.substring(last)))
            return Template(pieces)
        }

        /** `icon:<name>`, a picture file of the theme's folder, or one live picture. */
        private fun src(raw: Any?, path: String): Template {
            val text = string(raw, path)
            val piece = when {
                text.startsWith("icon:") -> {
                    if (text.removePrefix("icon:") !in vocab.icons) fail("$path has an unknown icon")
                    Piece.Fixed(text)
                }
                FILE.matches(text) -> Piece.Fixed(text)
                else -> {
                    val name = LIVE_REF.matchEntire(text)?.groupValues?.get(1)
                    if (name == null || name !in ThemeSchema.LIVE_PICTURES) fail("$path must be icon:<name>, a .webp or .png file or one live picture")
                    live(name, path)
                }
            }
            return Template(listOf(piece))
        }

        /** A number 0-1 or one live number. */
        private fun number(raw: Any?, path: String): Template {
            if (raw is String) {
                val name = LIVE_REF.matchEntire(raw)?.groupValues?.get(1)
                if (name == null || name !in ThemeSchema.LIVE_NUMBERS) fail("$path must be a number 0-1 or one live number")
                return Template(listOf(live(name, path)))
            }
            return Template(listOf(Piece.Fixed(number(raw, path, 0.0, 1.0).toString())))
        }

        private fun number(raw: Any?, path: String, low: Double, high: Double): Double =
            (raw as? Number)?.toDouble()?.takeIf { it.isFinite() && it in low..high } ?: fail("$path must be a number from $low to $high")

        private fun tone(raw: Any?, path: String, none: Boolean = false): Tone = when (val text = string(raw, path)) {
            "ink" -> Tone.Ink
            "onInk" -> Tone.OnInk
            "onGlass" -> Tone.OnGlass
            "accent" -> Tone.Accent
            "none" -> if (none) Tone.None else fail("$path cannot be \"none\"")
            else -> Tone.Fixed(hex(text, path))
        }

        private fun hex(text: String, path: String): Int {
            if (!HEX.matches(text)) fail("$path must be ink, onInk, onGlass, accent, #RRGGBB or #AARRGGBB")
            val value = text.substring(1).toLong(16).toInt()
            return if (text.length == 7) value or 0xFF000000.toInt() else value
        }

        private fun fill(raw: Any?, path: String): Fill {
            if (raw is JSONArray) {
                if (raw.length() !in 2..3) fail("$path needs 2-3 colours")
                return Fill.Gradient((0 until raw.length()).map { hex(string(raw.get(it), "$path[$it]"), "$path[$it]") })
            }
            return if (raw == "glass") Fill.Glass else Fill.Plain(tone(raw, path))
        }

        private fun action(raw: Any?, path: String): Action {
            val text = string(raw, path)
            ThemeSchema.PLAIN_ACTS.firstOrNull { it.storedName == text }?.let {
                if (it == Act.NEXT_SHOWS) needCards("The action nextShowList")
                return Action(it)
            }
            for (act in ThemeSchema.MEDIA_ACTS) if (text == act.storedName) return Action(act)
            for (act in ThemeSchema.TIMER_ACTS) {
                when (act) {
                    Act.START_TIMER, Act.ADD_TIMER -> {
                        val prefix = act.storedName
                        if (text.startsWith("$prefix:")) {
                            val range = if (act == Act.START_TIMER) 1..600 else 1..60
                            val minutes = text.removePrefix("$prefix:").toIntOrNull()?.takeIf { it in range }
                                ?: fail("$path: $prefix needs minutes ${range.first}-${range.last}")
                            return Action(act, value = minutes.toString())
                        }
                    }
                    else -> if (text == act.storedName) return Action(act)
                }
            }
            if (text.startsWith("open:")) {
                val panel = text.removePrefix("open:")
                panelRefs.add(panel to "$path: no panel \"$panel\"")
                return Action(Act.OPEN, panel)
            }
            val set = text.startsWith("set:")
            if (set || text.startsWith("next:")) {
                val parts = text.substringAfter(':').split('=')
                val state = states.firstOrNull { it.name == parts[0] } ?: fail("$path: no state \"${parts[0]}\"")
                if (state.focus) fail("$path: the state \"${state.name}\" follows focus, no action changes it")
                if (state.from != null) fail("$path: the state \"${state.name}\" reads a Plume setting, no action changes it")
                if (!set && parts.size == 1) return Action(Act.NEXT, state.name)
                if (set && parts.size == 2 && parts[1] in state.values) return Action(Act.SET, state.name, parts[1])
                fail("$path: ${if (set) "set needs state=value, a value of the state" else "next takes only the state"}")
            }
            fail("$path is not an action")
        }

        private fun apps(json: JSONObject, key: String, parent: NodeType?, node: Node, depth: Int): Node {
            val items = given(json, "items", "${key}items")?.let {
                val value = string(it, "${key}items")
                Items.ofStoredName(value)?.takeIf { it != Items.LAYERS } ?: fail("${key}items must be row, column or grid")
            } ?: Items.ROW
            val paged = given(json, "paged", "${key}paged")?.let {
                if (items != Items.ROW) fail("${key}paged is only allowed when items is \"row\"")
                bool(it, "${key}paged")
            } ?: false
            val columns = given(json, "columns", "${key}columns")?.let {
                if (items != Items.GRID) fail("${key}columns is only allowed when items is \"grid\"")
                columnCount(it, "${key}columns")
            }
            if (items == Items.GRID && columns == null) fail("${key}columns is required when items is \"grid\"")
            val iconSize = given(json, "iconSize", "${key}iconSize")?.let {
                if (items != Items.COLUMN) fail("${key}iconSize is only allowed when items is \"column\"")
                integer(it, "${key}iconSize").also { size -> if (size !in ICON_SIZES) fail("${key}iconSize must be ${ICON_SIZES.first}-${ICON_SIZES.last}") }
            }
            // The author's look of one app: the app itself stays the control.
            val item = given(json, "item", "${key}item")?.let {
                if (iconSize != null) fail("${key}item is not allowed with iconSize")
                item(it, key, depth)
            }
            if (items != Items.ROW) {
                val rowSizeOk = items == Items.COLUMN && iconSize != null
                for (property in listOf("rowSize", "align")) {
                    if (present(json, property) && !(property == "rowSize" && rowSizeOk))
                        fail("$key$property is only allowed when items is \"row\"" + if (property == "rowSize") " or an icon-size column" else "")
                }
            }
            val maxRows = given(json, "maxRows", "${key}maxRows")?.let {
                if (!paged) fail("${key}maxRows is only allowed when paged is true")
                choice(it, "${key}maxRows", ThemeSchema.APP_ROWS)
            }
            val groups = given(json, "groups", "${key}groups")?.let { raw ->
                val array = raw as? JSONArray ?: fail("${key}groups must be an array")
                if (array.length() !in 2..6) fail("${key}groups needs 2-6 groups")
                val out = ArrayList<AppGroup>(array.length())
                val ids = HashSet<String>()
                for (i in 0 until array.length()) {
                    val at = "${key}groups[$i]"
                    val group = checkedObject(array.opt(i), at, ThemeSchema.APP_GROUP_KEYS)
                    val id = string(required(group, "id", "$at.id"), "$at.id")
                    if (!ID.matches(id)) fail("$at.id must match ${ID.pattern}")
                    if (!ids.add(id)) fail("$at.id repeats \"$id\"")
                    out.add(AppGroup(id, plain(required(group, "title", "$at.title"), "$at.title")))
                }
                out
            }
            val all = given(json, "all", "${key}all")?.let { bool(it, "${key}all") } ?: false
            if (groups != null) {
                if (items != Items.ROW) fail("${key}groups is only allowed when items is \"row\"")
                if (paged) fail("${key}groups is not allowed with paged")
                if (all) fail("${key}groups is not allowed with all")
            }
            val result = node.copy(
                items = items,
                columns = columns,
                iconSize = iconSize,
                rowSize = given(json, "rowSize", "${key}rowSize")?.let { choice(it, "${key}rowSize", vocab.rowSizes) },
                maxRows = maxRows,
                align = given(json, "align", "${key}align")?.let { choice(it, "${key}align", vocab.rowAligns) },
                names = given(json, "names", "${key}names")?.let { choice(it, "${key}names", vocab.names) },
                item = item,
                paged = paged,
                all = all,
                groups = groups.orEmpty(),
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

        private fun cards(json: JSONObject, key: String, parent: NodeType?, node: Node, depth: Int): Node {
            val drop = given(json, "drop", "${key}drop")?.let { bool(it, "${key}drop") }
            if (drop != null && parent != NodeType.ROW && parent != NodeType.COLUMN) fail("${key}drop needs a row or column parent")
            // As in apps(): a weight under a row bounds the rendered width.
            if (node.width == Size.WRAP && !(parent == NodeType.ROW && node.weight != null)) {
                fail("${key}width must be \"fill\" or a dp value: a wrapped row never scrolls")
            }
            val items = given(json, "items", "${key}items")?.let { raw ->
                Items.ofStoredName(string(raw, "${key}items"))?.takeIf { it == Items.ROW || it == Items.LAYERS } ?: fail("${key}items must be row or layers")
            }
            if (items != Items.LAYERS && present(json, "motion")) fail("${key}motion is only allowed when items is \"layers\"")
            // The author's look of one show: the show itself stays the control.
            val item = given(json, "item", "${key}item")?.let { item(it, key, depth, show = true, layers = items == Items.LAYERS) }
            val view = given(json, "view", "${key}view")?.let { choice(it, "${key}view", ThemeSchema.CARDS_VIEWS) }
            if (item != null && view == "carousel") fail("${key}view cannot be \"carousel\" with an item")
            val axis = given(json, "axis", "${key}axis")?.let { choice(it, "${key}axis", ThemeSchema.CARDS_AXES) }
            val show = given(json, "show", "${key}show")?.let {
                val value = string(it, "${key}show")
                ShowMode.ofStoredName(value) ?: fail("${key}show is unknown")
            }
            val layers = layers(json, key, items, item)
            if (axis == "vertical" && show == ShowMode.DOWN) fail("${key}axis cannot be \"vertical\" with show \"down\"")
            return node.copy(
                items = items,
                item = item,
                layers = layers,
                cover = given(json, "cover", "${key}cover")?.let { choice(it, "${key}cover", ThemeSchema.CARDS_COVERS) },
                coverCrop = given(json, "coverCrop", "${key}coverCrop")?.let { choice(it, "${key}coverCrop", ThemeSchema.IMAGE_CROPS) },
                show = show,
                rows = given(json, "rows", "${key}rows")?.let { choice(it, "${key}rows", vocab.cardsRows) },
                drop = drop,
                title = given(json, "title", "${key}title")?.let { bool(it, "${key}title") },
                view = view,
                axis = axis,
            )
        }

        /** A container's children: 1-16 objects, judged against the container. */
        private fun children(json: JSONObject, key: String, parent: NodeType, depth: Int): List<Node> {
            val array = required(json, "children", "${key}children") as? JSONArray ?: fail("${key}children must be an array")
            if (array.length() !in 1..MAX_CHILDREN) fail("${key}children needs 1-$MAX_CHILDREN nodes")
            val result = ArrayList<Node>(array.length())
            for (i in 0 until array.length()) {
                val child = array.opt(i)
                if (child !is JSONObject) fail("${key}children[$i] must be an object")
                node(child, "${key}children[$i].", parent, root = false, depth = depth + 1)?.let { result.add(it) }
            }
            return result
        }

        private fun walk(node: Node, visit: (Node) -> Unit) {
            visit(node)
            for (child in node.children) walk(child, visit)
        }

        private fun keys(json: JSONObject, key: String, allowed: Set<String> = ThemeSchema.ALL_KEYS) {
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

        /** A fixed column count 1-[MAX_APP_COLUMNS], or the string "auto" ([AUTO_COLUMNS]). */
        private fun columnCount(raw: Any?, path: String): Int {
            val message = "$path must be 1-$MAX_APP_COLUMNS or \"auto\""
            if (raw == "auto") return AUTO_COLUMNS
            if (raw is String) fail(message)
            return integer(raw, path).also { if (it !in 1..MAX_APP_COLUMNS) fail(message) }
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
