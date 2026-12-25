package dev.plume.home

import android.text.Editable
import android.text.InputFilter
import android.text.InputType
import android.text.TextWatcher
import android.text.format.DateFormat
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import dev.plume.theme.Prop
import dev.plume.MainActivity
import dev.plume.R
import dev.plume.cue.CueWeather
import dev.plume.home.ClockFormat
import dev.plume.home.IconPacks
import dev.plume.home.ShowRows
import dev.plume.home.Watch
import dev.plume.home.appName
import dev.plume.home.applyClockFormats
import dev.plume.home.channelKey
import dev.plume.home.channelOn
import dev.plume.home.clockPattern
import dev.plume.home.fitInk
import dev.plume.home.manualCity
import dev.plume.ui.label
import dev.plume.ui.dp
import java.net.URLEncoder
import java.util.Calendar
import dev.plume.settings.page
import dev.plume.settings.renderSettings
import dev.plume.MainActivity.Companion.CHOSEN
import dev.plume.settings.showPage
import dev.plume.settings.textField
import dev.plume.MainActivity.Companion.WATCH_NEXT
import dev.plume.MainActivity.Companion.CARDS_ROWS
import dev.plume.MainActivity.RowStyle

internal fun MainActivity.clockFormatRow(title: Int, format: ClockFormat) = page(getString(title),
    clockPattern(format)?.let { DateFormat.format(it, System.currentTimeMillis()).toString() }
        ?: getString(R.string.clock_format_default)) { pickClockFormat(title, format) }

internal fun MainActivity.saveClockFormat(title: Int, format: ClockFormat, pattern: String?) {
    prefs.edit().putString(format.key, pattern).apply()
    applyClockFormats()
    layout.clock.time?.post { fitInk() }
    renderSettings(title)
}

internal fun MainActivity.pickClockFormat(title: Int, format: ClockFormat, focus: Int? = null) {
    val selected = clockPattern(format)
    val patterns = listOf(null) + format.presets
    val example = Calendar.getInstance().apply { set(2026, Calendar.NOVEMBER, 23, 17, 5, 9) }
    val rows = patterns.map { pattern ->
        page(pattern?.let { DateFormat.format(it, example).toString() } ?: getString(R.string.clock_format_default),
            if (pattern == selected) CHOSEN else "") { saveClockFormat(title, format, pattern) }
    } + page(getString(R.string.clock_format_custom), if (selected != null && selected !in format.presets) CHOSEN else "") {
        editClockFormat(title, format, selected ?: format.presets.first())
    }
    val selectedRow = patterns.indexOf(selected).takeIf { it >= 0 } ?: rows.lastIndex
    showPage(getString(title), rows, focus ?: selectedRow, crumb = getString(R.string.section_clock_weather)) {
        renderSettings(title)
    }
}

internal fun MainActivity.editClockFormat(title: Int, format: ClockFormat, pattern: String) {
    fun save(value: String, field: EditText) {
        if (!format.accepts(value)) return
        getSystemService(InputMethodManager::class.java).hideSoftInputFromWindow(field.windowToken, 0)
        saveClockFormat(title, format, value)
    }
    val preview = label("", 14f, look).apply { maxLines = 3; setPadding(dp(14), dp(8), dp(14), dp(8)) }
    val hint = getString(if (format == ClockFormat.DATE) R.string.date_format_hint else R.string.time_format_hint)
    lateinit var field: EditText
    field = textField(pattern, hint, InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS, EditorInfo.IME_ACTION_DONE) { save(it, field) }
    field.filters = arrayOf(InputFilter.LengthFilter(ClockFormat.MAX_LENGTH))
    fun updatePreview(value: String) {
        preview.text = if (format.accepts(value)) getString(R.string.clock_format_preview, DateFormat.format(value, System.currentTimeMillis()))
            else getString(R.string.clock_format_invalid, hint)
    }
    updatePreview(pattern)
    field.addTextChangedListener(object : TextWatcher {
        override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
        override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = updatePreview(s.toString().trim())
        override fun afterTextChanged(s: Editable?) {}
    })
    val top = (field.parent as LinearLayout).apply {
        val help = if (format == ClockFormat.DATE) R.string.date_format_tokens else R.string.time_format_tokens
        addView(label(getString(help), 12f, look).apply { maxLines = 3; setPadding(dp(14), dp(8), dp(14), 0) })
        addView(preview)
    }
    showPage(getString(R.string.clock_format_custom), listOf(page(getString(R.string.done)) { save(field.text.toString().trim(), field) }),
        top = top, crumb = getString(title)) { pickClockFormat(title, format, format.presets.size + 1) }
    val done = settingsList.getChildAt(1)
    done.nextFocusUpId = field.id
    field.nextFocusDownId = done.id
    pendingSettingsFocus = null
    field.requestFocus()
}

