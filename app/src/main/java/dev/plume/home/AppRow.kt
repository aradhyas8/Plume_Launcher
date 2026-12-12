package dev.plume.home

import dev.plume.MainActivity.Companion.ROW_SIZES
import dev.plume.MainActivity.Companion.ROW_TILES
import dev.plume.MainActivity.Companion.DECELERATE
import dev.plume.MainActivity.Companion.ROW_ALIGN
import dev.plume.MainActivity.Companion.EDIT_KEYS
import dev.plume.MainActivity.Companion.HDMI
import android.app.ActivityOptions
import android.content.Intent
import android.graphics.Color
import android.graphics.Rect
import android.graphics.drawable.Drawable
import android.provider.Settings
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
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
import dev.plume.home.tile
import dev.plume.remote.Remap
import dev.plume.theme.Items
import dev.plume.ui.FittingLabel
import dev.plume.ui.ancestor
import dev.plume.ui.dp
import dev.plume.ui.fittingLabel
import java.io.IOException
import java.lang.ref.WeakReference
import dev.plume.settings.renderSettings

/**
 * Where a key moves the tile at [at] in [count] tiles laid out as [items], with [perRow] across, or -1 when the key
 * does not move inside the apps (an edge, or an axis this layout does not use). A row wraps on Right and stays on
 * Left; a column steps Up/Down and stops at both ends; a grid steps one cell sideways, keeps its column vertically,
 * and clamps at every edge. An index of -1 means "leave the group", which is how Up/Down reach the row above/below.
 */
internal fun appStep(at: Int, key: Int, count: Int, items: Items, perRow: Int = 1): Int {
    if (at !in 0 until count) return -1
    val n = perRow.coerceAtLeast(1)
    return when (key) {
        KeyEvent.KEYCODE_DPAD_LEFT -> when {
            items == Items.ROW -> if (at == 0) -1 else at - 1
            items == Items.GRID && at % n > 0 -> at - 1
            else -> -1
        }
        KeyEvent.KEYCODE_DPAD_RIGHT -> when {
            items == Items.ROW -> if (at == count - 1) 0 else at + 1
            items == Items.GRID && at % n < n - 1 && at < count - 1 -> at + 1
            else -> -1
        }
        KeyEvent.KEYCODE_DPAD_UP -> when {
            items == Items.COLUMN -> if (at == 0) -1 else at - 1
            items == Items.GRID && at >= n -> at - n
            else -> -1
        }
        KeyEvent.KEYCODE_DPAD_DOWN -> when {
            items == Items.COLUMN -> if (at == count - 1) -1 else at + 1
            items == Items.GRID && at + n < count -> at + n
            else -> -1
        }
        else -> -1
    }
}

/**
 * The home apps. [items] is the axis: the classic one row, a column, or a grid of [perRow] tiles filled in reading
 * order. [perRow] is null by default: a row then reads the `row_size` preference, so the classic Home keeps its eight
 * (or six, or four) tiles. Tiles stay direct children of [host] in a row or a column; a grid adds one horizontal
 * row per [perRow] tiles, and the flat index below reads through them.
 */
