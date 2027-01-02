package dev.plume.settings

import dev.plume.update.myVersion
import dev.plume.update.availableUpdate
import dev.plume.update.showUpdates
import dev.plume.update.notesUnseen
import dev.plume.screensaver.galleryOn
import dev.plume.screensaver.screensaverName
import dev.plume.screensaver.photoScreensaver
import dev.plume.screensaver.aerialScreensaverOn
import dev.plume.screensaver.pickScreensaver
import dev.plume.screensaver.screensaverDelayName
import dev.plume.screensaver.pickScreensaverDelay
import dev.plume.screensaver.testScreensaver
import dev.plume.remote.keysSummary
import dev.plume.remote.pickKeys
import dev.plume.setup.homeServiceOn
import dev.plume.setup.toggleHomeButton
import dev.plume.setup.isDefaultHome
import dev.plume.setup.makeDefaultHome
import dev.plume.setup.googleTv
import dev.plume.setup.fireTv
import dev.plume.setup.homeSetUp
import dev.plume.setup.startHomeSetup
import dev.plume.setup.homePopup
import dev.plume.setup.previewHomeSetup
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.LayerDrawable
import android.os.Build
import android.provider.Settings
import android.text.format.DateFormat
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.LinearLayout
import android.widget.TextView
import dev.plume.MainActivity
import dev.plume.R
import dev.plume.allapps.RecentPreviews
import dev.plume.cue.CUE_ALERT_MS
import dev.plume.cue.CUE_ALERT_TIMES
import dev.plume.cue.CUE_IDLES
import dev.plume.cue.CUE_IDLE_MS
import dev.plume.cue.CueSports
import dev.plume.cue.CueWeather
import dev.plume.home.Cards
import dev.plume.home.ClockFormat
import dev.plume.home.Sun
import dev.plume.home.channelKey
import dev.plume.home.homeFallback
import dev.plume.home.channelOn
import dev.plume.home.clockFace
import dev.plume.home.settingValue
import dev.plume.home.setValue
import dev.plume.theme.Component
import dev.plume.theme.Prop
import dev.plume.theme.ThemeSchema
import dev.plume.home.component
import dev.plume.home.editable
import dev.plume.home.clockSize
import dev.plume.home.fitInk
import dev.plume.home.homeFocusable
import dev.plume.home.inRow
import dev.plume.home.autoAddApps
import dev.plume.home.manualCity
import dev.plume.home.style
import dev.plume.home.sunPlace
import dev.plume.home.tile
import dev.plume.home.followMode
import dev.plume.home.wantDark
import dev.plume.ui.panelShadow
import dev.plume.ui.Backdrop
import dev.plume.ui.CLEAR
import dev.plume.ui.FROSTED
import dev.plume.ui.GlassBox
import dev.plume.ui.dp
import dev.plume.ui.glassKey
import dev.plume.wallpaper.ShowsWall
import dev.plume.wallpaper.applyGlass
import dev.plume.wallpaper.currentWallpaper
import dev.plume.wallpaper.finishPhotoPreview
import dev.plume.wallpaper.glassActive
import dev.plume.wallpaper.glassLook
import dev.plume.wallpaper.glassName
import dev.plume.wallpaper.glassSpec
import dev.plume.wallpaper.loadWallpaper
import dev.plume.wallpaper.photoEvery
import dev.plume.wallpaper.pickPhotoEvery
import dev.plume.wallpaper.pickWallpaper
import dev.plume.wallpaper.pickWpSources
import dev.plume.wallpaper.styleGlass
import dev.plume.wallpaper.wallpaperName
import dev.plume.wallpaper.wpSourceList
import dev.plume.wallpaper.wpSourceOn
import java.util.Calendar
import java.util.Date
import dev.plume.ui.DARK_BG
import dev.plume.ui.LIGHT_PANEL
import dev.plume.MainActivity.Companion.PANEL_EDGE
import dev.plume.MainActivity.Companion.WATCH_NEXT
import dev.plume.MainActivity.Companion.CLOCK_SIZES
import dev.plume.MainActivity.Companion.CLOCK_STYLES
import dev.plume.MainActivity.Companion.ICON_STYLES
import dev.plume.MainActivity.Companion.THEMES
import dev.plume.MainActivity.Companion.ROW_SIZES
import dev.plume.MainActivity.Companion.ROW_ALIGN
import dev.plume.MainActivity.Companion.ROW_SHOW
import dev.plume.MainActivity.Companion.CUE_PRIVACY
import dev.plume.MainActivity.Companion.GLASS_SPECS
import dev.plume.MainActivity.Companion.PHOTO_EVERY
import dev.plume.home.pickIconPack
import dev.plume.home.pickWatchSources
import dev.plume.home.pickChannels
import dev.plume.home.pickRowName
import dev.plume.MainActivity.Companion.CARDS_ROWS
import dev.plume.home.pickCardsRows
import dev.plume.home.clockFormatRow
import dev.plume.home.pickCity
import dev.plume.HomeOverride
import dev.plume.cue.accessValue
import dev.plume.cue.listenerOn
import dev.plume.cue.listenerScreen
import dev.plume.cue.hasScreen
import dev.plume.cue.openListenerAccess
import dev.plume.cue.overlayBlocked
import dev.plume.cue.overlayOn
import dev.plume.cue.overlayScreen
import dev.plume.cue.openAccess
import dev.plume.MainActivity.Companion.CUE_IDLE_NAMES
import dev.plume.cue.pickCueTimer
import dev.plume.MainActivity.Companion.CUE_PRIVACY_NAMES
import dev.plume.cue.pickAlertApps
import dev.plume.cue.pickGames
import dev.plume.MainActivity.Companion.WALLPAPER_KEYS
import dev.plume.MainActivity.Companion.CUE_WX_ROWS
import dev.plume.MainActivity.Companion.ROW_HELP
import dev.plume.MainActivity.RowStyle
import dev.plume.MainActivity.Companion.ROW_ICONS
import dev.plume.MainActivity.Companion.SECTION_AREAS
import dev.plume.MainActivity.Companion.ROW_ART
import dev.plume.MainActivity.Companion.WRITE_SECURE
import dev.plume.MainActivity.Companion.SECTION_ICONS
import dev.plume.MainActivity.Companion.WALLPAPER_CARD
import dev.plume.MainActivity.Companion.AREA_ALL
import dev.plume.MainActivity.Companion.DECELERATE

// ---------- launcher settings panel (top-bar button; the Settings tile is Android's) ----------