internal fun MainActivity.updateIconPackSetting() {
    if (settingsScrim.visibility != View.VISIBLE || findViewById<TextView>(R.id.settingsTitle).text != getString(R.string.section_app_row)) return
    val focus = settingsList.indexOfChild(currentFocus)
    renderSettings(R.string.icon_pack)
    val row = settingsList.getChildAt(focus)?.takeIf { it.isFocusable }
    if (row != null) {
        pendingSettingsFocus = null
        row.requestFocus()
    }
}

internal fun MainActivity.pickIconPack() {
    var active = true
    showPage(getString(R.string.icon_pack), emptyList(), top = label(getString(R.string.icon_pack_loading), 14f, look)) {
        renderSettings(R.string.icon_pack)
    }
    pageExit = { active = false }
    io.execute {
        val packs = try { IconPacks.discover(this) } catch (_: Exception) { emptyList() }
        ui.post {
            if (!active || isDestroyed) return@post
            val chosen = prefs.getString("icon_pack", null)
            val choices = listOf(IconPacks.Choice("", getString(R.string.icon_pack_default))) + packs
            showPage(getString(R.string.icon_pack), choices.map { choice ->
                page(choice.label, if (choice.pkg == (chosen ?: "")) CHOSEN else "") {
                    refreshApps(choice.pkg.takeIf { it.isNotEmpty() }, selectPack = true)
                    renderSettings(R.string.icon_pack)
                }
            }, focus = choices.indexOfFirst { it.pkg == (chosen ?: "") }.coerceAtLeast(0),
                top = label(getString(if (packs.isEmpty()) R.string.icon_pack_empty else R.string.help_icon_pack), 14f, look)
                    .apply { maxLines = 6; ellipsize = null }) { renderSettings(R.string.icon_pack) }
        }
    }
}

// An IP's location is wherever the provider routes it, sometimes a whole region off (Rome showing as
// Sicily), so you can pick the city instead. Open-Meteo's geocoding, also free and keyless.

internal class City(val name: String, val where: String, val lat: Float, val lon: Float)

/** Automatic first, then the search box; a search lists what it found under them. */
internal fun MainActivity.pickCity(query: String = "", found: List<City>? = null, status: String = "") {
    val field = textField(query, getString(R.string.city_hint), InputType.TYPE_TEXT_FLAG_CAP_WORDS, EditorInfo.IME_ACTION_SEARCH) { searchCity(it) }
    val top = (field.parent as LinearLayout).apply {
        if (status.isNotEmpty()) addView(label(status, 12f, look).apply { alpha = 0.6f; setPadding(dp(14), dp(8), 0, 0) })
    }
    val rows = listOf(page(getString(R.string.automatic_ip), if (manualCity(prefs)) "" else CHOSEN) {
        prefs.edit().remove("geo_manual").remove("geo_time").remove("wx_time").apply()
        refreshWeather()
        renderSettings(R.string.weather_location)
    }) + found.orEmpty().map { c ->
        page(c.name, c.where) {
            prefs.edit().putBoolean("geo_manual", true).putString("geo_city", c.name)
                .putFloat("geo_lat", c.lat).putFloat("geo_lon", c.lon).remove("wx_time").apply()
            CueWeather.start(this)
            isl.show()
            refreshWeather()
            renderSettings(R.string.weather_location)
        }
    }
    showPage(getString(R.string.weather_location), rows, if (found.isNullOrEmpty()) 0 else 1, top = top) { renderSettings(R.string.weather_location) }
    // showPage pins Up on the first row to itself; here Up goes to the search box.
    settingsList.getChildAt(1).nextFocusUpId = field.id
    if (found.isNullOrEmpty()) {
        pendingSettingsFocus = null
        field.requestFocus()
    }
    // Results in: put the keyboard away, it would cover them.
    else getSystemService(InputMethodManager::class.java).hideSoftInputFromWindow(field.windowToken, 0)
}

internal fun MainActivity.searchCity(query: String) {
    if (query.isEmpty()) return
    pickCity(query, status = getString(R.string.searching))
    io.execute {
        val found = try {
            val r = getJson("https://geocoding-api.open-meteo.com/v1/search?count=8&format=json" +
                "&language=${java.util.Locale.getDefault().language}&name=${URLEncoder.encode(query, "UTF-8")}")
            val list = r.optJSONArray("results")
            (0 until (list?.length() ?: 0)).map { i ->
                val c = list!!.getJSONObject(i)
                City(c.getString("name"), listOf(c.optString("admin1"), c.optString("country")).filter { it.isNotEmpty() }.joinToString(", "),
                    c.getDouble("latitude").toFloat(), c.getDouble("longitude").toFloat())
            }
        } catch (e: Exception) {
            null
        }
        ui.post {
            if (isDestroyed) return@post
            // Only if the page is still open: Back may have left it while the search ran.
            if (settingsScrim.visibility != View.VISIBLE || findViewById<TextView>(R.id.settingsTitle).text.toString() != getString(R.string.weather_location)) return@post
            when {
                found == null -> pickCity(query, status = getString(R.string.search_failed))
                found.isEmpty() -> pickCity(query, status = getString(R.string.no_places, query))
                else -> pickCity(query, found)
            }
        }
    }
}

