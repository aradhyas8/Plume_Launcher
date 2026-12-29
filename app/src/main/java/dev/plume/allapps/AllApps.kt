package dev.plume.allapps

import android.graphics.Color
import android.graphics.Typeface
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.widget.FrameLayout
import android.widget.GridLayout
import android.widget.LinearLayout
import android.widget.TextView
import dev.plume.HomeOverride
import dev.plume.MainActivity
import dev.plume.R
import dev.plume.home.appTile
import dev.plume.home.fitAcross
import dev.plume.home.homeFocusable
import dev.plume.home.shareWidth
import dev.plume.home.sortAllApps
import dev.plume.theme.ThemeFile
import dev.plume.ui.pill
import dev.plume.ui.dp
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

    /** The grid of apps. Recent apps must be hidden first (see MainActivity.openAllApps). */
    fun open(restoreShortcut: Boolean = false) {
        val list = sortAllApps(a.homeApps.sortedApps()) { it.label }.let { all -> if (a.showMobileApps()) all else all.filter { !it.extra } }
        frame(recent = false, empty = list.isEmpty())
        val gap = a.dp(a.look.space.gridGap)
        val allApps = a.allApps
        val containerWidth = allApps.width.takeIf { it > 0 } ?: a.window.decorView.width.takeIf { it > 0 }
            ?: a.resources.displayMetrics.widthPixels
        val box = containerWidth - allApps.paddingLeft - allApps.paddingRight
        val columns = fitAcross(box, a.dp(130), gap, ThemeFile.MAX_COLUMNS)
        grid.columnCount = columns
        val rows = (list.size + columns - 1) / columns
        for ((index, app) in list.withIndex()) {
            grid.addView(a.appTile(app), GridLayout.LayoutParams().apply {
                width = shareWidth(box, columns, gap, index)
                height = a.dp(76)
                setMargins(
                    0,
                    0,
                    if (index < list.size - 1 && index % columns < columns - 1) gap else 0,
                    if (index / columns < rows - 1) gap else 0,
                )
            })
        }
        reveal(recent = false)
        val first = if (restoreShortcut) recentAppsButton else grid.getChildAt(0) ?: info
        first.requestFocus()
    }

    /** Focus the grid's tile for [tag], if it is there. */
    fun select(tag: Any?) {
        grid.findViewWithTag<View>(tag)?.requestFocus()
    }

    /** The shared frame, empty, for All apps or for Recent apps ([recent]); [empty] when the list has nothing. */
    fun frame(recent: Boolean, empty: Boolean) {
        val allApps = a.allApps
        val containerHeight = allApps.height.takeIf { it > 0 } ?: a.window.decorView.height.takeIf { it > 0 }
            ?: a.resources.displayMetrics.heightPixels
        makeButtons()
        grid.removeAllViews()
        grid.visibility = if (recent) View.GONE else View.VISIBLE
        val margin = if (recent) 0 else a.dp(48)
        allApps.setPadding(margin, if (recent) containerHeight / 14 else a.dp(28), margin, a.dp(28))
        // Recent apps sits on the bare wallpaper, like the home screen: no scrim (text colour and shadow give contrast).
        allApps.setBackgroundColor(if (recent || a.glassActive()) Color.TRANSPARENT else a.ground)
        // Recent apps titles itself like Continue Watching; All apps keeps its own title.
        title.apply {
            setText(if (recent) R.string.recent_apps else R.string.all_apps)
            setTextColor(a.fg)
            if (!recent) setShadowLayer(0f, 0f, 0f, 0)
            setPaddingRelative(if (recent) a.dp(48) else 0, 0, 0, 0)
            typeface = Typeface.create(if (recent) "sans-serif-medium" else "sans-serif", Typeface.NORMAL)
            textSize = if (recent) 14f else 20f
            alpha = if (recent) 0.7f else 1f
        }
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
        a.allApps.visibility = View.VISIBLE
        // Glass shows the wallpaper here, so the home screen under the grid has to go; without glass the opaque
        // background covers it anyway.
        a.findViewById<View>(R.id.content).visibility = if (recent || a.glassActive()) View.INVISIBLE else View.VISIBLE
        a.homeFocusable(false)
    }
}

/** Whether All apps lists the TV maker's mobile apps (extras) too, beside TV apps and apps the user installed. */
internal fun MainActivity.showMobileApps() = prefs.getBoolean("all_apps_mobile", false)