internal fun MainActivity.openLauncherSettings(at: Int = lastSettings) {
    showPanel()
    renderSettings(at)
}

internal fun MainActivity.showPanel() {
    parts?.closePanel() // a theme's own panel: focus is back on Home before it is remembered
    panelFrom = currentFocus
    // Dark: true black, set apart from the home screen by a hairline on its left edge.
    showPanelGlass()
    // Beside a small Home there is nothing to dim or to light up: all of it shows.
    settingsScrim.background = if (wide != null) ColorDrawable(Color.TRANSPARENT) else spotlight.apply { reset() }
    pages.clear()
    settingsScrim.visibility = View.VISIBLE
    settingsArea = null
    parts?.changed("settings")
    wide?.fit()
    homeFocusable(false)
}

/** The panel is frosted glass over the wallpaper when Glass is on, and the plain surface otherwise; its heading reads on both. */
internal fun MainActivity.showPanelGlass() {
    val panel = findViewById<GlassBox>(R.id.settingsPanel)
    if (homePack.floatSettings) wide?.paint()
    else if (glassActive()) {
        panel.background = null
        panel.setWillNotDraw(false)
        styleGlass(panel.glass, dp(22).toFloat(), flatRight = true)
        panel.glass.wash = glassLook().panelWash()
    } else {
        panel.setWillNotDraw(true)
        panel.background = if (!dark) ColorDrawable(LIGHT_PANEL)
            else LayerDrawable(arrayOf(ColorDrawable(DARK_BG), ColorDrawable(PANEL_EDGE))).apply {
                setLayerGravity(1, Gravity.START or Gravity.FILL_VERTICAL)
                setLayerWidth(1, 1)
            }
    }
    panel.invalidate()
    findViewById<TextView>(R.id.settingsTitle).apply { setTextColor(look.focusInk()); panelShadow(look) }
    for (id in listOf(R.id.settingsCrumb, R.id.settingsHelp)) findViewById<TextView>(id).apply { setTextColor(look.valueInk()); panelShadow(look) }
    if (settingsScrim.background === spotlight) spotlight.invalidateSelf()
    settingsScrim.invalidate()
}

internal fun MainActivity.closeLauncherSettings() {
    premiumPage?.dismiss()
    themesPage?.dismiss() // Home closes the Themes page with the panel
    finishPhotoPreview(false, returnToPicker = false)
    wallPreview = null
    settingsScrim.animate().cancel()
    settingsScrim.alpha = 1f
    pageExit?.invoke()
    pageExit = null
    pageBack = null
    // The hidden panel does not keep its last page alive: its rows hold views, drawables and thumbnails,
    // and keeping them made every theme switch report +88 Views. The next open rebuilds the page.
    settingsList.removeAllViews()
    settingsScrim.visibility = View.GONE
    parts?.changed("settings")
    wide?.fit()
    homeFocusable(allApps.visibility != View.VISIBLE) // the PIN can open over All apps
    // A theme may have no top bar: then there is no settings button, and Home picks what takes focus.
    val back = panelFrom?.takeIf { it.isAttachedToWindow } ?: findViewById<View?>(R.id.launcherSettings)
    (if (allApps.visibility == View.VISIBLE) back else homeFallback(back))?.requestFocus() // over All apps: never pull focus into Home
    panelFrom = null
    pendingSettingsFocus = null
    followMode() // it waited for the settings to close
}

/**
 * Plume settings, as a short list of sections that each open a page. [at] is the string id of the row to
 * focus: a row inside a section opens that section on it; a section or a top-level row focuses it in the
 * main list. Rows are found by name, so adding one never moves the others.
 */
