package dev.plume.home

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
import dev.plume.theme.Option
import dev.plume.ui.GLASS_GREY
import dev.plume.ui.Look
import dev.plume.ui.lookOf
import java.util.Calendar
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

/** A pack that omits an option ignores that preference (plan 5.5); an unloaded pack keeps today's behaviour. */
internal fun MainActivity.option(o: dev.plume.theme.Option) = themeLoad.theme?.let { o in it.options } ?: true

/** The clock's digits only: the date keeps the system font, which has every language's month names. */
internal fun MainActivity.clockFace(): Typeface = when (
    if (themeLoad.theme?.options?.contains(Option.CLOCK_FACE) != false) prefs.getString("clock_style", "light")
    else look.type.clockFace
) {
    "bold" -> Typeface.create("sans-serif", Typeface.BOLD) // strong on busy wallpapers
    "serif" -> resources.getFont(R.font.clock_serif) // Fraunces, OFL
    else -> Typeface.create("sans-serif-light", Typeface.NORMAL)
}

internal fun MainActivity.clockSize() = if (themeLoad.theme?.options?.contains(Option.CLOCK_SIZE) != false)
    CLOCK_SIZES.keys.firstOrNull { it.toString() == prefs.getString("clock_size", "48") } ?: 48 else look.type.clockSize

internal fun MainActivity.clockPattern(format: ClockFormat) = prefs.getString(format.key, null)?.takeIf(format::accepts)

internal fun MainActivity.applyClockFormats() {
    val time = clockPattern(ClockFormat.TIME)
    val date = clockPattern(ClockFormat.DATE) ?: "EEE d MMM"
    layout.clock.applyFormats(time ?: "h:mm", time ?: "HH:mm", date)
}

/** The one assignment of [look]: the mode and the glass on screen give every colour, and the theme its type and shape. */
internal fun MainActivity.applyTheme(resolved: Look = lookOf(themeLoad.theme, wantDark(), glassLook())) {
    if (resolved != look) { look = resolved; lookRev++ }
    layout.root?.setBackgroundColor(ground)
    // With glass, the wallpaper and the frost behind the grid are the point of All apps: let them show.
    allApps.setBackgroundColor(if (recents.isOpen || look.glass.active != null) Color.TRANSPARENT else ground)
    layout.clock.applyType(clockSize(), clockFace())
    layout.clock.date?.textSize = look.type.dateSize.toFloat()
    layout.clock.weather?.textSize = look.type.weatherSize.toFloat()
    layout.clock.featured?.textSize = look.type.featuredSize.toFloat()
    layout.appsTitle?.apply {
        textSize = look.type.appsTitleSize.toFloat()
        typeface = when (look.type.appsTitleFace) {
            "light" -> Typeface.create("sans-serif-light", Typeface.NORMAL)
            "bold" -> Typeface.create("sans-serif", Typeface.BOLD)
            else -> Typeface.create("sans-serif-medium", Typeface.NORMAL)
        }
    }
    layout.watchTitle?.textSize = look.type.rowTitleSize.toFloat()
    layout.rowLabel?.textSize = look.type.tileLabelSize.toFloat()
    applyClockFormats()
    for (v in layout.clock.inkViews + listOfNotNull(layout.appsTitle, layout.watchTitle, layout.allAppsTitle, layout.rowLabel)) v.setTextColor(fg)
    iconInk = fg
    for (v in topIcons()) v.setColorFilter(if (v.isFocused) fg else iconInk)
    watchInk = fg
    appsInk = fg
}
