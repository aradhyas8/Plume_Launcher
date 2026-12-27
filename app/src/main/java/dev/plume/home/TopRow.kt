package dev.plume.home

import dev.plume.setup.turnOnHomeButton
import android.content.ActivityNotFoundException
import android.content.Intent
import android.graphics.Rect
import android.graphics.drawable.Drawable
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import dev.plume.HomeOverride
import dev.plume.theme.Component
import dev.plume.theme.Prop
import dev.plume.MainActivity
import dev.plume.MainActivity.Companion.DECELERATE
import dev.plume.R
import dev.plume.ui.secondary
import dev.plume.ui.panelShadow
import dev.plume.ui.label
import dev.plume.ui.DARK_TEXT_2
import dev.plume.home.TopBar
import dev.plume.home.holdMenu
import dev.plume.home.menuSurface
import dev.plume.home.popupMenu
import dev.plume.remote.Remap
import dev.plume.ui.dp
import dev.plume.settings.locked
import dev.plume.wallpaper.glassActive
import dev.plume.settings.unlock
import dev.plume.settings.closeLauncherSettings
import dev.plume.settings.plate
import dev.plume.settings.settingsRow


class TopRow(private val a: MainActivity, internal val bar: LinearLayout?, internal val icons: Map<Int, ImageView>) {
    /** The bar's icons in their default order, with the key each is saved under. */
    companion object {
        internal val TOP_KEYS = linkedMapOf(R.id.wifi to "wifi", R.id.sourcesButton to "sources", R.id.allAppsButton to "apps",
            R.id.systemSettings to "system", R.id.launcherSettings to "plume", R.id.timerButton to "timer", R.id.powerButton to "power",
            R.id.recentsButton to "recents", R.id.screensaverButton to "screensaver")
    }

    // Hold OK on any icon: the bar goes into edit mode and a panel under it shows the icons that are not on it.
    // Everything is a key press on the bar itself: OK lifts an icon, Left and Right move it, OK places it, Down
    // takes it off. OK on an icon in the panel puts it on the bar; on a full bar it takes the place of one icon.
    // Every change is saved when it is placed, so Back only puts back a lifted icon, then ends editing.

    internal var last: View? = null // last focused view in the bar, so Up/Down return to it
    internal var topTray: LinearLayout? = null // the panel under the bar; null when the bar is not being edited
    internal var trayIcons: LinearLayout? = null
    internal var trayCount: TextView? = null
    internal var trayName: TextView? = null
    internal var trayHint: TextView? = null
    internal var movingTop: View? = null // the lifted icon: Left and Right move it, OK places it
    internal var topLive: List<Int> = emptyList() // the order on screen while editing
    internal var topBefore: List<Int> = emptyList() // the order when the icon was lifted, for Back
    internal var swapIn: Int? = null // a full bar: the icon being added
    internal var swapOut: Int? = null // and the one it takes the place of
    private var vpnOn = false // the network callback's latest VPN state

    internal val editing get() = topTray != null

    /** The first icon on the bar: Plume settings if it is shown, else the first one that is. */
    internal fun first(): View? = icons[R.id.launcherSettings]?.takeIf { it.visibility == View.VISIBLE }
        ?: with(a) { shownTop().firstOrNull()?.let { icons[it] } }

    /** The icon focus enters the bar on: the last one focus was on while it is still there, else the first. */
    private fun entry(): View? = last?.takeIf { it.isAttachedToWindow && it.parent === bar } ?: first()

    /** Rule 1 inside the bar: Left and Right step the icons on screen; null at either end. */
    private fun stepIcon(v: View, key: Int): View? {
        val shown = shownTop()
        val at = shown.indexOf(v.id)
        val to = when (key) {
            KeyEvent.KEYCODE_DPAD_LEFT -> at - 1
            KeyEvent.KEYCODE_DPAD_RIGHT -> at + 1
            else -> return null
        }
        return if (at < 0) null else shown.getOrNull(to)?.let { icons[it] }
    }

