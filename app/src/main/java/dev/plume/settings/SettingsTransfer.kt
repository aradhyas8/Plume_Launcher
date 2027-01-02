package dev.plume.settings

import android.content.Context
import android.content.SharedPreferences
import android.util.AtomicFile
import dev.plume.cue.CUE_ALERT_TIMES
import dev.plume.cue.CUE_IDLES
import dev.plume.home.ClockFormat
import dev.plume.home.ShowRows
import dev.plume.theme.ThemeFile
import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener
import java.io.File
import java.io.IOException

/** Version 1 transfers portable preferences only. Missing supported keys return to Plume defaults. */
internal object SettingsTransfer {
    private const val LIMIT = 65_536
    private val choices = mapOf(
        "theme" to setOf("light", "dark", "wallpaper", "auto"),
        "glass_style" to setOf("off", "frosted", "clear"),
        "icon_style" to setOf("mono", "colour", "banner", "bannermono"),
        "row_size" to setOf("standard", "large", "largest"),
        "app_rows" to setOf("all", "1", "2", "3", "4"),
        "row_align" to setOf("left", "centre", "right"),
        "names" to setOf("focus", "always", "never"),
        "row_show" to setOf("always", "down", "never"),
        "sort" to setOf("manual", "usage"),
        "clock_size" to setOf("38", "48", "60"),
        "clock_style" to setOf("light", "bold", "serif"),
        "weather" to setOf("off", "c", "f"),
        "wx_unit" to setOf("c", "f"),
        "cards_rows" to setOf(ShowRows.MIXED, ShowRows.BY_TITLE, ShowRows.PER_CHANNEL),
        "isl_alert_privacy" to setOf("full", "app", "hidden"),
    )
    // Backups record the source TV's apps and defaults so row_hidden keeps its meaning on another TV.
    private val switches = setOf("glass", "colour_icons", "app_anim", "row_drop", "cw_colour", "geo_manual", "extras_moved", "all_apps_mobile", "auto_add_apps",
        "isl_on", "isl_music", "isl_alerts", "isl_sports", "isl_wx_rain", "isl_update")
    private val times = mapOf("isl_idle" to CUE_IDLES, "isl_alert_ms" to CUE_ALERT_TIMES)
    // Shows by "package/title" and channels by "package/name": free text, so only their number and length are checked.
    private val showKeys = setOf("ch_flip", "hidden_watch")
    private fun showKey(key: String) = key.length <= 512 && '\u0000' !in key
    /** Keys that backups before 1.9 do not have: such a backup, which has no theme_pack, leaves the TV its own values. */
    private val later = setOf("cards_rows", "isl_alert_privacy", "isl_on", "isl_music", "isl_alerts", "isl_sports", "isl_wx_rain", "isl_update",
        "isl_alert_off", "theme_pack") + times.keys + showKeys
    private val clockFormats = ClockFormat.entries.associateBy { it.key }
    private val keys = choices.keys + switches + clockFormats.keys + setOf("order", "row_hidden", "row_extras", "row_apps", "cw_off", "row_name", "top_bar",
        "wp_every", "geo_city", "geo_lat", "geo_lon", "icon_pack", "app_groups") + later
    // A theme's own settings: theme_set.<pack>.<state>, the value is a word of the theme file.
    private val themeKey = Regex("theme_set\\.${ThemeFile.ID.pattern}\\.${ThemeFile.ID.pattern}")
    private const val THEME_KEYS = 200
    private fun known(key: String) = key in keys || themeKey.matches(key)
    private val pkg = Regex("[A-Za-z0-9_]+(?:\\.[A-Za-z0-9_]+)+")

    @Suppress("DEPRECATION")
    fun file(context: Context): File = File(context.externalMediaDirs.firstOrNull()
        ?: throw IOException("External media storage is unavailable"), "backup/plume-settings.json")

