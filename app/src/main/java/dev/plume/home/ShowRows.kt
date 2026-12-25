package dev.plume.home

/**
 * The shows row, when it is split by source: which sources there are, in what order, and where Left and Right (By title)
 * or Down and Up (Per channel) lead. Plain values only, so the unit tests need no Android framework.
 */
internal object ShowRows {
    const val MIXED = "mixed" // every source in one row
    const val BY_TITLE = "title" // one row at a time, switched with its title
    const val PER_CHANNEL = "stack" // one row for each source

    private val MODES = setOf(MIXED, BY_TITLE, PER_CHANNEL)

    fun mode(saved: String?) = saved?.takeIf { it in MODES } ?: MIXED

    /** What a source is, for the order: Android TV's Watch Next, a channel named "Continue Watching", or any other channel. */
    enum class Kind { WATCH_NEXT, CONTINUE, OTHER }

    class Source(val key: String, val title: String, val kind: Kind)

    /** Watch Next first, then the Continue Watching channels, then the others. Each group keeps the order it came in. */
    fun ordered(sources: List<Source>) = sources.sortedBy { it.kind.ordinal }

    /** The source on show: the saved one if it is still there, else the first. Null with no source. */
    fun current(keys: List<String>, saved: String?) = keys.firstOrNull { it == saved } ?: keys.firstOrNull()

    /** By title: the source [d] places to the right (+1) or left (-1) of [current], round the list. Null with fewer than two. */
    fun around(keys: List<String>, current: String?, d: Int): String? {
        val at = keys.indexOf(current)
        if (at < 0 || keys.size < 2) return null
        return keys[((at + d) % keys.size + keys.size) % keys.size]
    }

    /** Per channel: the source [d] rows down (+1) or up (-1) from [current]. Null at either end. */
    fun beside(keys: List<String>, current: String?, d: Int): String? {
        val at = keys.indexOf(current)
        return if (at < 0) null else keys.getOrNull(at + d)
    }

    /** On Down, the row is in while focus is on one of its cards or on its title (By title makes the title selectable). */
    fun slidesIn(show: String, onCard: Boolean, onTitle: Boolean) = show == "down" && (onCard || onTitle)

    /** How the row stands right now: whether a spacer holds its space, how the scroll and title show, and whether the row is slid out. */
    enum class Vis { SHOWN, HELD, GONE }

    class Placement(val spacer: Boolean, val vis: Vis, val hidden: Boolean)

    /**
     * What the cards row does for these settings and this content. "Stays put" (a show other than "always" with no drop) keeps
     * the row's space even with no shows; the spacer that holds it is measured from a card, not a blank card of its own.
     */
    fun placement(show: String, has: Boolean, drops: Boolean, out: Boolean): Placement {
        val keep = show != "always" && !drops
        val vis = when {
            !has -> if (keep) Vis.HELD else Vis.GONE
            show == "never" -> if (drops) Vis.GONE else Vis.HELD // invisible keeps its space
            else -> Vis.SHOWN
        }
        return Placement(spacer = !has && keep, vis = vis, hidden = show == "down" && has && !out)
    }

    /**
     * The cards row's translationY: its own [span] while it drops into the app row's place, the small [lift]
     * while it only slides out, and zero while it is in place.
     */
    fun drop(show: String, has: Boolean, drops: Boolean, out: Boolean, span: Float, lift: Float) =
        if (!placement(show, has, drops, out).hidden) 0f else if (drops) span else lift

    /**
     * What a refresh is compared on to know the row changed: the sources (key and name, in order), the one on show and its cards.
     * One source replacing another leaves their number and the cards on show as they were, but it changes what the row can switch to.
     */
    fun stamp(sources: List<Pair<String, String>>, current: String?, cards: List<String>) =
        current.orEmpty() + "|" + sources.joinToString(",") { it.first + "=" + it.second } + "|" + cards.joinToString("|")
}
