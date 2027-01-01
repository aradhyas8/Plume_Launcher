package dev.plume.home

import android.app.ActivityOptions
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import android.media.tv.TvContract
import android.media.tv.TvInputInfo
import android.media.tv.TvInputManager
import android.net.Uri
import android.view.View
import android.widget.Toast
import dev.plume.R
import dev.plume.MainActivity
import dev.plume.MainActivity.Companion.HDMI
import dev.plume.allapps.clearTaskOnLaunch
import dev.plume.home.focusKey
import dev.plume.remote.Remap
import dev.plume.theme.AppGroup
import dev.plume.theme.ThemeFile
import java.lang.ref.WeakReference

private val TV_SETTINGS = setOf("com.android.settings", "com.android.tv.settings")
private val TV_SETTINGS_PREFIXES = listOf("com.amazon.android.settings", "com.amazon.tv.settings", "com.amazon.tv.quicksettings")
private val STOCK_HOME = setOf(
    "com.amazon.tv.launcher",
    "com.amazon.firehomestarter",
    "com.amazon.firelauncher",
    "com.google.android.tvlauncher",
    "com.google.android.apps.tv.launcherx",
)

/** The TV's own home, settings and quick-settings screens are not apps to launch from Plume. */
internal fun isTvShell(pkg: String, systemApp: Boolean, homeApp: Boolean) =
    pkg in TV_SETTINGS || pkg in STOCK_HOME || TV_SETTINGS_PREFIXES.any { pkg == it || pkg.startsWith("$it.") } || (systemApp && homeApp)

/** HDMI tile icons by hdmiIcon key: brand marks (Simple Icons, CC0), the rest from Material Symbols (Apache 2.0). */
private val HDMI_ICONS = mapOf(
    "playstation" to R.drawable.logo_playstation,
    "xbox" to R.drawable.logo_xbox,
    "nintendoswitch" to R.drawable.logo_nintendoswitch,
    "appletv" to R.drawable.logo_appletv,
    "nvidia" to R.drawable.logo_nvidia,
    "chromecast" to R.drawable.logo_chromecast,
    "settop" to R.drawable.ic_settop,
    "playback" to R.drawable.ic_playback,
    "hdmi" to R.drawable.ic_hdmi,
)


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

/** What Home shows of [sorted]: the apps [kept] on it, and with [all] after them the others that All apps [lists]. */
internal fun <T> rowApps(sorted: List<T>, all: Boolean, kept: (T) -> Boolean, lists: (T) -> Boolean, label: (T) -> String): List<T> {
    val (own, rest) = sorted.partition(kept)
    return if (all) own + sortAllApps(rest.filter(lists), label) else own
}

/** Whether new installs join the home row; on by default. */
internal fun autoAddApps(prefs: SharedPreferences) = prefs.getBoolean("auto_add_apps", true)

/**
 * The row_hidden value after a refresh: when [autoAdd] is off, non-extra packages that were not in [known] are
 * hidden so a new install stays in All apps only. Known apps keep their state; with no baseline ([known] null)
 * nothing is hidden.
 */
internal fun hideNewApps(hidden: Set<String>, known: Set<String>?, apps: List<Pair<String, Boolean>>, autoAdd: Boolean): Set<String> {
    if (known == null || autoAdd) return hidden
    return hidden + apps.filter { (pkg, extra) -> !extra && pkg !in known }.map { it.first }
}

/** Packages seen so far; a temporary launcher-entry removal must not make an existing app look new later. */
internal fun addKnownApps(known: Set<String>?, current: Set<String>): Set<String> =
    if (known == null) current else known + current

/** A phone app the TV maker put on (no TV entry): All apps shows it only after Show mobile apps, the home row only when added. A preinstalled browser is still a TV app. */
internal fun isExtraApp(tvEntry: Boolean, systemApp: Boolean, browser: Boolean = false) = !tvEntry && systemApp && !browser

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

private val APP_GROUP_PKG = Regex("[A-Za-z0-9_]+(?:\\.[A-Za-z0-9_]+)+")

/** Reads the `app_groups` preference text: `package=id` pairs separated by commas. Bad entries are ignored. */
internal fun appGroups(text: String?): Map<String, String> {
    if (text.isNullOrEmpty()) return emptyMap()
    val out = LinkedHashMap<String, String>()
    for (part in text.split(',')) {
        val at = part.indexOf('=')
        if (at <= 0 || at == part.length - 1) continue
        val pkg = part.substring(0, at)
        val id = part.substring(at + 1)
        if (APP_GROUP_PKG.matches(pkg) && ThemeFile.ID.matches(id)) out[pkg] = id
    }
    return out
}

/** The `app_groups` preference text for [groups]. */
internal fun appGroupsText(groups: Map<String, String>): String =
    groups.entries.joinToString(",") { "${it.key}=${it.value}" }

