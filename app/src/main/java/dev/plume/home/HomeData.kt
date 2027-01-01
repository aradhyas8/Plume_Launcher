package dev.plume.home

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.net.NetworkCapabilities
import android.text.format.DateFormat
import android.view.View
import android.view.ViewGroup
import dev.plume.MainActivity
import dev.plume.R
import dev.plume.cue.CueKind
import dev.plume.cue.CueTimers
import dev.plume.cue.cueClock
import dev.plume.cue.islFraction
import dev.plume.cue.mediaState
import dev.plume.theme.Node
import dev.plume.theme.Pack
import dev.plume.theme.Part

/** Everything the part's look depends on: live values, states and engine states. */
internal fun Part.names(): Set<String> {
    val sets = whens.map { it.set } + base
    val texts = sets.flatMap { listOfNotNull(it.text, it.src, it.value) } + listOfNotNull(label)
    val tests = whens.flatMap { it.tests.keys }
    val empty = if ("empty" in tests && source != null) listOf(source.storedName + ".count") else emptyList()
    return (texts.flatMap { it.live } + tests + empty).toSet()
}

/** The live values of the whole tree. A name with a dot is one, but an item's own come from its list. */
internal fun liveNames(node: Node): Set<String> =
    (node.part?.names().orEmpty() + node.covers.flatMap { it.tests.keys }).filterTo(HashSet()) { '.' in it && !it.startsWith("item.") } +
        node.children.flatMap { liveNames(it) } + node.item?.let { liveNames(it) }.orEmpty()

/** Every live value the theme reads, including All apps' own drawer item. */
internal fun Pack.liveNames(): Set<String> = liveNames(layout) + drawerItem?.let(::liveNames).orEmpty()

/** Whether [current] is the last of the show list [keys]: `lists.last`. */
internal fun listsLast(keys: List<String>, current: String?): String {
    val at = keys.indexOf(current)
    return (at >= 0 && at == keys.lastIndex).toString()
}

/** A time pattern's letters, without its quoted text. */
private fun letters(pattern: String) = pattern.replace(Regex("'[^']*'"), "")

/** Whether the clock's [pattern] counts 24 hours. */
internal fun hour24(pattern: String) = 'H' in letters(pattern)

/** Digit [at] of [time] ("0941"), 0 to 9 in every language so a theme can test it; a 12 hour clock has no first one before 10. */
internal fun clockDigit(time: String, at: Int, h24: Boolean): String? =
    time.getOrNull(at)?.let(Character::getNumericValue)?.takeUnless { at == 0 && !h24 && it == 0 }?.toString()

/**
 * How long until something shown changes: the minute for a [clock], the second when it shows [seconds], or the next
 * whole second of a running timer with [left] ms to go. Null: nothing moves. [CueTimers] ends a timer itself.
 */
internal fun nextTick(now: Long, clock: Boolean, seconds: Boolean, left: Long?, media: Boolean = false): Long? = listOfNotNull(
    if (seconds) 1000 - now % 1000 else if (clock) 60_000 - now % 60_000 else null,
    left?.takeIf { it > 0 }?.let { (it - 1) % 1000 + 1 },
    if (media) 1000 - now % 1000 else null,
).minOrNull()

/** `cue.state`: [open] is the big shape; an [alert] is Cue open by itself, for a moment, on something new. */
internal fun cueState(shown: Boolean, open: Boolean, alert: Boolean) = if (!shown) "none" else if (open) "open" else if (alert) "alert" else "rest"

/** `settings.area`: the part of Home that the focused setting changes. */
internal fun settingsArea(open: Boolean, area: Int?) = if (!open) "none" else when (area) {
    MainActivity.AREA_ALL -> "all"
    MainActivity.AREA_CLOCK -> "clock"
    MainActivity.AREA_APPS -> "apps"
    MainActivity.AREA_SHOWS -> "shows"
    else -> "other"
}

/** How many items a list shows from [total]: the same cap as [ItemList] renders. */
internal fun listItemCount(total: Int) = minOf(total, MAX_LIST_ITEMS)

/** The children a theme left showing: the only ones a count or a place in "2 of 5" may include. */
internal fun ViewGroup.shownChildren(): List<View> = (0 until childCount).map(::getChildAt).filter { it.visibility == View.VISIBLE }

/** Live values for theme parts. [used]: the live names in the pack, conditions too. */
internal class HomeData(val a: MainActivity, val used: Set<String>) {
    private val last = HashMap<String, String?>()
    /** By group ("apps", "inputs", "controls"): the tag of the item that had focus last. Its place is found when read: items may hide or move. */
    private val selected = HashMap<String, String>()

