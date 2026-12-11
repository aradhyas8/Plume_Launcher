package dev.plume.home

import dev.plume.MainActivity.Companion.DARK_CARD_LIT
import dev.plume.MainActivity.Companion.DARK_BG
import dev.plume.MainActivity.Companion.DARK_CARD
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
import dev.plume.home.DARK_TEXT
import dev.plume.home.Sun
import dev.plume.home.keys
import dev.plume.home.prefersDark
import dev.plume.home.rimCard
import dev.plume.home.sunPlace
import dev.plume.home.tile
import dev.plume.ui.GLASS_GREY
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

/** The clock's digits only: the date keeps the system font, which has every language's month names. */
internal fun MainActivity.clockFace(): Typeface = when (prefs.getString("clock_style", "light")) {
    "bold" -> Typeface.create("sans-serif", Typeface.BOLD) // strong on busy wallpapers
    "serif" -> resources.getFont(R.font.clock_serif) // Fraunces, OFL
    else -> Typeface.create("sans-serif-light", Typeface.NORMAL)
}

internal fun MainActivity.clockSize() = CLOCK_SIZES.keys.first { it.toString() == prefs.getString("clock_size", "48") }

internal fun MainActivity.clockPattern(format: ClockFormat) = prefs.getString(format.key, null)?.takeIf(format::accepts)

internal fun MainActivity.applyClockFormats() {
    val time = clockPattern(ClockFormat.TIME)
    findViewById<TextClock>(R.id.clock).apply {
        format12Hour = time ?: "h:mm"
        format24Hour = time ?: "HH:mm"
    }
    val date = clockPattern(ClockFormat.DATE) ?: "EEE d MMM"
    findViewById<TextClock>(R.id.date).apply {
        format12Hour = date
        format24Hour = date
    }
}

internal fun MainActivity.applyTheme() {
    dark = wantDark()
    fg = if (dark) DARK_TEXT else 0xFF111214.toInt()
    // Without glass the cards are nearly solid, so Off looks clearly different from glass: dark ones are rimCard()s
    // at 90%, light ones grey at 94%, and focus lifts them to 95% and 100%.
    // Over a blur the light tiles need less colour of their own (43% at rest, 75% selected; Clear is lighter).
    val look = glassLook()
    val glassy = look.active
    // Glass tints with the wallpaper's own colour, and focus brightens a tile without filling it white.
    cardRest = if (dark) DARK_CARD else if (glassy != null) IntArray(2) { look.tile(lit = false) } else intArrayOf(0xF0E2E5E9.toInt(), 0xF0D8DCE1.toInt())
    cardLit = if (dark) DARK_CARD_LIT else if (glassy != null) IntArray(2) { look.tile(lit = true) } else intArrayOf(0xFFFFFFFF.toInt(), 0xFFFFFFFF.toInt())
    ground =if (dark) DARK_BG else 0xFFF3F5F7.toInt()
    findViewById<View>(R.id.root).setBackgroundColor(ground)
    // With glass, the wallpaper and the frost behind the grid are the point of All apps: let them show.
    allApps.setBackgroundColor(if (recents.isOpen || glassy != null) Color.TRANSPARENT else ground)
    findViewById<TextView>(R.id.clock).typeface = clockFace()
    findViewById<TextView>(R.id.clock).textSize = clockSize().toFloat()
    applyClockFormats()
    for (id in intArrayOf(R.id.clock, R.id.date, R.id.appsTitle, R.id.watchTitle, R.id.allAppsTitle, R.id.rowLabel, R.id.weather, R.id.featured)) {
        findViewById<TextView>(id).setTextColor(fg)
    }
    iconInk = fg
    for (v in topIcons()) v.setColorFilter(if (v.isFocused) fg else iconInk)
    watchInk = fg
    appsInk = fg
}
