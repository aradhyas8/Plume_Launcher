package dev.plume.home

import dev.plume.MainActivity.Companion.CARDS_AHEAD
import dev.plume.MainActivity.Companion.WRITE_EPG
import dev.plume.MainActivity.Companion.DARK_SURFACE
import dev.plume.MainActivity.Companion.DECELERATE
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
import android.graphics.BitmapFactory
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
import dev.plume.theme.PerRow
import dev.plume.theme.ShowMode
import dev.plume.ui.CrossfadeLabel
import dev.plume.ui.decode
import dev.plume.ui.dp
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL

internal class WatchRow(
    private val a: MainActivity,
    internal val host: LinearLayout?,
    internal val title: CrossfadeLabel?,
    internal val scroll: View?,
    private val show: ShowMode? = null,
    private val perRow: PerRow? = null,
) {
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
    internal var spacer: View? = null // holds the row's height with no shows and "Stays put" (see spaceHolder)
    private var spacerSize: Pair<Int, Int>? = null // the spacer's width and height, measured once from a card

    /** Where the new content of a source change comes from: +1 right or below, -1 left or above (the key's direction). */
    internal var switchX = 0
    internal var switchY = 0

    /** The card that [key] names, with the cards built up to it; null when it left the row (hidden, off the list). */
    internal fun viewFor(key: String): View? {
        val at = with(a) { watchList.indexOfFirst { cardKey(it) == key } }
        if (at < 0) return null
        addCardsTo(at)
        return (host?.getChildAt(at) as? ViewGroup)?.getChildAt(0)
    }

    /** The card focus goes to from the other rows: the last one, else the first; null while the group is not in the nav. */
    internal fun first(): View? {
        if (!cardsShown()) return null
        return lastCard?.takeIf { it.isAttachedToWindow } ?: firstCard()
    }

    /** True when the cards row is a stop on Home: it is on screen and has shows. A spacer is neither a card nor focusable. */
    internal fun cardsShown() = watchList.isNotEmpty() && scroll?.visibility == View.VISIBLE

    /** The first card, however many are built; null while a spacer holds the row's space. */
    internal fun firstCard(): View? = (host?.getChildAt(0) as? ViewGroup)?.getChildAt(0)

    /** Draws the row again from the lists it has (a look change that the cards are built with, such as source icons). */
    internal fun redraw() {
        watchKey = null
        showWatchNext(Cards(cardSources, cardCurrent, watchList))
    }

    internal fun refreshWatchNext() {
        with(a) {
            if (checkSelfPermission(TV_LISTINGS) != PackageManager.PERMISSION_GRANTED) {
                android.util.Log.w("Plume", "continue watching: no $TV_LISTINGS")
                showWatchNext(Cards(emptyList(), null, emptyList()))
                return
            }
            io.execute {
                val cards = try {
                    watchData.query(apps)
                } catch (e: Exception) {
                    android.util.Log.w("Plume", "continue watching failed ($e)")
                    Cards(emptyList(), null, emptyList())
                }
                ui.post { if (!isDestroyed) homeCards.showWatchNext(cards) }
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

    /** By title: Left or Right on the title shows the next or the previous source. */
    internal fun cycleSource(d: Int) {
        with(a) {
            switchX = d; switchY = 0
            switchTo(ShowRows.beside(cardSources.map { it.key }, cardCurrent?.key, d) ?: return) // stops at the ends, as the arrows show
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

    /**
     * The row's own keys, so `routeKey` names no view of it: the title pill (By title: Left/Right or OK shows another
     * source) and channel paging (Per channel: Down/Up on a card shows the next or previous source). True when the row
     * took the key; Home navigation never sees it.
     */
    internal fun key(e: KeyEvent, confirm: Boolean): Boolean {
        with(a) {
            val f = currentFocus
            if (title != null && f === title && (confirm || e.keyCode == KeyEvent.KEYCODE_DPAD_LEFT || e.keyCode == KeyEvent.KEYCODE_DPAD_RIGHT)) {
                if (e.action == KeyEvent.ACTION_DOWN && e.repeatCount == 0) cycleSource(if (e.keyCode == KeyEvent.KEYCODE_DPAD_LEFT) -1 else 1)
                return true
            }
            if (e.action == KeyEvent.ACTION_DOWN && e.repeatCount == 0 && cardsMode() == ShowRows.PER_CHANNEL &&
                settingsScrim.visibility != View.VISIBLE && allApps.visibility != View.VISIBLE &&
                f?.getTag(R.id.watchRow) is Prog &&
                (e.keyCode == KeyEvent.KEYCODE_DPAD_DOWN || e.keyCode == KeyEvent.KEYCODE_DPAD_UP) &&
                pageSource(if (e.keyCode == KeyEvent.KEYCODE_DPAD_DOWN) 1 else -1)
            ) return true
        }
        return false
    }

    internal fun switchTo(key: String) {
        with(a) {
            prefs.edit().putString("cards_src", key).apply()
            switching = true
            // The title answers the key at once; the cards follow when the new list is read.
            cardSources.firstOrNull { it.key == key }?.let { cardCurrent = it; showTitle(fade = true) }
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
            watchTitle.setOnFocusChangeListener { _, focused ->
                watchTitle.chip = focused
                watchTitle.animate().alpha(if (focused) 1f else titleAlpha).setDuration(160).start()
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
                alpha = if (watchTitle.isFocused) 255 else 0
            }
            watchTitle.setCompoundDrawablesRelative(null, null, arrows, null)
            val side = if (cycle) dp(12) else 0
            watchTitle.setPaddingRelative(side, dp(4), side, dp(4))
            val lp = watchTitle.layoutParams as LinearLayout.LayoutParams
            val start = -side
            if (lp.marginStart != start) { lp.marginStart = start; watchTitle.layoutParams = lp }
            val room = ((resources.displayMetrics.widthPixels - dp(96)) * 2 / 3).toFloat()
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
                packageManager.getApplicationIcon(pkg).mutate().apply { if (!colour) colorFilter = GREYSCALE }
            } catch (e: PackageManager.NameNotFoundException) {
                null
            }
        }
    }

    internal fun cardsMode() = with(a) { watchData.cardsMode() }

    internal fun showWatchNext(cards: Cards) {
        // A layout with no cards row (the wall) still keeps the data: an in-place theme switch hands it
        // to the next layout's row, and an empty hand-off would hide that row until the next refresh.
        val watchRow = host ?: run {
            watchList = cards.list
            cardSources = cards.sources
            cardCurrent = cards.current
            return
        }
        with(a) {
            val list = cards.list
            val key = ShowRows.stamp(cards.sources.map { it.key to it.title }, cards.current?.key, list.map { "${it.title}/${it.sub}/${it.progress}/${it.image}" })
            if (key == watchKey) { // unchanged: keep views (and focus) as they are, just fill in missing posters
                retryPosters()
                return
            }
            // Another source of the same row: the title and the cards stay where they are and change their content.
            val inPlace = switching && spacer == null && watchRow.childCount > 0 && list.isNotEmpty() && cardCurrent != null
            switching = false
            watchKey = key
            watchList = list
            cardSources = cards.sources
            cardCurrent = cards.current
            for (uri in cards.ahead) if (posters.get(uri) == null && loading.add(uri)) posterIo.execute {
                try { decode(uri)?.let { posters.put(uri, it) } } catch (e: Exception) { android.util.Log.w("TvHome", "poster failed: $uri ($e)") } finally { loading.remove(uri) }
            }
            if (cardsPage) pickCardsRows((settingsList.indexOfChild(currentFocus) - 1).coerceIn(0, CARDS_ROWS.size - 1)) // child 0 is the note
            if (inPlace) { // no wait for posters: each one fades in on its card when it is there
                showTitle(fade = true)
                swapCards()
                return
            }
            showTitle()
            val focusedAt = watchRow.indexOfChild(currentFocus?.parent as? View)
            val focusedKey = (currentFocus?.getTag(R.id.watchRow) as? Prog)?.let { cardKey(it) } // the same show, whatever place it has now
            watchRow.removeAllViews()
            spacer = null // it went with the rest; cards take the row from here
            placeRow(animate = false)
            // ~16 ms per card here and only four show at once: the first four now, the next four on the next frame.
            addCardsTo(3)
            watchRow.post { fitInk() }
            ui.post { if (watchKey == key) addCardsTo(CARDS_AHEAD - 1) } // unless a newer list replaced this one
            if (focusedAt >= 0) {
                val at = watchList.indexOfFirst { cardKey(it) == focusedKey }.takeIf { it >= 0 } ?: focusedAt.coerceAtMost(watchList.size - 1)
                addCardsTo(at) // the card may be past the first ones that are built
                ((watchRow.getChildAt(at) as? LinearLayout)?.getChildAt(0) ?: homeApps.first())?.requestFocus()
            }
        }
    }

    /** "always", "down" (hidden until Down reaches it) or "never". */
    internal fun rowShow() = when (show) {
        ShowMode.ALWAYS -> "always"
        ShowMode.DOWN -> "down"
        ShowMode.NEVER -> "never"
        null -> if (!a.option(dev.plume.theme.Option.ROW_SHOW)) "always"
        else a.prefs.getString("row_show", "always")?.takeIf { it in ROW_SHOW } ?: "always"
    }

    /** While the bottom row is hidden, the app row drops into its space (true) or stays where it is. */
    internal fun cardSizeFollowsRow() = perRow?.pref != null

    internal fun rowDrops() = a.option(dev.plume.theme.Option.ROW_DROP) && with(a) { prefs.getBoolean("row_drop", false) }

    /** "Icons" in the shows row: source marks in colour (true) or monochrome, apart from the app row's icon style. */
    internal fun cwColour() = with(a) { prefs.getBoolean("cw_colour", false) }

    /**
     * Puts the bottom row and the app row where "Show row" wants them. Both rows are built once and only
     * slide (translationY on a layer), so the move costs no layout or redraw, even on a slow TV.
     */
    internal fun placeRow(animate: Boolean) {
        val watchRow = host ?: return
        val watchScroll = scroll ?: return
        val watchTitle = title
        with(a) {
            val show = rowShow()
            val has = watchList.isNotEmpty()
            val drops = rowDrops()
            val place = ShowRows.placement(show, has, drops, rowOut)
            // With no shows and "Stays put", a spacer measured from a card holds the row's height, so the apps don't fall to the bottom.
            if (place.spacer) {
                if (watchRow.childCount == 0) watchRow.addView(spaceHolder())
            } else {
                spacer?.let { watchRow.removeView(it) }
                spacer = null
                if (!has && watchRow.childCount > 0) watchRow.removeAllViews()
            }
            val vis = when (place.vis) {
                ShowRows.Vis.SHOWN -> View.VISIBLE
                // Invisible keeps the row's space: "Stays put" is what the classic layout expects.
                ShowRows.Vis.HELD -> View.INVISIBLE
                ShowRows.Vis.GONE -> View.GONE
            }
            watchTitle?.visibility = vis
            watchScroll.visibility = vis
            val hidden = place.hidden
            // The cards block's own span: title and scroller with their margins, equal to the old cross-row difference without reading the app row.
            fun margins(v: View) = (v.layoutParams as? ViewGroup.MarginLayoutParams)?.let { it.topMargin + it.bottomMargin } ?: 0
            val span = ((watchTitle?.height ?: 0) + watchScroll.height + (watchTitle?.let(::margins) ?: 0) + margins(watchScroll)).toFloat().coerceAtLeast(0f)
            val drop = ShowRows.drop(show, has, drops, rowOut, span, dp(24).toFloat())
            val appY = if (hidden && drops) drop else 0f
            fun move(v: View, y: Float, alphaTo: Float) {
                if (v.translationY == y && v.alpha == alphaTo) return // a layer for a view that doesn't move only costs frames
                if (animate) v.animate().translationY(y).alpha(alphaTo).setDuration(250).setInterpolator(DECELERATE).start()
                else { v.animate().cancel(); v.translationY = y; v.alpha = alphaTo }
            }
            layout.appsTitle?.let { move(it, appY, it.alpha) }
            layout.appScroll?.let { move(it, appY, 1f) }
            watchTitle?.let { move(it, drop, if (hidden) 0f else if (it.isFocused) 1f else titleAlpha) }
            move(watchScroll, drop, if (hidden) 0f else 1f)
            // The rows are layers: they move and fade without a layout, so the frost has to be told to follow them.
            glass.kick(if (animate) 320 else 0)
        }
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
                watchRow.addView(watchCard(watchList[watchRow.childCount], watchRow.childCount > 0))
            }
        }
    }

    /** The cards' grid width: the scroller's inner width, or the screen formula before the first layout. */
    private fun gridWidth() = with(a) {
        scroll?.let { it.width - it.paddingLeft - it.paddingRight }?.takeIf { it > 0 }
            ?: (resources.displayMetrics.widthPixels - dp(96))
    }

    /**
     * A plain view the size of one card, measured once from a card with blank content. It holds the row's height while
     * there are no shows and "Stays put", and unlike the old stand-in card it is not focusable, so [cardsShown] can
     * tell an empty row from one with a card.
     */
    private fun spaceHolder(): View {
        val (w, h) = spacerSize ?: run {
            val probe = watchCard(Prog(" ", " ", 0, null, null, null), false)
            val width = gridWidth()
            probe.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED))
            (width to probe.measuredHeight).also { spacerSize = it }
        }
        return spacer ?: View(a).apply { layoutParams = LinearLayout.LayoutParams(w, h) }.also { spacer = it }
    }

    /**
     * Four posters across, each two apps-row columns wide. Progress sits on the artwork's bottom edge;
     * title and details (source, episode, time left) go underneath.
     */
    internal fun watchCard(p: Prog, gapBefore: Boolean): View {
        with(a) {
            val gap = dp(look.space.gridGap)
            val across = if (cardSizeFollowsRow()) homeApps.rowTiles() else perRow?.count ?: 4
            val w = ((gridWidth() - gap * (across - 1)) / across).coerceAtLeast(1)
            val col = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                clipChildren = false
                layoutParams = LinearLayout.LayoutParams(w, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                    if (gapBefore) marginStart = gap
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
            style(frame, dp(look.shape.cardRadius), card = true, lift = 1.1f, frost = false) { focused ->
                title.isSelected = focused
                title.ellipsize = if (focused) TextUtils.TruncateAt.MARQUEE else TextUtils.TruncateAt.END
                if (focused) {
                    lastCard = frame
                    host?.let { addCardsTo(it.indexOfChild(col) + CARDS_AHEAD) }
                }
            }
            frame.addView(img, MATCH_PARENT, MATCH_PARENT)
            frame.setOnClickListener { (frame.getTag(R.id.watchRow) as? Prog)?.let { open(it) } }
            // 2:1 keeps logos and badges that providers bake into 16:9 art.
            col.addView(frame, LinearLayout.LayoutParams(w, w / 2))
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
                val bmp = p.image?.let { posters.get(it) }
                if (bmp != null) { img.tag = p.image; img.setTag(R.id.poster_loaded, p.image); img.setImageDrawable(BitmapDrawable(resources, bmp)) }
                else { img.setImageDrawable(ColorDrawable(Color.TRANSPARENT)); img.setTag(R.id.poster_loaded, null); loadPoster(img, p.image) }
            }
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
        spacer?.let { watchRow.removeView(it) }
        spacer = null
        with(a) {
            for (i in watchRow.childCount - 1 downTo 0) if (watchRow.getChildAt(i).tag == FADING) watchRow.removeViewAt(i)
            val kept = minOf(watchRow.childCount, watchList.size)
            // A new source starts at its first show, at the start of the row.
            if (watchRow.hasFocus()) (watchRow.getChildAt(0) as ViewGroup).getChildAt(0).requestFocus()
            (watchScroll as? android.widget.HorizontalScrollView)?.smoothScrollTo(0, 0)
            // Only the cards on screen move, left to right; the ones past them change at once.
            for (i in 0 until kept) bindCard(watchRow.getChildAt(i) as ViewGroup, watchList[i], fade = i < 4, delay = i * STAGGER_MS)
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
                homeApps.startApp(Intent.parseUri(p.intent, Intent.URI_INTENT_SCHEME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), from)
            } catch (e: Exception) {
                p.pkg?.let { packageManager.getLeanbackLaunchIntentForPackage(it) }?.let { homeApps.startApp(it, from) }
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
            posters.get(uri)?.let { showPoster(v, uri, it); return }
            if (!loading.add(uri)) return // already on its way: posterArrived fills this card when it lands
            posterIo.execute {
                val bmp = try {
                    decode(uri)
                } catch (e: Exception) {
                    android.util.Log.w("TvHome", "poster failed: $uri ($e)") // retried by retryPosters()
                    null
                } finally {
                    loading.remove(uri)
                } ?: return@execute
                posters.put(uri, bmp)
                ui.post { posterArrived(uri) }
            }
        }
    }

    /** A poster is in the cache: each card that wants it shows it, whichever load fetched it. */
    internal fun posterArrived(uri: String) {
        val watchRow = host ?: return
        with(a) {
            if (isDestroyed) return
            val bmp = posters.get(uri) ?: return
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
        val watchRow = host ?: return
        with(a) {
            for (i in 0 until watchRow.childCount) {
                val img = ((watchRow.getChildAt(i) as? ViewGroup)?.getChildAt(0) as? ViewGroup)?.getChildAt(0) as? ImageView ?: continue
                if (img.tag != img.getTag(R.id.poster_loaded)) loadPoster(img, img.tag as? String)
            }
        }
    }
}
