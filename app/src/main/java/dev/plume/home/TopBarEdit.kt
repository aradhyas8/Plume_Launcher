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
import dev.plume.HomeOverride
import dev.plume.MainActivity
import dev.plume.R
import dev.plume.home.DARK_TEXT_2
import dev.plume.home.TopBar
import dev.plume.home.holdMenu
import dev.plume.home.launch
import dev.plume.home.menuSurface
import dev.plume.home.open
import dev.plume.home.pinnedInputs
import dev.plume.home.popupMenu
import dev.plume.home.togglePin
import dev.plume.remote.Remap
import dev.plume.ui.dp
import dev.plume.settings.locked
import dev.plume.settings.unlock
import dev.plume.settings.closeLauncherSettings
import dev.plume.settings.plate
import dev.plume.settings.settingsRow



/** The icons the bar shows, in order: the saved list, or all of them. Plume settings is always on it. */
internal fun MainActivity.topOrder(): List<Int> {
    val all = TOP_KEYS.values.toList()
    // Power, Recent apps and Screensaver are not on the bar until someone adds them.
    return keys(TopBar.parse(prefs.getString("top_bar", null), all, all - setOf("power", "recents", "screensaver"), "plume"))
}

internal fun MainActivity.hasSources() = sources.isNotEmpty() || cvteSourcePanel != null

/** What is really on screen: Sources stays out while there is nothing to open, and no more than [TopBar.MAX] icons. */
internal fun MainActivity.shownTop(order: List<Int> = topOrder()) =
    keys(TopBar.cap(keyList(order.filter { it != R.id.sourcesButton || hasSources() }), "plume"))

/** Puts the icons in [order], hides the others, and gives the first one on screen no left margin. */
internal fun MainActivity.applyTopBar(order: List<Int> = topOrder()) {
    val bar = wifi.parent as LinearLayout
    // Found before they leave the bar: findViewById cannot see a view that has been removed.
    val views = TOP_KEYS.keys.associateWith { findViewById<View>(it) }
    val start = views.values.minOf { bar.indexOfChild(it) }
    val focused = currentFocus?.takeIf { it.parent === bar }
    views.values.forEach { bar.removeView(it) }
    val shown = shownTop(order)
    (order + (TOP_KEYS.keys - order.toSet())).forEachIndexed { i, id ->
        val v = views.getValue(id)
        val lp = v.layoutParams as LinearLayout.LayoutParams
        lp.marginStart = if (id == shown.firstOrNull()) 0 else dp(8)
        v.visibility = if (id in shown) View.VISIBLE else View.GONE
        bar.addView(v, start + i, lp)
    }
    // Taking the focused icon out passed focus on, down to the empty app row's scroller on a cold start, and
    // then the first fill of the row did not take it. Give it back to the bar.
    focused?.let { (if (it.visibility == View.VISIBLE) it else findViewById(shown.first())).requestFocus() }
}

internal fun MainActivity.saveTopOrder(order: List<Int>) {
    prefs.edit().putString("top_bar", order.joinToString(",") { TOP_KEYS.getValue(it) }).apply()
}

internal fun MainActivity.keyList(ids: List<Int>) = ids.map { TOP_KEYS.getValue(it) }

internal fun MainActivity.keys(list: List<String>) = list.map { key -> TOP_KEYS.entries.first { it.value == key }.key }

/**
 * The system's own power dialog (power off, restart; Cancel leaves everything as it was). Only the Home button service can
 * ask for it, so without the service the icon offers to turn that on.
 */
internal fun MainActivity.powerDialog() {
    val service = HomeOverride.running
        ?: return holdMenu(findViewById(R.id.powerButton), listOf(getString(R.string.power_needs_home) to { turnOnHomeButton() }), below = true)
    Remap.powerMenu(service)
}

/** A menu row with [icon] before its name. The row is a column (name line, then choices), so the icon goes in the name line. */
internal fun MainActivity.rowIcon(row: View, icon: Drawable?) = row.also {
    ((it as ViewGroup).getChildAt(0) as LinearLayout).addView(ImageView(this).apply {
        setImageDrawable(icon)
        setColorFilter(if (dark) DARK_TEXT_2 else fg)
    }, 0, LinearLayout.LayoutParams(dp(20), dp(20)).apply { marginEnd = dp(12) })
}

/** Hold OK on a top-bar icon: edit the bar right there. With a PIN set, Plume asks for it first. */
internal fun MainActivity.topMenu(v: View) {
    if (topEditing) return
    if (locked()) return unlock {
        if (settingsScrim.visibility == View.VISIBLE) closeLauncherSettings()
        v.requestFocus()
        topMenu(v)
    }
    startTopEdit(v)
}

