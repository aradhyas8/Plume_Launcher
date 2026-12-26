package dev.plume.home

import android.content.Context
import android.content.SharedPreferences
import android.media.tv.TvContract
import android.net.Uri
import dev.plume.MainActivity.Companion.WATCH_NEXT
import dev.plume.R
import dev.plume.wallpaper.ShowsWall

internal const val PER_APP = 3 // Continue Watching items per app ahead of the rest
internal const val ROW_CARDS = 20 // the most cards a row holds

/**
 * [group]: what shares the front places in Continue Watching, the app or, for an app channel, that channel.
 * [sub] is [episode] and [left] in one line, for the card; a theme can show them apart.
 */
internal class Prog(val title: String, val sub: String, val progress: Int, val image: String?, val intent: String?, val pkg: String?,
                    val group: String? = pkg, val wallpaperArt: List<String> = emptyList(), val tmdbType: String? = null,
                    val episode: String? = null, val left: String? = null) {
    /** How much is watched, 0-1; null when nothing is. */
    val share: Float? get() = (progress / 100f).takeIf { progress > 0 }
    /** The picture for a theme: wide art first. */
    val picture: String? get() = wallpaperArt.firstOrNull() ?: image
}
/** One row of cards you can switch to: Watch Next, or one app channel that is on. */
internal class CardSource(val key: String, val title: String)
/** What the shows row holds: the [sources] it is split in (none when mixed), the one on show and its cards. */
internal class Cards(val sources: List<CardSource>, val current: CardSource?, val list: List<Prog>, val ahead: List<String> = emptyList())

/**
 * Sort key of a Watch Next row: what you started comes before suggestions (types other than 0, "continue"), then
 * newest first. Some apps write the time in seconds, not milliseconds (Wholphin does, for what is playing): a number
 * that small is read as seconds, or it would sort a thousand times older than every other row.
 */
internal fun watchSortKey(type: Long, engaged: Long): Long {
    val millis = if (engaged in 1 until 100_000_000_000L) engaged * 1000 else engaged
    return (if (type == 0L) 1L shl 50 else 0L) + millis
}

/**
 * Sort key of a card from an app's home-screen channel. Channels have no Watch Next type, so every card counts as
 * "continue". The card's own last-watched time when the app sets one (Nuvio does), else the time the app was last
 * opened from Plume.
 */
internal fun channelSortKey(engaged: Long, opened: Long) = watchSortKey(0, if (engaged > 0) engaged else opened)

/**
 * Rows as (weight, sort key, item) to (sort key, item), highest weight first. A channel's cards often share one sort
 * key; the weight is the app's own order for them (Nuvio gives its newest the highest), and [newestPerApp] keeps it.
 */
internal fun <T> byWeight(rows: List<Triple<Long, Long, T>>) = rows.sortedByDescending { it.first }.map { it.second to it.third }

/**
 * A season or episode number fit to show, else null. Some apps store their own data in these columns (Alder puts "e"
 * and a long base64 string there), which would print as "Se EeyJzIjoi..." under the card.
 */
internal fun displayNumber(s: String?) = s?.trim()?.takeIf { it.length in 1..6 && it.any(Char::isDigit) }

/**
 * Newest first across apps (ties keep their order), each app's [perApp] newest ahead of the rest: one app's ten
 * shows can't bury the others. The rest follow, newest first, so an app on its own isn't held to [perApp].
 */
internal fun <T> newestPerApp(items: List<Pair<Long, T>>, perApp: Int, app: (T) -> String?): List<T> {
    val shown = HashMap<String?, Int>()
    val (front, rest) = items.sortedByDescending { it.first }.map { it.second }.partition { shown.merge(app(it), 1, Int::plus)!! <= perApp }
    return front + rest
}

/**
 * The cards of one source of a split row (By title, Per channel), in the order of the mixed row: newest first by the sort key, not
 * the order the channel lists them in. Turned-off apps and repeats are left out, and no more than [limit] stay.
 */