/** The group id of [pkg]: null for an input, no group, or an id the theme does not have. */
internal fun appGroupOf(pkg: String, groups: List<AppGroup>, assigned: Map<String, String>): String? {
    if (pkg.startsWith(HDMI)) return null
    return assigned[pkg]?.takeIf { id -> groups.any { it.id == id } }
}

/** [sorted] ordered by the theme's [groups], then apps without a group; the order inside each group stays. */
internal fun <T> sortByGroups(sorted: List<T>, groups: List<AppGroup>, assigned: Map<String, String>, pkg: (T) -> String): List<T> {
    if (groups.isEmpty()) return sorted
    fun groupOf(app: T) = appGroupOf(pkg(app), groups, assigned)
    return groups.flatMap { group -> sorted.filter { groupOf(it) == group.id } } + sorted.filter { groupOf(it) == null }
}

/** All apps' order: alphabetical by label, ignoring case. */
internal fun <T> sortAllApps(listed: List<T>, label: (T) -> String): List<T> =
    listed.sortedWith(compareBy<T> { label(it).lowercase() })

/**
 * An app's icon is loaded once, but not held: the mono mark and the accent colour are made from it and kept, and a
 * tile that shows the icon holds its own copy, so ~20 launcher icons (up to a megabyte each) need not stay in memory.
 * If the garbage collector took it before it was needed, [load] brings it back.
 * [offline]: an HDMI port with no signal right now (the Sources list says so).
 */
internal class App(val pkg: String, val label: String, val launch: Intent, icon: Drawable, val offline: Boolean = false,
                  private val load: (() -> Drawable)? = null, val extra: Boolean = false) {
    private val strong = if (load == null) icon else null // our own drawables (HDMI marks) are tiny and have no loader
    private var weak = java.lang.ref.WeakReference(icon)
    val icon: Drawable get() = strong ?: weak.get() ?: load!!().also { weak = java.lang.ref.WeakReference(it) }
}

/**
 * Whether a package broadcast can change what Home lists. A component toggle ([Intent.ACTION_PACKAGE_CHANGED])
 * in a package Home neither lists nor could launch changes nothing: Play services sends many of these after
 * boot, and each one used to rebuild every app tile. Install, update and removal always count, and so does
 * any change while a load is in flight ([loading]): that load may already hold the package Home does not list yet.
 */
internal fun changesAppList(action: String?, pkg: String?, known: Boolean, loading: Boolean, launchable: () -> Boolean) =
    action != Intent.ACTION_PACKAGE_CHANGED || pkg == null || known || loading || launchable()

/** Whether [pkg] has an activity [loadApps] would list. */
internal fun hasLauncherEntry(pm: PackageManager, pkg: String) =
    listOf(Intent.CATEGORY_LEANBACK_LAUNCHER, Intent.CATEGORY_LAUNCHER).any { category ->
        pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(category).setPackage(pkg), 0).isNotEmpty()
    }

internal fun loadApps(pm: PackageManager, self: String): List<App> {
    fun query(category: String) = pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(category), 0)
        .map { it.activityInfo to category }
    val home = pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), 0)
        .map { it.activityInfo.packageName }.toSet()
    val browsers = pm.queryIntentActivities(Intent(Intent.ACTION_VIEW, Uri.parse("https://example.com")), 0)
        .map { it.activityInfo.packageName }.toSet()
    return preferTvApps(query(Intent.CATEGORY_LEANBACK_LAUNCHER), query(Intent.CATEGORY_LAUNCHER)) { it.first.packageName }
        .filter { (a, _) ->
            val system = a.applicationInfo.flags and ApplicationInfo.FLAG_SYSTEM != 0
            a.packageName != self && !isTvShell(a.packageName, system, a.packageName in home)
        }
        .map { (a, category) ->
            val system = a.applicationInfo.flags and ApplicationInfo.FLAG_SYSTEM != 0
            App(
                a.packageName,
                a.loadLabel(pm).toString(),
                Intent(Intent.ACTION_MAIN).addCategory(category)
                    .setComponent(ComponentName(a.packageName, a.name)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                a.loadIcon(pm),
                load = { a.loadIcon(pm) },
                extra = isExtraApp(category == Intent.CATEGORY_LEANBACK_LAUNCHER, system, a.packageName in browsers),
            )
        }
}

/**
 * One entry per HDMI port, keyed by the port's input id. A device that names itself over CEC (the PS5 shows up
 * as "PlayStation 5") takes over its port's entry; it's listed while asleep too, and opening it wakes it.
 * A port without one is named as in TV settings ("HDMI 2") and says so when it has no signal.
 */
