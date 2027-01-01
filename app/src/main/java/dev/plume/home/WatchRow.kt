package dev.plume.home

import dev.plume.theme.Change
import dev.plume.theme.Component
import dev.plume.theme.applyTo
import dev.plume.theme.Prop
import dev.plume.wallpaper.coverFor
import dev.plume.wallpaper.coverWallpaper
import dev.plume.theme.NodeType
import dev.plume.theme.Source
import dev.plume.MainActivity.Companion.CARDS_AHEAD
import dev.plume.MainActivity.Companion.WRITE_EPG
import dev.plume.MainActivity.Companion.DARK_SURFACE
import dev.plume.MainActivity.Companion.TITLE_SLIDE_MS
import dev.plume.MainActivity.Companion.CHEVRON
import dev.plume.MainActivity.Companion.CARDS_ROWS
import dev.plume.MainActivity.Companion.SLIDE_OUT_MS
import dev.plume.MainActivity.Companion.ROW_SHOW
import dev.plume.MainActivity.Companion.STAGGER_MS
import dev.plume.MainActivity.Companion.POSTER_FADE_MS
import dev.plume.MainActivity.Companion.GREYSCALE
import dev.plume.MainActivity.Companion.INK_MARK
import dev.plume.MainActivity.Companion.SLIDE
import dev.plume.MainActivity.Companion.SWAP_OUT_MS
import dev.plume.MainActivity.Companion.CARD_SLIDE_MS
import dev.plume.MainActivity.Companion.TV_LISTINGS
import dev.plume.MainActivity.Companion.FADING
import android.animation.ValueAnimator
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Rect
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.ClipDrawable
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.graphics.drawable.TransitionDrawable
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.text.SpannableStringBuilder
import android.text.TextUtils
import android.text.style.ForegroundColorSpan
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import dev.plume.MainActivity
import dev.plume.R
import dev.plume.home.App
import dev.plume.home.BRAND_COLOURS
import dev.plume.home.Cards
import dev.plume.home.LOGOS
import dev.plume.home.Prog
import dev.plume.home.ShowRows
import dev.plume.home.Watch
import dev.plume.home.fitInk
import dev.plume.home.hideKey
import dev.plume.home.ink
import dev.plume.home.style
import dev.plume.ui.CrossfadeLabel
import dev.plume.ui.SnapScrollView
import dev.plume.ui.dp
import java.lang.ref.WeakReference

/**
 * Where a cards key moves the card at [at] in [count] cards: horizontally Left and Right step along the row, or on a
 * vertical axis Down and Up step along the shows. [loop] wraps in the stepping direction except Up, which stops at the
 * first show so it can leave upward; [shown] are the cards the theme leaves visible. -1 at an edge or on a key the cards
 * leave to the boxes. These are rule 1's keys, not the boxes': the box each component is entered by leaves the component
 * focus is in out of the candidate set, so the geometry cannot see the card beside this one and takes whatever lies off
 * the row's end instead — the top bar, above and to the right of the first card, wins a Right that belongs to card two.
 */
internal fun watchStep(
    at: Int, key: Int, count: Int, vertical: Boolean = false, loop: Boolean = false, shown: (Int) -> Boolean = { true },
): Int {
    if (at !in 0 until count) return -1
    return if (vertical) when (key) {
        KeyEvent.KEYCODE_DPAD_DOWN -> nextItem(at, 1, count, loop, shown)
        KeyEvent.KEYCODE_DPAD_UP -> nextItem(at, -1, count, false, shown)
        else -> -1
    } else when (key) {
        KeyEvent.KEYCODE_DPAD_LEFT -> nextItem(at, -1, count, loop, shown)
        KeyEvent.KEYCODE_DPAD_RIGHT -> nextItem(at, 1, count, loop, shown)
        else -> -1
    }
}

/** Whether layered cards step vertically: per-channel rows and the Down reveal keep conventional axes. */
internal fun usesVerticalCards(axis: String?, rows: String, show: String) =
    axis == "vertical" && rows != ShowRows.PER_CHANNEL && show != "down"

/** How many cards of at least [min] px (with [gap] between) fit in [width], clamped to 1..[max]: the row adapts to its box. */
internal fun fitAcross(width: Int, min: Int, gap: Int, max: Int): Int = ((width + gap) / (min + gap).coerceAtLeast(1)).coerceIn(1, max)

/** The narrowest a Continue-watching card may get, in dp: a box too narrow for four at this width shows fewer, bigger cards. */
internal const val CARD_MIN_DP = 180

/** How long the selection rests on a show before its picture stands in for the wallpaper. */
private const val COVER_REST_MS = 300L
/** How often a cover that waits for moving views looks again. */
private const val COVER_MOVE_MS = 30L

class WatchRow(private val a: MainActivity, line: LinearLayout?, internal val title: CrossfadeLabel?, internal val scroll: View?) {
    private val cardsNode = a.component(Component.CARDS)
    internal val overlay = cardsNode?.parent == NodeType.STACK
    internal var revealedFrom: String? = null
    internal var revealedFromCue = false
    internal val titleAlpha = title?.alpha ?: 1f // the row title's own alpha from the layout, read before placeRow fades it
    internal var rowOut = false // "Show row: On Down": the bottom row has focus, so it's slid in
    internal var lastCard: View? = null
    internal var watchKey: String? = null
    internal var cardSources = emptyList<CardSource>() // By title and Per channel: the sources the shows row is split in
    internal var cardCurrent: CardSource? = null
    internal var watchList = emptyList<Prog>()
    internal var switching = false // the next list is another source of the same row: its cards are swapped in place
    internal val loading = java.util.Collections.synchronizedSet(HashSet<String>())
    internal var cardsPage = false
    /** Poster decode width in px; 0 is the card row's default. The carousel asks for art wide enough for its wide panel. */
    internal var posterWide = 0
    /** The shared picture cache and decoder; the row's posters live in the activity's [PictureCache]. */
    private val pictureStore by lazy { ThemePictures(a.applicationContext, a.themeAssets, a.pictures, a.io, a.posterIo, a.ui) }

    /** Where the new content of a source change comes from: +1 right or below, -1 left or above (the key's direction). */
    internal var switchX = 0
    internal var switchY = 0

    /** The place in [watchList] of the show the user is on; it stays when focus leaves the row. */
    internal var selected = 0
        private set
    internal val show: Prog? get() = watchList.getOrNull(selected)