internal fun MainActivity.startTopEdit(v: View) {
    val shown = shownTop()
    // Icons past the limit leave the saved list, so the panel offers them again. Sources with no input keeps its place.
    topLive = topOrder().filter { it in shown || it == R.id.sourcesButton && !hasSources() }
    saveTopOrder(topLive)
    val wrap = LinearLayout.LayoutParams.WRAP_CONTENT
    val panel = menuSurface()
    panel.orientation = LinearLayout.VERTICAL
    panel.setPadding(dp(20), dp(14), dp(20), dp(14))
    panel.minimumWidth = dp(360)
    val small = { text: String -> label(text, 13f).apply { setTextColor(valueInk()); panelShadow() } }
    trayCount = small("").also { panel.addView(it) }
    trayName = label("", 17f).apply { setTextColor(focusInk()); panelShadow() }
        .also { panel.addView(it, LinearLayout.LayoutParams(wrap, wrap).apply { topMargin = dp(2) }) }
    panel.addView(small(getString(R.string.top_more)), LinearLayout.LayoutParams(wrap, wrap).apply { topMargin = dp(14) })
    trayIcons = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL; minimumHeight = dp(44) }
        .also { panel.addView(it, LinearLayout.LayoutParams(wrap, wrap).apply { topMargin = dp(6) }) }
    trayHint = small("").also { panel.addView(it, LinearLayout.LayoutParams(wrap, wrap).apply { topMargin = dp(12) }) }
    val bar = wifi.parent as View
    val root = findViewById<FrameLayout>(R.id.root)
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

/** Ends editing: a lifted icon goes back first. Called by Back, and when Home or an app takes over. */
internal fun MainActivity.endTopEdit() {
    val panel = topTray ?: return
    if (swapIn != null) undoSwap()
    if (movingTop != null) undoTop()
    val back = barIcon()
    findViewById<FrameLayout>(R.id.root).removeView(panel)
    topTray = null
    trayIcons = null
    back.requestFocus()
}

/** The bar icon to come back to from the panel: the last one focused on the bar, or Plume settings. */
internal fun MainActivity.barIcon(): View = lastTop?.takeIf { it.parent === wifi.parent && it.visibility == View.VISIBLE }
    ?: findViewById(R.id.launcherSettings)

/** The icons not on the bar. Sources only on a TV with an input: elsewhere it would not show once added. */
internal fun MainActivity.trayList() = TOP_KEYS.keys.filter { it !in topLive && (it != R.id.sourcesButton || hasSources()) }

internal fun MainActivity.fillTray(focus: Int? = null) {
    val row = trayIcons ?: return
    row.removeAllViews()
    for (id in trayList()) {
        val src = findViewById<ImageView>(id)
        row.addView(ImageView(this).apply {
            tag = id
            setImageDrawable(src.drawable.constantState?.newDrawable(resources)?.mutate() ?: src.drawable)
            contentDescription = src.contentDescription
            setColorFilter(restInk())
            setPadding(dp(9), dp(9), dp(9), dp(9))
            isFocusable = true
            setOnFocusChangeListener { v, focused ->
                v.background = if (focused) plate(20) else null
                setColorFilter(if (focused) focusInk() else restInk())
                if (focused) topSays(id, inTray = true)
            }
        }, LinearLayout.LayoutParams(dp(40), dp(40)).apply { if (row.childCount > 0) marginStart = dp(8) })
    }
    if (row.childCount == 0) row.addView(label(getString(R.string.top_all_on), 15f).apply { setTextColor(restInk()); panelShadow() })
    focus?.let { id -> trayView(id)?.requestFocus() }
}

internal fun MainActivity.trayView(id: Int): View? = trayIcons?.let { r -> (0 until r.childCount).map(r::getChildAt).firstOrNull { it.tag == id } }