    fun select(group: String, tag: String) {
        selected[group] = tag
    }
    private val clock = used.any { it.startsWith("clock.") }
    private val timer = "timer.left" in used || "timer.progress" in used
    private val mediaProgress = "media.progress" in used
    private var on = false
    private val tick = Runnable { a.parts?.changed("clock", "timer", "media") }
    private val timeSet = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) = tick.run()
    }
    /** The timer lives in the prefs: heard there, it works in a theme without Cue too. */
    private val timerSet = SharedPreferences.OnSharedPreferenceChangeListener { _, key -> if (CueTimers.isTimer(key)) a.parts?.changed("timer") }

    /** Null = missing. An icon gives the number of its drawable: another number is another picture. */
    fun text(name: String): String? {
        if (name !in last) last[name] = read(name, System.currentTimeMillis())
        return last[name]
    }

    /** Reads [groups] again and gives the names that changed. */
    fun changed(groups: Array<out String>): Set<String> {
        val now = System.currentTimeMillis() // one time for all, or the hour and the minute could be from two minutes
        val names = used.filterTo(HashSet()) { name ->
            if (name.substringBefore('.') !in groups) return@filterTo false
            val next = read(name, now)
            (name !in last || last[name] != next).also { last[name] = next }
        }
        if ("clock" in groups || "timer" in groups || "media" in groups) schedule() // nothing else moves the next tick
        return names
    }

    /** weather.icon, network.icon, show.icon, "icon:<name>". */
    fun picture(name: String): Mark? {
        if (name == "show.icon") return a.homeCards.show?.let { a.homeCards.sourceMark(it.pkg) }
        val id = if (name.startsWith("icon:")) ICONS[name.removePrefix("icon:")] else text(name)?.toIntOrNull()
        return id?.let { a.getDrawable(it) }?.let { Mark(it, mono = true) }
    }

    private fun read(name: String, now: Long): String? = when (name) {
        "clock.time" -> DateFormat.format(pattern(), now).toString()
        "clock.date" -> DateFormat.format(a.datePattern(), now).toString()
        "clock.hour1" -> digit(0, now)
        "clock.hour2" -> digit(1, now)
        "clock.minute1" -> digit(2, now)
        "clock.minute2" -> digit(3, now)
        "weather.temp" -> a.weatherNow()?.temp
        "weather.text" -> a.weatherNow()?.word?.ifEmpty { null }
        "weather.icon" -> a.weatherNow()?.icon?.toString()
        "timer.left" -> CueTimers.timer(a.prefs, now)?.let { cueClock(it.left) }
        "timer.progress" -> CueTimers.timer(a.prefs, now)?.let { islFraction(it.left, it.total).toString() }
        "timer.running" -> (CueTimers.timer(a.prefs, now)?.running == true).toString()
        "timer.state" -> CueTimers.timer(a.prefs, now)?.state ?: "none"
        "media.title" -> a.isl.music?.title
        "media.artist" -> a.isl.music?.sub
        "media.state" -> mediaState(a.isl.music)
        "media.progress" -> if (a.isl.music != null) a.isl.musicProgress()?.toString() else null
        "media.cover" -> a.isl.music?.let { m -> m.image?.let { "${m.key}|${m.title}|${m.sub}|${System.identityHashCode(it)}" } }
        "network.connected" -> (a.netCaps != null).toString()
        "network.icon" -> networkIcon(a.netCaps).toString()
        "apps.count" -> count("apps").toString()
        "apps.row" -> a.homeApps.page.toString()
        "topBar.focused" -> focusedIcon()?.let { TopRow.TOP_KEYS[it.id] } ?: "none"
        "topBar.name" -> focusedIcon()?.contentDescription?.toString()
        "cue.state" -> a.isl.run { cueState(cueList.isNotEmpty(), cueWant ?: cueOpen, peekKey != null) }
        "settings.area" -> settingsArea(a.settingsScrim.visibility == View.VISIBLE && a.wallPreview == null && a.photoPreview == null, a.settingsArea)
        "menu.open" -> (a.activeMenu != null).toString()
        "inputs.count" -> count("inputs").toString()
        "inputs.names" -> a.sources.filter { !it.offline }.joinToString(", ") { it.label }.ifEmpty { null }
        "controls.count" -> count("controls").toString()
        "apps.selected", "inputs.selected", "controls.selected" -> name.substringBefore('.').let { group ->
            selected[group]?.let { place(group, it) }?.toString()
        }
        else -> if (name.startsWith("show")) show(name) else if (name.startsWith("lists.")) lists(name) else null
    }

    private fun focusedIcon() = a.homeTop.icons.values.firstOrNull(a::showsFocus)

    /** About the show the cards are on, and how many there are. */
    private fun show(name: String): String? {
        val cards = a.homeCards
        if (name == "shows.count") return cards.watchList.size.toString()
        val show = cards.show ?: return null
        return when (name) {
            "shows.selected" -> (cards.selected + 1).toString()
            "show.name" -> show.title
            "show.episode" -> show.episode
            "show.left" -> show.left
            "show.progress" -> show.share?.toString()
            "show.picture" -> show.picture
            "show.icon" -> "${show.pkg} ${cards.cwColour()}" // another text is another picture
            else -> null
        }
    }

    /** The show lists the user can switch between; none in one mixed row. */
    private fun lists(name: String): String? = when (name) {
        "lists.count" -> a.homeCards.cardSources.size.toString()
        "lists.selected" -> a.homeCards.run { cardSources.indexOfFirst { it.key == cardCurrent?.key } }.takeIf { it >= 0 }?.plus(1)?.toString()
        "lists.last" -> a.homeCards.run { listsLast(cardSources.map { it.key }, cardCurrent?.key) }
        else -> null
    }

    /** Items a theme hides are not counted. */
    private fun count(group: String): Int = when (group) {
        "apps" -> a.homeApps.host?.shownChildren()?.size ?: 0
        "inputs" -> list(group)?.count ?: listItemCount(a.sources.size)
        // ponytail: one number for all; the first controls list counts when a theme has two.
        else -> list(group)?.count ?: 0
    }

    private fun list(group: String) = a.parts?.lists?.firstOrNull { it.node.part?.source?.storedName == group }

    /** The place from 1 among the items shown, of the item with [tag]; null when it is hidden or gone. */
    private fun place(group: String, tag: String): Int? =
        if (group == "apps") a.homeApps.host?.shownChildren()?.indexOfFirst { it.tag == tag }?.takeIf { it >= 0 }?.plus(1)
        else a.parts?.lists?.firstOrNull { it.key == listKeyOf(tag) }?.placeOf(itemKeyOf(tag))

    private fun pattern() = a.timePattern(DateFormat.is24HourFormat(a))

    private fun digit(at: Int, now: Long): String? {
        val h24 = hour24(pattern())
        return clockDigit(DateFormat.format(if (h24) "HHmm" else "hhmm", now).toString(), at, h24)
    }

    /** Between here and [stop] one Handler callback runs, and only when a clock or a running timer is shown. */
    fun start() {
        if (on) return
        on = true
        if (clock || timer) a.registerReceiver(timeSet, IntentFilter(Intent.ACTION_TIME_CHANGED).apply { addAction(Intent.ACTION_TIMEZONE_CHANGED) })
        if (used.any { it.startsWith("timer.") }) a.prefs.registerOnSharedPreferenceChangeListener(timerSet)
        schedule()
    }

    fun stop() {
        if (!on) return
        on = false
        a.ui.removeCallbacks(tick)
        if (clock || timer) a.unregisterReceiver(timeSet)
        a.prefs.unregisterOnSharedPreferenceChangeListener(timerSet)
    }

    private fun schedule() {
        a.ui.removeCallbacks(tick)
        if (!on) return
        val now = System.currentTimeMillis()
        val left = if (timer) CueTimers.timer(a.prefs, now)?.takeIf { it.running }?.left else null
        val media = mediaProgress && a.isl.music?.kind == CueKind.MEDIA && a.parts?.shows("media.progress") == true
        nextTick(now, clock, "clock.time" in used && 's' in letters(pattern()), left, media)?.let { a.ui.postDelayed(tick, it) }
    }
}