    /**
     * §4.5's top bar. Left and Right step the icons (rule 1); the bar's end icon reaches the Cue pill when the Cue lies that
     * way, before any box can claim the key ([cueBeside]). Otherwise the ends keep focus.
     */
    internal fun stop() = Stop<View>(
        id = a.component(Component.TOP_BAR)?.name ?: "topBar",
        box = { viewBox(bar)?.takeIf { shownTop().isNotEmpty() } },
        entry = { _, _ -> entry() },
        owns = { v -> v.parent === bar },
        step = { v, key -> stepIcon(v, key) ?: cueBeside(v, key) },
        edge = { v, key -> when (key) {
            KeyEvent.KEYCODE_DPAD_LEFT -> if (v.id == shownTop().firstOrNull()) v else null
            KeyEvent.KEYCODE_DPAD_RIGHT -> if (v.id == shownTop().lastOrNull()) v else null
            KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN -> v // nothing above; nothing below when both rows are gone
            else -> null
        } },
    )

    /**
     * The Cue pill, when it is on screen and lies [key]'s way from [v] (Left from the bar's first icon, Right from its last).
     * Rule 1 of [navFlow] calls this before the box search, so a box further left, like the apps column in Rail, cannot take it.
     */
    private fun cueBeside(v: View, key: Int): View? {
        if (key != KeyEvent.KEYCODE_DPAD_LEFT && key != KeyEvent.KEYCODE_DPAD_RIGHT) return null
        val cue = cue() ?: return null
        val from = viewBox(v) ?: return null
        val to = viewBox(cue) ?: return null
        return cue.takeIf { liesToward(key, from, to) }
    }

    /** The Cue pill, while it is on screen. Focus reaches it from the bar's end icon, see [cueBeside]. */
    private fun cue(): View? = with(a) { isl.cue.takeIf { it.visibility == View.VISIBLE } }

    /** The icons the bar shows, in order: the saved list, or all of them. Plume settings is always on it. */
    internal fun topOrder(): List<Int> {
        with(a) {
            val all = TOP_KEYS.values.toList()
            // Power, Recent apps and Screensaver are not on the bar until someone adds them.
            return keys(TopBar.parse(value(Prop.TOP_ORDER), all, all - setOf("power", "recents", "screensaver"), "plume"))
        }
    }

    internal fun hasSources() = with(a) { sources.isNotEmpty() || cvteSourcePanel != null }

    /** What is really on screen: Sources stays out while there is nothing to open, and no more than [TopBar.MAX] icons. */
    internal fun shownTop(order: List<Int> = topOrder()) = with(a) {
        keys(TopBar.cap(keyList(order.filter { it != R.id.sourcesButton || hasSources() }), "plume")) }

    /** Shows or hides the VPN status icon beside the network icon. */
    internal fun showVpn(active: Boolean) {
        vpnOn = active
        with(a) {
            val vpn = layout.vpnIndicator ?: return
            vpn.visibility = if (TopBar.showVpn(active, R.id.wifi in shownTop())) View.VISIBLE else View.GONE
        }
    }

    /** Puts the icons in [order], hides the others, and gives the first one on screen no left margin. */
    internal fun applyTopBar(order: List<Int> = topOrder()) {
        with(a) {
            val bar = this@TopRow.bar ?: return
            // Resolved once, in HomeLayout: findViewById cannot see a view that has been removed.
            val views = icons
            val vpn = layout.vpnIndicator
            val start = views.values.minOfOrNull { bar.indexOfChild(it) } ?: return
            val focused = currentFocus?.takeIf { it.parent === bar }
            views.values.forEach { bar.removeView(it) }
            vpn?.let { bar.removeView(it) }
            val shown = shownTop(order)
            (order + (views.keys - order.toSet())).forEachIndexed { i, id ->
                val v = views[id] ?: return@forEachIndexed
                val lp = v.layoutParams as LinearLayout.LayoutParams
                lp.marginStart = if (id == shown.firstOrNull()) 0 else dp(8)
                v.visibility = if (id in shown) View.VISIBLE else View.GONE
                bar.addView(v, start + i, lp)
            }
            if (vpn != null) {
                // The status icon is not a bar key: keep it immediately after the network icon, out of edit order.
                val at = views[R.id.wifi]?.let(bar::indexOfChild)?.takeIf { it >= 0 }?.plus(1) ?: start
                vpn.visibility = if (TopBar.showVpn(vpnOn, R.id.wifi in shown)) View.VISIBLE else View.GONE
                bar.addView(vpn, at, vpn.layoutParams)
            }
            // Taking the focused icon out passed focus on, down to the empty app row's scroller on a cold start, and
            // then the first fill of the row did not take it. Give it back to the bar.
            focused?.let { (if (it.visibility == View.VISIBLE) it else views[shown.first()] ?: it).requestFocus() }
        }
    }