    /** The theme's cover, as its conditions say now. */
    private fun coverNow(): String? = cardsNode?.run { covers.applyTo(Change(cover = cover)) { a.parts?.value(it) }.cover }

    private var coverShown = cardsNode?.cover

    /** What stands in for the wallpaper, once the selection rests. Not while Home is away: the next refresh asks again. */
    private val cover: Runnable = Runnable {
        if (!a.resumed || a.isDestroyed || a.homeCards !== this) return@Runnable
        // A fade as big as the screen under cards that move is more than a slow TV draws in time: first one, then the other.
        if (a.parts?.mover?.busy == true) return@Runnable restCover(COVER_MOVE_MS)
        coverShown = coverNow()
        a.coverWallpaper(coverFor(coverShown, show?.picture.takeIf { rowShow() != "never" }, whole = cardsNode?.coverCrop == "fit"))
    }

    /** The theme's conditions may want another cover: that one comes at once. */
    internal fun followCover() {
        val next = coverNow()
        if (next == null) return clearCover()
        if (next == coverShown) return
        a.ui.removeCallbacks(cover)
        a.ui.post(cover)
    }

    /** No cover is wanted now: the old one goes at once. */
    private fun clearCover() {
        if (coverShown == null && a.cover == null) return
        coverShown = null
        a.ui.removeCallbacks(cover)
        a.coverWallpaper(null)
    }

    /** Another look than the plain cards: `cards.view: "carousel"`'s expanding panels, or the theme's own `cards.item`; null for the plain row. */
    internal val view: CardsView? = when {
        line == null || scroll !is SnapScrollView -> null
        cardsNode?.item != null -> ThemeCards(a, this, cardsNode, line, scroll)
        cardsNode?.view == "carousel" -> Carousel(a, this, line, scroll)
        else -> null
    }
    /** What holds the cards: child i is the card of show i. */
    internal val host: ViewGroup? = (view as? ThemeCards)?.host ?: line

    init {
        // Cards built before the first layout used the screen formula. When the box's real width arrives, resize them
        // in place, as the apps grid does: no rebuild, so focus, the last card and the scroll all stay as they are.
        scroll?.addOnLayoutChangeListener { _, left, _, right, _, oldLeft, _, oldRight, _ ->
            if (right - left != oldRight - oldLeft) host?.let { fitCards(it) }
        }
    }

    /** Show [i] is the selected one now. */
    internal fun pick(i: Int) {
        if (i == selected) return
        selected = i
        tell()
    }

    /** The shows, the lists or the selection changed: what a theme shows of them follows. */
    private fun tell() {
        a.parts?.let { parts ->
            for (list in parts.lists) if (list.ofCards) list.render()
            parts.changed("show", "shows", "lists", "showLists")
        }
        restCover()
    }

    private fun restCover(ms: Long = COVER_REST_MS) {
        if (coverNow() == null) return clearCover()
        a.ui.removeCallbacks(cover)
        a.ui.postDelayed(cover, ms)
    }

    private fun cardsAcross() = with(a) { fitAcross(gridWidth(), dp(CARD_MIN_DP), dp(look.space.gridGap), 4) }

    /**
     * Width of card [index]: as many as fit the box at [CARD_MIN_DP], up to four, filling it exactly (see [shareWidth]).
     * Card [cardsAcross] - 1 takes no leftover pixel: its width is the base the poster heights come from.
     */
    internal fun cardWidth(index: Int) = with(a) { shareWidth(gridWidth(), cardsAcross(), dp(look.space.gridGap), index) }

    /** Gives every built card (and the stand-in) its current [cardWidth]: the column, its poster at 2:1, its progress bar. */
    private fun fitCards(row: ViewGroup) {
        view?.let { it.fit(); return }
        val h = cardWidth(cardsAcross() - 1) / 2
        for (i in 0 until row.childCount) {
            val col = row.getChildAt(i) as? LinearLayout ?: continue
            val w = cardWidth(i)
            if (col.layoutParams.width == w && col.getChildAt(0)?.layoutParams?.height == h) continue
            col.layoutParams = col.layoutParams.apply { width = w }
            col.getChildAt(0)?.let { it.layoutParams = it.layoutParams.apply { width = w; height = h } }
            col.getChildAt(1)?.let { it.layoutParams = it.layoutParams.apply { width = w } }
        }
    }

    /** The card that [key] names, with the cards built up to it; null when it left the row (hidden, off the list). */
    internal fun viewFor(key: String): View? {
        val at = with(a) { watchList.indexOfFirst { cardKey(it) == key } }
        if (at < 0) return null
        addCardsTo(at)
        return cardAt(at)
    }

    /** The view of card [i] that takes focus. [dir]: the way of the key that goes there, 0 without one. */
    private fun cardAt(i: Int, dir: Int = 0): View? =
        if (view != null) view.at(i, dir) else (host?.getChildAt(i) as? ViewGroup)?.getChildAt(0)

    /** The card focus goes to from the other rows: the last one, else the first; null while the row is not shown. */
    internal fun first(): View? {
        val watchScroll = scroll ?: return null
        val watchRow = host ?: return null
        return if (watchScroll.visibility != View.VISIBLE) null
            else view?.at(selected) ?: lastCard?.takeIf { it.isAttachedToWindow } ?: (watchRow.getChildAt(0) as? ViewGroup)?.getChildAt(0)
    }

    /** The title when By title makes it selectable, as it is for the cards' entry rule (Q4), else null. */
    private fun titleOrNull(): View? = title?.takeIf { it.isFocusable && it.visibility == View.VISIBLE }

    /** The card's place in the row; -1 for the title and for anything else. */
    private fun cardIndex(v: View): Int = (v.parent as? View)?.let { host?.indexOfChild(it) } ?: -1

