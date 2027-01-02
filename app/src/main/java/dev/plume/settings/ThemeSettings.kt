package dev.plume.settings

import android.content.SharedPreferences
import android.util.Log
import dev.plume.MainActivity
import dev.plume.MainActivity.Companion.ROW_SIZES
import dev.plume.MainActivity.RowStyle
import dev.plume.R
import dev.plume.home.ICONS
import dev.plume.home.iconStyleOf
import dev.plume.home.prefersDark
import dev.plume.home.showsName
import dev.plume.theme.Component
import dev.plume.theme.Node
import dev.plume.theme.Pack
import dev.plume.theme.Prop
import dev.plume.theme.State
import dev.plume.theme.Template
import dev.plume.theme.ThemeFallback
import dev.plume.theme.ThemeFile
import dev.plume.theme.readThemeFallback
import dev.plume.theme.themeSettingKey
import dev.plume.wallpaper.ShowsWall

// The settings a theme file declares (states with a `setting`): reading them, the page that sets them, and
// which of Plume's own rows the theme makes useless.

/** What the user chose for pack [id], from all preferences: state name to value. The parser ignores a wrong one. */
internal fun themeSettings(all: Map<String, *>, id: String): Map<String, String> {
    val head = themeSettingKey(id, "")
    return all.mapNotNull { (k, v) -> if (k.startsWith(head) && v is String) k.removePrefix(head) to v else null }.toMap()
}

/** The keys of pack [id]'s stored settings in [all], which a rejected fallback clears. */
internal fun themeSettingKeys(all: Map<String, *>, id: String): List<String> =
    all.keys.filter { it.startsWith(themeSettingKey(id, "")) }

/** The language tag themes are translated for. */
internal fun MainActivity.themeLocale(): String = resources.configuration.locales[0].toLanguageTag()

/** The chosen values after [name] becomes [value]; the start value is not stored. */
internal fun settingsAfter(states: List<State>, chosen: Map<String, String>, name: String, value: String): Map<String, String> {
    val state = states.first { it.name == name }
    return chosen - name + (if (value == state.values.first()) emptyMap() else mapOf(name to value))
}

/**
 * [stored] without the values that the theme knows and does not show ([values] is what it shows): together they left its file
 * unreadable, and the next change starts from what the user sees. A value of another release stays.
 */
internal fun shownSettings(states: List<State>, values: Map<String, String>, stored: Map<String, String>): Map<String, String> =
    stored.filter { (name, value) -> states.none { it.name == name && (it.from != null || (value in it.values && values[name] != value)) } }

/** The value [dir] steps from [current], round. */
internal fun State.stepped(current: String, dir: Int): String =
    values[((values.indexOf(current) + dir) % values.size + values.size) % values.size]

/** The settings of a pack in file order. A state that reads a Plume setting is not one of them. */
internal fun List<State>.settings() = filter { it.title != null && it.from == null }

/** True while a setting that names another with `only` does not have that value: its row is off. */
internal fun State.isOff(values: Map<String, String>): Boolean = only?.let { values[it.state] != it.value } == true

/** Reset has something to do when a setting is not at its start value. */
internal fun canReset(states: List<State>, values: Map<String, String>) =
    states.settings().any { values[it.name]?.let { v -> v != it.values.first() } == true }

/** 2-4 short values show side by side like other rows' choices; else the row just names the value. */
internal fun State.choices(): List<Pair<String, Int?>>? =
    labels.takeIf { it.size in 2..4 && it.all { l -> l.length <= 12 } }?.map { it to null }

/** What the home layout uses, so Plume's rows that do nothing in it are left out. */
internal class Uses(val clock: Boolean, val clockValues: Boolean, val weather: Boolean, val apps: Boolean, val appsName: Boolean)