internal fun MainActivity.renderSettings(at: Int = 0) {
    // A negative `at` is a row of the theme's own settings page (see showThemeSettings).
    if (at < 0 && !settingsPlaced() && homePack.states.settings().isNotEmpty()) return showThemeSettings(at)
    val theme = prefs.getString("theme", "light")!!
    // The name shown is the pack actually loaded. The Themes page reads the bundled packs when it opens, and
    // only a valid pack can be chosen, so a rejected pack never reaches the pref.
    val packName = homePack.name
    val bottomKeys = listOf(R.string.cw_apps, R.string.cw_channels, R.string.cards_rows, R.string.show_row, R.string.apps_when_hidden,
        R.string.row_name, R.string.show_icons, R.string.restore_hidden)
    val sort = prefs.getString("sort", "manual")!!
    val hidden = prefs.getStringSet("hidden_watch", emptySet())!!.size
    val weather = prefs.getString("weather", "off")!!
    val unit = if (weather == "off") prefs.getString("wx_unit", "c")!! else weather
    val cwOff = prefs.getStringSet("cw_off", emptySet())!!.count { pkg -> apps.any { it.pkg == pkg } } // uninstalled ones don't count
    val rowHidden = homeApps.rowHiddenSet().let { set -> apps.count { !inRow(it.pkg, set, it.extra) } }
    val chFlip = prefs.getStringSet("ch_flip", emptySet())!!
    // The TV provider is asked only for the page that shows the count; the row exists on every page, its value is not read elsewhere.
    val channelsOn = if (at !in bottomKeys) 0 else (if (WATCH_NEXT in chFlip) 0 else 1) +
        watchData.appChannels().distinctBy { (_, p, n) -> channelKey(p, n) }.count { (_, p, n) -> channelOn(n, channelKey(p, n), chFlip) }
    val names = homeApps.rowNames()
    val placed = placedRows()
    val sizes = rowSizes()
    val size = settingValue(Prop.ROW_SIZE).let { if (it in ROW_SIZES && it !in sizes) sizes.last() else it }
    // Clear needs a still picture: over a video it is not offered, and the glass is frosted (see GlassLook.active).
    val glassSpecs = if (currentWallpaper().startsWith("video:")) GLASS_SPECS - CLEAR else GLASS_SPECS
    val glassShown = if (glassSpec() in glassSpecs) getString(glassName()) else getString(R.string.glass_frosted)
    // Rows with more than two values also step back with Left; two-value rows flip either way.
    val steps = mutableMapOf<Int, (Int) -> Unit>(
        R.string.clock_size to { d ->
            setValue(Prop.CLOCK_SIZE, CLOCK_SIZES.keys.toList().step(settingValue(Prop.CLOCK_SIZE).toIntOrNull() ?: 48, d).toString())
            if (!refreshShared(R.string.clock_size)) {
                layout.clock.time?.textSize = clockSize().toFloat()
                layout.clock.time?.post { fitInk() } // the clock now covers other pixels
                renderSettings(R.string.clock_size)
            }
        },
        R.string.clock_style to { d ->
            setValue(Prop.CLOCK_FACE, CLOCK_STYLES.keys.toList().step(settingValue(Prop.CLOCK_FACE), d))
            if (!refreshShared(R.string.clock_style)) {
                layout.clock.time?.typeface = clockFace()
                layout.clock.time?.post { fitInk() } // the clock now covers other pixels
                renderSettings(R.string.clock_style)
            }
        },
        R.string.icon_style to { d ->
            prefs.edit().putString("icon_style", ICON_STYLES.keys.toList().step(homeApps.iconStyle(), d)).apply()
            if (!refreshShared(R.string.icon_style)) {
                homeApps.renderApps()
                renderSettings(R.string.icon_style)
            }
        },
        R.string.theme to { d ->
            prefs.edit().putString("theme", THEMES.step(theme, d)).apply()
            if (!refreshShared(R.string.theme)) {
                applyGlass(wantDark())
                renderSettings(R.string.theme)
            }
        },
        R.string.row_size to { d ->
            setValue(Prop.ROW_SIZE, sizes.step(size, d))
            if (!refreshShared(R.string.row_size)) {
                homeApps.renderApps()
                renderSettings(R.string.row_size)
            }
        },
        R.string.app_rows to { d ->
            setValue(Prop.APP_ROWS, ThemeSchema.APP_ROWS.toList().step(homeApps.appRows(), d))
            homeApps.renderApps()
            renderSettings(R.string.app_rows)
        },
        R.string.row_position to { d ->
            setValue(Prop.ROW_ALIGN, ROW_ALIGN.keys.toList().step(homeApps.rowAlign(), d))
            homeApps.alignRow()
            renderSettings(R.string.row_position)
        },
        R.string.app_names to { d ->
            setValue(Prop.NAMES, listOf("focus", "always", "never").step(names, d))
            homeApps.renderApps()
            renderSettings(R.string.app_names)
        },
        R.string.show_row to { d ->
            setValue(Prop.CARDS_SHOW, ROW_SHOW.keys.toList().step(homeCards.rowShow(), d))
            homeCards.placeRow(animate = false)
            renderSettings(R.string.show_row)
        },
        R.string.apps_when_hidden to { _ ->
            setValue(Prop.CARDS_DROP, (!homeCards.rowDrops()).toString())
            homeCards.placeRow(animate = false)
            renderSettings(R.string.apps_when_hidden)
        },
        R.string.show_icons to { _ ->
            prefs.edit().putBoolean("cw_colour", !homeCards.cwColour()).apply()
            homeCards.redraw() // rebuild the cards with the new source icons
            renderSettings(R.string.show_icons)
        },
        R.string.isl_idle to { d ->
            prefs.edit().putLong("isl_idle", CUE_IDLES.step(prefs.getLong("isl_idle", CUE_IDLE_MS), d)).apply()
            isl.show()
            renderSettings(R.string.isl_idle)
        },
        R.string.isl_alert_time to { d ->
            prefs.edit().putLong("isl_alert_ms", CUE_ALERT_TIMES.step(prefs.getLong("isl_alert_ms", CUE_ALERT_MS), d)).apply()
            renderSettings(R.string.isl_alert_time)
        },
        R.string.isl_privacy to { d ->
            prefs.edit().putString("isl_alert_privacy", CUE_PRIVACY.step(prefs.getString("isl_alert_privacy", "app")!!, d)).apply()
            isl.show()
            renderSettings(R.string.isl_privacy)
        },
        R.string.glass to { d ->
            prefs.edit().putString("glass_style", glassKey(glassSpecs.step(glassSpec().let { if (it in glassSpecs) it else FROSTED }, d))).apply()
            // Clear's sharp picture is made only while Clear is the style: load the wallpaper again to make it.
            if (glassSpec() == CLEAR && sharpPixels == null && Backdrop.of(currentWallpaper()) == Backdrop.PICTURE) loadWallpaper()
            else applyGlass()
            renderSettings(R.string.glass)
        },
    )
    val rows = linkedMapOf<Int, Triple<String, String, () -> Unit>>(
        R.string.edit_apps_row to Triple(getString(R.string.edit_apps_row), "") { closeLauncherSettings(); homeApps.startEdit(grab = null) },
        R.string.theme to Triple(getString(R.string.theme), getString(mapOf("light" to R.string.theme_light, "dark" to R.string.theme_dark, "wallpaper" to R.string.theme_wallpaper, "auto" to R.string.theme_auto)[theme] ?: R.string.theme_light)) {
            steps[R.string.theme]!!(1)
        },
        R.string.theme_pack to Triple(getString(if (homePack.floatSettings) R.string.themes else R.string.change_theme), "$packName  ›") { openThemes() },
        R.string.theme_settings to Triple(getString(R.string.theme_settings), "$packName  ›") { renderSettings(-1) },
        R.string.theme_reset to Triple(getString(R.string.theme_reset), "") { resetTheme(R.string.theme_reset) },
        R.string.edit_top_bar to Triple(getString(R.string.edit_top_bar), "") { closeLauncherSettings(); homeTop.barIcon()?.let(homeTop::startTopEdit) },
        R.string.wallpaper to Triple(getString(R.string.wallpaper), wallpaperName(currentWallpaper())) { pickWallpaper(dark) },
        R.string.glass to Triple(getString(R.string.glass), glassShown) {
            steps[R.string.glass]!!(1)
        },
        R.string.app_animations to Triple(getString(R.string.app_animations), toggle(homeApps.animationsOn())) {
            prefs.edit().putBoolean("app_anim", !homeApps.animationsOn()).apply()
            renderSettings(R.string.app_animations)
        },
        R.string.folder_photo_changes to Triple(getString(R.string.folder_photo_changes), getString(PHOTO_EVERY[photoEvery()]!!)) { pickPhotoEvery() },
        R.string.wp_sources to Triple(getString(R.string.wp_sources), // the count queries the channels: only when the Shows wallpaper is on, so the settings do not wait for it
            if (ShowsWall.CHOICE in listOf(currentWallpaper(false), currentWallpaper(true))) getString(R.string.n_on, wpSourceList().count { wpSourceOn(it.first) }) else "") { pickWpSources() },
        R.string.sort_apps to Triple(getString(R.string.sort_apps), if (sort == "manual") getString(R.string.manual) else getString(R.string.most_used)) {
            prefs.edit().putString("sort", if (sort == "manual") "usage" else "manual").apply()
            homeApps.renderApps()
            renderSettings(R.string.sort_apps)
        },
        R.string.apps_in_row to Triple(getString(R.string.apps_in_row), if (rowHidden == 0) getString(R.string.all) else getString(R.string.n_of_m, apps.size - rowHidden, apps.size)) { homeApps.pickRowApps() },
        R.string.auto_add_apps to Triple(getString(R.string.auto_add_apps), toggle(autoAddApps(prefs))) {
            prefs.edit().putBoolean("auto_add_apps", !autoAddApps(prefs)).apply()
            renderSettings(R.string.auto_add_apps)
        },
        R.string.row_position to Triple(getString(R.string.row_position), getString(ROW_ALIGN[homeApps.rowAlign()]!!.first)) {
            steps[R.string.row_position]!!(1)
        },
        R.string.app_names to Triple(getString(R.string.app_names), mapOf("focus" to getString(R.string.on_focus), "always" to getString(R.string.always), "never" to getString(R.string.never))[names]!!) {
            steps[R.string.app_names]!!(1)
        },
        R.string.icon_style to Triple(getString(R.string.icon_style), getString(ICON_STYLES.getValue(homeApps.iconStyle()))) {
            steps[R.string.icon_style]!!(1)
        },
        R.string.icon_pack to Triple(getString(R.string.icon_pack),
            if (prefs.getString("icon_pack", null) == null) getString(R.string.icon_pack_default)
            else iconPack?.label ?: getString(R.string.icon_pack_unavailable)) { pickIconPack() },
        R.string.row_size to Triple(getString(R.string.row_size), getString((ROW_SIZES[size] ?: ROW_SIZES.getValue("standard")).first)) {
            steps[R.string.row_size]!!(1)
        },
        R.string.app_rows to Triple(getString(R.string.app_rows), homeApps.appRows().let { if (it == "all") getString(R.string.all) else it }) {
            steps[R.string.app_rows]!!(1)
        },
        R.string.restore_hidden to Triple(getString(R.string.restore_hidden), if (hidden == 0) getString(R.string.none_hidden) else resources.getQuantityString(R.plurals.show_again, hidden, hidden)) {
            prefs.edit().remove("hidden_watch").apply()
            homeCards.watchKey = null
            homeCards.refreshWatchNext()
            renderSettings(R.string.restore_hidden)
        },
        R.string.cw_apps to Triple(getString(R.string.cw_apps), if (cwOff == 0) getString(R.string.all_on) else getString(R.string.n_off, cwOff)) { pickWatchSources() },
        R.string.cw_channels to Triple(getString(R.string.cw_channels), getString(R.string.n_on, channelsOn)) { pickChannels() },
        R.string.row_name to Triple(getString(R.string.row_name), homeCards.rowName()) { pickRowName() },
        R.string.show_icons to Triple(getString(R.string.show_icons), getString(if (homeCards.cwColour()) R.string.colour else R.string.monochrome)) {
            steps[R.string.show_icons]!!(1)
        },
        R.string.show_row to Triple(getString(R.string.show_row), getString(ROW_SHOW.getValue(homeCards.rowShow()))) { steps[R.string.show_row]!!(1) },
        R.string.cards_rows to Triple(getString(R.string.cards_rows), getString(CARDS_ROWS.getValue(homeCards.cardsMode()))) { pickCardsRows() },
        R.string.apps_when_hidden to Triple(getString(R.string.apps_when_hidden), getString(if (homeCards.rowDrops()) R.string.moves_down else R.string.stays_put)) {
            steps[R.string.apps_when_hidden]!!(1)
        },
        R.string.clock_size to Triple(getString(R.string.clock_size), getString(CLOCK_SIZES[settingValue(Prop.CLOCK_SIZE).toIntOrNull()] ?: R.string.clock_medium)) {
            steps[R.string.clock_size]!!(1)
        },
        R.string.clock_style to Triple(getString(R.string.clock_style), getString(CLOCK_STYLES[settingValue(Prop.CLOCK_FACE)] ?: R.string.clock_light)) {
            steps[R.string.clock_style]!!(1)
        },
        R.string.date_format to clockFormatRow(R.string.date_format, ClockFormat.DATE),
        R.string.time_format to clockFormatRow(R.string.time_format, ClockFormat.TIME),
        // "weather" is off/c/f as before; "wx_unit" keeps the unit while it's off.
        R.string.weather to Triple(getString(R.string.weather), toggle(weather != "off")) {
            if (weather == "off") prefs.edit().putString("weather", unit).apply()
            else prefs.edit().putString("wx_unit", weather).putString("weather", "off").apply()
            showWeather()
            ui.removeCallbacks(weatherTick)
            ui.post(weatherTick)
            renderSettings(R.string.weather)
        },
        R.string.weather_units to Triple(getString(R.string.weather_units), if (unit == "f") "°F" else "°C") {
            val next = if (unit == "f") "c" else "f"
            prefs.edit().putString("wx_unit", next).putString("weather", if (weather == "off") "off" else next).apply()
            showWeather()
            renderSettings(R.string.weather_units)
        },
        R.string.weather_location to Triple(getString(R.string.weather_location), if (manualCity(prefs)) prefs.getString("geo_city", null) ?: "" else "Automatic") { pickCity() },
        R.string.screensaver to Triple(getString(R.string.screensaver), when {
            downloading -> getString(R.string.downloading_gallery)
            !galleryOn() -> screensaverName()
            aerialScreensaverOn() -> getString(R.string.aerial_views)
            else -> photoScreensaver()?.let { wallpaperName(it) } ?: getString(R.string.gallery)
        }) { pickScreensaver() },
        R.string.test_screensaver to Triple(getString(R.string.test_screensaver), "") { testScreensaver() },
        R.string.screensaver_timing to Triple(getString(R.string.screensaver_timing), screensaverDelayName()) { pickScreensaverDelay() },
        R.string.setup_home to Triple(getString(R.string.setup_home), "") { closeLauncherSettings(); startHomeSetup() },
        R.string.home_button to Triple(getString(R.string.home_button), toggle(homeServiceOn())) { toggleHomeButton() },
        R.string.smooth_volume to Triple(getString(R.string.smooth_volume), toggle(prefs.getBoolean("smooth_volume", false))) {
            prefs.edit().putBoolean("smooth_volume", !prefs.getBoolean("smooth_volume", false)).commit()
            HomeOverride.running?.applyKeyFilter()
            renderSettings(R.string.smooth_volume)
        },
        R.string.recent_previews to Triple(getString(R.string.recent_previews), toggle(prefs.getBoolean(HomeOverride.RECENT_PREVIEWS, false))) {
            if (prefs.getBoolean(HomeOverride.RECENT_PREVIEWS, false)) {
                prefs.edit().remove(HomeOverride.RECENT_PREVIEWS).apply()
                HomeOverride.running?.applyKeyFilter()
                RecentPreviews.clear(this)
                renderSettings(R.string.recent_previews)
            } else {
                homePopup(0, getString(R.string.recent_previews), getString(R.string.recent_previews_disclosure), null,
                    getString(R.string.recent_previews_enable) to {
                        prefs.edit().putBoolean(HomeOverride.RECENT_PREVIEWS, true).apply()
                        HomeOverride.running?.applyKeyFilter()
                        setupDialog?.dismiss()
                        renderSettings(R.string.recent_previews)
                    },
                    getString(R.string.cancel) to { setupDialog?.dismiss() })
            }
        },
        R.string.default_launcher to Triple(getString(R.string.default_launcher), if (isDefaultHome()) "Plume" else getString(R.string.press_to_set)) { makeDefaultHome() },
        R.string.updates to Triple(getString(R.string.updates), when {
            updating -> getString(R.string.updating)
            checking -> getString(R.string.checking)
            availableUpdate() != null -> getString(R.string.update_available_row, availableUpdate())
            notesUnseen() -> getString(R.string.whats_new_title, myVersion())
            else -> getString(R.string.up_to_date_row, myVersion())
        }) { showUpdates() },
        R.string.lock_layout to Triple(getString(R.string.lock_layout), toggle(lockOn())) {
            if (!lockOn()) return@Triple setLock()
            prefs.edit().remove("lock_pin").apply()
            renderSettings(R.string.lock_layout)
        },
    )
    for (p in placed) {
        rows[p.key] = Triple(p.state.title!!, p.state.labels.getOrNull(p.state.values.indexOf(p.value)) ?: p.value) { stepPlaced(p, 1) }
        steps[p.key] = { d -> stepPlaced(p, d) }
    }
    val headers = listOf(R.string.group_your_apps, R.string.group_look, R.string.group_arrangement)
    for (k in headers) rows[k] = page(getString(k)) {}
    // Cue's rows: most are switches that take effect at once.
    fun islRow(k: Int, pref: String, def: Boolean = true, after: () -> Unit = {}) = Triple(getString(k), toggle(isl.on(pref, def))) {
        prefs.edit().putBoolean(pref, !isl.on(pref, def)).apply()
        after()
        isl.show()
        renderSettings(k)
    }
    val wxAgain = { CueWeather.stop(); CueWeather.start(this) }
    rows[R.string.isl_on] = islRow(R.string.isl_on, "isl_on") {
        wxAgain()
        CueSports.start(this)
    }
    rows[R.string.isl_access] = Triple(getString(R.string.isl_access), accessValue(listenerOn(), listenerScreen())) {
        if (listenerOn() && !hasScreen(listenerScreen())) toast(getString(R.string.isl_access_on)) else openListenerAccess()
    }
    rows[R.string.isl_overlay_access] = Triple(getString(R.string.isl_overlay_access),
        if (overlayBlocked()) getString(R.string.isl_overlay_low) else accessValue(overlayOn(), overlayScreen())) {
        when {
            overlayBlocked() -> toast(getString(R.string.isl_overlay_low))
            overlayOn() && !hasScreen(overlayScreen()) -> toast(getString(R.string.isl_access_on))
            else -> openAccess(overlayScreen(), R.string.isl_overlay_access)
        }
    }
    // On only with the access too. Turning it on without access asks for it; onResume undoes a refusal.
    rows[R.string.isl_alert_time] = Triple(getString(R.string.isl_alert_time),
        getString(R.string.isl_seconds, prefs.getLong("isl_alert_ms", CUE_ALERT_MS) / 1000)) { steps[R.string.isl_alert_time]!!(1) }
    rows[R.string.isl_overlay] = Triple(getString(R.string.isl_overlay), toggle(isl.on("isl_overlay", false) && overlayOn())) {
        val on = isl.on("isl_overlay", false) && overlayOn()
        prefs.edit().putBoolean("isl_overlay", !on && !overlayBlocked()).apply()
        when {
            on || overlayOn() -> renderSettings(R.string.isl_overlay)
            overlayBlocked() -> toast(getString(R.string.isl_overlay_low))
            else -> openAccess(overlayScreen(), R.string.isl_overlay)
        }
    }
    rows[R.string.isl_music] = islRow(R.string.isl_music, "isl_music")
    rows[R.string.isl_idle] = Triple(getString(R.string.isl_idle), getString(CUE_IDLE_NAMES[CUE_IDLES.indexOf(prefs.getLong("isl_idle", CUE_IDLE_MS)).coerceAtLeast(0)])) {
        steps[R.string.isl_idle]!!(1)
    }
    rows[R.string.isl_timers] = Triple(getString(R.string.isl_timers), "›") { pickCueTimer() }
    rows[R.string.isl_alerts] = islRow(R.string.isl_alerts, "isl_alerts")
    rows[R.string.isl_privacy] = Triple(getString(R.string.isl_privacy),
        getString(CUE_PRIVACY_NAMES[CUE_PRIVACY.indexOf(prefs.getString("isl_alert_privacy", "app")).coerceAtLeast(0)])) { steps[R.string.isl_privacy]!!(1) }
    rows[R.string.isl_alert_apps] = Triple(getString(R.string.isl_alert_apps), prefs.getStringSet("isl_alert_seen", emptySet())!!.let { seen ->
        val off = prefs.getStringSet("isl_alert_off", emptySet())!!.count { it in seen }
        if (seen.isEmpty()) "" else if (off == 0) getString(R.string.all_on) else getString(R.string.n_off, off)
    }) { pickAlertApps() }
    rows[R.string.isl_sports] = islRow(R.string.isl_sports, "isl_sports") { CueSports.start(this) }
    // Everything about games on one page: the picks, where to pick them, your teams and how many fit.
    rows[R.string.isl_games] = Triple(getString(R.string.isl_games), CueSports.pinned(this).size.let { if (it == 0) "›" else getString(R.string.isl_n_pinned, it) }) { pickGames() }
    rows[R.string.isl_wx_rain_row] = islRow(R.string.isl_wx_rain_row, "isl_wx_rain", def = false, after = wxAgain)
    rows[R.string.isl_update_row] = islRow(R.string.isl_update_row, "isl_update")
    for (k in listOf(R.string.sort_apps, R.string.weather_units)) steps[k] = { rows[k]!!.third() }
    // Like the layout: behind the PIN. unlock() closes the panel after the PIN, so open it again.
    rows[R.string.section_keys] = page(getString(R.string.section_keys), "${keysSummary()}  ›") {
        unlock(back = { renderSettings(R.string.section_keys) }) {
            if (settingsScrim.visibility != View.VISIBLE) showPanel()
            pickKeys()
        }
    }
    val on = { b: Boolean -> getString(if (b) R.string.on else R.string.off) }
    val uses = homePack.layout.uses()
    val hasApps = component(Component.APPS) != null
    val readsIconStyle = readsSharedRow(R.string.icon_style)
    val readsRowSize = readsSharedRow(R.string.row_size)
    // The wallpaper has its own page of pictures; the photo timer and the shows sources live there too.
    if (at in WALLPAPER_KEYS) return pickWallpaper(dark)
    // In the order things sit on the home screen, top to bottom, then the TV itself.
    // A floating panel is a plain list: every row is one line with the picked value alone, and what a row is for stands
    // under the small Home.
    val plain = homePack.floatSettings
    val ownRows = listOfNotNull(R.string.theme_settings.takeIf { homePack.states.settings().isNotEmpty() }, R.string.theme_pack)
    val placedAt = placed.associateBy { it.key }
    val own = { name: String -> placed.firstOrNull { it.state.name == name }?.key }
    val appRow = if (hasApps) listOfNotNull(R.string.group_your_apps, R.string.edit_apps_row, R.string.apps_in_row, R.string.auto_add_apps, R.string.sort_apps,
        R.string.group_look, R.string.icon_style, R.string.icon_pack, own("shape"), R.string.row_size, own("spacing"), own("focus"), R.string.app_names.takeIf { !uses.appsName },
        R.string.group_arrangement, own("rows"), R.string.app_rows, R.string.row_position)
    else listOfNotNull(R.string.icon_style.takeIf { readsIconStyle }, R.string.row_size.takeIf { readsRowSize })
    val appHeader = (if (hasApps) listOf(R.string.apps_in_row, R.string.row_position) else appRow).joinToString(" · ") { rows[it]!!.second }
    val sections = listOf(
        Triple(R.string.section_theme, packName, if (plain) emptyList() else
            listOfNotNull(R.string.theme_pack, own("layout"), if (settingsPlaced()) R.string.theme_reset else R.string.theme_settings.takeIf { it in ownRows })),
        Triple(R.string.section_style, "${rows[R.string.theme]!!.second} · $glassShown",
            listOfNotNull(R.string.theme, R.string.glass, R.string.app_animations.takeIf { uses.apps }, R.string.edit_top_bar.takeIf { component(Component.TOP_BAR) != null && editable(Prop.TOP_ORDER) })),
        Triple(R.string.section_app_row, appHeader, appRow),
        // "When hidden" only means something once the row can hide.
        Triple(R.string.bottom_row, "${homeCards.rowName()} · ${rows[R.string.show_row]!!.second}", bottomKeys.filter { it != R.string.apps_when_hidden || homeCards.rowShow() != "always" }),
        Triple(R.string.section_clock_weather, if (weather == "off") on(false) else "${rows[R.string.weather_units]!!.second} · ${prefs.getString("geo_city", null) ?: rows[R.string.weather_location]!!.second}",
            listOfNotNull(
                own("clockLook"), own("clockPos"),
                R.string.clock_style.takeIf { uses.clock || readsSharedRow(R.string.clock_style) },
                R.string.clock_size.takeIf { uses.clock || readsSharedRow(R.string.clock_size) },
                R.string.date_format.takeIf { uses.formats() }, R.string.time_format.takeIf { uses.formats() },
            ) + (if (uses.weatherRows()) listOfNotNull(R.string.weather, R.string.weather_units.takeIf { weather != "off" }, R.string.weather_location.takeIf { weather != "off" }) else emptyList())),
        Triple(R.string.isl_section, on(isl.on("isl_on")), if (!isl.on("isl_on")) listOf(R.string.isl_on, R.string.isl_timers)
            else listOfNotNull(R.string.isl_on, R.string.isl_access.takeIf { !listenerOn() }, // what Cue lacks comes first, what it has last
                R.string.isl_music, R.string.isl_idle.takeIf { isl.on("isl_music") }, R.string.isl_timers,
                R.string.isl_alerts, R.string.isl_privacy.takeIf { isl.on("isl_alerts") }, R.string.isl_alert_apps.takeIf { isl.on("isl_alerts") },
                R.string.isl_overlay.takeIf { isl.on("isl_alerts") },
                R.string.isl_alert_time.takeIf { isl.on("isl_alerts") },
                R.string.isl_sports, R.string.isl_games.takeIf { isl.on("isl_sports") },
                R.string.isl_wx_rain_row,
                R.string.isl_update_row,
                R.string.isl_access.takeIf { listenerOn() }, R.string.isl_overlay_access)),
        Triple(R.string.section_screensaver, rows[R.string.screensaver]!!.second, listOf(R.string.screensaver, R.string.test_screensaver, R.string.screensaver_timing)),
        // Home app is Android TV's own way (Google TV and Fire OS keep their home); Fire OS never passes keys to us, so no smooth volume there.
        Triple(R.string.section_remote_home, if (homeSetUp()) getString(R.string.home_button) else on(false),
            listOfNotNull(R.string.home_button, R.string.default_launcher.takeIf { !googleTv() && !fireTv() }, R.string.smooth_volume.takeIf { !fireTv() },
                R.string.recent_previews.takeIf { Build.VERSION.SDK_INT >= 30 && !fireTv() },
                R.string.section_keys, R.string.setup_home)),
    )
    val section = sections.firstOrNull { at in it.third && showPropertyRow(at) }
    if (section != null) {
        lastSettings = section.first
        // A heading shows only over rows of its own; a floating panel has none.
        val keys = section.third.filter(::showPropertyRow).let { all ->
            all.filterIndexed { i, k -> k !in headers || !plain && all.getOrNull(i + 1).let { it != null && it !in headers } }
        }
        // What Auto does today, and that Clear needs a still picture (see GlassLook.active), go in those rows' help.
        val help = { k: Int ->
            when {
                k == R.string.theme && theme == "auto" -> autoNote()
                k == R.string.theme_pack -> getString(R.string.help_themes)
                k == R.string.theme && theme == "wallpaper" -> getString(R.string.help_theme_wallpaper)
                k == R.string.glass && glassSpec() == CLEAR && currentWallpaper().startsWith("video:") -> getString(R.string.glass_clear_video)
                // Fire OS never passes the Home key to Plume, so it can't see a double press there.
                k == R.string.home_button && fireTv() -> getString(R.string.help_home_button_fire)
                k in CUE_WX_ROWS && !prefs.contains("geo_lat") -> getString(R.string.isl_wx_needs_place)
                else -> ROW_HELP[k]?.let { getString(it) } ?: placedAt[k]?.state?.help
            }
        }
        // Choices show side by side (or under the title when long); the row's value is the picked one's name.
        val choices = mapOf(
            R.string.theme to listOf(R.string.theme_light to R.drawable.ms_light_mode, R.string.theme_dark to R.drawable.ms_dark_mode,
                R.string.theme_wallpaper to R.drawable.ms_wallpaper, R.string.theme_auto to R.drawable.ms_routine).map { (s, i) -> getString(s) to i },
            R.string.glass to listOfNotNull(R.string.off, R.string.glass_frosted, R.string.glass_clear.takeIf { CLEAR in glassSpecs }).map { getString(it) to null },
            R.string.sort_apps to listOf(R.string.manual, R.string.most_used).map { getString(it) to null },
            R.string.app_names to listOf(R.string.on_focus, R.string.always, R.string.never).map { getString(it) to null },
            R.string.row_size to sizes.map { getString(ROW_SIZES.getValue(it).first) to null },
            R.string.app_rows to listOf(getString(R.string.all), "1", "2", "3", "4").map { it to null },
            R.string.row_position to ROW_ALIGN.values.map { getString(it.first) to null },
            R.string.show_row to ROW_SHOW.values.map { getString(it) to null },
            R.string.apps_when_hidden to listOf(R.string.stays_put, R.string.moves_down).map { getString(it) to null },
            R.string.show_icons to listOf(R.string.monochrome, R.string.colour).map { getString(it) to null },
            R.string.weather_units to listOf("°C" to null, "°F" to null),
            R.string.isl_idle to CUE_IDLE_NAMES.map { getString(it) to null },
            R.string.isl_alert_time to CUE_ALERT_TIMES.map { getString(R.string.isl_seconds, it / 1000) to null },
            R.string.isl_privacy to CUE_PRIVACY_NAMES.map { getString(it) to null },
            R.string.clock_style to CLOCK_STYLES.values.map { getString(it) to null },
            R.string.clock_size to CLOCK_SIZES.values.map { getString(it) to null },
        ) + placed.associate { p -> p.key to p.state.labels.map { it to null } }
        val styles = keys.map { k ->
            if (k in headers) return@map RowStyle(header = true)
            val cost = k == R.string.smooth_volume && prefs.getBoolean("smooth_volume", false)
            val volumeNote = if (prefs.getBoolean(HomeOverride.RECENT_PREVIEWS, false) && Build.VERSION.SDK_INT >= 30)
                R.string.smooth_volume_preview_pause else R.string.smooth_volume_cost
            RowStyle(ROW_ICONS[k] ?: placedAt[k]?.icon, sub = if (cost) getString(volumeNote) else null, choices = choices[k].takeIf { !plain },
                help = help(k), area = SECTION_AREAS[section.first], art = (ROW_ART[k] ?: placedAt[k]?.art).takeIf { !plain },
                enabled = k != R.string.theme_reset || canReset(homePack.states, homePack.values),
                // Without the adb permission, Home opens Plume is switched on in Android's Accessibility screen.
                ext = k == R.string.home_button && !homeServiceOn() && checkSelfPermission(WRITE_SECURE) != PackageManager.PERMISSION_GRANTED)
        }
        return showPage(getString(section.first), keys.map { rows[it]!! }, keys.indexOf(at), steps = keys.map { steps[it] }, styles = styles,
            crumb = getString(R.string.plume_settings)) {
            renderSettings(section.first)
        }
    }
    val sectionRow = { key: Int ->
        val (k, value, keys) = sections.first { it.first == key }
        Triple(k, page(getString(k), "›") { renderSettings(keys.first(::showPropertyRow)) }, RowStyle(SECTION_ICONS[k], value.takeIf { !plain }, help = ROW_HELP[k]?.let { getString(it) }, area = SECTION_AREAS[k]))
    }
    val group = { text: Int -> Triple(-1, page(getString(text)) {}, RowStyle(header = true)) }
    val wall = currentWallpaper()
    // Until Home opens Plume one way or the other, a card on top leads to the setup; not after Home was turned off on purpose.
    val top = listOfNotNull(if (homeSetUp() || prefs.getBoolean("home_off", false)) null
            else Triple(R.string.finish_setup, page(getString(R.string.finish_setup), "›") { closeLauncherSettings(); startHomeSetup() },
                RowStyle(R.drawable.ms_home, getString(R.string.finish_setup_value), help = getString(R.string.help_finish_setup)))) +
        Triple(WALLPAPER_CARD, page(getString(R.string.wallpaper), wallpaperName(wall)) { pickWallpaper(dark) },
            RowStyle(R.drawable.ms_wallpaper, thumb = (wall to dark).takeIf { !plain }, help = getString(R.string.help_wallpaper), area = AREA_ALL, hero = !plain)) +
        (if (!plain) listOf(sectionRow(R.string.section_theme)) else ownRows.map { k ->
            Triple(k, page(rows[k]!!.first, "›", rows[k]!!.third), RowStyle(ROW_ICONS[k], help = getString(if (k == R.string.theme_pack) R.string.help_themes else R.string.help_theme_settings), area = AREA_ALL))
        }) +
        group(R.string.group_home_screen) +
        listOfNotNull(
            R.string.section_style,
            R.string.section_app_row.takeIf { hasApps || readsIconStyle || readsRowSize },
            R.string.bottom_row.takeIf { component(Component.CARDS) != null },
            R.string.section_clock_weather.takeIf { uses.clockSection() || readsSharedRow(R.string.clock_size) || readsSharedRow(R.string.clock_style) },
            R.string.isl_section, R.string.section_screensaver,
        ).map(sectionRow) +
        group(R.string.group_tv) +
        sectionRow(R.string.section_remote_home) +
        Triple(R.string.lock_layout, rows[R.string.lock_layout]!!, RowStyle(R.drawable.ms_lock, help = getString(R.string.lock_note))) +
        Triple(R.string.backup, page(getString(R.string.backup), "›") { showBackup() },
            RowStyle(R.drawable.ms_folder, help = getString(R.string.help_backup))) +
        Triple(R.string.updates, rows[R.string.updates]!!.let { (t, _, a) -> page(t, "›", a) },
            RowStyle(R.drawable.ms_system_update, rows[R.string.updates]!!.second.takeIf { !plain }, help = getString(R.string.help_updates))) +
        Triple(R.string.licences, page(getString(R.string.licences), "›") { showLicences() },
            RowStyle(R.drawable.ms_code, help = getString(R.string.help_licences))) +
        listOfNotNull(if (applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE == 0) null
            else Triple(R.string.preview_home_setup, page(getString(R.string.preview_home_setup)) { closeLauncherSettings(); previewHomeSetup() },
                RowStyle(R.drawable.ms_code)))
    lastSettings = 0
    val shown = if (plain) top.filter { !it.third.header } else top
    showPage(getString(R.string.plume_settings), shown.map { it.second }, maxOf(0, shown.indexOfFirst { it.first == at }), styles = shown.map { it.third }, back = null)
}

