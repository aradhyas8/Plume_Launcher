package dev.plume.home

import dev.plume.theme.Prop
import dev.plume.MainActivity.Companion.CLOCK_STYLES
import dev.plume.MainActivity.Companion.CLOCK_SIZES
import android.content.SharedPreferences
import android.graphics.Color
import android.graphics.Typeface
import android.view.View
import android.widget.TextClock
import android.widget.TextView
import dev.plume.MainActivity
import dev.plume.R
import dev.plume.home.ClockFormat
import dev.plume.home.Sun
import dev.plume.home.prefersDark
import dev.plume.home.rimCard
import dev.plume.home.sunPlace
import dev.plume.home.tile
import dev.plume.settings.refreshShared
import dev.plume.ui.GLASS_GREY
import dev.plume.ui.lookOf
import java.util.Calendar
import dev.plume.wallpaper.applyGlass
import dev.plume.wallpaper.glassLook

/** Light/dark from the launcher's theme setting; shared with the Gallery screensaver. Wallpaper: dark on a dark picture. */
internal fun prefersDark(prefs: SharedPreferences) = when (prefs.getString("theme", "light")) {
    "dark" -> true
    "wallpaper" -> prefs.getInt("glass_hue", GLASS_GREY).let { (it shr 16 and 0xFF) * 299 + (it shr 8 and 0xFF) * 587 + (it and 0xFF) * 114 } < 128_000
    "auto" -> autoDark(sunPlace(prefs), System.currentTimeMillis(), Calendar.getInstance().get(Calendar.HOUR_OF_DAY))
    else -> false
}

/** The weather's location (found or chosen), kept on the TV: Auto follows the sun there. Null until there is one. */
internal fun sunPlace(prefs: SharedPreferences) =
    if (prefs.contains("geo_lat")) prefs.getFloat("geo_lat", 0f).toDouble() to prefs.getFloat("geo_lon", 0f).toDouble() else null

/** Dark from sunset to sunrise at [place]; with no place, from 19:00 to 7:00 as before. */
internal fun autoDark(place: Pair<Double, Double>?, now: Long, hour: Int) =
    if (place == null) hour !in 7..18 else Sun.dark(place.first, place.second, now)

internal fun MainActivity.wantDark() = prefersDark(prefs)

/**
 * Light or dark for Home now: [wantDark], but what is open over Home (settings, All apps, a menu, a card, a move) keeps the mode its
 * views were made in, and Home changes when it closes. The wallpaper preview hides the settings, so there Home changes at once.
 */
internal fun MainActivity.modeNow() =
    if (settingsScrim.visibility == View.VISIBLE && wallPreview == null || allApps.visibility == View.VISIBLE ||
        activeMenu != null || setupDialog != null || homeApps.editing || homeTop.editing) dark else wantDark()

/** Home in the mode it should have now, on the same screen (see [applyGlass]); nothing to do in most calls. */
internal fun MainActivity.followMode() {
    val mode = modeNow() != dark
    // Settings rows update Home themselves; a wallpaper picked in the panel is applied when it closes, and the mode still follows.
    // All apps and an active edit stay as built until they close, as settings does: only the glass follows now.
    if (settingsScrim.visibility == View.VISIBLE || allApps.visibility == View.VISIBLE || homeApps.editing || homeTop.editing) {
        if (mode) applyGlass(); return
    }
    if (!refreshShared() && mode) applyGlass()
}

/** The clock's digits only: the date keeps the system font, which has every language's month names. */
internal fun MainActivity.clockFace(): Typeface = when (clockStyle()) {
    "bold" -> Typeface.create("sans-serif", Typeface.BOLD) // strong on busy wallpapers
    "serif" -> resources.getFont(R.font.clock_serif) // Fraunces, OFL
    else -> Typeface.create("sans-serif-light", Typeface.NORMAL)
}

internal fun MainActivity.clockStyle() = value(Prop.CLOCK_FACE).takeIf { it in CLOCK_STYLES } ?: Prop.CLOCK_FACE.classic

internal fun MainActivity.clockSize() = value(Prop.CLOCK_SIZE).toIntOrNull()?.takeIf { it in CLOCK_SIZES }
    ?: Prop.CLOCK_SIZE.classic.toInt()

internal fun MainActivity.clockPattern(format: ClockFormat) = prefs.getString(format.key, null)?.takeIf(format::accepts)

/** The time as the person set it, else the TV's 12 or 24 hours. */
internal fun MainActivity.timePattern(h24: Boolean) = clockPattern(ClockFormat.TIME) ?: if (h24) "HH:mm" else "h:mm"

internal fun MainActivity.datePattern() = clockPattern(ClockFormat.DATE) ?: "EEE d MMM"

internal fun MainActivity.applyClockFormats() {
    layout.clock.applyFormats(timePattern(false), timePattern(true), datePattern())
    parts?.changed("clock")
}

/** The one assignment of [look]: the mode and the glass on screen give every colour, and the theme its type and shape. */
internal fun MainActivity.applyTheme(mode: Boolean = modeNow()) {
    val next = lookOf(mode, glassLook(), homePack.style)
    if (next != look) { look = next; lookRev++ }
    layout.root?.setBackgroundColor(ground)
    wide?.dress()
    // With glass, the wallpaper and the frost behind the grid are the point of All apps: let them show.
    allApps.setBackgroundColor(if (recents.isOpen || look.glass.active != null || homePack.sheetApps) Color.TRANSPARENT else ground)
    layout.clock.applyType(clockSize(), clockFace())
    layout.clock.date?.textSize = look.type.dateSize.toFloat()
    layout.clock.weather?.textSize = look.type.weatherSize.toFloat()
    layout.clock.featured?.textSize = look.type.featuredSize.toFloat()
    layout.appsTitle?.textSize = look.type.appsTitleSize.toFloat()
    layout.watchTitle?.textSize = look.type.rowTitleSize.toFloat()
    layout.rowLabel?.textSize = look.type.tileLabelSize.toFloat()
    layout.groupRow?.let { row -> for (i in 0 until row.childCount) (row.getChildAt(i) as? TextView)?.textSize = look.type.tileLabelSize.toFloat() }
    applyClockFormats()
    for (v in layout.clock.inkViews + listOfNotNull(layout.appsTitle, layout.watchTitle, layout.allAppsTitle, layout.rowLabel)) v.setTextColor(fg)
    iconInk = fg
    for (v in topIcons()) paintTopIcon(v)
    layout.vpnIndicator?.setColorFilter(iconInk)
    watchInk = fg
    appsInk = fg
}