    /**
     * Rule 1 inside the row: Left and Right step a card along its own channel row, or on a vertical axis Down and Up
     * step the shows. Up from a card reaches the title (By title), Down from the title reaches the cards. At the row's
     * ends: Right keeps focus here, as the boxes cannot see the neighbour beside the card and would hand a Right at the
     * last card to whatever lies up right of it, the top bar; Left returns null so the geometry can search the boxes that
     * way, and [stop]'s edge keeps focus if none lie there. On a vertical axis Up on the first show leaves upward and
     * Down on the last show without loop leaves downward; Left and Right leave to the boxes.
     */
    internal fun step(v: View, key: Int): View? {
        if (v === title) return if (key == KeyEvent.KEYCODE_DPAD_DOWN) first() else null // as it always was: cards, else stay
        if (verticalCards()) {
            if (key != KeyEvent.KEYCODE_DPAD_UP && key != KeyEvent.KEYCODE_DPAD_DOWN) return null // Left and Right go to the boxes
            val dir = if (key == KeyEvent.KEYCODE_DPAD_UP) -1 else 1
            val at = cardIndex(v)
            val to = (view as? ThemeCards)?.next(at, key) ?: watchStep(at, key, host?.childCount ?: 0, vertical = true, loop = cardsNode?.layers?.loop == true)
            if (to >= 0) return cardAt(to, dir)
            return if (key == KeyEvent.KEYCODE_DPAD_UP) titleOrNull() else null
        }
        return when (key) {
            KeyEvent.KEYCODE_DPAD_UP -> titleOrNull() // else the boxes above, which is apps then top bar
            KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT -> {
                // The card's own row moves it (see [watchStep]); at the ends Left falls through to the boxes, Right keeps focus.
                val dir = if (key == KeyEvent.KEYCODE_DPAD_LEFT) -1 else 1
                val to = (view as? ThemeCards)?.next(cardIndex(v), key) ?: watchStep(cardIndex(v), key, host?.childCount ?: 0)
                if (to < 0) if (key == KeyEvent.KEYCODE_DPAD_LEFT) null else v
                else cardAt(to, dir)
            }
            else -> null // Down is the row's edge
        }
    }

    /** §4.5's cards row: its title and its cards, entered by the Q4 rule, with the cards' own Up/Down and edges. */
    internal fun stop() = Stop<View>(
        id = a.component(Component.CARDS)?.name ?: "cards",
        box = { contentBox(scroll)?.takeIf { watchList.isNotEmpty() && !(overlay && rowShow() == "down" && !rowOut) } },
        // Q4, the one rule of any theme: Down from the apps lands on the title when it can take focus; any other way in lands on a card.
        entry = { from, key -> if (from == a.component(Component.APPS)?.name && key == KeyEvent.KEYCODE_DPAD_DOWN) titleOrNull() ?: first() else first() },
        owns = { v -> v === title || v.getTag(R.id.watchRow) is Prog },
        step = { v, key -> step(v, key) },
        // The boxes and the Down reveal have been checked; a direction with nothing there keeps focus instead of falling through to Android's search.
        edge = { v, key -> v.takeIf { focusDir(key) != 0 } },
    )

    /** Draws the row again from the lists it has (a look change that the cards are built with, such as source icons). */
    internal fun redraw() {
        watchKey = null
        showWatchNext(Cards(cardSources, cardCurrent, watchList))
    }

    /** Home is built again: this row starts with the cards of [old], which is gone. The next refresh brings what changed since. */
    internal fun takeOver(old: WatchRow) {
        a.ui.removeCallbacks(old.cover)
        coverShown = old.coverShown
        if (old.watchKey == null) {
            restCover()
            return // not read yet
        }
        old.watchKey = null // it builds no more cards
        selected = old.selected
        showWatchNext(Cards(old.cardSources, old.cardCurrent, old.watchList))
    }

    internal fun refreshWatchNext() {
        if (a.checkSelfPermission(TV_LISTINGS) != PackageManager.PERMISSION_GRANTED) {
            android.util.Log.w("Plume", "continue watching: no $TV_LISTINGS")
            showWatchNext(Cards(emptyList(), null, emptyList()))
            return
        }
        val watch = a.watchData
        val apps = a.apps
        val mode = cardsMode()
        val handler = Handler(Looper.getMainLooper())
        val rowRef = WeakReference(this)
        a.io.execute {
            val cards = try {
                watch.query(apps, mode)
            } catch (e: Exception) {
                android.util.Log.w("Plume", "continue watching failed ($e)")
                Cards(emptyList(), null, emptyList())
            }
            handler.post {
                val row = rowRef.get() ?: return@post
                if (!row.a.isDestroyed && row.a.homeCards === row) row.showWatchNext(cards)
            }
        }
    }

    /**
     * Apps that can feed Continue Watching: anything allowed to write TV listings, plus anything
     * actually publishing now. Built from installed apps each time, so new apps appear on their own.
     */
    internal fun watchSources(): List<App> = with(a) {
        apps.filter { app ->
            app.pkg in watchData.publishingPkgs || try {
                packageManager.getPackageInfo(app.pkg, PackageManager.GET_PERMISSIONS)
                    .requestedPermissions?.contains(WRITE_EPG) == true
            } catch (e: PackageManager.NameNotFoundException) {
                false
            }
        }.sortedBy { it.label.lowercase() }
    }

    /** The bottom row's name: the user's own, else the one channel on, else Continue Watching. */
    internal fun rowName() = with(a) { prefs.getString("row_name", null).orEmpty().ifEmpty { watchData.autoRowName ?: getString(R.string.continue_watching) } }

    /** By title with at least two sources: the title is a pill you can select. */
    internal fun canCycle() = with(a) { cardsMode() == ShowRows.BY_TITLE && cardSources.size > 1 }

    /** The theme hides the title and a visible list of the lists on Home switches every source. */
    internal val ownLists get(): Boolean {
        if (cardsNode?.title != false) return false
        val sources = cardSources.size
        if (sources == 0 || sources > MAX_LIST_ITEMS) return false
        val parts = a.parts ?: return false
        return parts.lists.any { list ->
            val p = list.node.part
            p?.source == Source.LISTS && p.panel == null && list.reachable == sources && parts.onHome(list.view)
        }
    }

    // A pack can hide the row heading while By title still needs the same view as a source switcher.
    private fun titleVisibility(rowVisibility: Int) =
        if (cardsNode?.title == false && (!canCycle() || ownLists)) View.GONE else rowVisibility

    /** Re-checks whether the theme's own list replaces the title. */
    internal fun refreshTitle() {
        val watchTitle = title ?: return
        val watchScroll = scroll ?: return
        val visibility = titleVisibility(watchScroll.visibility)
        if (watchTitle.visibility == visibility) return
        watchTitle.visibility = visibility
        if (visibility != View.VISIBLE && watchTitle.hasFocus()) first()?.requestFocus()
    }