internal fun networkIcon(caps: NetworkCapabilities?) =
    if (caps?.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) == true) R.drawable.ic_ethernet else R.drawable.ic_wifi

/** Icon names a theme may use, over existing drawables. */
internal val ICONS: Map<String, Int> = mapOf(
    "apps" to R.drawable.ic_apps, "history" to R.drawable.ic_history, "hdmi" to R.drawable.ic_hdmi,
    "inputs" to R.drawable.ic_sources, "timer" to R.drawable.ms_timer, "wifi" to R.drawable.ic_wifi,
    "ethernet" to R.drawable.ic_ethernet, "settings" to R.drawable.ic_settings, "tune" to R.drawable.ic_tune,
    "moon" to R.drawable.ms_dark_mode, "sun" to R.drawable.ms_light_mode, "home" to R.drawable.ms_home,
    "play" to R.drawable.ic_play, "pause" to R.drawable.ic_pause, "movie" to R.drawable.ms_movie,
    "tv" to R.drawable.ic_settop, "check" to R.drawable.ms_check, "left" to R.drawable.ms_chevron_left,
    "right" to R.drawable.ms_chevron_right, "palette" to R.drawable.ms_palette, "cloud" to R.drawable.ms_cloud_fill,
    "globe" to R.drawable.ms_public, "music" to R.drawable.ic_music_note, "volume" to R.drawable.ms_volume_up,
    "grid" to R.drawable.ms_apps, "carousel" to R.drawable.ms_view_carousel, "landscape" to R.drawable.ms_landscape,
    "previous" to R.drawable.ic_skip_previous, "next" to R.drawable.ic_skip_next, "stop" to R.drawable.ic_isl_stop,
)
