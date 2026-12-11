package dev.plume.home

internal const val PER_APP = 3 // Continue Watching items per app ahead of the rest
internal const val ROW_CARDS = 20 // the most cards a row holds

/** [group]: what shares the front places in Continue Watching, the app or, for an app channel, that channel. */
internal class Prog(val title: String, val sub: String, val progress: Int, val image: String?, val intent: String?, val pkg: String?,
                    val group: String? = pkg, val wallpaperArt: List<String> = emptyList(), val tmdbType: String? = null)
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
 * By title and Per channel: a list of cards for Watch Next and one for each channel that is on, each in its own order
 * (the same rules as the mixed row: hidden shows and turned-off apps left out, no repeats, at most [ROW_CARDS]).
 * A source with nothing in it is left out. [ShowRows.ordered] puts Watch Next first, then the Continue Watching channels.
 * [sources]: Watch Next, then each channel, with their rows; [picked]: the source last on show.
 */
internal fun splitCards(sources: List<Pair<ShowRows.Source, List<Pair<Long, Prog>>>>, off: Set<String>, picked: String?): Cards {
    val found = sources.mapNotNull { (source, items) ->
        sourceCards(items, PER_APP, ROW_CARDS, { it.group }, { it.pkg in off }) { it.intent ?: it.title }.takeIf { it.isNotEmpty() }?.let { source to it }
    }
    val rows = ShowRows.ordered(found.map { it.first }).map { s -> found.first { it.first === s } }
    val at = ShowRows.current(rows.map { it.first.key }, picked)
    val current = rows.firstOrNull { it.first.key == at }
    // The first posters of the other sources load in the background, so a switch finds them ready.
    val ahead = rows.filter { it !== current }.flatMap { r -> r.second.take(4).mapNotNull { it.image } }
        .take(8) // ponytail: the 6 MB poster cache holds ~18; more ahead would push out the row on show
    return Cards(rows.map { CardSource(it.first.key, it.first.title) }, current?.let { CardSource(it.first.key, it.first.title) }, current?.second ?: emptyList(), ahead)
}