internal fun Node.uses(): Uses {
    val names = mutableSetOf<String>()
    var clock = false
    var apps = false
    var appsName = false
    fun walk(n: Node) {
        if (n.component == Component.CLOCK) clock = true
        if (n.component == Component.APPS) {
            apps = true
            if (n.item?.showsName() == true) appsName = true
        }
        n.part?.let { p ->
            fun add(t: Template?) = t?.let { names += it.live }
            for (c in listOf(p.base) + p.whens.map { it.set }) { add(c.text); add(c.src); add(c.value) }
            add(p.label)
            p.whens.forEach { names += it.tests.keys }
        }
        n.item?.let(::walk)
        n.children.forEach(::walk)
    }
    walk(this)
    return Uses(clock, names.any { it.startsWith("clock.") }, names.any { it.startsWith("weather.") }, apps, appsName)
}

/** Date and time formats matter when the clock is there or a part shows them. */
internal fun Uses.formats() = clock || clockValues

/** Weather has its own switch and place: with the clock, or when a part shows it. */
internal fun Uses.weatherRows() = clock || weather

/** The section is worth showing when any of its rows is. */
internal fun Uses.clockSection() = formats() || weatherRows()

/** Classic's own settings that stand among Plume's rows (renderSettings places them): the icon and the kind of pictures (see OptionArt). */
private val CLASSIC_ROWS = mapOf(
    "layout" to (R.drawable.ms_widgets to "layout"), "shape" to (R.drawable.ms_widgets to "shape"), "spacing" to (R.drawable.ms_swap_horiz to "spacing"),
    "focus" to (R.drawable.ms_open_in_full to null), "rows" to (R.drawable.ms_view_carousel to "rows"),
    "clockLook" to (R.drawable.ms_schedule to null), "clockPos" to (R.drawable.ms_format_align_left to "position"),
)

/** True when the theme's settings stand among Plume's own rows and it has no page of its own. */
internal fun MainActivity.settingsPlaced() = homePack.id == "classic"

/** A setting of the theme as a row of a section: [key] finds it again after Home is read anew. */
internal class PlacedRow(val key: Int, val state: State, val value: String, val icon: Int, val art: String?)

/** Classic's settings that do something in the layout on screen. */
internal fun MainActivity.placedRows(): List<PlacedRow> = if (!settingsPlaced()) emptyList() else
    homePack.states.settings().mapIndexedNotNull { i, s ->
        val (icon, art) = CLASSIC_ROWS[s.name] ?: return@mapIndexedNotNull null
        if (s.name !in homePack.usedSettings) null else PlacedRow(-1 - i, s, homePack.values[s.name] ?: s.values.first(), icon, art)
    }

internal fun MainActivity.stepPlaced(row: PlacedRow, dir: Int) =
    changeSetting(settingsAfter(homePack.states, chosenSettings(), row.state.name, row.state.stepped(row.value, dir)), row.key)

internal fun MainActivity.resetTheme(reopenAt: Int) = changeSetting(emptyMap(), reopenAt)

/** The sizes the layout on screen has room for. */
internal fun MainActivity.rowSizes(): List<String> = ROW_SIZES.keys.toList().let {
    if (settingsPlaced() && homePack.values["layout"] in setOf("centred", "appsOnly")) it - "largest" else it
}

/** The page of the theme's own settings. [at] is -1 for the first row, -2 for the second..., the last is Reset. */
internal fun MainActivity.showThemeSettings(at: Int) {
    if (settingsPlaced()) return renderSettings(R.string.theme_pack)
    val states = homePack.states.settings().filter { it.name in homePack.usedSettings }
    lastSettings = if (homePack.floatSettings) R.string.section_style else R.string.section_theme
    // Left and Right step a setting either way, OK forward; the page reopens on the row that changed.
    val step = { i: Int, d: Int ->
        val s = states[i]
        val value = homePack.values[s.name] ?: s.values.first()
        changeSetting(settingsAfter(homePack.states, chosenSettings(), s.name, s.stepped(value, d)), -1 - i)
    }
    val off = states.map { it.isOff(homePack.values) }
    val rows = states.mapIndexed { i, s ->
        val value = homePack.values[s.name] ?: s.values.first()
        Triple(s.title!!, if (off[i]) s.only!!.label else s.labels.getOrNull(s.values.indexOf(value)) ?: value) { step(i, 1) }
    } + Triple(getString(R.string.theme_reset), "") { changeSetting(emptyMap(), -1) }
    val steps = states.indices.map { i -> { d: Int -> step(i, d) } }
    val styles = states.mapIndexed { i, s ->
        RowStyle(s.icon?.let(ICONS::get), choices = s.choices().takeIf { !off[i] && !homePack.floatSettings }, enabled = !off[i], help = s.help)
    } + RowStyle(R.drawable.ms_restart_alt.takeIf { homePack.floatSettings }, enabled = canReset(homePack.states, homePack.values))
    showPage(getString(R.string.theme_settings), rows, -at - 1, steps = steps, styles = styles, crumb = getString(if (homePack.floatSettings) R.string.section_style else R.string.section_theme)) {
        renderSettings(R.string.theme_settings)
    }
}

