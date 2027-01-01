package dev.plume.home

import dev.plume.theme.AUTO_COLUMNS
import dev.plume.theme.AppGroup
import dev.plume.theme.Component
import dev.plume.theme.Node
import dev.plume.theme.Prop
import dev.plume.theme.ThemeFile
import dev.plume.theme.ThemeSchema
import dev.plume.MainActivity.Companion.ROW_SIZES
import dev.plume.MainActivity.Companion.ROW_TILES
import dev.plume.MainActivity.Companion.DECELERATE
import dev.plume.MainActivity.Companion.ROW_ALIGN
import dev.plume.MainActivity.Companion.EDIT_KEYS
import dev.plume.MainActivity.Companion.HDMI
import dev.plume.MainActivity.Companion.INK_MARK
import android.animation.ValueAnimator
import android.app.ActivityOptions
import android.content.Intent
import android.graphics.Color
import android.graphics.Point
import android.graphics.Rect
import android.graphics.drawable.Drawable
import android.provider.Settings
import android.text.TextUtils
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.widget.FrameLayout
import android.widget.GridLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import dev.plume.MainActivity
import dev.plume.R
import dev.plume.home.App
import dev.plume.home.AppPictures
import dev.plume.home.Prog
import dev.plume.home.appTile
import dev.plume.home.fitInk
import dev.plume.home.iconStyleOf
import dev.plume.home.inRow
import dev.plume.home.ink
import dev.plume.home.isBannerStyle
import dev.plume.home.pinsAfterSourcesUpdate
import dev.plume.home.sortApps
import dev.plume.home.style
import dev.plume.allapps.showMobileApps
import dev.plume.home.tile
import dev.plume.remote.Remap
import dev.plume.ui.fittingLabel
import dev.plume.ui.FittingLabel
import dev.plume.ui.TurnRow
import dev.plume.ui.ancestor
import dev.plume.ui.dp
import java.io.IOException
import java.lang.ref.WeakReference
import dev.plume.settings.renderSettings

/**
 * Where a key moves the tile at [at] in [count] tiles laid out as [items], with [perRow] across, or -1 when the key
 * does not move inside the apps (an edge, or an axis this layout does not use). A row steps Left/Right and a column
 * Up/Down, and both stop at their ends; a grid steps one cell sideways, keeps its column vertically (or goes to the
 * last tile of a shorter last row), and clamps at every edge. An index of -1 means "leave the group", which is how Up/Down reach the row above/below.
 * A [paged] row runs on through its rows with Left/Right; Up/Down go to the nearest app in the row before or after,
 * matching columns by [align]. [total] is how many tiles are drawn; [count] is how many the key may reach.
 */
internal fun appStep(at: Int, key: Int, count: Int, items: Items, perRow: Int = 1, paged: Boolean = false,
                     align: String = "left", total: Int = count): Int {
    if (at !in 0 until count) return -1
    val n = perRow.coerceAtLeast(1)
    return when (key) {
        KeyEvent.KEYCODE_DPAD_LEFT -> when {
            items == Items.ROW -> if (at == 0) -1 else at - 1
            items == Items.GRID && at % n > 0 -> at - 1
            else -> -1
        }
        KeyEvent.KEYCODE_DPAD_RIGHT -> when {
            items == Items.ROW -> if (at == count - 1) -1 else at + 1
            items == Items.GRID && at % n < n - 1 && at < count - 1 -> at + 1
            else -> -1
        }
        KeyEvent.KEYCODE_DPAD_UP -> when {
            items == Items.COLUMN -> if (at == 0) -1 else at - 1
            items == Items.GRID && at >= n -> at - n
            paged && at >= n -> {
                val row = at / n - 1
                val from = minOf(n, total - (at / n) * n)
                val to = minOf(n, total - row * n)
                minOf(row * n + nearestColumn(at % n, from, to, n, align), count - 1)
            }
            else -> -1
        }
        KeyEvent.KEYCODE_DPAD_DOWN -> when {
            items == Items.COLUMN -> if (at == count - 1) -1 else at + 1
            items == Items.GRID && at / n < (count - 1) / n -> minOf(at + n, count - 1)
            paged && at / n < (count - 1) / n -> {
                val row = at / n + 1
                val from = minOf(n, total - (at / n) * n)
                val to = minOf(n, total - row * n)
                minOf(row * n + nearestColumn(at % n, from, to, n, align), count - 1)
            }
            else -> -1
        }
        else -> -1
    }
}

/** Where Left/Right moves tile [at] among tiles with group ids [ids]: only inside its own group, -1 at its edge. */
internal fun groupStep(at: Int, key: Int, ids: List<String?>): Int {
    if (at !in ids.indices) return -1
    val to = when (key) {
        KeyEvent.KEYCODE_DPAD_LEFT -> at - 1
        KeyEvent.KEYCODE_DPAD_RIGHT -> at + 1
        else -> return -1
    }
    return to.takeIf { it in ids.indices && ids[it] == ids[at] } ?: -1
}

/** Column [at] of a row of [from] tiles, moved to the nearest column of a row of [to] tiles, by [align]. */
internal fun nearestColumn(at: Int, from: Int, to: Int, across: Int, align: String): Int {
    fun space(k: Int) = when (align) {
        "centre" -> across - k
        "right" -> 2 * (across - k)
        else -> 0
    }
    return Math.floorDiv(2 * at + space(from) - space(to), 2).coerceIn(0, to - 1)
}

/** How many apps Home draws: [total], capped to [maxRows] rows of [columns]. */
internal fun visibleAppCount(total: Int, columns: Int, maxRows: Int?): Int =
    if (maxRows == null) total else minOf(total, maxRows * columns.coerceAtLeast(1))

/** The arrows of the keys that move an app among [count] laid out as [items], for the hint: what [appStep] lets them do. */
internal fun moveArrows(count: Int, items: Items, perRow: Int, paged: Boolean = false): String {
    val n = count.coerceAtLeast(2) // one app alone still names the way its row or column runs
    return listOf(KeyEvent.KEYCODE_DPAD_LEFT to "◀", KeyEvent.KEYCODE_DPAD_RIGHT to "▶", KeyEvent.KEYCODE_DPAD_UP to "▲", KeyEvent.KEYCODE_DPAD_DOWN to "▼")
        .filter { (key, _) -> (0 until n).any { appStep(it, key, n, items, perRow, paged) >= 0 } }.joinToString(" ") { it.second }
}

/** An app line's room above and below its tile, in dp. */
internal const val ICON_ROW_PAD = 4