    internal fun saveTopOrder(order: List<Int>) {
        with(a) {
            setValue(Prop.TOP_ORDER, keyList(order).joinToString(","))
        }
    }

    internal fun keyList(ids: List<Int>) = with(a) { ids.map { TOP_KEYS.getValue(it) } }

    internal fun keys(list: List<String>) = with(a) { list.map { key -> TOP_KEYS.entries.first { it.value == key }.key } }

    /**
     * The system's own power dialog (power off, restart; Cancel leaves everything as it was). Only the Home button service can
     * ask for it, so without the service the menu offers to turn that on; it opens on [from], the view that was pressed.
     */
    internal fun powerDialog(from: View? = icons[R.id.powerButton]) {
        with(a) {
            val service = HomeOverride.running ?: run {
                from?.let { holdMenu(it, listOf(getString(R.string.power_needs_home) to { turnOnHomeButton() }), below = true) }
                return
            }
            Remap.powerMenu(service)
        }
    }

    /** A menu row with [icon] before its name. The row is a column (name line, then choices), so the icon goes in the name line. */
    internal fun rowIcon(row: View, icon: Drawable?) = row.also {
        with(a) {
            ((it as ViewGroup).getChildAt(0) as LinearLayout).addView(ImageView(this).apply {
                setImageDrawable(icon)
                setColorFilter(if (dark) DARK_TEXT_2 else fg)
            }, 0, LinearLayout.LayoutParams(dp(20), dp(20)).apply { marginEnd = dp(12) })
        }
    }

    /** Hold OK on a top-bar icon: edit the bar right there. With a PIN set, Plume asks for it first. */
    internal fun topMenu(v: View) {
        with(a) {
            if (editing || !editable(Prop.TOP_ORDER)) return
            if (locked()) return unlock {
                if (settingsScrim.visibility == View.VISIBLE) closeLauncherSettings()
                v.requestFocus()
                topMenu(v)
            }
            startTopEdit(v)
        }
    }

