package dev.plume.settings

import android.util.Log
import dev.plume.MainActivity
import dev.plume.MainActivity.Companion.CLOCK_STYLES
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
import dev.plume.theme.ThemeFile
import dev.plume.theme.Template
import dev.plume.theme.themeSettingKey
import dev.plume.wallpaper.ShowsWall
import dev.plume.wallpaper.movedWallpaper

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

/** The page of the theme's own settings. [at] is -1 for the first row, -2 for the second..., the last is Reset. */
internal fun MainActivity.showThemeSettings(at: Int) {
    val states = homePack.states.settings()
    lastSettings = R.string.section_style
    // Left and Right step a setting either way, OK forward; the page reopens on the row that changed.
    val step = { i: Int, d: Int ->
        val s = states[i]
        val value = homePack.values[s.name] ?: s.values.first()
        changeSetting(settingsAfter(homePack.states, chosenSettings(), s.name, s.stepped(value, d)), -1 - i)
    }
    val rows = states.mapIndexed { i, s ->
        val value = homePack.values[s.name] ?: s.values.first()
        Triple(s.title!!, s.labels.getOrNull(s.values.indexOf(value)) ?: value) { step(i, 1) }
    } + Triple(getString(R.string.theme_reset), "") { changeSetting(emptyMap(), -1) }
    val steps = states.indices.map { i -> { d: Int -> step(i, d) } }
    val styles = states.map { RowStyle(it.icon?.let(ICONS::get), choices = it.choices().takeIf { !homePack.floatSettings }, help = it.help) } +
        RowStyle(R.drawable.ms_restart_alt.takeIf { homePack.floatSettings }, enabled = canReset(homePack.states, homePack.values))
    showPage(getString(R.string.theme_settings), rows, -at - 1, steps = steps, styles = styles, crumb = getString(R.string.section_style)) {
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

/**
 * Plume's own settings that a theme state may read with `from`; reads no views, so it also works before Home is built.
 * [changedPrefs] are the preference values a pending edit would write, so a change can be checked before it is stored.
 */
internal fun MainActivity.sharedSettings(changedPrefs: Map<String, String> = emptyMap()): Map<String, String> {
    fun pref(key: String) = changedPrefs[key] ?: prefs.getString(key, null)
    val theme = pref("theme") ?: "light"
    val wallpaper = pref(if (prefersDark(prefs, theme)) "wp_dark" else "wp_light")
    return mapOf(
        "iconStyle" to iconStyleOf(pref("icon_style"), prefs.getBoolean("colour_icons", false)),
        "rowSize" to (pref(Prop.ROW_SIZE.prefKey)?.takeIf { it in ROW_SIZES } ?: Prop.ROW_SIZE.classic),
        "clockSize" to when (pref(Prop.CLOCK_SIZE.prefKey)) { "38" -> "small"; "60" -> "large"; else -> "medium" },
        "clockFace" to (pref(Prop.CLOCK_FACE.prefKey)?.takeIf { it in CLOCK_STYLES } ?: Prop.CLOCK_FACE.classic),
        "wallpaper" to if (wallpaper?.let { movedWallpaper(it) } == ShowsWall.CHOICE) "shows" else "other",
    )
}

/** Parses pack [id] with [settings] as the person's choices; failure means they would leave its file unreadable. */
internal fun MainActivity.readSettings(id: String, settings: Map<String, String>, shared: Map<String, String> = sharedSettings()) = runCatching {
    ThemeFile.parse(
        themeAssets.json(id) ?: error("themes/$id/theme.json is missing"),
        id, themeVocab(), settings, themeLocale(), shared,
    )
}

/** The outcome of changing a preference that a theme state may read with `from`. */
internal sealed class SharedEdit {
    /** No value the theme reads changed: the caller writes it and updates as usual. */
    object Unchanged : SharedEdit()
    /** The theme was read with the new values. */
    class Updated(val pack: Pack) : SharedEdit()
    /** The theme would not read with the new values; nothing was written. */
    class Failed(val reason: String?) : SharedEdit()
}

/** Reads [pack] again only when [shared] changes a value of one of its `from` states. */
internal fun sharedEdit(pack: Pack, shared: Map<String, String>, read: (Map<String, String>) -> Result<Pack>): SharedEdit {
    val changed = pack.states.any { state ->
        val source = state.from ?: return@any false
        val value = shared[source]?.takeIf { it in state.values } ?: state.values.first()
        value != (pack.values[state.name] ?: state.values.first())
    }
    if (!changed) return SharedEdit.Unchanged
    return read(shared).fold({ SharedEdit.Updated(it) }, { SharedEdit.Failed(it.message) })
}

/** Checks a shared change before [write] runs; a failed read never writes. */
internal fun applySharedEdit(pack: Pack, shared: Map<String, String>, read: (Map<String, String>) -> Result<Pack>, write: () -> Unit): SharedEdit {
    val edit = sharedEdit(pack, shared, read)
    if (edit !is SharedEdit.Failed) write()
    return edit
}

/**
 * Preflights and writes a change to Plume's own settings. When the pack on screen reads a changed source, Home is shown
 * with the new values; on failure nothing is written and [R.string.theme_setting_failed] is shown.
 */
internal fun MainActivity.applySharedPrefs(changedPrefs: Map<String, String>, row: Int? = null, write: () -> Unit): SharedEdit {
    val pack = homePack
    val edit = applySharedEdit(pack, sharedSettings(changedPrefs), { shared ->
        readSettings(pack.id, chosenSettings(), shared)
    }) { write() }
    when (edit) {
        is SharedEdit.Failed -> {
            Log.w("PlumeTheme", "Setting not changed for \"${pack.id}\": ${edit.reason}")
            toast(getString(R.string.theme_setting_failed))
        }
        is SharedEdit.Updated -> showPack(edit.pack, reopenAt = row)
        SharedEdit.Unchanged -> Unit
    }
    return edit
}

/** Re-reads the pack on screen when a shared setting changed without an edit here, such as the auto theme's time. */
internal fun MainActivity.refreshShared(row: Int? = null): SharedEdit {
    val pack = homePack
    val edit = sharedEdit(pack, sharedSettings()) { shared -> readSettings(pack.id, chosenSettings(), shared) }
    if (edit is SharedEdit.Updated) showPack(edit.pack, reopenAt = row)
    if (edit is SharedEdit.Failed) Log.w("PlumeTheme", "Setting not reread for \"${pack.id}\": ${edit.reason}")
    return edit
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
