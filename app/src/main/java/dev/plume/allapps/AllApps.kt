package dev.plume.allapps

import android.animation.ValueAnimator
import android.graphics.Color
import android.graphics.Outline
import android.graphics.Typeface
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewOutlineProvider
import android.widget.FrameLayout
import android.widget.GridLayout
import android.widget.LinearLayout
import android.widget.TextView
import dev.plume.HomeOverride
import dev.plume.MainActivity
import dev.plume.MainActivity.Companion.SHEET_EASE
import dev.plume.R
import dev.plume.home.appItemView
import dev.plume.home.appTile
import dev.plume.home.directGlassFill
import dev.plume.home.fitAcross
import dev.plume.home.homeFocusable
import dev.plume.home.shareWidth
import dev.plume.home.sortAllApps
import dev.plume.theme.ThemeFile
import dev.plume.ui.dp
import dev.plume.ui.pill
import dev.plume.wallpaper.glassActive

/**
 * All apps: the frame both overlay screens share (title, empty text, the header row), the grid of apps, the
 * Recent apps shortcut and the Show mobile apps / Hide mobile apps switch. Recent apps (see [RecentApps]) shows
 * its windows in the same frame. Views are looked up on first use, so creating this before the Direct Boot check
 * touches nothing.
 */
internal class AllApps(private val a: MainActivity) {
    private val grid by lazy { a.findViewById<GridLayout>(R.id.allAppsGrid) }
    val title by lazy { a.findViewById<TextView>(R.id.allAppsTitle) }
    val info by lazy { a.findViewById<TextView>(R.id.allAppsInfo) }