// ---------- continue watching (Android TV Watch Next) ----------

internal fun MainActivity.pickWatchSources() {
    val sources = homeCards.watchSources()
    if (sources.isEmpty()) {
        toast(getString(R.string.no_cw_apps))
        return
    }
    toggles(getString(R.string.cw_apps), sources.map { it.label to it.pkg }, "cw_off", getString(R.string.on), getString(R.string.off)) {
        homeCards.watchKey = null
        homeCards.refreshWatchNext()
        renderSettings(R.string.cw_apps)
    }
}

internal fun MainActivity.pickRowName() {
    val field = textField(prefs.getString("row_name", null).orEmpty(), watchData.autoRowName ?: getString(R.string.continue_watching),
        InputType.TYPE_TEXT_FLAG_CAP_WORDS, EditorInfo.IME_ACTION_DONE) { name ->
        prefs.edit().putString("row_name", name).apply()
        homeCards.showTitle()
        renderSettings(R.string.row_name)
    }
    val auto = page(getString(R.string.automatic), if (prefs.getString("row_name", null).isNullOrEmpty()) CHOSEN else "") {
        prefs.edit().remove("row_name").apply()
        homeCards.showTitle()
        renderSettings(R.string.row_name)
    }
    // Opens on Automatic, so the keyboard only comes up when you go Up to the box to type.
    showPage(getString(R.string.row_name), listOf(auto), top = field.parent as View) { renderSettings(R.string.row_name) }
    settingsList.getChildAt(1).nextFocusUpId = field.id
}

/** Pick what fills the bottom row: Android TV Watch Next and any app channel on this TV now ("Plex · On Deck"). */
internal fun MainActivity.pickChannels() {
    val channels = watchData.appChannels().distinctBy { (_, p, n) -> channelKey(p, n) }
    val label = apps.associate { it.pkg to it.label }
    fun app(p: String) = appName(packageManager, label, p) ?: p
    val items = listOf(getString(R.string.watch_next) to WATCH_NEXT) +
        channels.map { (_, p, n) -> (if (n == app(p)) n else "${app(p)} · $n") to channelKey(p, n) }.sortedBy { it.first.lowercase() }
    val startsOff = channels.filter { (_, p, n) -> !channelOn(n, channelKey(p, n), emptySet()) }.map { (_, p, n) -> channelKey(p, n) }.toSet()
    toggles(getString(R.string.cw_channels), items, "ch_flip", getString(R.string.on), getString(R.string.off), startsOff = startsOff) {
        homeCards.watchKey = null
        homeCards.refreshWatchNext()
        renderSettings(R.string.cw_channels)
    }
}

/**
 * The Rows page: one line for each way to group the shows, to select (not a value to step through). The picked one has a
 * tick, and the help line under the list says what it does and which keys to press.
 */
internal fun MainActivity.pickCardsRows(focusAt: Int = CARDS_ROWS.keys.indexOf(homeCards.cardsMode())) {
    val current = homeCards.cardsMode()
    val help = mapOf(ShowRows.MIXED to R.string.help_cards_mixed, ShowRows.BY_TITLE to R.string.help_cards_title, ShowRows.PER_CHANNEL to R.string.help_cards_each)
    val rows = CARDS_ROWS.map { (mode, name) ->
        page(getString(name), if (mode == current) CHOSEN else "") {
            setValue(Prop.CARDS_ROWS, mode)
            homeCards.watchKey = null
            homeCards.refreshWatchNext()
            pickCardsRows()
        }
    }
    // Split by source with one source only, the row looks like Mixed: say so, or the choice seems to do nothing.
    val note = getString(R.string.cards_rows_note) + if (current != ShowRows.MIXED && homeCards.cardSources.size == 1) " " + getString(R.string.cards_rows_one) else ""
    showPage(getString(R.string.cards_rows), rows, focusAt, styles = CARDS_ROWS.keys.map { RowStyle(help = getString(help.getValue(it))) },
        top = label(note, 15f, look).apply {
            maxLines = 5
            setPadding(dp(14), dp(4), dp(14), dp(10))
        }) {
        renderSettings(R.string.cards_rows)
    }
    homeCards.cardsPage = true // the sources are known a moment after a choice: the note is drawn again then (see showWatchNext)
    pageExit = { homeCards.cardsPage = false }
}