/** This pack with the states that follow focus where they are now ([now], by name): a new setting does not move the user. */
internal fun Pack.keepFocusStates(now: (String) -> String?): Pack =
    copy(values = values + states.filter { it.focus }.mapNotNull { s -> now(s.name)?.let { s.name to it } })

internal fun MainActivity.chosenSettings() = shownSettings(homePack.states, homePack.values, themeSettings(prefs.all, homePack.id))

/** Stores [next] as the settings of the theme on screen; the start value is not stored. */
internal fun MainActivity.storeSettings(next: Map<String, String>): Boolean = prefs.edit().apply {
    for (s in homePack.states.settings()) {
        val key = themeSettingKey(homePack.id, s.name)
        next[s.name]?.let { putString(key, it) } ?: remove(key)
    }
}.commit()

/** The window width in dp from which the `screen` source reads `large`. */
private const val LARGE_SCREEN_DP = 1280

/**
 * The table of Plume's own settings a theme state may read with `from`: preference, allowed values (first is the
 * default), settings row, component property and how a stored preference maps to a value.
 */
internal enum class SharedSource(val source: String, val pref: String = "", val values: List<String>, val row: Int = 0, val prop: Prop? = null) {
    ICON_STYLE("iconStyle", "icon_style", listOf("mono", "colour", "banner", "bannermono"), R.string.icon_style),
    ROW_SIZE("rowSize", Prop.ROW_SIZE.prefKey, listOf("standard", "large", "largest"), R.string.row_size, Prop.ROW_SIZE),
    CLOCK_SIZE("clockSize", Prop.CLOCK_SIZE.prefKey, listOf("medium", "small", "large"), R.string.clock_size, Prop.CLOCK_SIZE),
    CLOCK_FACE("clockFace", Prop.CLOCK_FACE.prefKey, listOf("light", "bold", "serif"), R.string.clock_style, Prop.CLOCK_FACE),
    WALLPAPER("wallpaper", "wp_light", listOf("other", "shows"), R.string.wallpaper),
    /** The window's width, not a setting, so it has no preference and no row. */
    SCREEN("screen", values = listOf("normal", "large"));

    val default: String get() = values.first()
    fun read(prefs: SharedPreferences, widthDp: Int = 0): String {
        val value = when (this) {
            ICON_STYLE -> iconStyleOf(prefs.getString(pref, null), prefs.getBoolean("colour_icons", false))
            CLOCK_SIZE -> when (prefs.getString(pref, null)) { "38" -> "small"; "60" -> "large"; else -> "medium" }
            WALLPAPER -> if (prefs.getString(if (prefersDark(prefs)) "wp_dark" else pref, null) == ShowsWall.CHOICE) values[1] else default
            SCREEN -> if (widthDp >= LARGE_SCREEN_DP) values[1] else default
            else -> prefs.getString(pref, null)
        }
        return value?.takeIf { it in values } ?: default
    }
}