internal fun <T> sourceCards(items: List<Pair<Long, T>>, perApp: Int, limit: Int, app: (T) -> String?, off: (T) -> Boolean, same: (T) -> String): List<T> =
    newestPerApp(items, perApp, app).filter { !off(it) }.distinctBy(same).take(limit)

/**
 * Whether an app's home-screen channel feeds Continue Watching. Channels named "Continue Watching" (Stremio's) start
 * on, every other one (Plex On Deck, a Stremio catalog) starts off; [flipped] holds the ones the user switched.
 */
internal fun channelOn(name: String, key: String, flipped: Set<String>) =
    name.equals("Continue Watching", ignoreCase = true) != (key in flipped)

/**
 * Mixed: Watch Next and the channels that are on in one list, newest first, no repeats, at most [ROW_CARDS].
 * [off] (From apps) is about Watch Next only: a channel has its own switch, see [channelOn].
 */
internal fun mixedCards(watchNext: List<Pair<Long, Prog>>, channels: List<Pair<Long, Prog>>, off: Set<String>): List<Prog> =
    newestPerApp((watchNext.filter { it.second.pkg !in off } + channels).distinctBy { it.second.intent ?: it.second.title }, PER_APP) { it.group }
        .take(ROW_CARDS)

/**
 * By title and Per channel: a list of cards for Watch Next and one for each channel that is on, each in its own order
 * (the same rules as the mixed row: hidden shows left out, apps in [off] left out of Watch Next, no repeats, at most [ROW_CARDS]).
 * A source with nothing in it is left out. [ShowRows.ordered] puts Watch Next first, then the Continue Watching channels.
 * [sources]: Watch Next, then each channel, with their rows; [picked]: the source last on show.
 */
internal fun splitCards(sources: List<Pair<ShowRows.Source, List<Pair<Long, Prog>>>>, off: Set<String>, picked: String?): Cards {
    val found = sources.mapNotNull { (source, items) ->
        sourceCards(items, PER_APP, ROW_CARDS, { it.group }, { source.kind == ShowRows.Kind.WATCH_NEXT && it.pkg in off }) { it.intent ?: it.title }.takeIf { it.isNotEmpty() }?.let { source to it }
    }
    val rows = ShowRows.ordered(found.map { it.first }).map { s -> found.first { it.first === s } }
    val at = ShowRows.current(rows.map { it.first.key }, picked)
    val current = rows.firstOrNull { it.first.key == at }
    // The first posters of the other sources load in the background, so a switch finds them ready.
    val ahead = rows.filter { it !== current }.flatMap { r -> r.second.take(4).mapNotNull { it.image } }
        .take(8) // ponytail: the 6 MB poster cache holds ~18; more ahead would push out the row on show
    return Cards(rows.map { CardSource(it.first.key, it.first.title) }, current?.let { CardSource(it.first.key, it.first.title) }, current?.second ?: emptyList(), ahead)
}

internal fun channelKey(pkg: String, name: String) = "$pkg/$name"

internal fun hideKey(pkg: String?, title: String) = "$pkg/$title"

