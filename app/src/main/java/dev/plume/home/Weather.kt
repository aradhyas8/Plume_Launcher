package dev.plume.home

import android.content.SharedPreferences
import org.json.JSONObject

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