    /**
     * The title's line: the title at the start, a small button at the end (Recent apps' Clear all, or the mobile
     * apps switch). Made once: the title moves into it.
     */
    val header: FrameLayout by lazy {
        val column = title.parent as ViewGroup
        val at = column.indexOfChild(title)
        val params = title.layoutParams as LinearLayout.LayoutParams
        column.removeView(title)
        val header = FrameLayout(a)
        header.addView(title, FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
            Gravity.START or Gravity.CENTER_VERTICAL))
        column.addView(header, at, LinearLayout.LayoutParams(MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = params.bottomMargin })
        header
    }

    /** The recent apps shortcut and the mobile apps switch, at the end of the title's line. */
    private val headerActions: LinearLayout by lazy {
        LinearLayout(a).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }.also { row ->
            header.addView(row, FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.END or Gravity.CENTER_VERTICAL)) // All apps' own padding sets it in from the edge
        }
    }

    /** Opens Recent apps from All apps, so Back returns here with this shortcut focused. */
    internal lateinit var recentAppsButton: LinearLayout
        private set

    /** All apps' Show mobile apps / Hide mobile apps switch, after the Recent apps shortcut. */
    private lateinit var mobileAppsButton: LinearLayout
    private var buttonsRev = -1

    /** The floating sheet. GONE unless in use. */
    private var sheet: View? = null
    private var sheetRev = -1
    private var openRev = 0

    /** True while the sheet and grid fade out before being cleared: Home has focus and keys meanwhile. */
    internal var closing = false
        private set

    /** Creates the sheet view when the theme draws All apps as a sheet; removes it otherwise. */
    fun syncSheet() {
        val parent = a.allApps.parent as? ViewGroup ?: return
        if (!a.homePack.sheetApps) {
            releaseSheet()
            return
        }
        if (sheet != null) return
        val sh = View(a).apply {
            visibility = View.GONE
            isFocusable = false
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }
        val at = parent.indexOfChild(a.allApps)
        parent.addView(sh, at, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT).apply { setMargins(a.dp(48), a.dp(27), a.dp(48), a.dp(27)) })
        sheet = sh
        sheetRev = -1
    }

    /** Remakes the sheet surfaces after the look changed or the glass tiles were cleared. */
    fun restyleSheet() {
        sheetRev = -1
        styleSheet()
    }

    private fun styleSheet() {
        val v = sheet ?: return
        if (sheetRev == a.lookRev) return
        sheetRev = a.lookRev
        val radius = a.dp(34)
        v.background = a.directGlassFill(radius)
        if (a.glassActive()) a.glass.add(v, radius.toFloat()) else a.glass.remove(v)
    }

    /** The sheet is visible only while it is shown. */
    private fun showSheet(on: Boolean) {
        sheet?.visibility = if (on) View.VISIBLE else View.GONE
    }

    /** The two buttons stay while the screen is closed, so another look makes them again. */
    private fun makeButtons() {
        if (buttonsRev == a.lookRev) return
        buttonsRev = a.lookRev
        headerActions.removeAllViews()
        recentAppsButton = a.pill(a.getString(R.string.recent_apps), small = true) {
            a.openAllApps(recent = true, fromAllApps = true)
        }.also { button ->
            headerActions.addView(button, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        }
        mobileAppsButton = a.pill("", small = true) {
            a.prefs.edit().putBoolean("all_apps_mobile", !a.showMobileApps()).apply()
            if (a.homeApps.all) a.homeApps.renderApps()
            open()
            mobileAppsButton.requestFocus()
        }.also { button ->
            headerActions.addView(button, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                .apply { marginStart = a.dp(8) })
        }
    }

    /** The grid of apps. Recent apps must be hidden first (see MainActivity.openAllApps). [nearX]: focus starts in the column there on the screen. */
    fun open(restoreShortcut: Boolean = false, nearX: Int? = null) {
        val list = sortAllApps(a.homeApps.sortedApps()) { it.label }.let { all -> if (a.showMobileApps()) all else all.filter { !it.extra } }
        frame(recent = false, empty = list.isEmpty())
        val gap = a.dp(a.look.space.gridGap)
        val (containerWidth, _) = size()
        val allApps = a.allApps
        val box = containerWidth - allApps.paddingLeft - allApps.paddingRight
        val drawerItem = a.homePack.drawerItem?.takeIf { a.parts != null }
        // An explicit count works with or without an item; otherwise fit the item's own width, else 130 dp.
        val ownWidth = drawerItem?.width?.dp?.let { a.dp(it) }
        val columns = a.homePack.drawerColumns ?: fitAcross(box, ownWidth ?: a.dp(130), gap, ThemeFile.MAX_COLUMNS)
        grid.columnCount = columns
        val rows = (list.size + columns - 1) / columns
        for ((index, app) in list.withIndex()) {
            val (tileWidth, side) = drawerTile(box, columns, gap, ownWidth, index)
            val tile = if (drawerItem != null) a.appItemView(drawerItem, app, tileWidth) { false } else a.appTile(app)
            val cellHeight = if (drawerItem != null) drawerItem.height.dp?.let { a.dp(it) } ?: a.dp(76) else a.dp(76)
            grid.addView(tile, GridLayout.LayoutParams().apply {
                width = tileWidth
                height = cellHeight
                setMargins(
                    side / 2,
                    0,
                    side - side / 2 + if (index < list.size - 1 && index % columns < columns - 1) gap else 0,
                    if (index / columns < rows - 1) gap else 0,
                )
            })
        }
        reveal(recent = false)
        val first = if (restoreShortcut) recentAppsButton else grid.getChildAt(nearX?.let { x ->
            val left = (allApps.layoutParams as ViewGroup.MarginLayoutParams).leftMargin + allApps.paddingLeft
            ((x - left) * columns / box).coerceIn(0, maxOf(0, minOf(columns, list.size) - 1))
        } ?: 0) ?: info
        first.requestFocus()
    }

    /** Nothing lies above [v] here: it is a button of the header, or an app of the first line without a button over it. */
    fun atTop(v: View?): Boolean {
        v ?: return false
        if (v.parent === headerActions) return true
        if (v.parent !== grid || grid.indexOfChild(v) >= grid.columnCount) return false
        val at = IntArray(2).also(v::getLocationInWindow)[0]
        return (0 until headerActions.childCount).map(headerActions::getChildAt).none { button ->
            val left = IntArray(2).also(button::getLocationInWindow)[0]
            button.isShown && left < at + v.width && left + button.width > at
        }
    }

    /** The frame's size: the root's, less the scroll view's margins. */
    private fun size(): Pair<Int, Int> {
        val root = a.layout.root
        val width = root?.width?.takeIf { it > 0 } ?: a.window.decorView.width.takeIf { it > 0 }
            ?: a.resources.displayMetrics.widthPixels
        val height = root?.height?.takeIf { it > 0 } ?: a.window.decorView.height.takeIf { it > 0 }
            ?: a.resources.displayMetrics.heightPixels
        val lp = a.allApps.layoutParams as? ViewGroup.MarginLayoutParams
        return (width - (lp?.leftMargin ?: 0) - (lp?.rightMargin ?: 0)) to
            (height - (lp?.topMargin ?: 0) - (lp?.bottomMargin ?: 0))
    }

    /** Releases the drawer's item views and empties the grid. */
    private fun clearGrid() {
        if (a.homePack.drawerItem != null) for (i in 0 until grid.childCount) a.parts?.release(grid.getChildAt(i))
        grid.removeAllViews()
    }

    /** Cancels the sheet's motion, drops its surface and detaches it. */
    private fun releaseSheet() {
        sheet?.let {
            it.animate().cancel()
            it.translationY = 0f
            it.alpha = 1f
            a.glass.remove(it)
            it.background = null
            (it.parent as? ViewGroup)?.removeView(it)
        }
        sheet = null
        sheetRev = -1
    }

    /** Stops a pending or running motion of the frame and the sheet, and puts both at rest. */
    private fun stopOpenMotion() {
        openRev++
        closing = false
        (a.allApps as ViewGroup).descendantFocusability = ViewGroup.FOCUS_AFTER_DESCENDANTS
        a.allApps.isFocusable = true
        for (v in listOfNotNull(a.allApps, sheet)) {
            v.animate().cancel()
            v.translationY = 0f
            v.alpha = 1f
        }
    }

    /** All apps closed: drop the drawer's items, stop the sheet's motion and release its views. */
    fun closed() {
        if (a.homePack.drawerItem != null) clearGrid()
        stopOpenMotion()
        releaseSheet()
    }

    /** Fades the sheet and grid out from where they are, then hides, clears and releases them unless reopened first. */
    fun closeAnimated() {
        closing = true
        val rev = ++openRev
        (a.allApps as ViewGroup).descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
        (a.currentFocus as? View)?.takeIf { f ->
            var p = f.parent
            while (p is View) { if (p === a.allApps) return@takeIf true; p = p.parent }
            f === a.allApps
        }?.clearFocus()
        a.allApps.isFocusable = false
        a.allApps.animate().cancel()
        sheet?.animate()?.cancel()
        val done = {
            if (rev == openRev) {
                a.allApps.visibility = View.GONE
                sheet?.visibility = View.GONE
                closed()
            }
        }
        a.allApps.animate().alpha(0f).setDuration(160).setInterpolator(SHEET_EASE).withLayer().withEndAction(done).start()
        sheet?.animate()?.alpha(0f)?.setDuration(160)?.setInterpolator(SHEET_EASE)?.start()
    }

    /** Focus the grid's tile for [tag], if it is there. */
    fun select(tag: Any?) {
        grid.findViewWithTag<View>(tag)?.requestFocus()
    }

    /** The shared frame, empty, for All apps or for Recent apps ([recent]); [empty] when the list has nothing. */
    fun frame(recent: Boolean, empty: Boolean) {
        syncSheet()
        val allApps = a.allApps
        val sheetMode = a.homePack.sheetApps && !recent
        makeButtons()
        clearGrid()
        grid.visibility = if (recent) View.GONE else View.VISIBLE
        val lp = allApps.layoutParams as ViewGroup.MarginLayoutParams
        if (sheetMode) lp.setMargins(a.dp(48), a.dp(27), a.dp(48), a.dp(27)) else lp.setMargins(0, 0, 0, 0)
        allApps.layoutParams = lp
        val (_, containerHeight) = size()
        if (sheetMode) {
            allApps.setPadding(a.dp(24), a.dp(18), a.dp(24), a.dp(24))
            allApps.clipToOutline = true
            val radius = a.dp(34).toFloat()
            allApps.outlineProvider = object : ViewOutlineProvider() {
                override fun getOutline(v: View, o: Outline) {
                    o.setRoundRect(0, 0, v.width, v.height, radius)
                }
            }
        } else {
            val margin = if (recent) 0 else a.dp(48)
            allApps.setPadding(margin, if (recent) containerHeight / 14 else a.dp(28), margin, a.dp(28))
            allApps.clipToOutline = false
            allApps.outlineProvider = ViewOutlineProvider.BACKGROUND
        }
        (allApps as? EdgeScroll)?.edge = if (sheetMode) a.dp(14) else 0
        // Recent apps sits on the bare wallpaper, like the home screen: no scrim (text colour and shadow give contrast).
        allApps.setBackgroundColor(if (recent || a.glassActive() || sheetMode) Color.TRANSPARENT else a.ground)
        // Recent apps titles itself like Continue Watching; All apps keeps its own title.
        title.apply {
            setText(if (recent) R.string.recent_apps else R.string.all_apps)
            setTextColor(a.fg)
            if (!recent) setShadowLayer(0f, 0f, 0f, 0)
            setPaddingRelative(if (recent) a.dp(48) else 0, 0, 0, 0)
            typeface = Typeface.create(if (recent || sheetMode) "sans-serif-medium" else "sans-serif", Typeface.NORMAL)
            textSize = if (recent) 14f else 20f
            alpha = if (recent) 0.7f else 1f
        }
        showSheet(sheetMode)
        styleSheet()
        info.apply {
            visibility = if (recent && empty) View.VISIBLE else View.GONE
            isFocusable = empty
            isFocusableInTouchMode = empty
            // Without the Home service Plume sees only the apps it opens itself.
            setText(if (HomeOverride.running != null) R.string.recent_apps_empty_any else R.string.recent_apps_empty)
            textSize = 18f
            (layoutParams as ViewGroup.MarginLayoutParams).topMargin = if (recent) containerHeight / 4 else a.dp(26)
        }
        val extras = a.apps.count { it.extra }
        headerActions.visibility = if (recent) View.GONE else View.VISIBLE
        recentAppsButton.visibility = if (recent) View.GONE else View.VISIBLE
        mobileAppsButton.visibility = if (!recent && extras > 0) View.VISIBLE else View.GONE
        if (extras > 0) (mobileAppsButton.getChildAt(0) as TextView).text =
            if (a.showMobileApps()) a.getString(R.string.hide_mobile_apps) else a.getString(R.string.show_mobile_apps, extras)
        val other = if (mobileAppsButton.visibility == View.VISIBLE) mobileAppsButton else null
        recentAppsButton.apply {
            nextFocusLeftId = id
            nextFocusRightId = other?.id ?: id
            nextFocusUpId = id
        }
        mobileAppsButton.apply {
            nextFocusLeftId = recentAppsButton.id
            nextFocusRightId = id
            nextFocusUpId = id
        }
    }

    /** Show the frame over the home screen. */
    fun reveal(recent: Boolean) {
        val sheetMode = a.homePack.sheetApps && !recent
        val animated = sheetMode && a.homeApps.animationsOn() && ValueAnimator.areAnimatorsEnabled()
        val wasClosing = closing
        val wasOpen = a.allApps.visibility == View.VISIBLE && !wasClosing
        val content = a.findViewById<View>(R.id.content)
        if (!animated || wasOpen) {
            a.cancelContentMotion()
            a.allApps.visibility = View.VISIBLE
            // Glass shows the wallpaper here, so the home screen under the grid has to go; without glass the opaque
            // background covers it anyway. The sheet always keeps Home hidden.
            content.visibility = if (recent || a.glassActive() || sheetMode) View.INVISIBLE else View.VISIBLE
            a.homeFocusable(false)
            stopOpenMotion()
            return
        }
        // The sheet fades Home out under it; from a close fade, both carry on from where they are now.
        a.cancelContentMotion(reset = !wasClosing)
        a.allApps.visibility = View.VISIBLE
        content.visibility = View.VISIBLE
        a.homeFocusable(false)
        val rev = ++openRev
        closing = false
        (a.allApps as ViewGroup).descendantFocusability = ViewGroup.FOCUS_AFTER_DESCENDANTS
        a.allApps.isFocusable = true
        a.allApps.animate().cancel()
        sheet?.animate()?.cancel()
        if (!wasClosing) {
            val offset = a.dp(24).toFloat()
            a.allApps.translationY = offset
            a.allApps.alpha = 0.01f // draw the grid once while it waits, then fade in
            sheet?.let { it.translationY = offset; it.alpha = 0f }
        }
        // The animation waits for the heavy first frame that builds the grid.
        a.allApps.postOnAnimation { a.allApps.postOnAnimation {
            if (rev != openRev || a.allApps.visibility != View.VISIBLE || closing) return@postOnAnimation
            a.allApps.animate().translationY(0f).alpha(1f).setDuration(240).setInterpolator(SHEET_EASE).withLayer().start()
            sheet?.animate()?.translationY(0f)?.alpha(1f)?.setDuration(240)?.setInterpolator(SHEET_EASE)?.start()
            a.fadeHomeForSheet()
            a.glass.kick(240)
        } }
    }
}

/** A drawer tile's width and the spare width beside it in a cell: the item's fixed [ownWidth], else the cell's share. */
internal fun drawerTile(box: Int, columns: Int, gap: Int, ownWidth: Int?, index: Int): Pair<Int, Int> {
    val cell = shareWidth(box, columns, gap, index)
    return (ownWidth ?: cell) to (if (ownWidth != null) (cell - ownWidth).coerceAtLeast(0) else 0)
}

/** Whether All apps lists the TV maker's mobile apps (extras) too, beside TV apps and apps the user installed. */
internal fun MainActivity.showMobileApps() = prefs.getBoolean("all_apps_mobile", false)