    internal fun startTopEdit(v: View) {
        with(a) {
            if (!editable(Prop.TOP_ORDER)) return
            val shown = shownTop()
            // Offer icons past the limit in the panel. Sources with no input keeps its place.
            topLive = topOrder().filter { it in shown || it == R.id.sourcesButton && !hasSources() }
            val wrap = LinearLayout.LayoutParams.WRAP_CONTENT
            val panel = menuSurface()
            panel.orientation = LinearLayout.VERTICAL
            panel.setPadding(dp(20), dp(14), dp(20), dp(14))
            panel.minimumWidth = dp(360)
            val small = { text: String -> label(text, 13f, look).apply { setTextColor(look.valueInk()); panelShadow(look) } }
            trayCount = small("").also { panel.addView(it) }
            trayName = label("", 17f, look).apply { setTextColor(look.focusInk()); panelShadow(look) }
                .also { panel.addView(it, LinearLayout.LayoutParams(wrap, wrap).apply { topMargin = dp(2) }) }
            panel.addView(small(getString(R.string.top_more)), LinearLayout.LayoutParams(wrap, wrap).apply { topMargin = dp(14) })
            trayIcons = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL; minimumHeight = dp(44) }
                .also { panel.addView(it, LinearLayout.LayoutParams(wrap, wrap).apply { topMargin = dp(6) }) }
            trayHint = small("").also { panel.addView(it, LinearLayout.LayoutParams(wrap, wrap).apply { topMargin = dp(12) }) }
            val bar = this@TopRow.bar ?: return
            val root = layout.root ?: return
            // The header also holds the clock. Use the icon's bottom edge for the panel.
            val at = Rect(0, 0, bar.width, v.bottom)
            root.offsetDescendantRectToMyCoords(bar, at)
            panel.elevation = dp(16).toFloat()
            root.addView(panel, FrameLayout.LayoutParams(wrap, wrap, Gravity.TOP or Gravity.END).apply {
                topMargin = at.bottom + dp(8)
                marginEnd = if (root.layoutDirection == View.LAYOUT_DIRECTION_RTL) at.left else root.width - at.right
            })
            topTray = panel
            fillTray()
            v.requestFocus()
            topSays(v.id)
        }
    }

    /** Ends editing: a lifted icon goes back first. Called by Back, and when Home or an app takes over. */
    internal fun endTopEdit() {
        with(a) {
            val panel = topTray ?: return
            if (swapIn != null) undoSwap()
            if (movingTop != null) undoTop()
            val back = barIcon()
            layout.root?.removeView(panel)
            topTray = null
            trayIcons = null
            back?.requestFocus()
        }
    }

    /** The bar icon to return to from the panel: the last one focused on the bar, or Plume settings. */
    internal fun barIcon(): View? = with(a) { last?.takeIf { it.parent === bar && it.visibility == View.VISIBLE }
        ?: icons[R.id.launcherSettings] }

    /** The icons not on the bar. Sources only on a TV with an input: elsewhere it would not show once added. */
    internal fun trayList() = with(a) { TOP_KEYS.keys.filter { it !in topLive && (it != R.id.sourcesButton || hasSources()) } }

    internal fun fillTray(focus: Int? = null) {
        with(a) {
            val row = trayIcons ?: return
            row.removeAllViews()
            for (id in trayList()) {
                val src = icons[id] ?: continue
                row.addView(ImageView(this).apply {
                    tag = id
                    setImageDrawable(src.drawable.constantState?.newDrawable(resources)?.mutate() ?: src.drawable)
                    contentDescription = src.contentDescription
                    setColorFilter(look.restInk())
                    setPadding(dp(9), dp(9), dp(9), dp(9))
                    isFocusable = true
                    setOnFocusChangeListener { v, focused ->
                        v.background = if (focused) plate(20) else null
                        setColorFilter(if (focused) look.focusInk() else look.restInk())
                        if (focused) topSays(id, inTray = true)
                    }
                }, LinearLayout.LayoutParams(dp(40), dp(40)).apply { if (row.childCount > 0) marginStart = dp(8) })
            }
            if (row.childCount == 0) row.addView(label(getString(R.string.top_all_on), 15f, look).apply { setTextColor(look.restInk()); panelShadow(look) })
            focus?.let { id -> trayView(id)?.requestFocus() }
        }
    }

    internal fun trayView(id: Int): View? = with(a) { trayIcons?.let { r -> (0 until r.childCount).map(r::getChildAt).firstOrNull { it.tag == id } } }

    /** The panel's lines for the icon in focus: how full the bar is, the icon's name, and what each key does now. */
    internal fun topSays(id: Int, inTray: Boolean = false) {
        with(a) {
            trayCount?.text = getString(R.string.top_count, shownTop(topLive).size, TopBar.MAX)
            val name = icons[id]?.contentDescription
            val out = swapOut
            trayName?.text = when {
                out != null -> getString(R.string.top_replaces, name, icons[out]?.contentDescription)
                id == R.id.launcherSettings -> getString(R.string.top_always, name)
                else -> name
            }
            trayHint?.text = getString(when {
                out != null -> R.string.top_hint_swap
                movingTop != null -> if (id == R.id.launcherSettings) R.string.top_hint_lifted_plume else R.string.top_hint_lifted
                inTray -> if (shownTop(topLive).size >= TopBar.MAX) R.string.top_hint_tray_full else R.string.top_hint_tray
                else -> R.string.top_hint_bar
            })
        }
    }

    /** A picked-up icon rises as a picked-up app does. */
    internal fun lift(v: View, up: Boolean) {
        with(a) {
            v.animate().translationY(if (up) -dp(GRAB_RISE).toFloat() else 0f)
                .setDuration(look.focus.duration).setInterpolator(DECELERATE).start()
            if (glassActive()) glass.kick(260) // its glass disc goes with it
        }
    }

    internal fun liftTop(v: View) {
        with(a) {
            topBefore = topLive
            movingTop = v
            lift(v, true)
            topSays(v.id)
        }
    }

    internal fun slideTop(dir: Int) {
        with(a) {
            val v = movingTop ?: return
            val order = keys(TopBar.slide(keyList(topLive), keyList(shownTop(topLive)), TOP_KEYS.getValue(v.id), dir))
            if (order == topLive) return
            topLive = order
            applyTopBar(order) // the view leaves the bar and comes back: take focus again
            v.requestFocus()
        }
    }

    internal fun placeTop() {
        with(a) {
            val v = movingTop ?: return
            movingTop = null
            lift(v, false)
            if (topLive != topBefore) saveTopOrder(topLive)
            topSays(v.id)
        }
    }

    /** Back on a lifted icon: the bar as it was. An icon that was just added goes back to the panel. */
    internal fun undoTop() {
        with(a) {
            val v = movingTop ?: return
            movingTop = null
            lift(v, false)
            topLive = topBefore
            applyTopBar(topLive)
            if (v.id in topLive) { v.requestFocus(); topSays(v.id) } else fillTray(focus = v.id)
        }
    }

    /** Down on a lifted icon: off the bar, into the panel. Plume settings stays. */
    internal fun removeTop() {
        with(a) {
            val v = movingTop ?: return
            if (v.id == R.id.launcherSettings) return
            movingTop = null
            lift(v, false)
            topLive = topLive - v.id
            applyTopBar(topLive)
            saveTopOrder(topLive)
            fillTray(focus = v.id)
        }
    }

    /** OK on an icon in the panel: onto the bar after the icon last focused there, lifted, so Left and Right place it. */
    internal fun addTop(id: Int) {
        with(a) {
            topBefore = topLive
            val after = barIcon()?.id ?: return
            if (shownTop(topLive).size >= TopBar.MAX) {
                swapIn = id
                val targets = swapTargets()
                return showSwap(after.takeIf { it in targets } ?: targets.last())
            }
            topLive = keys(TopBar.addAfter(keyList(topLive), TOP_KEYS.getValue(id), TOP_KEYS.getValue(after)))
            applyTopBar(topLive)
            val v = icons[id] ?: return
            v.requestFocus() // before the panel refills: its focused icon leaves it
            movingTop = v
            lift(v, true)
            fillTray()
            topSays(id)
        }
    }

    /** On a full bar the added icon can take the place of any icon but Plume settings. */
    internal fun swapTargets() = with(a) { shownTop(topBefore) - R.id.launcherSettings }

    internal fun showSwap(out: Int) {
        with(a) {
            val id = swapIn ?: return
            swapOut = out
            topLive = keys(TopBar.swap(keyList(topBefore), TOP_KEYS.getValue(out), TOP_KEYS.getValue(id)))
            applyTopBar(topLive)
            val v = icons[id] ?: return
            v.requestFocus()
            lift(v, true)
            topSays(id)
        }
    }

    internal fun stepSwap(dir: Int) {
        with(a) {
            val targets = swapTargets()
            targets.getOrNull(targets.indexOf(swapOut) + dir)?.let { showSwap(it) }
        }
    }

    internal fun placeSwap() {
        with(a) {
            val id = swapIn ?: return
            swapIn = null
            swapOut = null
            val v = icons[id] ?: return
            lift(v, false)
            saveTopOrder(topLive)
            fillTray()
            v.requestFocus()
            topSays(id)
        }
    }

    internal fun undoSwap() {
        with(a) {
            val id = swapIn ?: return
            swapIn = null
            swapOut = null
            icons[id]?.let { lift(it, false) }
            topLive = topBefore
            applyTopBar(topLive)
            fillTray(focus = id)
        }
    }

    /** Left and Right on the bar or in the panel: the next icon, never out of either. */
    internal fun stepFocus(dir: Int, inTray: Boolean) {
        with(a) {
            val f = currentFocus ?: return
            if (inTray) {
                val row = trayIcons ?: return
                row.getChildAt(row.indexOfChild(f) + dir)?.takeIf { it.isFocusable }?.requestFocus()
                return
            }
            val shown = shownTop(topLive)
            shown.getOrNull(shown.indexOf(f.id) + dir)?.let { icons[it]?.requestFocus(); topSays(it) }
        }
    }

    /** Every key while the bar is edited. Keys it has no use for (Home, volume, media) go on as usual. */
    internal fun topEditKey(e: KeyEvent, confirm: Boolean): Boolean {
        with(a) {
            val down = e.action == KeyEvent.ACTION_DOWN
            val f = currentFocus
            val inTray = f != null && f.parent === trayIcons
            when {
                confirm -> {
                    if (down) {
                        if (e.repeatCount == 0) holdFired = false
                        return true
                    }
                    if (holdFired) { holdFired = false; return true } // the OK held to start editing, let go
                    when {
                        swapIn != null -> placeSwap()
                        movingTop != null -> placeTop()
                        inTray -> addTop(f!!.tag as Int)
                        f != null && f.parent === bar -> liftTop(f)
                    }
                }
                e.keyCode == KeyEvent.KEYCODE_BACK -> if (!down) when {
                    swapIn != null -> undoSwap()
                    movingTop != null -> undoTop()
                    else -> endTopEdit()
                }
                e.keyCode == KeyEvent.KEYCODE_DPAD_LEFT || e.keyCode == KeyEvent.KEYCODE_DPAD_RIGHT -> if (down) {
                    val dir = if (e.keyCode == KeyEvent.KEYCODE_DPAD_LEFT) -1 else 1
                    when {
                        swapIn != null -> stepSwap(dir)
                        movingTop != null -> slideTop(dir)
                        else -> stepFocus(dir, inTray)
                    }
                }
                e.keyCode == KeyEvent.KEYCODE_DPAD_DOWN -> if (down && e.repeatCount == 0) when {
                    swapIn != null -> undoSwap()
                    movingTop != null -> removeTop()
                    !inTray -> trayIcons?.getChildAt(0)?.takeIf { it.isFocusable }?.requestFocus()
                }
                e.keyCode == KeyEvent.KEYCODE_DPAD_UP -> if (down && e.repeatCount == 0 && inTray) barIcon()?.let { it.requestFocus(); topSays(it.id) }
                else -> return false
            }
            return true
        }
    }

    internal fun openCvteSources(panel: Intent) {
        with(a) {
            try {
                startActivity(panel)
            } catch (_: ActivityNotFoundException) {
                toast(getString(R.string.tv_sources_failed))
            } catch (_: SecurityException) {
                toast(getString(R.string.tv_sources_failed))
            }
        }
    }

    /** The native source panel where available, plus the HDMI inputs users can pin. */
    internal fun showSources(anchor: View) {
        with(a) {
            if (!hasSources()) return
            popupMenu(anchor, below = true) { dismiss ->
                val pinned = pinnedInputs()
                val native = cvteSourcePanel?.let { panel ->
                    settingsRow(getString(R.string.tv_sources), "") { dismiss(); openCvteSources(panel) }
                }
                val hdmi = sources.sortedBy { it.label.lowercase() }.map { src ->
                    val state = listOfNotNull(
                        if (src.offline) getString(R.string.no_signal) else null,
                        if (src.pkg in pinned) getString(R.string.in_row) else null,
                    ).joinToString(" · ")
                    rowIcon(settingsRow(src.label, state) { dismiss(); launch(src) }, src.icon).also { row ->
                        row.setOnLongClickListener { dismiss(); unlock { togglePin(src) }; true } // hold OK: in or out of the home row
                    }
                }
                val hint = if (hdmi.isEmpty()) null else label(getString(R.string.sources_hint), 12f, look).apply {
                    secondary(0.6f, look)
                    setPadding(dp(14), dp(8), dp(14), dp(4))
                    isSingleLine = false // short, and it wraps rather than widen the list
                    maxWidth = dp(180)
                }
                listOfNotNull(native) + hdmi + listOfNotNull(hint)
            }
        }
    }
}