    /** By title: Left or Right on the title shows the next or the previous source. [round]: the first follows the last. */
    internal fun cycleSource(d: Int, round: Boolean = false) {
        with(a) {
            switchX = d; switchY = 0
            val keys = cardSources.map { it.key }
            // The title stops at the ends, as its arrows show.
            switchTo((if (round) ShowRows.around(keys, cardCurrent?.key, d) else ShowRows.beside(keys, cardCurrent?.key, d)) ?: return)
        }
    }

    /** Per channel: Down on a card shows the next row (+1), Up the one before (-1). False when there is none that way. */
    internal fun pageSource(d: Int): Boolean {
        with(a) {
            switchX = 0; switchY = d
            switchTo(ShowRows.beside(cardSources.map { it.key }, cardCurrent?.key, d) ?: return false)
            return true
        }
    }

    /** A list the theme offers: shows [key], coming from the side it lies on. */
    internal fun pickSource(key: String) {
        val keys = cardSources.map { it.key }
        val d = keys.indexOf(key) - keys.indexOf(cardCurrent?.key)
        if (d == 0 || key !in keys) return
        switchX = if (d > 0) 1 else -1
        switchY = 0
        switchTo(key)
    }

    internal fun switchTo(key: String) {
        with(a) {
            prefs.edit().putString("cards_src", key).apply()
            switching = true
            // The title answers the key at once; the cards follow when the new list is read.
            cardSources.firstOrNull { it.key == key }?.let { cardCurrent = it; showTitle(fade = true); tell() }
            refreshWatchNext()
        }
    }

    /** What the row is called: its own name when mixed, else the source on show; Per channel adds an arrow to each other row. */
    internal fun rowTitle(): String {
        with(a) {
            val cur = cardCurrent
            if (cardsMode() == ShowRows.MIXED || cur == null) return rowName()
            return cur.title
        }
    }

    /**
     * Split by source, the row has one title: the source on show, then a counter (dots up to five sources, "2 / 7" past that).
     * By title it can be selected: a glass chip that fits the name, with the arrows after the name. The chip's start edge
     * never moves, so the name sits on the grid edge, where the plain title sits, for every source.
     */
    internal fun setUpTitle() {
        val watchTitle = title ?: return
        with(a) {
            watchTitle.isFocusable = false
            watchTitle.isSingleLine = true
            watchTitle.compoundDrawablePadding = dp(8)
            watchTitle.setOnFocusChangeListener { v, _ ->
                val focused = showsFocus(v)
                watchTitle.chip = focused
                watchTitle.animate().alpha(if (focused) 1f else titleAlpha).setDuration(look.focus.duration).start()
                showTitle()
            }
            (watchTitle.parent as ViewGroup).clipChildren = false // the chip can shrink past the label's new width
        }
    }

    /** Change the title without interrupting the row's visibility or focus animations. */
    internal fun showTitle(fade: Boolean = false) {
        val watchTitle = title ?: return
        with(a) {
            val cycle = canCycle()
            watchTitle.isFocusable = cycle
            // OK is a click, so holding it does not also show the next source: fireHold cancels the click.
            watchTitle.setOnClickListener(if (cycle) View.OnClickListener { cycleSource(1) } else null)
            watchTitle.setOnLongClickListener(if (cycle) View.OnLongClickListener { if (!holdFired) fireHold(it); true } else null)
            watchTitle.isClickable = cycle
            watchTitle.isLongClickable = cycle
            scroll?.let { watchTitle.visibility = titleVisibility(it.visibility) }
            val ink = watchTitle.currentTextColor
            watchTitle.chipColor = if (Color.luminance(ink) > 0.5f) 0x38FFFFFF else 0x24000000
            val at = cardSources.indexOfFirst { it.key == cardCurrent?.key }
            // Arrows only while selected, one for each way that has another source, both after the name (left one on the left, as
            // the remote's keys), so the chip's start edge stays in one place for every source.
            val ids = listOfNotNull(R.drawable.ms_chevron_left.takeIf { at > 0 }, R.drawable.ms_chevron_right.takeIf { at in 0 until cardSources.size - 1 })
            val c = dp(CHEVRON)
            val arrows = if (!cycle || ids.isEmpty()) null else LayerDrawable(ids.map { getDrawable(it)!!.mutate().apply { setTint(ink) } }.toTypedArray()).apply {
                ids.indices.forEach { setLayerSize(it, c, c); setLayerGravity(it, Gravity.LEFT or Gravity.TOP); setLayerInset(it, it * (c + dp(4)), 0, 0, 0) }
                setBounds(0, 0, ids.size * c + (ids.size - 1) * dp(4), c)
                alpha = if (showsFocus(watchTitle)) 255 else 0
            }
            watchTitle.setCompoundDrawablesRelative(null, null, arrows, null)
            val side = if (cycle) dp(12) else 0
            watchTitle.setPaddingRelative(side, dp(4), side, dp(4))
            val lp = watchTitle.layoutParams as LinearLayout.LayoutParams
            // The title starts where the first card does: the scroller's padding less the bleed it puts outside its box.
            val inset = scroll?.let { it.paddingStart + ((it.layoutParams as? ViewGroup.MarginLayoutParams)?.marginStart ?: 0) } ?: 0
            val start = inset - side
            if (lp.marginStart != start) { lp.marginStart = start; watchTitle.layoutParams = lp }
            val room = (gridWidth() * 2 / 3).toFloat()
            val name = TextUtils.ellipsize(rowTitle(), watchTitle.paint, room, TextUtils.TruncateAt.END)
            val text: CharSequence = if (cardsMode() == ShowRows.MIXED || cardSources.size < 2 || at < 0) name else {
                val count = if (cardSources.size <= 5) cardSources.indices.joinToString(" ") { if (it == at) "●" else "○" }
                    else "${at + 1} / ${cardSources.size}"
                SpannableStringBuilder(name).append("   ").also {
                    val from = it.length
                    it.append(count)
                    if (cardSources.size <= 5) it.setSpan(android.text.style.RelativeSizeSpan(0.75f), from, it.length, 0)
                    it.setSpan(ForegroundColorSpan((ink and 0xFFFFFF) or (0x99 shl 24)), from, it.length, 0)
                }
            }
            val shift = dp(16).toFloat()
            watchTitle.change(text, if (fade) TITLE_SLIDE_MS else 0, offsetX = switchX * shift, offsetY = switchY * shift)
        }
    }