/**
 * The gap between an icon-size column's lines (and banners), in dp: five 64 dp lines, or three sidebar-wide banners,
 * fill a 960x540 Rail column whole.
 */
internal const val ICON_ROW_GAP = 6

/** The standard home row's width in dp at 960 dp: the box the reference tile sizes come from. */
internal const val REF_ROW_DP = 864

/** The wide start margin of the first tile of each later app group, in place of `gridGap`, in dp. */
internal const val GROUP_GAP = 44

/** The height of the group names row, in dp: the same line as the row label. */
internal const val GROUP_NAME_HEIGHT = 20

/** How long a paged apps row takes to turn to another of its rows. */
private const val TURN_MS = 250L

/** Tiles across a Largest-size row (ROW_SIZES "largest"): the widest a tile may get in a vertical presentation. */
internal const val LARGEST_TILES = 4

/**
 * Item [index]'s width when [across] items with [gap] between fill [box]: the share, plus one of the leftover pixels for
 * the first items of each run of [across]. Any [across] items in a row and their gaps then fill the box exactly, so the
 * next item starts past its edge, and the last of a run never takes a leftover pixel.
 */
internal fun shareWidth(box: Int, across: Int, gap: Int, index: Int): Int {
    val n = across.coerceAtLeast(1)
    val inner = box - gap * (n - 1)
    return inner / n + if (index % n < inner % n) 1 else 0
}

/**
 * Whether row tiles built at base width [built] need a rebuild at base width [base]: the base sets the row scale baked
 * into the tiles and their height. When only the leftover pixels move (see [shareWidth]), the tiles are resized in place.
 */
internal fun rowNeedsRebuild(built: Int, base: Int) = built != base

/**
 * A column or grid tile's width: tile [index]'s share of the box ([columns] across, [gap] between), never wider than
 * [max]. The container decides the cell, the item decides its own cap: a wide box leaves the spare space after its
 * tiles, and a capped tile never takes a leftover pixel.
 */
internal fun itemWidth(box: Int, columns: Int, gap: Int, max: Int, index: Int): Int {
    val n = columns.coerceAtLeast(1)
    val cell = (box - gap * (n - 1)) / n
    return (if (cell >= max) max else minOf(shareWidth(box, n, gap, index), max)).coerceAtLeast(1)
}

/**
 * Swaps the children at [i] and [j] together with their LayoutParams. A remove-and-insert would rotate the
 * tiles between them: their child indices (the saved order) would move while their params (the visual place,
 * in a grid) stayed, so the two orders would disagree after a non-adjacent move. Swapping both keeps the
 * first tile's margin-less params on whichever tile lands first.
 */
internal fun swapChildren(row: ViewGroup, i: Int, j: Int) {
    if (i == j) return
    val a = row.getChildAt(i)
    val b = row.getChildAt(j)
    val lp = a.layoutParams
    a.layoutParams = b.layoutParams
    b.layoutParams = lp
    val lo = minOf(i, j)
    val hi = maxOf(i, j)
    row.removeViewAt(hi)
    row.removeViewAt(lo)
    row.addView(if (j == lo) a else b, lo)
    row.addView(if (j == hi) a else b, hi)
}

class AppRow(private val a: MainActivity, internal val host: ViewGroup?, private val scroll: View?) {
    private val appsNode = a.component(Component.APPS)
    private val items = appsNode?.items ?: Items.ROW
    private val autoColumns = appsNode?.columns == AUTO_COLUMNS
    internal var columns = if (autoColumns) 1 else appsNode?.columns ?: 1 // auto and paged: renderApps sets the real count
        private set
    /** `apps.paged`: the tiles in rows as wide as the box, one row on show, and their names the same way; null else. */
    private val rows = host as? TurnRow
    private val nameRows = a.layout.nameRow as? TurnRow
    private val paged = rows != null
    /** `apps.all`: the first [kept] tiles are the apps on Home, which can be moved and taken out; the rest follow by name. */
    internal val all = appsNode?.all == true
    private val themeGroups = appsNode?.groups.orEmpty()
    /** True when at least one app on Home has a group of the theme now. */
    private var groupsShown = false
    /** The effective group of each tile in the row, in order; null for an app without one. */
    private var groupIds: List<String?> = emptyList()
    internal var kept = 0
        private set
    /** The row on show, or in a grid the row of the last app, from 0; else it stays 0. */
    internal var page = 0
        private set
    private var turned = 0f // where the rows stand now, counted in rows
    private var building = false
    private val turning by lazy {
        ValueAnimator.ofFloat(0f, 1f).apply {
            duration = TURN_MS
            interpolator = DECELERATE
            addUpdateListener { placeRows(it.animatedValue as Float) }
        }
    }
    /** A column with an icon size: each app is one line as wide as the box, a square tile and its name (dp). */
    private val iconSize = appsNode?.iconSize
    /** The theme draws each app itself (`apps.item`): its size, lift and name rules replace the tiles' own. */
    private val itemNode = appsNode?.item
    private val custom = itemNode != null
    internal var lastApp: View? = null
        private set
    internal var editing = false
    internal var grabbed: View? = null
        private set
    internal var moveOnce = false // moving one app from the hold menu: OK places it and editing ends
    private var rowBase = -1 // the base tile width the row was built at
    private var cardHeight = 0 // a row card's height from its width alone, before [fitCards]; 0: nothing to fit