/** What Auto does here today, under Wallpaper & theme. Times in the TV's 12- or 24-hour format. */
internal fun MainActivity.autoNote(): String {
    val time = DateFormat.getTimeFormat(this)
    val place = sunPlace(prefs) ?: return getString(R.string.auto_note_clock,
        time.format(Calendar.getInstance().apply { set(Calendar.HOUR_OF_DAY, 7); set(Calendar.MINUTE, 0) }.time),
        time.format(Calendar.getInstance().apply { set(Calendar.HOUR_OF_DAY, 19); set(Calendar.MINUTE, 0) }.time))
    val city = prefs.getString("geo_city", null).orEmpty().ifEmpty { getString(R.string.your_area) }
    // Today's noon, not now: just after midnight, now's nearest sun day is still yesterday's.
    val noon = Calendar.getInstance().apply { set(Calendar.HOUR_OF_DAY, 12); set(Calendar.MINUTE, 0) }.timeInMillis
    return when (val d = Sun.day(place.first, place.second, noon)) {
        Sun.Day.AlwaysUp -> getString(R.string.auto_note_up, city)
        Sun.Day.AlwaysDown -> getString(R.string.auto_note_down, city)
        is Sun.Day.Times -> getString(R.string.auto_note_sun, city, time.format(Date(d.rise)), time.format(Date(d.set)))
    }
}