    /** We can't delete another app's Watch Next row, so hiding is a local filter. */
    internal fun hideWatch(p: Prog) {
        with(a) {
            val hidden = prefs.getStringSet("hidden_watch", emptySet())!! + hideKey(p.pkg, p.title)
            prefs.edit().putStringSet("hidden_watch", hidden).apply()
            toast(getString(R.string.hidden_from_cw))
            refreshWatchNext()
        }
    }

    /** Small source-app mark for the details line: its logo when we have one (brand colour with colour icons), else its icon (greyscale unless colour). */
    internal fun sourceIcon(pkg: String?): Drawable? {
        with(a) {
            if (pkg == null) return null
            val colour = cwColour()
            val tint = BRAND_COLOURS[pkg]?.takeIf { colour } ?: watchInk // a mark without its brand colour goes with the card's text
            LOGOS[pkg]?.takeIf { !it.second }?.let { return getDrawable(it.first)!!.mutate().apply { setTint(tint) } }
            return try {
                flatIcon(pkg) { packageManager.getApplicationIcon(pkg) }.mutate().apply { if (!colour) colorFilter = GREYSCALE }
            } catch (e: PackageManager.NameNotFoundException) {
                null
            }
        }
    }

    /** [sourceIcon] for a theme's `item.icon` and `show.icon`: a plain mark takes the node's colour unless it has its brand's. */
    internal fun sourceMark(pkg: String?): Mark? {
        val plain = LOGOS[pkg]?.second == false
        return sourceIcon(pkg)?.let {
            Mark(it, plain, tint = BRAND_COLOURS[pkg].takeIf { plain && cwColour() }, filter = GREYSCALE.takeIf { !plain && !cwColour() })
        }
    }

    /** What a theme's item shows of [p]. */
    internal fun values(p: Prog) = ItemValues(a.cardKey(p), p.title, sourceMark(p.pkg) ?: Mark(ColorDrawable(Color.TRANSPARENT), mono = false),
        own = { p.pkg?.let(a::ownIcon) }, picture = p.picture, episode = p.episode, left = p.left, progress = p.share)

    internal fun cardsMode() = with(a) { ShowRows.mode(value(Prop.CARDS_ROWS)) }

    /** Whether the cards move with Up and Down rather than Left and Right. */
    internal fun verticalCards() = usesVerticalCards(cardsNode?.axis, cardsMode(), rowShow())

    internal fun showWatchNext(cards: Cards) {
        val watchRow = host ?: return
        with(a) {
            val list = cards.list
            val key = ShowRows.stamp(cards.sources.map { it.key to it.title }, cards.current?.key, list.map { "${it.title}/${it.sub}/${it.progress}/${it.image}" })
            if (key == watchKey) { // unchanged: keep views (and focus) as they are, just fill in missing posters
                retryPosters()
                return
            }
            val was = show?.let { cardKey(it) }
            // Another source of the same row: the title and the cards stay where they are and change their content.
            val inPlace = switching && watchRow.childCount > 0 && list.isNotEmpty() && cardCurrent != null
            switching = false
            watchKey = key
            watchList = list
            cardSources = cards.sources
            cardCurrent = cards.current
            if (view !is ThemeCards) for (uri in cards.ahead) prefetchPoster(uri)
            if (cardsPage) pickCardsRows((settingsList.indexOfChild(currentFocus) - 1).coerceIn(0, CARDS_ROWS.size - 1)) // child 0 is the note
            if (view is ThemeCards) selected = if (inPlace) 0 else // the same show, whatever place it has now
                list.indexOfFirst { cardKey(it) == was }.takeIf { it >= 0 } ?: selected.coerceIn(0, maxOf(0, list.size - 1))
            val focused = watchRow.hasFocus()
            if (view?.renew() == true) {
                showTitle(fade = inPlace)
                placeRow(animate = false)
                watchRow.post { fitInk() }
                ui.post { if (watchKey == key) addCardsTo(CARDS_AHEAD - 1) }
                if (focused && list.isEmpty()) a.homeFallback(null)?.requestFocus()
                tell()
                a.restoreHomeRef()
                a.restoreCardScroll()
                return
            }
            if (inPlace) { // no wait for posters: each one fades in on its card when it is there
                showTitle(fade = true)
                swapCards()
                tell()
                a.restoreHomeRef() // a saved cards ref from a recreate lands now the cards exist
                a.restoreCardScroll() // …and the saved cards scroll, even when focus already landed
                return
            }
            showTitle()
            val focusedAt = watchRow.indexOfChild(currentFocus?.parent as? View)
            val focusedKey = (currentFocus?.getTag(R.id.watchRow) as? Prog)?.let { cardKey(it) } // the same show, whatever place it has now
            watchRow.removeAllViews()
            if (view == null) selected = 0
            placeRow(animate = false)
            // ~16 ms per card here and only four show at once: the first four now, the next four on the next frame.
            addCardsTo(3)
            view?.reset()
            watchRow.post { fitInk() }
            ui.post { if (watchKey == key) addCardsTo(CARDS_AHEAD - 1) } // unless a newer list replaced this one
            if (focusedAt >= 0) {
                val at = watchList.indexOfFirst { cardKey(it) == focusedKey }.takeIf { it >= 0 } ?: focusedAt.coerceAtMost(watchList.size - 1)
                addCardsTo(at) // the card may be past the first ones that are built
                ((watchRow.getChildAt(at) as? ViewGroup)?.getChildAt(0)).let { card ->
                    a.homeFallback(card)?.requestFocus()
                }
            }
            tell()
            a.restoreHomeRef() // a saved cards ref from a recreate lands now the cards exist
            a.restoreCardScroll() // …and the saved cards scroll, even when focus already landed
        }
    }

    /** "always", "down" (hidden until Down reaches it) or "never". */
    internal fun rowShow() = with(a) { value(Prop.CARDS_SHOW).takeIf { it in ROW_SHOW } ?: "always" }

    /** While the bottom row is hidden, the app row drops into its space (true) or stays where it is. */
    internal fun rowDrops() = with(a) { value(Prop.CARDS_DROP).toBoolean() }

    /** "Icons" in the shows row: source marks in colour (true) or monochrome, apart from the app row's icon style. */
    internal fun cwColour() = with(a) { prefs.getBoolean("cw_colour", false) }