/** Continue Watching data from the TV provider: Watch Next and the app channels that are on. Holds what the last read found. */
internal class Watch(private val context: Context, private val prefs: SharedPreferences) {
    /**
     * Two sources, same columns:
     * 1. The system Watch Next list (Netflix etc.), newest engagement first.
     * 2. Apps' own home-screen channels the user switched on (see [channelOn]); ones named "Continue Watching"
     *    are on to start with. Stremio publishes one (with progress and an autoPlay resume link) instead of
     *    using Watch Next, so signing in to Stremio on the TV is all it takes. Channel rows sort by their own
     *    last-watched time when the app sets one, else by the time the app was last opened from Plume, see [channelSortKey].
     * Newest first across apps, each app's [PER_APP] newest ahead of the rest, so one app with ten shows can't bury the others.
     */
    fun query(apps: List<App>, mode: String): Cards {
        val hidden = prefs.getStringSet("hidden_watch", emptySet())!!
        val watchNextOn = WATCH_NEXT !in prefs.getStringSet("ch_flip", emptySet())!!
        val watchNext = if (watchNextOn) readPrograms(TvContract.WatchNextPrograms.CONTENT_URI, hidden) else emptyList()
        val on = continueChannels()
        autoRowName = if (watchNextOn) null
            else on.map { it.third }.distinct().singleOrNull()?.takeUnless { it.equals("Continue Watching", ignoreCase = true) }
        val off = prefs.getStringSet("cw_off", emptySet())!!
        if (mode != ShowRows.MIXED) return split(apps, watchNext, on, hidden, off)
        val channels = on.flatMap { (id) ->
            readPrograms(TvContract.buildPreviewProgramsUriForChannel(id), hidden, "ch$id")
        }
        val all = watchNext + channels
        android.util.Log.i("Plume", "continue watching: ${watchNext.size} from Watch Next, ${channels.size} from ${on.size} channels")
        publishingPkgs = all.mapNotNull { it.second.pkg }.toSet()
        return Cards(emptyList(), null, mixedCards(watchNext, channels, off))
    }

    private fun split(apps: List<App>, watchNext: List<Pair<Long, Prog>>, on: List<Triple<Long, String, String>>, hidden: Set<String>, off: Set<String>): Cards {
        val label = apps.associate { it.pkg to it.label }
        val sources = listOf(ShowRows.Source(WATCH_NEXT, context.getString(R.string.watch_next_tab), ShowRows.Kind.WATCH_NEXT) to watchNext) +
            on.distinctBy { (_, p, n) -> channelKey(p, n) }.map { (id, p, n) ->
                val kind = if (n.equals("Continue Watching", ignoreCase = true)) ShowRows.Kind.CONTINUE else ShowRows.Kind.OTHER
                // The app list can still be empty on the first read after a start: ask the package manager, or the name loses its app.
                val app = appName(context.packageManager, label, p)
                ShowRows.Source(channelKey(p, n), if (n == app || app.isNullOrBlank()) n else "$app · $n", kind) to
                    readPrograms(TvContract.buildPreviewProgramsUriForChannel(id), hidden, "ch$id")
            }
        publishingPkgs = sources.flatMap { (_, items) -> items.mapNotNull { it.second.pkg } }.toSet()
        return splitCards(sources, off, prefs.getString("cards_src", null))
    }

    /** Apps last seen publishing, so the settings list includes them even without the permission check. */
    @Volatile var publishingPkgs = emptySet<String>()

    /** Every other app's home-screen channel as (id, package, name); empty where Android won't let us read them. */
    fun appChannels(): List<Triple<Long, String, String>> = try {
        val out = ArrayList<Triple<Long, String, String>>()
        context.contentResolver.query(TvContract.Channels.CONTENT_URI, null, null, null, null)?.use { c ->
            val name = c.getColumnIndex("display_name")
            val pkg = c.getColumnIndex("package_name")
            val id = c.getColumnIndex("_id")
            while (c.moveToNext()) {
                val p = c.getString(pkg) ?: continue
                val n = c.getString(name) ?: continue
                if (p != context.packageName) out += Triple(c.getLong(id), p, n)
            }
        }
        out
    } catch (e: Exception) {
        emptyList()
    }

    private fun continueChannels(): List<Triple<Long, String, String>> {
        val flipped = prefs.getStringSet("ch_flip", emptySet())!!
        return appChannels().filter { (_, p, n) -> channelOn(n, channelKey(p, n), flipped) }
    }

    /** The one channel on, unless it's a "Continue Watching" one: the bottom row is named after it. */
    @Volatile var autoRowName: String? = null