    fun portable(all: Map<String, *>): Map<String, Any> {
        val values = all.filterKeys(::known).toMutableMap()
        // HDMI identifiers and automatic location results belong to this TV.
        (values["order"] as? String)?.let { order -> values["order"] = order.split(',').filter { pkg.matches(it) }.joinToString(",") }
        (values["row_hidden"] as? Set<*>)?.let { hidden -> values["row_hidden"] = hidden.filterIsInstance<String>().filter { pkg.matches(it) }.toSet() }
        // One odd entry, such as the system package "android", must not stop the whole backup.
        fun keep(key: String, ok: (String) -> Boolean) { (values[key] as? Set<*>)?.let { set -> values[key] = set.filterIsInstance<String>().filter(ok).take(512).toSet() } }
        keep("isl_alert_off", pkg::matches)
        for (key in showKeys) keep(key, ::showKey)
        if (values["geo_manual"] != true) for (key in listOf("geo_city", "geo_lat", "geo_lon")) values.remove(key)
        return validate(values)
    }

    /** Also used before any preference mutation; JSON numbers are converted to their declared preference types. */
    fun validate(values: Map<String, *>): Map<String, Any> = LinkedHashMap<String, Any>().apply {
        for ((key, value) in values) {
            if (!known(key)) continue
            val checked: Any = when {
                key in choices -> {
                    require(value is String && value in choices.getValue(key)) { "Unsupported $key" }
                    value
                }
                key in switches -> { require(value is Boolean) { "Invalid $key" }; value }
                themeKey.matches(key) -> { require(value is String && ThemeFile.ID.matches(value)) { "Invalid $key" }; value }
                key == "icon_pack" -> { require(value is String && value.length <= 255 && pkg.matches(value)) { "Invalid $key" }; value }
                key in times -> {
                    require(value is Number && value.toLong() in times.getValue(key)) { "Invalid $key" }
                    value.toLong()
                }
                key in showKeys -> {
                    require(value is Collection<*> && value.size <= 512 && value.all { it is String && showKey(it) }) { "Invalid $key" }
                    value.filterIsInstance<String>().toSet()
                }
                key == "theme_pack" -> { require(value is String && ThemeFile.ID.matches(value)) { "Invalid $key" }; value }
                key in clockFormats -> {
                    require(value is String && clockFormats.getValue(key).accepts(value)) { "Invalid $key" }
                    value
                }
                key == "geo_lat" || key == "geo_lon" -> {
                    require(value is Number) { "Invalid $key" }
                    val number = value.toDouble()
                    val max = if (key == "geo_lat") 90.0 else 180.0
                    require(number.isFinite() && number in -max..max) { "Invalid $key" }
                    number.toFloat()
                }
                key == "wp_every" -> {
                    require(value is Number && value.toDouble() in setOf(1.0, 5.0, 10.0, 15.0, 30.0, 60.0, 1440.0, 10080.0, 43200.0)) { "Invalid $key" }
                    value.toInt()
                }
                key in setOf("row_hidden", "row_extras", "row_apps", "cw_off", "isl_alert_off") -> {
                    require(value is Collection<*> && value.size <= 512 && value.all { it is String && pkg.matches(it) }) { "Invalid $key" }
                    value.filterIsInstance<String>().toSet()
                }
                key == "app_groups" -> {
                    require(value is String && value.length <= 16_384) { "Invalid $key" }
                    val parts = if (value.isEmpty()) emptyList() else value.split(',')
                    require(parts.size <= 512 && parts.all { part ->
                        val at = part.indexOf('=')
                        at > 0 && at < part.length - 1 && pkg.matches(part.substring(0, at)) && ThemeFile.ID.matches(part.substring(at + 1))
                    }) { "Invalid $key" }
                    value
                }
                else -> {
                    require(value is String && value.length <= 16_384 && '\u0000' !in value) { "Invalid $key" }
                    if (key == "order") require(value.isEmpty() || value.split(',').let { it.size <= 512 && it.all(pkg::matches) }) { "Invalid order" }
                    if (key == "top_bar") require(value.split(',').all { it in setOf("wifi", "sources", "apps", "system", "plume", "timer", "power", "recents", "screensaver") }) { "Invalid top bar" }
                    value
                }
            }
            put(key, checked)
        }
        require(keys.count { themeKey.matches(it) } <= THEME_KEYS) { "Too many theme settings" }
        if (get("geo_manual") == true) require(listOf("geo_city", "geo_lat", "geo_lon").all { containsKey(it) }) { "Incomplete weather location" }
        else for (key in listOf("geo_city", "geo_lat", "geo_lon")) remove(key)
    }