    /**
     * Puts the bottom row where "Show row" wants it. The row is built once and only slides (translationY
     * on a layer), so the move costs no layout or redraw, even on a slow TV. The app row's drop into the
     * row's place is the layout's business: [settleAppsRow] moves it here, from the same call.
     */
    internal fun placeRow(animate: Boolean) {
        val watchRow = host ?: return
        val watchScroll = scroll ?: return
        val watchTitle = title ?: return
        with(a) {
            val show = rowShow()
            val has = watchList.isNotEmpty()
            val place = ShowRows.placement(show, has, overlay || rowDrops(), rowOut)
            // With no shows, an invisible stand-in card holds the row's height, so the apps don't fall to the bottom.
            if (!has && place.spacer && watchRow.childCount == 0) watchRow.addView(watchCard(Prog(" ", " ", 0, null, null, null), 0))
            else if (!has && !place.spacer && watchRow.childCount > 0) watchRow.removeAllViews()
            val vis = when (place.vis) {
                ShowRows.Vis.GONE -> View.GONE
                ShowRows.Vis.HELD -> View.INVISIBLE // invisible keeps its space
                ShowRows.Vis.SHOWN -> View.VISIBLE
            }
            watchScroll.visibility = if (overlay && place.hidden) View.GONE else vis
            if (overlay) coverApps(watchScroll.visibility == View.VISIBLE)
            watchTitle.visibility = titleVisibility(watchScroll.visibility)
            val rowY = if (overlay) 0f else ShowRows.drop(show, has, rowDrops(), rowOut, dropSpan(), dp(24).toFloat())
            watchTitle.rowSlide(rowY, if (place.hidden) 0f else if (a.showsFocus(watchTitle)) 1f else titleAlpha, animate)
            watchScroll.rowSlide(rowY, if (place.hidden) 0f else 1f, animate)
            view?.dots?.let { it.visibility = watchScroll.visibility; it.rowSlide(rowY, if (place.hidden) 0f else 1f, animate) }
            settleAppsRow(animate)
            // The rows are layers: they move and fade without a layout, so the frost has to be told to follow them.
            glass.kick(if (animate) 320 else 0)
        }
    }

    /** The apps scroller's bottom padding as Home set it, read once before [coverApps] first changes it. */
    private var appsPadBottom = -1

    /**
     * An overlay row covers the bottom of the apps grid. While it shows, the apps scroller gets padding for the part it
     * covers and scrolls to its end, so the last rows sit above the row; on hide the padding goes back. Only a vertical
     * apps ScrollView is handled: a horizontal row is not covered this way.
     */
    private fun coverApps(shown: Boolean) {
        val apps = a.layout.appScroll as? android.widget.ScrollView ?: return
        if (appsPadBottom < 0) appsPadBottom = apps.paddingBottom
        val block = scroll?.parent as? View ?: return
        if (!shown) {
            apps.setPadding(apps.paddingLeft, apps.paddingTop, apps.paddingRight, appsPadBottom)
            return
        }
        fun fit(v: View) {
            // The cards may have been hidden again before this layout pass: then there is nothing to cover.
            if (scroll?.visibility != View.VISIBLE) return
            val appAt = IntArray(2).also { apps.getLocationInWindow(it) }
            val blockAt = IntArray(2).also { v.getLocationInWindow(it) }
            val covered = maxOf(0, appAt[1] + apps.height - blockAt[1])
            apps.setPadding(apps.paddingLeft, apps.paddingTop, apps.paddingRight, appsPadBottom + covered)
            val child = apps.getChildAt(0)
            val end = maxOf(0, (child?.height ?: 0) + apps.paddingTop + apps.paddingBottom - apps.height)
            apps.smoothScrollTo(0, end)
            a.glass.kick(320) // the scroll moves the tiles: the frost follows
        }
        // The cards' place is only known after their layout pass; when none is pending, it is known now.
        if (!block.isLayoutRequested) fit(block)
        else block.addOnLayoutChangeListener(object : View.OnLayoutChangeListener {
            override fun onLayoutChange(v: View, l: Int, t: Int, r: Int, b: Int, ol: Int, ot: Int, or: Int, ob: Int) {
                v.removeOnLayoutChangeListener(this)
                fit(v)
            }
        })
    }

    /**
     * Cards exist up to index [last] only: the four on screen and the four after them, more as focus moves on.
     * Every card costs drawing time on each frame of the home screen (20 dropped ~6% of frames on the test
     * TV, 8 about 2%), on screen or not, so the rest of the list waits until focus gets near.
     */
    internal fun addCardsTo(last: Int) {
        val watchRow = host ?: return
        with(a) {
            while (watchRow.childCount <= minOf(last, watchList.size - 1)) {
                watchRow.addView(watchCard(watchList[watchRow.childCount], watchRow.childCount))
            }
        }
    }

    /** The cards' grid width: the scroller's inner width, or the screen formula before the first layout. */
    private fun gridWidth() = with(a) {
        scroll?.let { it.width - it.paddingLeft - it.paddingRight }?.takeIf { it > 0 }
            ?: (resources.displayMetrics.widthPixels - dp(96))
    }

