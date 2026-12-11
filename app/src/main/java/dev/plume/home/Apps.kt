package dev.plume.home

import android.content.SharedPreferences
import dev.plume.MainActivity.Companion.HDMI

private val SET_TOP_WORDS = listOf("sky", "tivo", "xfinity", "comcast", "directv", "dish", "stb", "set-top", "settop", "cable", "satellite", "freesat", "freeview")
private val AUDIO_WORDS = listOf("soundbar", "sound bar", "sonos", "avr", "receiver", "home theater", "home theatre", "bose", "denon", "marantz", "onkyo", "yamaha", "harman", "jbl")

/**
 * Icon key for an HDMI tile, from its name: the CEC device name, or the name the user gave the input in TV
 * settings. Android doesn't give apps the CEC device type, so the name is all there is. One brand word covers
 * the family ("PlayStation" is PS3 to PS5). [named]: a CEC device, which is a player when nothing else matches.
 */
internal fun hdmiIcon(name: String, named: Boolean): String {
    val n = name.lowercase()
    return when {
        "playstation" in n -> "playstation"
        "xbox" in n -> "xbox"
        "nintendo" in n || "switch" in n -> "nintendoswitch"
        "apple tv" in n || "appletv" in n -> "appletv"
        "shield" in n -> "nvidia"
        "chromecast" in n || "google tv" in n -> "chromecast"
        SET_TOP_WORDS.any { it in n } -> "settop"
        named -> "playback"
        else -> "hdmi"
    }
}

/** Soundbars and AV receivers name themselves over CEC too, but there's nothing to switch to. */
internal fun isAudioDevice(name: String) = name.lowercase().let { n -> AUDIO_WORDS.any { it in n } }

/**
 * An app is in the home row unless it was taken out; it stays in All apps either way. An [extra] app starts out of
 * the row, so for it [hidden] lists the ones put in.
 */
internal fun inRow(pkg: String, hidden: Set<String>, extra: Boolean = false) = (pkg in hidden) == extra

/** A phone app the TV maker put on (no TV entry): All apps shows it only after Show mobile apps, the home row only when added. */
internal fun isExtraApp(tvEntry: Boolean, systemApp: Boolean) = !tvEntry && systemApp

/**
 * Before the Sources list, an input with a signal or a CEC name was in the row without a pin. Once, on the update,
 * pin every input that was in the row so that no tile goes away. [inputs]: the input key and whether it has no signal.
 */
internal fun pinsAfterSourcesUpdate(inputs: List<Pair<String, Boolean>>, hidden: Set<String>, pinned: Set<String>) =
    pinned + inputs.filter { (pkg, offline) -> pkg !in hidden && (!offline || pkg in pinned) }.map { it.first }

internal fun <T> preferTvApps(tv: List<T>, other: List<T>, pkg: (T) -> String) = (tv + other).distinctBy(pkg)

internal val DEFAULT_ORDER = listOf(
    "com.netflix.ninja",
    "com.stremio.one",
    "io.gh.reisxd.tizentube.cobalt",
    "com.google.android.youtube.tv",
    "com.amazon.amazonvideo.livingroom",
    "com.spotify.tv.android",
)

/** The row's order. [pkg] and [label] read an entry, so the order can be tested without an App. */
internal fun <T> sortApps(listed: List<T>, prefs: SharedPreferences, pkg: (T) -> String, label: (T) -> String): List<T> {
    // Streaming apps first by default, then alphabetical; manual order or usage overrides.
    val byDefault = compareBy<T> { DEFAULT_ORDER.indexOf(pkg(it)).let { i -> if (i < 0) Int.MAX_VALUE else i } }
        .thenBy { label(it).lowercase() }
    if (prefs.getString("sort", "manual") == "usage") {
        return listed.sortedWith(compareByDescending<T> { prefs.getInt("n_" + pkg(it), 0) }.then(byDefault))
    }
    val order = prefs.getString("order", "")!!.split(',')
    // An input just pinned goes first, so it's visible without scrolling.
    return listed.sortedWith(compareBy<T> {
        order.indexOf(pkg(it)).let { i -> if (i >= 0) i else if (pkg(it).startsWith(HDMI)) -1 else Int.MAX_VALUE }
    }.then(byDefault))
}