/** The panel's lines for the icon in focus: how full the bar is, the icon's name, and what each key does now. */
internal fun MainActivity.topSays(id: Int, inTray: Boolean = false) {
    trayCount?.text = getString(R.string.top_count, shownTop(topLive).size, TopBar.MAX)
    val name = findViewById<View>(id).contentDescription
    val out = swapOut
    trayName?.text = when {
        out != null -> getString(R.string.top_replaces, name, findViewById<View>(out).contentDescription)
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

internal fun MainActivity.lift(v: View, up: Boolean) {
    v.translationY = if (up) -dp(6).toFloat() else 0f
}

internal fun MainActivity.liftTop(v: View) {
    topBefore = topLive
    movingTop = v
    lift(v, true)
    topSays(v.id)
}

internal fun MainActivity.slideTop(dir: Int) {
    val v = movingTop ?: return
    val order = keys(TopBar.slide(keyList(topLive), keyList(shownTop(topLive)), TOP_KEYS.getValue(v.id), dir))
    if (order == topLive) return
    topLive = order
    applyTopBar(order) // the view leaves the bar and comes back: take focus again
    v.requestFocus()
}

internal fun MainActivity.placeTop() {
    val v = movingTop ?: return
    movingTop = null
    lift(v, false)
    saveTopOrder(topLive)
    topSays(v.id)
}

/** Back on a lifted icon: the bar as it was. An icon that was just added goes back to the panel. */
internal fun MainActivity.undoTop() {
    val v = movingTop ?: return
    movingTop = null
    lift(v, false)
    topLive = topBefore
    applyTopBar(topLive)
    if (v.id in topLive) { v.requestFocus(); topSays(v.id) } else fillTray(focus = v.id)
}

/** Down on a lifted icon: off the bar, into the panel. Plume settings stays. */
internal fun MainActivity.removeTop() {
    val v = movingTop ?: return
    if (v.id == R.id.launcherSettings) return
    movingTop = null
    lift(v, false)
    topLive = topLive - v.id
    applyTopBar(topLive)
    saveTopOrder(topLive)
    fillTray(focus = v.id)
}

/** OK on an icon in the panel: onto the bar after the icon last focused there, lifted, so Left and Right place it. */
internal fun MainActivity.addTop(id: Int) {
    topBefore = topLive
    val after = barIcon().id
    if (shownTop(topLive).size >= TopBar.MAX) {
        swapIn = id
        val targets = swapTargets()
        return showSwap(after.takeIf { it in targets } ?: targets.last())
    }
    topLive = keys(TopBar.addAfter(keyList(topLive), TOP_KEYS.getValue(id), TOP_KEYS.getValue(after)))
    applyTopBar(topLive)
    val v = findViewById<View>(id)
    v.requestFocus() // before the panel refills: its focused icon leaves it
    movingTop = v
    lift(v, true)
    fillTray()
    topSays(id)
}

/** On a full bar the added icon can take the place of any icon but Plume settings. */
internal fun MainActivity.swapTargets() = shownTop(topBefore) - R.id.launcherSettings

internal fun MainActivity.showSwap(out: Int) {
    val id = swapIn ?: return
    swapOut = out
    topLive = keys(TopBar.swap(keyList(topBefore), TOP_KEYS.getValue(out), TOP_KEYS.getValue(id)))
    applyTopBar(topLive)
    val v = findViewById<View>(id)
    v.requestFocus()
    lift(v, true)
    topSays(id)
}

internal fun MainActivity.stepSwap(dir: Int) {
    val targets = swapTargets()
    targets.getOrNull(targets.indexOf(swapOut) + dir)?.let { showSwap(it) }
}

internal fun MainActivity.placeSwap() {
    val id = swapIn ?: return
    swapIn = null
    swapOut = null
    val v = findViewById<View>(id)
    lift(v, false)
    saveTopOrder(topLive)
    fillTray()
    v.requestFocus()
    topSays(id)
}

internal fun MainActivity.undoSwap() {
    val id = swapIn ?: return
    swapIn = null
    swapOut = null
    lift(findViewById(id), false)
    topLive = topBefore
    applyTopBar(topLive)
    fillTray(focus = id)
}

/** Left and Right on the bar or in the panel: the next icon, never out of either. */
internal fun MainActivity.stepFocus(dir: Int, inTray: Boolean) {
    val f = currentFocus ?: return
    if (inTray) {
        val row = trayIcons ?: return
        row.getChildAt(row.indexOfChild(f) + dir)?.takeIf { it.isFocusable }?.requestFocus()
        return
    }
    val shown = shownTop(topLive)
    shown.getOrNull(shown.indexOf(f.id) + dir)?.let { findViewById<View>(it).requestFocus(); topSays(it) }
}

/** Every key while the bar is edited. Keys it has no use for (Home, volume, media) go on as usual. */
internal fun MainActivity.topEditKey(e: KeyEvent, confirm: Boolean): Boolean {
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
                f != null && f.parent === wifi.parent -> liftTop(f)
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
        e.keyCode == KeyEvent.KEYCODE_DPAD_UP -> if (down && e.repeatCount == 0 && inTray) barIcon().let { it.requestFocus(); topSays(it.id) }
        else -> return false
    }
    return true
}

internal fun MainActivity.openCvteSources(panel: Intent) {
    try {
        startActivity(panel)
    } catch (_: ActivityNotFoundException) {
        toast(getString(R.string.tv_sources_failed))
    } catch (_: SecurityException) {
        toast(getString(R.string.tv_sources_failed))
    }
}

/** The native source panel where available, plus the HDMI inputs users can pin. */
internal fun MainActivity.showSources(anchor: View) {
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
        val hint = if (hdmi.isEmpty()) null else label(getString(R.string.sources_hint), 12f).apply {
            secondary(0.6f)
            setPadding(dp(14), dp(8), dp(14), dp(4))
            isSingleLine = false // short, and it wraps rather than widen the list
            maxWidth = dp(180)
        }
        listOfNotNull(native) + hdmi + listOfNotNull(hint)
    }
}