internal fun sharedSource(name: String): SharedSource? = SharedSource.entries.firstOrNull { it.source == name }
internal fun sharedSourceOf(prop: Prop): SharedSource? = SharedSource.entries.firstOrNull { it.prop == prop }
internal fun sharedSourceOf(row: Int): SharedSource? = SharedSource.entries.firstOrNull { it.row == row }

/** Whether the theme on screen reads [source] with `from`. */
internal fun MainActivity.readsShared(source: String?): Boolean =
    source != null && homePack.states.any { it.from == source }

/** Whether a part on screen follows the Plume setting of [row]. */
internal fun MainActivity.readsSharedRow(row: Int): Boolean =
    sharedSourceOf(row)?.source.let { source -> source != null && homePack.states.any { it.from == source && it.name in homePack.usedSettings } }

/** Plume's own settings that a theme state may read with `from`; reads no views, so it also works before Home is built. */
internal fun MainActivity.sharedSettings(): Map<String, String> =
    SharedSource.entries.associate { it.source to it.read(prefs, resources.configuration.screenWidthDp) }

/** The values [pack] reads from Plume's settings, only for its `from` states. */
internal fun Pack.sharedValues(shared: Map<String, String>): Map<String, String> =
    states.filter { it.from != null }.associate { s ->
        s.from!! to (shared[s.from]?.takeIf { it in s.values } ?: s.values.first())
    }

/** Runs [read] once when a Plume value [pack] reads differs from [used], the values it was last read with. */
internal fun <T> refreshSharedIfChanged(pack: Pack, used: Map<String, String>, now: Map<String, String>, read: () -> T): T? =
    if (pack.sharedValues(used) == pack.sharedValues(now)) null else read()

/** Parses pack [id] with [settings] as the person's choices; failure means they would leave its file unreadable. */
internal fun MainActivity.readSettings(id: String, settings: Map<String, String>, shared: Map<String, String> = sharedSettings()) = runCatching {
    ThemeFile.parse(
        themeAssets.json(id) ?: error("themes/$id/theme.json is missing"),
        id, themeVocab(), settings, themeLocale(), shared,
    )
}

/** Reads theme [id] by the fallback order, logging once when a fallback was used and clearing only unrelated stored settings of a bundled theme. */
internal fun MainActivity.readTheme(id: String, stored: Map<String, String>, shared: Map<String, String> = sharedSettings()): ThemeFallback {
    val read = readThemeFallback(id, themeVocab(), themeAssets::json, stored, themeLocale(), shared)
    if (read.pack != null && read.reason != null) Log.w("PlumeTheme", "Theme \"$id\" read with fallback: ${read.reason}")
    if (read.settingsFault && themeAssets.bundled(id)) {
        prefs.edit().apply { for (key in themeSettingKeys(prefs.all, id)) remove(key) }.apply()
    }
    return read
}

/**
 * Re-reads Home once when a Plume value the theme on screen reads changed, using the same fallback order as a start;
 * [row] reopens settings there. True when Home was shown again.
 */
internal fun MainActivity.refreshShared(row: Int? = null): Boolean {
    val pack = homePack
    val shared = sharedSettings()
    return refreshSharedIfChanged(pack, sharedUsed, shared) {
        val load = loadHome(pack.id, shared)
        val next = load.theme ?: return@refreshSharedIfChanged false
        if (load.reason != null) Log.w("PlumeTheme", load.reason)
        showPack(next, reopenAt = row)
        true
    } ?: false
}

/**
 * Stores [next] as this pack's settings and shows Home with them, on the same page. A change that makes the file fail to
 * read is not stored: the user would be left with a theme that falls back to Classic.
 */
private fun MainActivity.changeSetting(next: Map<String, String>, reopenAt: Int) {
    val id = homePack.id
    val read = readSettings(id, next)
    if (read.isFailure) {
        Log.w("PlumeTheme", "Setting not stored for \"$id\": ${read.exceptionOrNull()?.message}")
        return toast(getString(R.string.theme_setting_failed))
    }
    if (storeSettings(next)) showPack(read.getOrThrow(), reopenAt) else toast(getString(R.string.theme_setting_failed))
}