    /**
     * Up to four posters across, as many as fit the row's width at [CARD_MIN_DP] minimum, so a narrow box gets fewer,
     * bigger ones. Progress sits on the artwork's bottom edge; title and details (source, episode, time left) go underneath.
     */
    internal fun watchCard(p: Prog, index: Int): View {
        view?.let { return it.card(p, index) }
        with(a) {
            val gap = dp(look.space.gridGap)
            val w = cardWidth(index)
            val col = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                clipChildren = false
                layoutParams = LinearLayout.LayoutParams(w, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                    if (index > 0) marginStart = gap
                }
            }
            val img = ImageView(this).apply {
                scaleType = ImageView.ScaleType.CENTER_CROP
                setBackgroundColor(if (dark) DARK_SURFACE else 0xFFDDE1E5.toInt())
            }
            // Long titles scroll while their poster is focused instead of staying cut off.
            val title = TextView(this).apply {
                text = p.title
                textSize = 14f
                setPadding(0, dp(6), 0, 0)
                isSingleLine = true
                ellipsize = TextUtils.TruncateAt.END // MARQUEE while focused
                marqueeRepeatLimit = -1
                ink(this, watchInk)
                // TextView widens its clip by the shadow, so a scrolling title would show past the card's sides.
                addOnLayoutChangeListener { v, l, t, r, b, _, _, _, _ -> v.clipBounds = Rect(0, -dp(4), r - l, b - t + dp(4)) }
            }
            val frame = FrameLayout(this)
            // The poster fills the card, so frost under it would never show and would only cost work on every frame.
            style(frame, dp(look.shape.cardRadius), card = true, lift = partLift(look.focus.lift, CARD_LIFT), frost = false,
                // The title sits titleGap above the cards: a focused card rises no further than that.
                top = minOf(BLEED_TOP, look.space.titleGap)) { focused ->
                title.isSelected = focused
                title.ellipsize = if (focused) TextUtils.TruncateAt.MARQUEE else TextUtils.TruncateAt.END
                if (focused) {
                    lastCard = frame
                    host?.let { pick(it.indexOfChild(col)); addCardsTo(it.indexOfChild(col) + CARDS_AHEAD) }
                }
            }
            frame.addView(img, MATCH_PARENT, MATCH_PARENT)
            frame.setOnClickListener { (frame.getTag(R.id.watchRow) as? Prog)?.let { open(it) } }
            // 2:1 keeps logos and badges that providers bake into 16:9 art.
            col.addView(frame, LinearLayout.LayoutParams(w, cardWidth(cardsAcross() - 1) / 2))
            // Thin bar under the poster, card width. Kept (invisible) when there's no progress so titles line up.
            col.addView(ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
                max = 100
                progressDrawable = progressBarDrawable(watchInk)
            }, LinearLayout.LayoutParams(w, dp(3)).apply { topMargin = dp(8) })
            col.addView(title)
            col.addView(TextView(this).apply {
                text = p.sub
                textSize = 12f
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                ink(this, watchInk)
                alpha = 0.8f
                setPadding(0, dp(2), 0, 0)
                compoundDrawablePadding = dp(6)
            })
            bindCard(col, p)
            return col
        }
    }

    /**
     * Keep the card and focus in place. Text and posters crossfade together.
     */
    internal fun bindCard(col: ViewGroup, p: Prog, fade: Boolean = false, delay: Long = 0) {
        with(a) {
            val frame = col.getChildAt(0) as ViewGroup
            val img = frame.getChildAt(0) as ImageView
            val bar = col.getChildAt(1) as ProgressBar
            val title = col.getChildAt(2) as TextView
            val sub = col.getChildAt(3) as TextView
            frame.setTag(R.id.watchRow, p) // holding OK hides it (see onHold)
            frame.contentDescription = p.title
            val icon = sourceIcon(p.pkg)
            bar.setProgress(p.progress, fade && ValueAnimator.areAnimatorsEnabled())
            bar.visibility = if (p.progress > 0) View.VISIBLE else View.INVISIBLE
            val slide = fade && ValueAnimator.areAnimatorsEnabled()
            val dx = switchX * dp(SLIDE).toFloat()
            val dy = switchY * dp(SLIDE).toFloat()
            fun swap(v: View, rest: Float, after: Long, set: () -> Unit) = if (slide) slideSwap(v, rest, delay + after, dx, dy, set) else set()
            swap(title, 1f, 0) { title.text = p.title }
            swap(sub, 0.8f, 20) {
                sub.text = p.sub
                icon?.setBounds(0, 0, dp(12), dp(12))
                sub.setCompoundDrawablesRelative(icon, null, null, null)
                // A plain mark (not the app's own icon, not in brand colour) follows the text, as fitInk tints it.
                sub.tag = if (LOGOS[p.pkg]?.second == false && (!cwColour() || BRAND_COLOURS[p.pkg] == null)) INK_MARK else null
                if (sub.tag == INK_MARK) icon?.setTint(watchInk)
                // Split by source, a card without details keeps their space, or the row would change height with the source.
                sub.visibility = if (p.sub.isNotEmpty() || icon != null) View.VISIBLE else if (cardsMode() == ShowRows.MIXED) View.GONE else View.INVISIBLE
            }
            if (!slide || img.getTag(R.id.poster_loaded) == p.image) loadPoster(img, p.image)
            else swap(img, 1f, 0) {
                // Out of sight now: put the new poster in at once (no crossfade from the old one), or the empty card to fade into.
                val bmp = p.image?.let { pictureStore.cached(it) }
                if (bmp != null) { img.tag = p.image; img.setTag(R.id.poster_loaded, p.image); img.setImageDrawable(BitmapDrawable(resources, bmp)) }
                else { img.setImageDrawable(ColorDrawable(Color.TRANSPARENT)); img.setTag(R.id.poster_loaded, null); loadPoster(img, p.image) }
            }
            view?.bind(col, p)
        }
    }

    /**
     * [v] moves out against the key's direction and fades, [set] changes its content while it is out of sight, then it comes in
     * from the other side to [rest] alpha. These are view properties, so the GPU moves what is drawn and nothing is drawn again
     * on each frame. The card frame clips the poster, so the card stays still and only its picture moves.
     */
    internal fun slideSwap(v: View, rest: Float, delay: Long, dx: Float, dy: Float, set: () -> Unit) {
        with(a) {
            v.animate().cancel()
            v.animate().translationX(-dx).translationY(-dy).alpha(0f).setStartDelay(delay).setDuration(SLIDE_OUT_MS)
                .setInterpolator(android.view.animation.AccelerateInterpolator()).withEndAction {
                    set()
                    v.translationX = dx; v.translationY = dy
                    v.animate().translationX(0f).translationY(0f).alpha(rest).setStartDelay(0).setDuration(CARD_SLIDE_MS - SLIDE_OUT_MS)
                        .setInterpolator(CrossfadeLabel.EASE).withEndAction(null).start()
                }.start()
        }
    }

    /**
     * Another source of the same row: the cards that are there change their content in place (title, poster, progress), the
     * ones the new source has more of fade in and the ones it has fewer of fade out. Nothing slides and the row keeps its place.
     */
    internal fun swapCards() {
        val watchRow = host ?: return
        val watchScroll = scroll ?: return
        with(a) {
            for (i in watchRow.childCount - 1 downTo 0) if (watchRow.getChildAt(i).tag == FADING) watchRow.removeViewAt(i)
            val kept = minOf(watchRow.childCount, watchList.size)
            // A new source starts at its first show, at the start of the row.
            if (watchRow.hasFocus()) (watchRow.getChildAt(0) as ViewGroup).getChildAt(0).requestFocus()
            pick(0)
            if (view != null) view.select(0) else (watchScroll as? android.widget.HorizontalScrollView)?.smoothScrollTo(0, 0)
            // Only the cards on screen move, left to right; the ones past them change at once. Carousel text fades with its
            // panel's width, so its panels change content at once.
            for (i in 0 until kept) bindCard(watchRow.getChildAt(i) as ViewGroup, watchList[i], fade = i < 4 && view == null, delay = i * STAGGER_MS)
            for (i in watchRow.childCount - 1 downTo kept) {
                val col = watchRow.getChildAt(i)
                if (col.hasFocus()) (watchRow.getChildAt(kept - 1) as ViewGroup).getChildAt(0).requestFocus()
                col.tag = FADING
                col.animate().alpha(0f).setDuration(SWAP_OUT_MS).withEndAction { watchRow.removeView(col) }.start()
            }
            val before = watchRow.childCount
            addCardsTo(3)
            for (i in before until watchRow.childCount) watchRow.getChildAt(i).apply { alpha = 0f; animate().alpha(1f).setStartDelay(i * STAGGER_MS).setDuration(CARD_SLIDE_MS).start() }
            placeRow(animate = false)
            watchRow.post { fitInk() }
            val key = watchKey
            ui.post { if (watchKey == key) addCardsTo(CARDS_AHEAD - 1) }
        }
    }

    /** [ink] fills it; the track is a faint version on the same side, light behind white and dark behind near-black. */
    internal fun progressBarDrawable(ink: Int = a.fg): Drawable {
        with(a) {
            fun bar(color: Int) = GradientDrawable().apply { cornerRadius = dp(2).toFloat(); setColor(color) }
            return LayerDrawable(arrayOf(
                bar(if (Color.luminance(ink) > 0.5f) 0x40FFFFFF else 0x26000000),
                ClipDrawable(bar(ink), Gravity.START, ClipDrawable.HORIZONTAL),
            )).apply {
                setId(0, android.R.id.background)
                setId(1, android.R.id.progress)
            }
        }
    }

    internal fun open(p: Prog) {
        with(a) {
            prefs.edit().putLong("t_${p.pkg}", System.currentTimeMillis()).apply()
            val from = currentFocus?.takeIf { it.getTag(R.id.watchRow) is Prog }
            try {
                val link = Intent.parseUri(p.intent, Intent.URI_INTENT_SCHEME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                startApp(link.inPublisher(p.pkg, packageManager), from)
            } catch (e: Exception) {
                p.pkg?.let { packageManager.getLeanbackLaunchIntentForPackage(it) }?.let { startApp(it, from) }
            }
        }
    }

    internal fun loadPoster(v: ImageView, uri: String?) {
        with(a) {
            v.tag = uri // a load still on its way for the show this card had finds another uri here and drops its picture
            if (uri == null) {
                v.setImageDrawable(null)
                v.setTag(R.id.poster_loaded, null)
                return
            }
            if (v.getTag(R.id.poster_loaded) == uri) return
            pictureStore.cached(uri)?.let { showPoster(v, uri, it); return }
            prefetchPoster(uri, notify = true)
        }
    }

    /** Loads [uri] on a poster thread without holding the row or its screen; the main-thread result is picked up weakly. */
    private fun prefetchPoster(uri: String, notify: Boolean = false) {
        if (pictureStore.cached(uri) != null || !loading.add(uri)) return
        val wide = posterWide
        val bitmaps = pictureStore
        val load = loading
        val rowRef = WeakReference(this)
        bitmaps.background(local = false) {
            val bmp = try {
                attempt("Poster $uri") { // retried by retryPosters()
                    if (wide > 0) bitmaps.decodeUri(uri, wide, exact = true) else bitmaps.decodeUri(uri)
                }
            } finally {
                load.remove(uri)
            } ?: return@background
            bitmaps.retain(uri, bmp)
            if (notify) bitmaps.onMain {
                val row = rowRef.get() ?: return@onMain
                if (!row.a.isDestroyed) row.posterArrived(uri)
            }
        }
    }

    /** A poster is in the cache: each card that wants it shows it, whichever load fetched it. */
    internal fun posterArrived(uri: String) {
        val watchRow = host ?: return
        with(a) {
            if (isDestroyed) return
            val bmp = pictureStore.cached(uri) ?: return
            for (i in 0 until watchRow.childCount) {
                val img = ((watchRow.getChildAt(i) as? ViewGroup)?.getChildAt(0) as? ViewGroup)?.getChildAt(0) as? ImageView ?: continue
                if (img.tag == uri) showPoster(img, uri, bmp)
            }
        }
    }

    internal fun showPoster(v: ImageView, uri: String, bmp: Bitmap) {
        with(a) {
            if (v.getTag(R.id.poster_loaded) == uri) return
            v.setTag(R.id.poster_loaded, uri)
            val next = BitmapDrawable(resources, bmp)
            val old = v.drawable.let { if (it is TransitionDrawable) it.getDrawable(1) else it }
            if (old == null || !ValueAnimator.areAnimatorsEnabled()) {
                v.setImageDrawable(next)
                return
            }
            val fade = TransitionDrawable(arrayOf(old, next)).apply { isCrossFadeEnabled = true }
            v.setImageDrawable(fade)
            // TransitionDrawable does not apply the system duration scale; match the text's ValueAnimator.
            val duration = (POSTER_FADE_MS * Settings.Global.getFloat(contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)).toLong()
            fade.startTransition(duration.toInt())
            ui.postDelayed({ if (!isDestroyed && v.drawable === fade) v.setImageDrawable(next) }, duration)
        }
    }

    /** Cards whose poster never arrived (offline, server timeout) try again; loaded ones are left alone. */
    internal fun retryPosters() {
        restCover() // also on network recovery, even if the selected show did not change
        a.parts?.retryPictures()
        if (view is ThemeCards) return // it has no others
        val watchRow = host ?: return
        with(a) {
            for (i in 0 until watchRow.childCount) {
                val img = ((watchRow.getChildAt(i) as? ViewGroup)?.getChildAt(0) as? ViewGroup)?.getChildAt(0) as? ImageView ?: continue
                if (img.tag != img.getTag(R.id.poster_loaded)) loadPoster(img, img.tag as? String)
            }
        }
    }
}