internal class AppRow(
    private val a: MainActivity,
    internal val host: LinearLayout?,
    internal val items: Items = Items.ROW,
    internal val perRow: Int? = null,
) {
    /** Tiles across: a column is one wide; otherwise the node's own count (when it is a real one), or the `row_size`
     * preference for a row and 4 for a grid. */
    internal fun across() = if (items == Items.COLUMN) 1 else
        perRow?.takeIf { it > 0 } ?: if (items == Items.ROW) rowTiles() else 4

    /** How many tiles the apps hold: the host's children, or every grid row's children. */
    internal fun tileCount(): Int {
        val h = host ?: return 0
        if (items != Items.GRID) return h.childCount
        var n = 0
        for (i in 0 until h.childCount) n += (h.getChildAt(i) as? ViewGroup)?.childCount ?: 0
        return n
    }

    /** The tile at flat reading-order [at], across the grid's rows. */
    internal fun tileAt(at: Int): View? {
        val h = host ?: return null
        if (items != Items.GRID) return h.getChildAt(at)
        var i = at
        for (r in 0 until h.childCount) {
            val row = h.getChildAt(r) as? ViewGroup ?: continue
            if (i < row.childCount) return row.getChildAt(i)
            i -= row.childCount
        }
        return null
    }

    /** The flat reading-order place of [v], or -1 when it is not a tile. */
    internal fun indexOf(v: View): Int {
        val h = host ?: return -1
        if (items != Items.GRID) return h.indexOfChild(v)
        var n = 0
        for (r in 0 until h.childCount) {
            val row = h.getChildAt(r) as? ViewGroup ?: continue
            val i = row.indexOfChild(v)
            if (i >= 0) return n + i
            n += row.childCount
        }
        return -1
    }

    /** The tile [key] moves focus to inside the apps, or null when it stays at the group's edge or leaves it. */
    internal fun step(v: View, key: Int): View? =
        appStep(indexOf(v), key, tileCount(), items, across()).takeIf { it >= 0 }?.let { tileAt(it) }

    private val appBottomMargin = (a.layout.appScroll?.layoutParams as? LinearLayout.LayoutParams)?.bottomMargin ?: 0
    internal var lastApp: View? = null
    internal var editing = false
    internal var grabbed: View? = null
        private set
    internal var moveOnce = false // moving one app from the hold menu: OK places it and editing ends

    /** The app tile whose tag is [key], or null. */
    internal fun viewFor(key: String): View? {
        return (0 until tileCount()).firstNotNullOfOrNull { tileAt(it)?.takeIf { v -> v.tag == key } }
    }

    internal fun first(): View? = tileAt(0)

    /** HDMI inputs pinned to the home row by hand (hold OK in the Sources list): shown with or without a signal. */
    internal fun pinnedInputs() = with(a) { prefs.getStringSet("inputs_pinned", emptySet())!! }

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

    internal fun togglePin(src: App) {
        with(a) {
            val pinned = pinnedInputs()
            val on = src.pkg !in pinned
            prefs.edit().putStringSet("inputs_pinned", if (on) pinned + src.pkg else pinned - src.pkg).apply()
            renderApps()
            Toast.makeText(a, getString(if (on) R.string.input_added else R.string.input_removed), Toast.LENGTH_SHORT).show()
        }
    }

    internal fun sortedApps(): List<App> = with(a) { sortApps(listed(), prefs, { it.pkg }, { it.label }) }

    /**
     * Every app, logo only, on the same 8-column grid as the Continue Watching cards (one card = two
     * tiles), so 8 show at once and the row scrolls for the rest. All apps and Settings are in the top bar.
     */
    internal fun rowAlign() = with(a) { if (!option(dev.plume.theme.Option.ROW_ALIGN)) "left" else prefs.getString("row_align", "left")!!.takeIf { it in ROW_ALIGN } ?: "left" }

    /**
     * A row shorter than the screen sits left, centred or right. A longer row always starts at the left:
     * centred, the scroller would push its first tiles out of reach.
     */
    internal fun alignRow() {
        if (items != Items.ROW) return
        with(a) {
            val content = host?.parent as? View ?: return
            (content.layoutParams as FrameLayout.LayoutParams).gravity =
                if (appTileCount() > across()) Gravity.START else ROW_ALIGN[rowAlign()]!!.second
            content.requestLayout()
        }
    }

    internal fun renderApps(restoreFocus: Boolean = true, fromEdit: AppRow? = null) {
        with(a) {
            val appRow = host ?: return
            val focusedTag = currentFocus?.tag
            // Rebuilds can happen in the background (an app or HDMI device added); only take focus if the row had it.
            // First fill after a cold start: Android already gave the default focus to the top bar's first icon.
            val firstFill = appRow.childCount == 0 && currentFocus?.parent === layout.topBar
            val takeFocus = currentFocus == null || currentFocus?.let { it.parent === appRow || indexOf(it) >= 0 } == true || firstFill
            val gap = dp(look.space.gridGap)
            val across = across()
            val width = rowTileWidth(across)
            val tileH = if (items == Items.COLUMN) dp(76) else if (isBannerStyle(iconStyle())) width * 9 / 16 else (dp(76) * rowScale()).toInt() // 16:9 like a banner
            // The row sits on the bottom of its space. A banner row is shorter, so lift it by half the difference: its
            // centre stays where the card row's is, between the clock and Continue Watching. A taller row (Large,
            // Largest) grows upward only, or it would cover Continue Watching's title.
            if (items == Items.ROW) layout.appScroll?.apply {
                (layoutParams as LinearLayout.LayoutParams).bottomMargin = appBottomMargin + maxOf(0, dp(76) - tileH) / 2
                requestLayout()
            }
            appRow.removeAllViews()
            appRow.orientation = if (items == Items.ROW) LinearLayout.HORIZONTAL else LinearLayout.VERTICAL
            val hidden = rowHiddenSet()
            val edit = fromEdit?.takeIf { it.editing && items == Items.ROW }
            val listed = sortedApps().filter { inRow(it.pkg, hidden, it.extra) }
            val order = edit?.let { row -> (0 until row.tileCount()).mapNotNull { row.tileAt(it)?.tag as? String } }
            val ordered = if (order == null) listed else listed.sortedBy { order.indexOf(it.pkg).takeIf { i -> i >= 0 } ?: Int.MAX_VALUE }
            val tiles = ordered.map { appTile(it, labeled = items == Items.COLUMN || (items == Items.GRID && rowNames() == "always")) }
            if (tiles.isEmpty()) return showNames()
            var band: LinearLayout? = null
            tiles.forEachIndexed { i, t ->
                t.id = View.generateViewId()
                when (items) {
                    Items.ROW -> appRow.addView(t, LinearLayout.LayoutParams(width, tileH).apply { if (i > 0) marginStart = gap })
                    Items.COLUMN -> appRow.addView(t, LinearLayout.LayoutParams(gridWidth(), tileH).apply { if (i > 0) topMargin = gap })
                    Items.GRID -> {
                        if (i % across == 0) {
                            band = LinearLayout(appRow.context).apply { orientation = LinearLayout.HORIZONTAL }
                            appRow.addView(band, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT,
                                LinearLayout.LayoutParams.WRAP_CONTENT).apply { if (i > 0) topMargin = gap })
                        }
                        band!!.addView(t, LinearLayout.LayoutParams(width, tileH).apply { if (i % across != 0) marginStart = gap })
                    }
                }
                val own = t.onFocusChangeListener
                t.setOnFocusChangeListener { v, focused ->
                    own.onFocusChange(v, focused)
                    if (focused) lastApp = v
                    showRowLabel(v, focused)
                }
            }
            showNames()
            if (items == Items.ROW) alignRow() else (appRow.parent as? View)?.let {
                (it.layoutParams as FrameLayout.LayoutParams).gravity = Gravity.START
                it.requestLayout()
            }
            if (edit != null) startEdit(viewFor(edit.grabbed?.tag as? String ?: ""), edit.moveOnce, restoreFocus = false)
            if (restoreFocus && takeFocus) (tiles.firstOrNull { it.tag == focusedTag } ?: tiles[0]).requestFocus()
            if (!prefs.getBoolean("tip_move", false)) {
                prefs.edit().putBoolean("tip_move", true).apply()
                toast(getString(R.string.tip_move), long = true)
            }
        }
    }

    /** Home row names: "focus" (under the focused tile only), "always" (in every tile) or "never". */
    internal fun rowNames() = with(a) { if (!option(dev.plume.theme.Option.APP_NAMES)) "focus" else prefs.getString("names", "focus")!! }

    /** "mono", "colour" or "banner". The old on/off "colour_icons" decides until a style has been picked. */
    internal fun iconStyle() = with(a) { iconStyleOf(prefs.getString("icon_style", null), prefs.getBoolean("colour_icons", false)) }

    internal fun colourIcons() = iconStyle().let { it == "colour" || it == "banner" } // a monochrome banner row keeps the marks grey too

    /** A brand or app colour made deep enough to carry a white mark. */
    internal fun deepen(c: Int) = with(a) { Color.rgb((Color.red(c) * 0.6f).toInt(), (Color.green(c) * 0.6f).toInt(), (Color.blue(c) * 0.6f).toInt()) }

    /** "standard", "large" or "largest": how big the home row's tiles and banners are. */
    internal fun rowSize() = with(a) { if (!option(dev.plume.theme.Option.ROW_SIZE)) "standard" else prefs.getString("row_size", "standard")!!.takeIf { it in ROW_SIZES } ?: "standard" }

    internal fun rowTiles() = with(a) { ROW_SIZES.getValue(rowSize()).second }

    /**
     * The grid the tiles fill. The row wraps its tiles, so its own width is theirs: the scroller's inner width is the
     * area they fill. Before the first layout neither is known and the screen formula is, as it always was.
     */
    internal fun gridWidth() = with(a) {
        layout.appScroll?.let { maxOf(it.width, it.measuredWidth) - it.paddingLeft - it.paddingRight }?.takeIf { it > 0 }
            ?: (resources.displayMetrics.widthPixels - dp(96))
    }

    /** Width of a home row tile: [across] of them fill the row, eight at Standard size. */
    internal fun rowTileWidth(across: Int = across()) = ((gridWidth() - a.dp(a.look.space.gridGap) * (across - 1)) / across).coerceAtLeast(1)

    /** How much bigger the row's tiles are than at Standard size: their height and the space around the mark grow with it. */
    internal fun rowScale() = with(a) { rowTileWidth().toFloat() / rowTileWidth(ROW_TILES) }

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

    /** "App names: Always": a name under every tile, same width and gap as the tiles, so they line up. */
    internal fun showNames() {
        with(a) {
            val row = layout.nameRow ?: return
            if (items != Items.ROW) { // a column or grid has no strip under it: its labels belong in the tile
                row.visibility = View.GONE
                layout.rowLabel?.visibility = View.GONE
                return
            }
            val names = rowNames()
            val always = names == "always"
            row.visibility = if (always) View.VISIBLE else View.GONE
            layout.rowLabel?.visibility = if (names == "focus") View.VISIBLE else View.GONE
            row.removeAllViews()
            if (!always) return
            val appRow = host ?: return
            for (i in 0 until appRow.childCount) {
                val t = appRow.getChildAt(i)
                row.addView(fittingLabel(t.contentDescription.toString(), look.type.tileLabelSize.toFloat(), look).apply {
                    gravity = Gravity.CENTER
                    alpha = if (dark) 0.85f else 1f
                    ink(this, appsInk)
                }, LinearLayout.LayoutParams(t.layoutParams as LinearLayout.LayoutParams).apply { height = MATCH_PARENT })
            }
            row.post { fitInk() } // measured again over the names' own place on the wallpaper
        }
    }

    /** Slides the shared name label under the focused row tile; fades it out once focus leaves the row. */
    internal fun showRowLabel(v: View, focused: Boolean) {
        with(a) {
            val label = layout.rowLabel as? FittingLabel ?: return
            if (items != Items.ROW) return // the shared label sits under a row only (see showNames)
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
                if (v.width > 0 && label.width > 0) place() else v.post { if (v.isFocused) place() }
                label.animate().alpha(if (dark) 0.85f else 1f).setDuration(160).start()
            } else {
                ui.post {
                    if (currentFocus?.parent !== host || editing) {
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

    internal fun appTileCount() = tileCount()

    internal fun startEdit(grab: View?, once: Boolean = false, restoreFocus: Boolean = true) {
        if (items != Items.ROW || host == null) return
        with(a) {
            editing = true
            moveOnce = once
            layout.appsTitle?.text = if (once) getString(R.string.moving_hint) else getString(R.string.editing_hint)
            layout.appsTitle?.visibility = View.VISIBLE
            if (restoreFocus) (grab ?: first())?.requestFocus()
            setGrabbed(grab)
        }
    }

    internal fun setGrabbed(v: View?) {
        with(a) {
            grabbed?.alpha = 1f
            grabbed = v
            v?.alpha = 0.6f
        }
    }

    internal fun endEdit() {
        with(a) {
            setGrabbed(null)
            editing = false
            moveOnce = false
            layout.appsTitle?.visibility = View.GONE
            val row = host?.let { h -> (0 until h.childCount).map { h.getChildAt(it).tag as String } } ?: emptyList()
            saveOrder(row + sortedApps().map { it.pkg }.filter { it !in row })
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
                if (e.action == KeyEvent.ACTION_UP && i in 0 until appTileCount()) {
                    if (moveOnce) endEdit() else setGrabbed(if (grabbed === v) null else v)
                }
                return true
            }
            if (e.action != KeyEvent.ACTION_DOWN) return e.keyCode in EDIT_KEYS
            when (e.keyCode) {
                KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN -> return true
                KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT -> {
                    val j = if (e.keyCode == KeyEvent.KEYCODE_DPAD_LEFT) i - 1 else i + 1
                    if (j !in 0 until appTileCount()) return true
                    if (grabbed === v) {
                        // Swap layout params too, so the first tile keeps no leading margin.
                        val other = row.getChildAt(j)
                        val lp = v.layoutParams
                        v.layoutParams = other.layoutParams
                        other.layoutParams = lp
                        row.removeViewAt(i)
                        row.addView(v, j)
                        showNames()
                        v.requestFocus()
                        return true
                    }
                    return false // not holding anything: normal focus movement within the row
                }
            }
            return false
        }
    }

    /** Apps left out of the home row; they stay in All apps. New installs show until hidden. */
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

    internal fun launch(app: App) {
        with(a) {
            prefs.edit().putInt("n_" + app.pkg, prefs.getInt("n_" + app.pkg, 0) + 1).putLong("t_" + app.pkg, System.currentTimeMillis()).apply()
            if (prefs.getString("sort", "manual") == "usage") appsDirty = true
            val from = currentFocus?.takeIf { it.tag == app.pkg } // the tile that was pressed, not one a remote key opened it from
            try {
                if (app.pkg.startsWith(HDMI)) {
                    Remap.openInput(a, app.pkg.removePrefix(HDMI))
                    returnKey = focusRef(from)
                } else startApp(app.launch, from)
            } catch (e: Exception) {
                (packageManager.getLeanbackLaunchIntentForPackage(app.pkg) ?: packageManager.getLaunchIntentForPackage(app.pkg))?.let { startApp(it, from) }
            }
        }
    }

    internal fun animationsOn() = with(a) { prefs.getBoolean("app_anim", true) }

    /** Starts an app. With [from] and the animations on, the app opens out of that tile and the row settles on return. */
    internal fun startApp(intent: Intent, from: View?) {
        with(a) {
            val source = from?.takeIf { animationsOn() && it.isAttachedToWindow && it.width > 0 }
            val options = source?.let { ActivityOptions.makeScaleUpAnimation(it, 0, 0, it.width, it.height).toBundle() }
            try {
                startActivity(intent, options)
            } catch (_: SecurityException) {
                toast(getString(R.string.cant_open_app))
                return
            }
            openedFrom = source?.let { WeakReference(it) }
            returnKey = focusRef(from)
        }
    }

    /**
     * Back from an app: the row of the tile it came from settles in, a little larger and dimmer at first. It settles
     * around that tile when it is on screen, and around the middle of the row's window when Home has moved the row.
     */
    internal fun settleRow(tile: View) {
        with(a) {
            // A Continue watching card sits in a column of its own: the row is the one that holds the columns.
            val row = (if (tile.getTag(R.id.watchRow) is Prog) homeCards.host else tile.parent) as? ViewGroup ?: return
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