internal fun hdmiInputs(context: Context): List<App> = try {
    val tv = context.getSystemService(TvInputManager::class.java)
    val inputs = tv.tvInputList.filter { it.type == TvInputInfo.TYPE_HDMI && !it.isHidden(context) }
    val devices = inputs.filter { it.parentId != null }
    val audio = devices.filter { isAudioDevice(it.loadLabel(context).toString()) }.map { it.parentId }.toSet()
    // Devices first, so distinctBy keeps the device over its port.
    (devices + inputs.filter { it.parentId == null }).filter { (it.parentId ?: it.id) !in audio }.map { input ->
        val port = input.parentId ?: input.id
        val named = input.parentId != null
        val label = (if (named) input.loadLabel(context) else input.loadCustomLabel(context) ?: input.loadLabel(context)).toString()
        App(
            HDMI + port,
            label,
            Intent(Intent.ACTION_VIEW, TvContract.buildChannelUriForPassthroughInput(port)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            context.getDrawable(HDMI_ICONS[hdmiIcon(label, named)]!!)!!,
            offline = !named && tv.getInputState(port) != TvInputManager.INPUT_STATE_CONNECTED,
        )
    }.distinctBy { it.pkg }
} catch (e: Exception) {
    emptyList()
}

/** An app's name: from the app list when it is loaded, else from the package manager (null when the app is not there). */
internal fun appName(pm: PackageManager, label: Map<String, String>, p: String): String? = label[p] ?: try {
    pm.getApplicationLabel(pm.getApplicationInfo(p, 0)).toString()
} catch (e: PackageManager.NameNotFoundException) { null }

/**
 * A card's link, opened by the app that published the card ([pkg]) when that app takes it: Android gives a web link
 * that names no app to the browser. Unchanged when the link names its app, or the publisher has no screen for it.
 */
internal fun Intent.inPublisher(pkg: String?, pm: PackageManager): Intent {
    if (pkg == null || component != null || `package` != null || selector != null) return this
    val screen = pm.queryIntentActivities(Intent(this).setPackage(pkg), PackageManager.MATCH_DEFAULT_ONLY).map { it.activityInfo }
        .firstOrNull { it.exported && it.permission == null } ?: return this
    return Intent(this).setClassName(pkg, screen.name)
}

/**
 * Starts an app. With [from] and the animations on, the app opens out of that tile and the row settles
 * on return ([openedFrom] and [returnKey], both the activity's).
 */
internal fun MainActivity.startApp(intent: Intent, from: View?) {
    val source = from?.takeIf { homeApps.animationsOn() && it.isAttachedToWindow && it.width > 0 }
    val options = source?.let { ActivityOptions.makeScaleUpAnimation(it, 0, 0, it.width, it.height).toBundle() }
    try {
        startActivity(intent, options)
    } catch (_: SecurityException) {
        toast(getString(R.string.cant_open_app))
        return
    }
    openedFrom = source?.let { WeakReference(it) }
    returnKey = focusKey(from)
    appLaunchPending = true
}

/**
 * Opens an app from a tile or a list: the usage is counted, an HDMI port goes to the input player, and
 * anything else starts as [startApp] does.
 */
internal fun MainActivity.launch(app: App) {
    val clear = clearTaskOnLaunch(prefs.getLong("r_${app.pkg}", 0), prefs.getLong("t_${app.pkg}", 0))
    prefs.edit().putInt("n_" + app.pkg, prefs.getInt("n_" + app.pkg, 0) + 1).putLong("t_" + app.pkg, System.currentTimeMillis()).apply()
    if (prefs.getString("sort", "manual") == "usage") appsDirty = true
    // The tile (or a theme's list item) that was pressed, not one a remote key opened it from.
    val from = currentFocus?.takeIf { it.tag == app.pkg || (it.getTag(R.id.themePart) as? String)?.let(::itemKeyOf) == app.pkg }
    fun Intent.fresh() = if (clear) Intent(this).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK) else this
    try {
        if (app.pkg.startsWith(HDMI)) {
            Remap.openInput(this, app.pkg.removePrefix(HDMI))
            returnKey = focusKey(from)
            appLaunchPending = true
        } else startApp(app.launch.fresh(), from)
    } catch (e: Exception) {
        (packageManager.getLeanbackLaunchIntentForPackage(app.pkg) ?: packageManager.getLaunchIntentForPackage(app.pkg))?.let { startApp(it.fresh(), from) }
    }
}

/** HDMI inputs pinned to the home row by hand (hold OK in the Sources list): shown with or without a signal. */
internal fun MainActivity.pinnedInputs() = prefs.getStringSet("inputs_pinned", emptySet())!!

/** Pins or unpins an input and redraws the row it may be in. */
internal fun MainActivity.togglePin(src: App) {
    val pinned = pinnedInputs()
    val on = src.pkg !in pinned
    prefs.edit().putStringSet("inputs_pinned", if (on) pinned + src.pkg else pinned - src.pkg).apply()
    homeApps.renderApps()
    Toast.makeText(this, getString(if (on) R.string.input_added else R.string.input_removed), Toast.LENGTH_SHORT).show()
}