    fun encode(all: Map<String, *>): ByteArray {
        val settings = JSONObject()
        portable(all).forEach { (key, value) -> settings.put(key, if (value is Set<*>) JSONArray(value.toList()) else value) }
        return JSONObject().put("format", "plume-settings").put("version", 1).put("settings", settings)
            .toString(2).toByteArray(Charsets.UTF_8).also { require(it.size <= LIMIT) { "Settings file is too large" } }
    }

    fun decode(bytes: ByteArray): Map<String, Any> {
        require(bytes.size <= LIMIT) { "Settings file is too large" }
        val text = bytes.toString(Charsets.UTF_8)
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
                '{', '[' -> { depth++; require(depth <= 8) { "Settings file is too deeply nested" } }
                '}', ']' -> depth--
            }
        }
        val parser = JSONTokener(text)
        val root = parser.nextValue()
        require(root is JSONObject && parser.nextClean() == '\u0000') { "Invalid settings file" }
        require(root.opt("format") == "plume-settings" && root.opt("version") == 1) { "Unsupported settings file" }
        val settings = root.getJSONObject("settings")
        val values = LinkedHashMap<String, Any?>().apply {
            for (key in settings.keys()) {
                val value = settings.get(key)
                put(key, if (value is JSONArray) (0 until value.length()).map { value.get(it) } else value)
            }
        }
        return validate(values)
    }

    fun save(file: File, all: Map<String, *>) {
        val bytes = encode(all)
        if (!file.parentFile!!.isDirectory && !file.parentFile!!.mkdirs()) throw IOException("Cannot create backup folder")
        val atomic = AtomicFile(file)
        val stream = atomic.startWrite()
        try { stream.write(bytes); atomic.finishWrite(stream) }
        catch (e: Exception) { atomic.failWrite(stream); throw e }
    }

    fun load(file: File): Map<String, Any> = AtomicFile(file).openRead().use { input ->
        val bytes = ByteArray(LIMIT + 1)
        var size = 0
        while (size < bytes.size) {
            val count = input.read(bytes, size, bytes.size - size)
            if (count < 0) break
            size += count
        }
        decode(bytes.copyOf(size))
    }

    fun restore(prefs: SharedPreferences, values: Map<String, *>, extras: Set<String> = emptySet()) {
        val valid = validate(values).toMutableMap()
        val hidden = (valid["row_hidden"] as? Set<*>)?.filterIsInstance<String>()?.toSet() ?: emptySet()
        val sourceExtras = (valid.remove("row_extras") as? Set<*>)?.filterIsInstance<String>()?.toSet() ?: emptySet()
        val sourceApps = (valid.remove("row_apps") as? Set<*>)?.filterIsInstance<String>()?.toSet()
        // Finish legacy migration here: activity recreation can reuse the cached app list.
        valid["row_hidden"] = if (valid["extras_moved"] != true) hidden - extras
            // shortcut: early feature builds omit categories; save a new backup before transferring between TVs.
            else if (sourceApps == null) hidden
            else {
                val off = hidden - sourceExtras + (sourceExtras - hidden)
                off - extras + ((extras intersect sourceApps) - off)
            }
        valid["extras_moved"] = true
        val before = prefs.all.filterKeys { known(it) || it == "geo_time" || it == "wx_time" }
        fun write(values: Map<String, *>, exact: Boolean): Boolean {
            val edit = prefs.edit()
            (keys.filter { exact || it !in later } + setOf("geo_time", "wx_time") + prefs.all.keys.filter(themeKey::matches)).forEach { edit.remove(it) }
            for ((key, value) in values) when (value) {
                is String -> edit.putString(key, value)
                is Boolean -> edit.putBoolean(key, value)
                is Int -> edit.putInt(key, value)
                is Long -> edit.putLong(key, value)
                is Float -> edit.putFloat(key, value)
                is Set<*> -> edit.putStringSet(key, value.filterIsInstance<String>().toSet())
            }
            return edit.commit()
        }
        if (!write(valid, exact = "theme_pack" in valid)) {
            val restored = write(before, exact = true)
            throw IOException(if (restored) "Cannot save settings" else "Cannot save or restore settings")
        }
    }
}