// Pages inside the settings panel (wallpaper list, app toggles…) instead of system dialogs, so they
// match Plume's look. Back goes up one page; from the main list it closes the panel.

internal fun MainActivity.page(title: String, value: String = "", action: () -> Unit) = Triple(title, value, action)

internal fun MainActivity.showPage(title: String, rows: List<Triple<String, String, () -> Unit>>, focus: Int = 0, top: View? = null,
                     steps: List<((Int) -> Unit)?> = emptyList(), styles: List<RowStyle?> = emptyList(), crumb: String? = null,
                     back: (() -> Unit)?) {
    pageExit?.invoke()
    pageExit = null
    pageBack = back
    // Deeper pages slide in from the right, ones already visited (Back) from the left; a redraw of the same page stays put.
    // With the crumb, so a section and a page inside it with the same name (Screensaver) count as two pages.
    val key = "$crumb › $title"
    val dir = when {
        pages.lastOrNull() == key -> 0
        key in pages -> -1.also { while (pages.last() != key) pages.removeAt(pages.size - 1) }
        else -> (if (pages.isEmpty()) 0 else 1).also { pages.add(key) }
    }
    if (dir != 0) for (v in listOf<View>(settingsList, findViewById(R.id.settingsTitle), findViewById(R.id.settingsCrumb))) {
        v.translationX = dp(32) * dir.toFloat()
        v.alpha = 0f
        v.animate().translationX(0f).alpha(1f).setDuration(200).setInterpolator(DECELERATE).start()
    }
    findViewById<TextView>(R.id.settingsTitle).text = title
    findViewById<TextView>(R.id.settingsCrumb).apply {
        text = crumb?.let { "$it  ›" }
        visibility = if (crumb == null || homePack.floatSettings) View.GONE else View.VISIBLE
    }
    findViewById<TextView>(R.id.settingsHelp).setLines(if (back == null) 2 else 3)
    showHelp(null)
    wide?.tell("", null) // the row that takes focus says its own
    settingsList.removeAllViews()
    pendingSettingsFocus = null
    top?.let { settingsList.addView(it) }
    val first = settingsList.childCount
    rows.forEachIndexed { i, (name, value, action) ->
        val style = styles.getOrNull(i)
        settingsList.addView(settingsRow(name, value, steps.getOrNull(i), style, action),
            LinearLayout.LayoutParams(MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { if (style?.header != true) topMargin = dp(if (homePack.floatSettings) 2 else 4) })
    }
    (settingsList.parent as View).scrollTo(0, 0)
    if (rows.isEmpty()) return // a page that's all [top], like the PIN boxes, focuses itself
    val added = (first until settingsList.childCount).map { settingsList.getChildAt(it) }
    val focusables = added.filter { it.isFocusable }
    if (focusables.isEmpty()) return
    // Focus stops at both ends. A page with a field above its rows points the first one's Up at it.
    focusables.first().let { it.nextFocusUpId = it.id }
    focusables.last().let { it.nextFocusDownId = it.id }
    val target = added.drop(focus.coerceIn(0, rows.size - 1)).firstOrNull { it.isFocusable } ?: focusables.first()
    pendingSettingsFocus = target
    target.requestFocus()
    target.post { restoreSettingsFocus() } // framework default focus can override the first request
}

/** Re-asserts the pending row focus when the framework moved it (for example after a recreate). */
internal fun MainActivity.restoreSettingsFocus() {
    val target = pendingSettingsFocus ?: return
    if (settingsScrim.visibility != View.VISIBLE || target.parent !== settingsList) {
        pendingSettingsFocus = null
        return
    }
    if (currentFocus !== target) target.requestFocus()
}