    /**
     * Only the columns [readPrograms] reads. A null projection makes the TV provider select every column Android
     * knows, split_id included (added in Android 12); some TVs upgraded to 12 (Philips 2019 OLEDs) never added it to
     * watch_next_programs, so the whole query failed and Continue Watching stayed empty.
     * weight exists only for preview programs; watch_next_type and the engagement time only for Watch Next.
     */
    private fun programColumns(uri: Uri): Array<String> {
        val common = arrayOf("browsable", "title", "package_name", "season_display_number", "episode_display_number",
            "duration_millis", "last_playback_position_millis", "thumbnail_uri", "poster_art_uri", "poster_art_aspect_ratio",
            "type", "intent_uri")
        return if (uri.pathSegments.firstOrNull() == TvContract.WatchNextPrograms.CONTENT_URI.pathSegments.first())
            common + arrayOf("watch_next_type", "last_engagement_time_utc_millis")
        else common + "weight"
    }

    /** Pairs of (sort key, item), see [watchSortKey]; a [group] is a channel, its rows sorted by [channelSortKey] and [byWeight]. */
    fun readPrograms(uri: Uri, hidden: Set<String>, group: String? = null): List<Pair<Long, Prog>> {
        val out = ArrayList<Triple<Long, Long, Prog>>()
        val cursor = context.contentResolver.query(uri, programColumns(uri), null, null, null)
        if (cursor == null) android.util.Log.w("Plume", "no TV provider answer for $uri") // provider hidden from us or missing
        cursor?.use { c ->
            fun str(col: String) = c.getColumnIndex(col).let { if (it < 0 || c.isNull(it)) null else c.getString(it) }
            fun num(col: String) = c.getColumnIndex(col).let { if (it < 0 || c.isNull(it)) 0L else c.getLong(it) }
            while (c.moveToNext()) {
                if (str("browsable") == "0") continue
                val title = str("title") ?: continue
                if (hideKey(str("package_name"), title) in hidden) continue
                val season = displayNumber(str("season_display_number"))
                val episode = displayNumber(str("episode_display_number"))
                val duration = num("duration_millis")
                val position = num("last_playback_position_millis")
                val number = if (season != null && episode != null) context.getString(R.string.season_episode, season, episode) else null
                // Under a second in means "not really started": no "time left", no bar.
                val left = if (duration > 0 && position in 1000 until duration) timeLeft(duration - position) else null
                val sub = listOfNotNull(number, left).joinToString(" - ")
                val progress = if (duration > 0 && position >= 1000) (position * 100 / duration).toInt().coerceIn(0, 100) else 0
                val pkg = str("package_name")
                val thumbnail = str("thumbnail_uri")
                val poster = str("poster_art_uri")
                val widePoster = poster?.takeIf { ShowsWall.wide(false, num("poster_art_aspect_ratio").toInt()) }
                val tmdbType = when (str("type")?.toIntOrNull()) {
                    TvContract.PreviewPrograms.TYPE_MOVIE -> "movie"
                    TvContract.PreviewPrograms.TYPE_TV_SERIES, TvContract.PreviewPrograms.TYPE_TV_SEASON,
                    TvContract.PreviewPrograms.TYPE_TV_EPISODE -> "tv"
                    null -> null
                    else -> ""
                }
                val prog = Prog(title, sub, progress, thumbnail ?: poster, str("intent_uri"), pkg, group ?: pkg,
                    listOfNotNull(widePoster, thumbnail).distinct(), tmdbType, number, left)
                val engaged = num("last_engagement_time_utc_millis")
                out += Triple(num("weight"),
                    if (group == null) watchSortKey(num("watch_next_type"), engaged) else channelSortKey(engaged, prefs.getLong("t_$pkg", 0)), prog)
            }
        }
        return byWeight(out)
    }

    private fun timeLeft(ms: Long): String {
        val min = ms / 60_000
        return if (min >= 60) context.getString(R.string.time_left_hm, min / 60, min % 60) else context.getString(R.string.time_left_m, min)
    }
}
