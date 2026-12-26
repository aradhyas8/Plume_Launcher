package dev.plume.home

import android.content.SharedPreferences
import dev.plume.MainActivity
import dev.plume.R
import dev.plume.cue.weatherIcon
import org.json.JSONObject

/** The last weather in the chosen unit: "21°", its word ("" for an unknown code) and its icon. */
internal class WeatherNow(val temp: String, val word: String, val icon: Int)

/** Null when weather is off or not read yet. */
internal fun MainActivity.weatherNow(): WeatherNow? {
    val unit = prefs.getString("weather", "off")
    if (unit == "off" || !prefs.contains("wx_temp")) return null
    val c = prefs.getFloat("wx_temp", 0f)
    val code = prefs.getInt("wx_code", 0)
    return WeatherNow("${Math.round(if (unit == "f") c * 9 / 5 + 32 else c)}°", weatherWord(code), weatherIcon(code, prefs.getBoolean("wx_day", true)))
}

/** The same WMO codes as icons. Clear and partly cloudy have a night version. */
/** WMO weather codes, as Open-Meteo reports them. */
private fun MainActivity.weatherWord(code: Int) = when (code) {
    0 -> getString(R.string.wx_clear)
    1, 2 -> getString(R.string.wx_partly_cloudy)
    3 -> getString(R.string.wx_cloudy)
    45, 48 -> getString(R.string.wx_fog)
    in 51..57 -> getString(R.string.wx_drizzle)
    in 61..67, in 80..82 -> getString(R.string.wx_rain)
    in 71..77, 85, 86 -> getString(R.string.wx_snow)
    in 95..99 -> getString(R.string.wx_thunderstorm)
    else -> ""
}

internal fun manualCity(prefs: SharedPreferences) = prefs.getBoolean("geo_manual", false)

/**
 * Reads the place from the IP (unless a city was picked, and at most every 6 hours), then the weather there, into prefs.
 * False when no place is known yet. [getJson] fetches a URL; it throws when the network fails.
 */
internal fun fetchWeather(prefs: SharedPreferences, getJson: (String) -> JSONObject): Boolean {
    if (!manualCity(prefs) && System.currentTimeMillis() - prefs.getLong("geo_time", 0) > 6 * 3600_000L) {
        val geo = getJson("https://ipwho.is/?fields=success,city,latitude,longitude")
        if (geo.optBoolean("success")) prefs.edit()
            .putString("geo_city", geo.getString("city"))
            .putFloat("geo_lat", geo.getDouble("latitude").toFloat())
            .putFloat("geo_lon", geo.getDouble("longitude").toFloat())
            .putLong("geo_time", System.currentTimeMillis()).apply()
    }
    if (!prefs.contains("geo_lat")) return false
    val now = getJson("https://api.open-meteo.com/v1/forecast?latitude=${prefs.getFloat("geo_lat", 0f)}" +
        "&longitude=${prefs.getFloat("geo_lon", 0f)}&current=temperature_2m,weather_code,is_day").getJSONObject("current")
    prefs.edit()
        .putFloat("wx_temp", now.getDouble("temperature_2m").toFloat())
        .putInt("wx_code", now.getInt("weather_code"))
        .putBoolean("wx_day", now.optInt("is_day", 1) == 1)
        .putLong("wx_time", System.currentTimeMillis()).apply()
    return true
}