    init {
        if (items == Items.ROW) a.layout.content?.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> fitCards() }
        if (host != null) scroll?.addOnLayoutChangeListener { view, left, _, right, _, oldLeft, _, oldRight, _ ->
            // Not mid-move: a rebuild would drop the grabbed tile.
            if (!editing && right - left != oldRight - oldLeft && view.width > view.paddingLeft + view.paddingRight) {
                // Row tiles bake the row scale (from the base width) into their insides: a new base needs a rebuild.
                // Not when the scroller wraps its tiles: its width would follow theirs and the two would chase each other.
                if (items == Items.ROW) {
                    // A run fills its box exactly, so a new box can change any tile, even when the first keeps its width
                    // (883 to 884 px, 8 across, 12 px gap: the last tile goes 99 to 100), so every tile is checked. A new
                    // base width rebuilds; leftover pixels alone resize in place, keeping focus and the scroll as they are.
                    val wraps = view.layoutParams.width == ViewGroup.LayoutParams.WRAP_CONTENT
                    if (wraps || host.childCount == 0) return@addOnLayoutChangeListener
                    if (paged && pageSize() != columns) {
                        renderApps()
                        return@addOnLayoutChangeListener
                    }
                    // A custom item bakes no row scale into itself, so it is only resized.
                    if (!custom && rowNeedsRebuild(rowBase, rowTileWidth())) renderApps()
                    else {
                        var resized = false
                        for (i in 0 until host.childCount) {
                            val tile = host.getChildAt(i)
                            val w = rowWidth(i)
                            if (tile.layoutParams.width == w) continue
                            tile.layoutParams = tile.layoutParams.apply { width = w }
                            resized = true
                        }
                        if (resized) showGroupNames(groupIds) // the names are as wide as their tiles
                    }
                    return@addOnLayoutChangeListener
                }
                // Auto columns follow the box width: a new count means a rebuild.
                if (autoColumns && fitColumns() != columns) {
                    renderApps()
                    return@addOnLayoutChangeListener
                }
                val bannerH = if (!custom && isBannerStyle(iconStyle())) itemWidth(columns - 1) * 9 / 16 else 0
                for (index in 0 until host.childCount) {
                    val tile = host.getChildAt(index)
                    val params = tile.layoutParams
                    val width = itemWidth(index % columns)
                    if (params.width == width && (bannerH == 0 || params.height == bannerH)) continue
                    params.width = width
                    if (bannerH > 0) params.height = bannerH
                    tile.layoutParams = params
                }
            }
        }
    }

    /**
     * Keeps the row's cards clear of the clock block, also while one is lifted or moved: at Largest size, with shows
     * below, there is less room than the height their width asks for. Only the height gives way, see [fitCard].
     */
    private fun fitCards() {
        val content = a.layout.content ?: return
        val tile = first()?.takeIf { cardHeight > 0 && it.height > 0 } ?: return
        fun box(v: View) = Rect(0, 0, v.width, v.height).also { content.offsetDescendantRectToMyCoords(v, it) }
        // What does not fit on the screen pushes the row down: it counts as room the row does not have.
        val column = (scroll?.parent as? View)?.parent as? LinearLayout
        val last = column?.takeIf { it.orientation == LinearLayout.VERTICAL }
            ?.let { c -> (0 until c.childCount).map(c::getChildAt).lastOrNull { it.visibility != View.GONE } }
        val over = if (last == null) 0 else
            maxOf(0, last.bottom + (last.layoutParams as ViewGroup.MarginLayoutParams).bottomMargin - (column.height - column.paddingBottom))
        val bottom = box(tile).bottom - over
        val above = a.layout.clock.inkViews.filter { it.visibility == View.VISIBLE && it.width > 0 }
            .map { box(it).bottom }.filter { it < bottom }.maxOrNull() ?: return
        val height = fitCard(cardHeight, bottom - above - a.dp(LIFT_CLEAR) - groupNamesHeight(), a.dp(76)) { reach(tile.width, it) }
        for (i in 0 until appTileCount()) host!!.getChildAt(i).let { t ->
            if (t.layoutParams.height == height) return@let
            t.layoutParams = t.layoutParams.apply { this.height = height }
            val fit = height.toFloat() / cardHeight // the mark keeps its share of the card
            val mark = (t as? ViewGroup)?.getChildAt(0) as? ImageView ?: return@let
            if (mark.scaleType == ImageView.ScaleType.CENTER_CROP) wordmarkInset(t.layoutParams.width, fit).let { mark.setPadding(it, 0, it, 0) }
            else insetMark(mark, fit)
        }
    }

    /** How far a tile of [width] x [height] px comes out above its place while it is moved, as [style] lifts it. */
    private fun reach(width: Int, height: Float): Float {
        val look = a.look
        val lift = when {
            itemNode != null -> if (itemNode.testsFocus()) 1f else look.focus.lift
            isBannerStyle(iconStyle()) -> partLift(look.focus.lift, BANNER_LIFT)
            else -> look.focus.lift
        }
        val grow = focusGrow(lift, a.dp(look.space.gridGap).toFloat(), width.toFloat(), a.dp(BLEED_SIDE).toFloat())
        val top = a.dp(BLEED_TOP).toFloat()
        val risen = focusRise(height, grow, a.dp(CLASSIC_RISE).toFloat(), look.focus.rise, top)
        return height * (grow - 1) / 2 + risen + grabRise(height, grow, risen, a.dp(GRAB_RISE).toFloat(), top)
    }

    /** The app tile whose tag is [key], or null. */
    internal fun viewFor(key: String): View? {
        val appRow = host ?: return null
        return (0 until appRow.childCount).map { appRow.getChildAt(it) }.firstOrNull { it.tag == key }
    }

    internal fun first(): View? = host?.getChildAt(0)

    /** The tile focus enters the row on: the last one focus was on while it is still there, else the first. */
    internal fun entry(): View? =
        lastApp?.takeIf { it.isAttachedToWindow && it.parent === host } ?: first()

    /** Keeps [v] as the last focused app; in a custom item, the one before stops looking selected. */
    private fun remember(v: View) {
        val before = lastApp
        if (before === v) return
        lastApp = v
        if (custom && before != null && before.parent === host) a.parts?.itemFocus(before, false, false)
    }

    /** Rule 1 inside the row: Left and Right step it, and focus stays on the row's first and last tile. */
    internal fun step(v: View, key: Int): View? {
        val appRow = host ?: return null
        val at = appStep(appRow.indexOfChild(v), key, appRow.childCount, items, columns, paged, align = rowAlign(), total = appTileCount())
        // Right on the last tile stays, and that is settled here. Left to the row's edge instead, a box would claim the
        // key first: the geometry leaves this row out of its candidates, so from a last tile that lies under the top
        // bar's right end focus would jump up to the bar.
        if (items == Items.ROW && key == KeyEvent.KEYCODE_DPAD_RIGHT && at < 0) return v
        return if (at < 0) null else appRow.getChildAt(at)
    }

    /** Whether [v] is the last tile of a grid. */
    internal fun endsGrid(v: View) = items == Items.GRID && host?.let { v.parent === it && it.indexOfChild(v) == it.childCount - 1 } == true

    /** How many tiles one row of a paged apps row holds: a full box, or as many of the theme's own fixed ones as fit. */
    private fun pageSize() = fixedWidth()?.let { fitAcross(gridWidth(), it, a.dp(a.look.space.gridGap), Int.MAX_VALUE) } ?: rowTiles()

    private fun placeRows(at: Float) {
        turned = at
        rows?.turn(at)
        nameRows?.turn(at)
    }

    /** Shows row [to]: one motion from wherever the rows stand, so a held key keeps it running; a rebuild is at once. */
    private fun turnTo(to: Int) {
        val rows = rows
        if (rows == null) {
            if (items != Items.GRID || to == page) return
            page = to
            a.parts?.changed("apps")
            return
        }
        val live = !building
        val moved = to != page
        if (!moved && live) return // there, or on the way there
        page = to
        turning.cancel()
        if (live && moved && rows.isLaidOut && animationsOn() && ValueAnimator.areAnimatorsEnabled()) {
            turning.setFloatValues(turned, to.toFloat())
            turning.start()
            a.glass.kick(TURN_MS + 50) // the frost is drawn behind the tiles: it follows them
        } else {
            placeRows(to.toFloat())
            a.glass.kick(0)
        }
        if (live && moved) a.parts?.changed("apps")
    }

    /** §4.5's apps row: its scroller's content (less the focus-lift bleed) is the box, and its own edges stay on Left and Down. */
    internal fun stop() = Stop<View>(
        id = a.component(Component.APPS)?.name ?: APPS_ID,
        box = { contentBox(a.layout.appScroll)?.takeIf { appTileCount() > 0 } },
        entry = { _, _ -> entry() },
        owns = { v -> v.parent === host },
        step = { v, key -> step(v, key) },
        edge = { v, key -> when (key) {
            KeyEvent.KEYCODE_DPAD_LEFT -> v // the first tile: focus stays
            // A row's Right on the last tile stays in [step], so rule 1 takes it before any box can. A grid may have a box on its right.
            KeyEvent.KEYCODE_DPAD_RIGHT -> v.takeIf { endsGrid(it) }
            KeyEvent.KEYCODE_DPAD_DOWN -> v // no row below the apps (no cards): focus stays
            else -> null
        } },
    )

    /** The apps, and the inputs pinned to the row: the entries the row and All apps are made of. */
    internal fun listed(): List<App> = with(a) { apps + sources.filter { it.pkg in pinnedInputs() } }

    /** Once: after an update, the inputs in the row stay pinned, and the inputs drop out of row_hidden, where only apps go now. */
    internal fun moveInputsToSources(inputs: List<App>) {
        with(a) {
            val hidden = rowHiddenSet()
            val info = packageManager.getPackageInfo(packageName, 0)
            val pins = if (info.firstInstallTime == info.lastUpdateTime) pinnedInputs() // a new install: no tile to keep
                else pinsAfterSourcesUpdate(inputs.map { it.pkg to it.offline }, hidden, pinnedInputs())
            prefs.edit()
                .putStringSet("inputs_pinned", pins)
                .putStringSet("row_hidden", hidden.filterNot { it.startsWith(HDMI) }.toSet())
                .putBoolean("inputs_moved", true)
                .apply()
        }
    }

    internal fun sortedApps(): List<App> = with(a) { sortApps(listed(), prefs, { it.pkg }, { it.label }) }

    internal fun hasGroups() = themeGroups.isNotEmpty()

    internal fun groups(): List<AppGroup> = themeGroups

    internal fun assignedGroups(): Map<String, String> = appGroups(a.prefs.getString("app_groups", null))

    internal fun setGroup(pkg: String, id: String?) {
        val assigned = assignedGroups().toMutableMap()
        if (id == null) assigned.remove(pkg) else assigned[pkg] = id
        a.prefs.edit().putString("app_groups", appGroupsText(assigned)).apply()
    }

    private fun groupNamesHeight(): Int {
        val row = a.layout.groupRow ?: return 0
        if (row.visibility != View.VISIBLE || row.childCount == 0) return 0
        val lp = row.layoutParams as? LinearLayout.LayoutParams
        val height = if (row.height > 0) row.height else a.dp(GROUP_NAME_HEIGHT)
        return height + (lp?.topMargin ?: 0) + (lp?.bottomMargin ?: 0)
    }

    /**
     * Every app, logo only, on the same 8-column grid as the Continue Watching cards (one card = two
     * tiles), so 8 show at once and the row scrolls for the rest. All apps and Settings are in the top bar.
     */
    internal fun rowAlign() = with(a) { value(Prop.ROW_ALIGN).takeIf { it in ROW_ALIGN } ?: "left" }

    /**
     * A row shorter than the screen sits left, centred or right. A longer row always starts at the left:
     * centred, the scroller would push its first tiles out of reach.
     */
    internal fun alignRow() {
        if (items != Items.ROW) return
        with(a) {
            val content = host?.parent as? View ?: return
            (content.layoutParams as FrameLayout.LayoutParams).gravity =
                if (!paged && (appTileCount() > rowTiles() || groupsShown)) Gravity.START else ROW_ALIGN[rowAlign()]!!.second
            content.requestLayout()
            val align = rowAlign()
            rows?.align = align
            nameRows?.align = align
        }
    }

    /** "all", "1", "2", "3" or "4": how many rows of a paged apps row Home draws. */
    internal fun appRows() = with(a) { value(Prop.APP_ROWS).takeIf { it in ThemeSchema.APP_ROWS } ?: Prop.APP_ROWS.classic }

    private fun maxRows(): Int? = if (paged) appRows().toIntOrNull() else null

    internal fun renderApps() {
        with(a) {
            val appRow = host ?: return
            val focusedTag = currentFocus?.tag
            // Rebuilds can happen in the background (an app or HDMI device added); only take focus if the row had it.
            // First fill after a cold start takes focus even when Android gave the default focus to the top bar:
            // the top bar sits inside content, so a hasFocus guard there would always block the first tile.
            val firstFill = appRow.childCount == 0
            // Not when focus stands where the theme's `start` or a key put it, and never over a theme's open panel.
            val takeFocus = (currentFocus == null || currentFocus?.parent === appRow || firstFill && (homePack.start == null || startWaits)) &&
                parts?.panel == null
            if (items != Items.ROW) columns = fitColumns()
            if (paged) {
                building = true
                columns = pageSize()
                rows?.across = columns
                nameRows?.across = columns
            }
            val gap = dp(look.space.gridGap)
            if (items == Items.ROW) rowBase = rowTileWidth()
            // Heights come from the base width (the last of a run, which takes no leftover pixel): one row, one height.
            val width = if (items == Items.ROW) rowTileWidth() else itemWidth(columns - 1)
            val lines = iconRows()
            val tileH = when {
                custom -> fixedHeight() ?: ViewGroup.LayoutParams.WRAP_CONTENT // as high as what is in it
                isBannerStyle(iconStyle()) -> width * 9 / 16 // 16:9 like a banner
                lines -> dp(iconSize!! + 2 * ICON_ROW_PAD)
                else -> (dp(76) * rowScale()).toInt()
            }
            cardHeight = if (items == Items.ROW && !custom && !isBannerStyle(iconStyle())) tileH else 0
            // The row sits on the bottom of its space. A banner row is shorter, so lift it by half the difference: its
            // centre stays where the card row's is, between the clock and Continue Watching. A taller row (Large,
            // Largest) grows upward only, or it would cover Continue Watching's title.
            if (items == Items.ROW) layout.appScroll?.apply {
                (layoutParams as LinearLayout.LayoutParams).bottomMargin = dp(-24) + if (tileH > 0) maxOf(0, dp(76) - tileH) / 2 else 0
                requestLayout()
            }
            val lastTag = lastApp?.tag as? String // the rebuilt row remembers the same app, even when focus is elsewhere
            if (custom) for (i in 0 until appRow.childCount) parts?.release(appRow.getChildAt(i))
            appRow.removeAllViews()
            layout.groupRow?.let { it.removeAllViews(); it.visibility = View.GONE }
            (appRow as? GridLayout)?.columnCount = columns // after removeAllViews: GridLayout rejects a count below its children's
            val hidden = rowHiddenSet()
            val nameMode = rowNames()
            val mobile = showMobileApps()
            val onHome = { app: App -> inRow(app.pkg, hidden, app.extra) }
            val shown = rowApps(sortedApps(), all, onHome, { mobile || !it.extra }) { it.label }
            val assigned = if (themeGroups.isEmpty()) emptyMap() else assignedGroups()
            val ordered = sortByGroups(shown, themeGroups, assigned) { it.pkg }
            val appGroupIds = ordered.map { appGroupOf(it.pkg, themeGroups, assigned) }
            kept = if (all) ordered.count(onHome) else ordered.size
            val drawn = ordered.take(visibleAppCount(ordered.size, columns, maxRows().takeUnless { editing }))
            val drawnGroups = appGroupIds.take(drawn.size)
            groupsShown = themeGroups.isNotEmpty() && drawnGroups.any { it != null }
            groupIds = if (groupsShown) drawnGroups else emptyList()
            val tiles = drawn.map {
                if (itemNode != null) return@map customTile(it, itemNode)
                // A banner in an icon-size column fills the line, as its picture carries the name.
                val label = items != Items.ROW && nameMode != "never" && iconSize == null
                if (lines) iconRow(it, iconSize!!, named = nameMode != "never") else appTile(it, labeled = label, forceName = label)
            }
            if (tiles.isEmpty()) {
                turnTo(0)
                building = false
                showNames()
                parts?.changed("apps")
                return
            }
            tiles.forEachIndexed { i, t ->
                t.id = View.generateViewId()
                val params = if (items == Items.ROW) {
                    LinearLayout.LayoutParams(rowWidth(i), tileH).apply {
                        if (if (paged) i % columns > 0 else i > 0) {
                            marginStart = if (groupsShown && drawnGroups[i] != drawnGroups[i - 1]) dp(GROUP_GAP) else gap
                        }
                    }
                } else {
                    GridLayout.LayoutParams(GridLayout.spec(i / columns), GridLayout.spec(i % columns)).apply {
                        this.width = itemWidth(i % columns)
                        height = tileH
                        if (i % columns != 0) marginStart = gap
                        if (i >= columns) topMargin = itemGap()
                    }
                }
                appRow.addView(t, params)
                val focusName = if (!custom && items != Items.ROW && nameMode == "focus") (t as? LinearLayout)?.getChildAt(1) else null
                focusName?.visibility = View.INVISIBLE
                val own = t.onFocusChangeListener
                t.setOnFocusChangeListener { v, _ ->
                    val focused = showsFocus(v)
                    own.onFocusChange(v, focused)
                    focusName?.visibility = if (focused) View.VISIBLE else View.INVISIBLE
                    if (focused) {
                        turnTo(appRow.indexOfChild(v) / columns)
                        remember(v)
                    }
                    showRowLabel(v, focused)
                }
            }
            lastApp = lastTag?.let { viewFor(it) }
            if (custom) lastApp?.let { parts?.itemFocus(it, it.isFocused, true) }
            showGroupNames(drawnGroups)
            showNames()
            alignRow()
            // Paged, it stays on the row of the last app, or goes at once to the one a recreate brings focus back to.
            val back = if (!paged) tiles[0] else lastApp
                ?: pendingHomeRef?.takeIf { it.group == Component.APPS.storedName }?.let { viewFor(it.key) }
                ?: tiles[minOf(page, tiles.lastIndex / columns) * columns]
            turnTo(appRow.indexOfChild(lastApp ?: back) / columns)
            if (takeFocus) (tiles.firstOrNull { it.tag == focusedTag } ?: back).requestFocus()
            building = false
            startFocus()
            restoreAppScroll() // a recreate's saved apps scroll lands once the tiles exist, focus ref or not
            parts?.changed("apps")
            // Onboarding owns the first screen; show the rearrange tip once setup is done.
            if (prefs.getBoolean("setup_done", false) && !prefs.getBoolean("tip_move", false)) {
                prefs.edit().putBoolean("tip_move", true).apply()
                toast(getString(R.string.tip_move), long = true)
            }
        }
    }

    /** Home row names: "focus" (under the focused tile only), "always" (in every tile) or "never". */
    internal fun rowNames() = with(a) { value(Prop.NAMES) }

    /** "mono", "colour" or "banner". The old on/off "colour_icons" decides until a style has been picked. */
    internal fun iconStyle() = with(a) { iconStyleOf(prefs.getString("icon_style", null), prefs.getBoolean("colour_icons", false)) }

    internal fun colourIcons() = iconStyle().let { it == "colour" || it == "banner" } // a monochrome banner row keeps the marks grey too

    /** A brand or app colour made deep enough to carry a white mark. */
    internal fun deepen(c: Int) = with(a) { Color.rgb((Color.red(c) * 0.6f).toInt(), (Color.green(c) * 0.6f).toInt(), (Color.blue(c) * 0.6f).toInt()) }

    /** "standard", "large" or "largest": how big the home row's tiles and banners are. */
    internal fun rowSize() = with(a) { value(Prop.ROW_SIZE).takeIf { it in ROW_SIZES } ?: "standard" }

    internal fun rowTiles() = with(a) { ROW_SIZES.getValue(rowSize()).second }

    /**
     * The grid the tiles fill. The row wraps its tiles, so its own width is theirs: the scroller's inner width is the
     * area they fill. Before the first layout neither is known and the screen formula is, as it always was.
     */
    internal fun gridWidth() = with(a) {
        scroll?.let { it.width - it.paddingLeft - it.paddingRight }?.takeIf { it > 0 }
            ?: (resources.displayMetrics.widthPixels - dp(96))
    }

    /** Width of a home row tile: [across] of them fill the row, eight at Standard size. */
    internal fun rowTileWidth(across: Int = rowTiles()) = (gridWidth() - a.dp(a.look.space.gridGap) * (across - 1)) / across

    /** Whether the apps are an icon-size column (vertical lines or the same column in a banner style). */
    internal fun iconColumn() = iconSize != null

    internal fun bannerStyle() = isBannerStyle(iconStyle())

    /**
     * Width to rasterize a home banner at: an icon-size column's measured size-capped width, or a row tile's width.
     * Before an icon-size column has a measured box there is no width yet (null).
     */
    internal fun bannerWidth(): Int? {
        if (iconSize == null) return rowTileWidth().takeIf { it > 0 }
        val scroll = scroll ?: return null
        val box = scroll.width - scroll.paddingLeft - scroll.paddingRight
        return if (box > 0) minOf(box, refTile(rowTiles())) else null
    }

    /** Row tile [index]'s width: [rowTileWidth] plus its leftover pixel, so a run of tiles fills the row exactly. */
    private fun rowWidth(index: Int) = fixedWidth() ?: shareWidth(gridWidth(), rowTiles(), a.dp(a.look.space.gridGap), index)

    /**
     * Columns of the grid or column now. Auto: as many as fit the box at the home row's tile size, so the grid's
     * tiles match the row's. A fixed count from the theme stays as it is.
     */
    private fun fitColumns(): Int {
        if (!autoColumns) return appsNode?.columns ?: 1
        return fitAcross(gridWidth(), fixedWidth() ?: refTile(rowTiles()), a.dp(a.look.space.gridGap), ThemeFile.MAX_COLUMNS)
    }

    /** A tile of the standard [REF_ROW_DP] row with [across] of them: Standard, Large or Largest size. */
    private fun refTile(across: Int) = (a.dp(REF_ROW_DP) - a.dp(a.look.space.gridGap) * (across - 1)) / across

    /**
     * Column [column]'s tile: its share of the box, capped at a Largest-size tile so a wide box does not stretch it.
     * An icon-size column's lines fill the box; its banners follow Size, capped to the box.
     */
    internal fun itemWidth(column: Int) =
        fixedWidth() ?: if (iconSize != null) {
            if (isBannerStyle(iconStyle())) minOf(gridWidth(), refTile(rowTiles())) else gridWidth()
        } else itemWidth(gridWidth(), columns, a.dp(a.look.space.gridGap), maxItem(), column)

    /** [v] is an app with no line of apps under it. */
    internal fun onLastLine(v: View?) = v != null && host != null && v.parent === host && (0 until host.childCount).none { host.getChildAt(it).top >= v.bottom }

    /** A custom item's own width and height in px, when the theme gave them in dp. */
    private fun fixedWidth() = itemNode?.width?.dp?.let { a.dp(it) }
    private fun fixedHeight() = itemNode?.height?.dp?.let { a.dp(it) }

    /** One app drawn by the theme's own item: the same picture as a tile, its banner baked at the item's width. */
    private fun customTile(app: App, item: Node): View {
        val width = fixedWidth() ?: if (items == Items.ROW) rowTileWidth() else itemWidth(0)
        return a.appItemView(item, app, width) { it === lastApp }
    }

    /** The gap between a vertical list's rows: an icon-size column's lines and banners sit [ICON_ROW_GAP] apart. */
    internal fun itemGap() = a.dp(if (iconSize != null) ICON_ROW_GAP else a.look.space.gridGap)

    /** Apps as lines (square tile, name beside): an icon-size column in an icon style. Banner styles keep their 16:9 tiles. */
    internal fun iconRows() = iconSize != null && !custom && !isBannerStyle(iconStyle())

    /** An app line's name and mono mark follow the row's adaptive ink; focus lifts the line and brightens its tile. */
    internal fun paintRow(line: ViewGroup) {
        with(a) {
            ((line.getChildAt(0) as? ViewGroup)?.getChildAt(0) as? ImageView)?.takeIf { it.tag == INK_MARK }?.setColorFilter(appsInk)
            (line.getChildAt(1) as? TextView)?.let { ink(it, appsInk) }
        }
    }

    /** The widest a column or grid tile gets: a Largest-size tile. */
    internal fun maxItem() = refTile(LARGEST_TILES)

    /** How much bigger the row's tiles are than at Standard size: their height and the space around the mark grow with it. */
    internal fun rowScale() = when {
        items == Items.ROW -> rowTileWidth().toFloat() / rowTileWidth(ROW_TILES)
        iconRows() -> iconSize!! / 76f // a square tile: the mark's room scales with its height against the row's 76 dp
        else -> 1f
    }

    /** The room around a row tile's mark; [fit] is how much of its full height the card has, see [fitCards]. */
    internal fun insetMark(mark: ImageView, fit: Float = 1f) {
        val s = rowScale() * fit // only home row tiles have no name: All apps keeps its one size
        val v = ((if (isBannerStyle(iconStyle())) a.dp(8) else a.dp(20)) * s).toInt() // banner rows are shorter
        val h = (a.dp(16) * s).toInt()
        mark.setPadding(h, v, h, v)
    }

    /** A wordmark is sized by its width: the room at its sides on a card of [width], [fit] of its full height. */
    internal fun wordmarkInset(width: Int = 0, fit: Float = 1f): Int {
        val inset = a.dp(14) * rowScale()
        return (inset * fit + width * (1 - fit) / 2).toInt()
    }

    /**
     * Apple TV style: the app's own banner fills the tile, rounded. Only when the banner is at least as wide as a
     * Standard-size tile, or it would be upscaled and soft (4K); null then, and the tile shows the app's mark as usual.
     * Large and Largest stretch a banner of that width a little (most are 320 px, Largest is ~400 px on a 1080p TV).
     */
    internal fun appBanner(app: App): Drawable? = with(a) {
    AppPictures.read(a, app.pkg, banner = true) ?: try {
            packageManager.getActivityBanner(app.launch)
        } catch (e: Exception) {
            null
        } }

    /** The group names above the row: one label per non-empty group, aligned with its tiles and scrolling with them. */
    private fun showGroupNames(ids: List<String?>) {
        val row = a.layout.groupRow ?: return
        row.removeAllViews()
        if (!groupsShown) {
            row.visibility = View.GONE
            return
        }
        val appRow = host ?: return
        val labels = themeGroups.mapNotNull { group ->
            val first = ids.indexOf(group.id)
            if (first < 0) return@mapNotNull null
            var last = first
            while (last + 1 < ids.size && ids[last + 1] == group.id) last++
            Triple(group, first, last)
        }
        labels.forEach { (group, first, last) ->
            var width = 0
            for (i in first..last) {
                val lp = appRow.getChildAt(i).layoutParams as LinearLayout.LayoutParams
                width += lp.width + if (i > first) lp.marginStart else 0
            }
            val firstLp = appRow.getChildAt(first).layoutParams as LinearLayout.LayoutParams
            val label = TextView(a).apply {
                text = group.title
                textSize = a.look.type.tileLabelSize.toFloat()
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                gravity = Gravity.START or Gravity.CENTER_VERTICAL
                includeFontPadding = false
                isFocusable = false
                a.ink(this, a.appsInk)
            }
            row.addView(label, LinearLayout.LayoutParams(width, a.dp(GROUP_NAME_HEIGHT)).apply { marginStart = firstLp.marginStart })
        }
        // Clear of a tile while it is moved, and no further from the row than that.
        val tile = appRow.getChildAt(0).layoutParams
        (row.layoutParams as LinearLayout.LayoutParams).bottomMargin =
            if (tile.height > 0) minOf(a.dp(BLEED_TOP), reach(tile.width, tile.height.toFloat()).toInt() + a.dp(2)) else a.dp(BLEED_TOP)
        row.visibility = View.VISIBLE
    }

    /** "App names: Always": a name under every tile, same width and gap as the tiles, so they line up. */
    internal fun showNames() {
        with(a) {
            val row = layout.nameRow
            if (row != null) {
                val names = rowNames()
                val own = itemNode?.showsName() == true // the item names the app itself
                val always = names == "always" && !own
                row.visibility = if (always) View.VISIBLE else View.GONE
                layout.rowLabel?.visibility = if (names == "focus" && !own) View.VISIBLE else View.GONE
                row.removeAllViews()
                if (always) {
                    val appRow = host
                    if (appRow != null) for (i in 0 until appRow.childCount) {
                        val t = appRow.getChildAt(i)
                        row.addView(fittingLabel(t.contentDescription.toString(), look.type.tileLabelSize.toFloat(), look).apply {
                            gravity = Gravity.CENTER
                            alpha = if (dark) 0.85f else 1f
                            ink(this, appsInk)
                        }, LinearLayout.LayoutParams(t.layoutParams as LinearLayout.LayoutParams).apply { height = MATCH_PARENT })
                    }
                }
            }
            // Every name mode and layout (the vertical ones have no name row): renderApps has made the tiles,
            // so fitInk can retint their mono marks and remeasure over the names' own place on the wallpaper.
            (row ?: host)?.post { fitInk() }
        }
    }

    /** Slides the shared name label under the focused row tile; fades it out once focus leaves the row. */
    internal fun showRowLabel(v: View, focused: Boolean) {
        with(a) {
            val label = layout.rowLabel as? FittingLabel ?: return
            if (rowNames() == "always") { // the names under every tile: only the selected tile's name scrolls, if it is too wide
                val names = layout.nameRow ?: return
                val at = host?.indexOfChild(v) ?: return
                for (i in 0 until names.childCount) (names.getChildAt(i) as? FittingLabel)?.setActive(focused && !editing && i == at)
            }
            if (focused && !editing && rowNames() == "focus") {
                // Name and place change together, or moving quickly shows the next name under the previous tile for a frame.
                // Posted only on first render, when focus lands before layout and every width is still 0. A post that runs
                // after focus moved on is skipped, or it would show this old name while a newer tile is selected.
                val place = {
                    label.text = v.contentDescription
                    label.box = v.width // the name stays inside its tile: when it is wider it scrolls
                    label.translationX = v.left + v.width / 2f - label.width / 2f
                    label.setActive(true)
                    ink(label, appsInk) // the row's colour (see fitInk): one colour, not a new one under each tile
                }
                if (v.width > 0 && label.width > 0) place() else v.post { if (showsFocus(v)) place() }
                label.animate().alpha(if (dark) 0.85f else 1f).setDuration(look.focus.duration).start()
            } else {
                ui.post {
                    if (currentFocus?.parent !== host || editing || setupDialog != null) {
                        label.animate().alpha(0f).setDuration(120).start()
                        label.setActive(false)
                    }
                }
            }
        }
    }

    /** Optional per-theme icons: assets/icons/<package>_dark.png, <package>_light.png, or <package>.png. */
    internal fun customIcon(pkg: String): Drawable? = with(a) {
    listOf("icons/${pkg}_${if (dark) "dark" else "light"}.png", "icons/$pkg.png").firstNotNullOfOrNull { path ->
            try {
                assets.open(path).use { Drawable.createFromStream(it, null) }
            } catch (e: IOException) {
                null
            }
        } }

    internal fun appTileCount() = with(a) { host?.childCount ?: 0 }

    /**
     * Shows [text] over Home, so that nothing moves for it: above the apps where it fits there, else under the top bar,
     * at the bar's end. It keeps [HINT_GAP] from everything, and Cue coming or going never takes its place.
     */
    private fun showHint(text: String) {
        val hint = a.layout.appsTitle ?: return
        val root = a.layout.root ?: return
        val scroll = a.layout.appScroll ?: return
        hint.text = text
        hint.visibility = View.VISIBLE
        hint.measure(View.MeasureSpec.UNSPECIFIED, View.MeasureSpec.UNSPECIFIED)
        val (w, h) = hint.measuredWidth to hint.measuredHeight
        val gap = a.dp(HINT_GAP)
        val at = IntArray(2)
        fun box(v: View): Rect { v.getLocationInWindow(at); return Rect(at[0], at[1], at[0] + v.width, at[1] + v.height) }
        val apps = box(scroll)
        val left = apps.left + scroll.paddingLeft
        val lift = first()?.let { reach(it.width, it.height.toFloat()) } ?: 0f
        val top = apps.top + scroll.paddingTop - if (groupNamesHeight() > 0) 0 else lift.toInt()
        val above = Point(left, top - gap - h)
        val bar = a.layout.topBar?.takeIf { it.isShown && it.width > 0 }?.let(::box)
        val free = above.y >= 0 && (a.layout.clock.inkViews + a.layout.topIcons.values +
            listOfNotNull(a.findViewById(R.id.cue), a.layout.watchTitle, a.homeCards.host))
            .filter { it.isShown && it.width > 0 }.map(::box)
            .none { it.intersects(above.x - gap, above.y - gap, above.x + w + gap, above.y + h + gap) }
        val spot = if (free) above else Point((bar?.right ?: (root.width - left)) - w, (bar?.bottom ?: 0) + gap)
        hint.layoutParams = (hint.layoutParams as FrameLayout.LayoutParams).apply { leftMargin = spot.x; topMargin = spot.y }
        hint.layout(spot.x, spot.y, spot.x + w, spot.y + h) // now, for the colour the wallpaper asks for there
        a.ink(hint, a.inkBehind(listOf(hint)))
    }

    internal fun startEdit(grab: View?, once: Boolean = false) {
        with(a) {
            wide?.finish() // the hint is placed by what is on the screen
            val tag = grab?.tag
            editing = true
            moveOnce = once
            if (maxRows() != null) renderApps() // moving shows every app
            val target = if (grab != null) tag?.let { viewFor(it as String) } else host?.getChildAt(0)
            showHint(getString(if (once) R.string.moving_hint else R.string.editing_hint, moveArrows(if (once) kept else appTileCount(), items, columns, paged)))
            target?.requestFocus()
            setGrabbed(if (grab != null) target else null)
        }
    }

    /** Picks [v] up (null puts it down): it stays selected and rises higher, see [grabRise] in style(). */
    internal fun setGrabbed(v: View?) {
        grabbed = v
        a.repaintFocus() // the tile picked up or put down is always the selected one
    }

    internal fun endEdit() {
        with(a) {
            setGrabbed(null)
            editing = false
            moveOnce = false
            layout.appsTitle?.visibility = View.GONE
            val row = host?.let { h -> (0 until minOf(kept, h.childCount)).map { h.getChildAt(it).tag as String } } ?: emptyList()
            saveOrder(row + sortedApps().map { it.pkg }.filter { it !in row })
            if (maxRows() != null) renderApps()
            currentFocus?.takeIf { it.parent === host }?.let { showRowLabel(it, true) } // the name was hidden while editing
        }
    }

    /** While editing, keys only rearrange the row; nothing launches and focus can't leave it. */
    internal fun editKey(e: KeyEvent, confirm: Boolean): Boolean {
        with(a) {
            if (e.keyCode == KeyEvent.KEYCODE_BACK) {
                if (e.action == KeyEvent.ACTION_UP) endEdit()
                return true
            }
            val v = currentFocus ?: return false
            val row = host ?: return false
            val i = row.indexOfChild(v)
            if (confirm) {
                if (e.action == KeyEvent.ACTION_UP && i in 0 until kept) {
                    if (moveOnce) endEdit() else setGrabbed(if (grabbed === v) null else v)
                }
                return true
            }
            if (e.action != KeyEvent.ACTION_DOWN) return e.keyCode in EDIT_KEYS
            if (e.keyCode in EDIT_KEYS) {
                // A held app moves among the apps on Home only: the others have no order of their own.
                val count = if (grabbed === v) kept else appTileCount()
                val j = if (grabbed === v && groupsShown) groupStep(i, e.keyCode, groupIds)
                    else appStep(i, e.keyCode, count, items, columns, paged, align = rowAlign(), total = appTileCount())
                if (j !in 0 until count) return true
                if (grabbed === v) {
                    swapChildren(row, i, j)
                    parts?.changed("apps") // the place of a tile in "2 of 5" moved
                    showNames()
                    v.requestFocus()
                    return true
                }
                return false // not holding anything: normal focus movement within the row
            }
            return false
        }
    }

    /** Apps left out of the home row; they stay in All apps. New installs join unless Add new apps to Home is off. */
    internal fun rowHiddenSet() = with(a) { prefs.getStringSet("row_hidden", emptySet())!! }

    internal fun putInRow(pkg: String, show: Boolean) {
        with(a) {
            val listed = show != apps.any { it.pkg == pkg && it.extra } // see inRow
            prefs.edit().putStringSet("row_hidden", if (listed) rowHiddenSet() - pkg else rowHiddenSet() + pkg).apply()
        }
    }

    internal fun pickRowApps() {
        with(a) {
            val list = sortedApps().filter { !it.pkg.startsWith(HDMI) } // inputs are pinned from the Sources list
            toggles(getString(R.string.apps_in_row), list.map { it.label to it.pkg }, "row_hidden", getString(R.string.shown), getString(R.string.hidden),
                startsOff = list.filter { it.extra }.map { it.pkg }.toSet()) {
                renderApps()
                renderSettings(R.string.apps_in_row)
            }
        }
    }

    internal fun saveOrder(pkgs: List<String>) {
        with(a) {
            prefs.edit().putString("order", pkgs.joinToString(",")).putString("sort", "manual").apply()
        }
    }

    internal fun animationsOn() = with(a) { prefs.getBoolean("app_anim", true) }

    /**
     * Back from an app: the row of the tile it came from settles in, a little larger and dimmer at first. It settles
     * around that tile when it is on screen, and around the middle of the row's window when Home has moved the row.
     */
    internal fun settleRow(tile: View, row: ViewGroup) {
        with(a) {
            row.animate().cancel()
            val at = Rect(0, 0, tile.width, tile.height)
            row.offsetDescendantRectToMyCoords(tile, at) // the tile's place in the row, whatever sits between them
            var pivot = at.exactCenterX()
            val scroll = row.ancestor<HorizontalScrollView>()
            if (scroll != null && (at.left < scroll.scrollX || at.right > scroll.scrollX + scroll.width)) pivot = scroll.scrollX + scroll.width / 2f
            row.pivotX = pivot
            row.pivotY = at.exactCenterY()
            row.scaleX = 1.12f
            row.scaleY = 1.12f
            row.alpha = 0.4f
            // A moment late: the app's own window is still fading out over us for the first part.
            row.animate().scaleX(1f).scaleY(1f).alpha(1f).setStartDelay(90).setDuration(420).setInterpolator(DECELERATE).start()
            // The row scales and fades with no layout and no focus change: the frost must redraw as it settles.
            glass.kick(600)
        }
    }
}

/** One app drawn by the theme's own item ([item]), with its banner baked at [width]. */
internal fun MainActivity.appItemView(item: Node, app: App, width: Int, selected: (View) -> Boolean): View {
    val values = ItemValues(app.pkg, app.label, appMark(app), own = { ownIcon(app.pkg) }, banner = { appBannerDrawable(app, width) },
        accent = if (parts!!.accented) cachedAccent(app) else null)
    return itemView(parts!!, item, values, BLEED_TOP, selected) { launch(app) }.apply { tag = app.pkg }
}
