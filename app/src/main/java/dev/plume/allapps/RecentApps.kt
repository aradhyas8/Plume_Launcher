package dev.plume.allapps

import android.animation.ValueAnimator
import android.content.SharedPreferences
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import dev.plume.MainActivity
import dev.plume.MainActivity.Companion.EASE
import dev.plume.MainActivity.Companion.HDMI
import dev.plume.R
import dev.plume.home.holdMenu
import dev.plume.home.ink
import dev.plume.home.inkBehind
import dev.plume.home.launch
import dev.plume.ui.pill
import dev.plume.ui.dp
import java.lang.ref.WeakReference

/**
 * Recent launches, not running tasks. The installed app list removes entries for apps that are gone. An app
 * removed from the list (see [removed]) comes back only when it is opened again after that. Its next launch from
 * Plume asks Android to clear its task, since one app cannot finish another app's task directly.
 */
internal fun <T> recentApps(items: List<T>, removed: (T) -> Long = { 0L }, opened: (T) -> Long): List<T> =
    items.map { it to opened(it) }.filter { it.second > 0 && it.second > removed(it.first) }
        .sortedByDescending { it.second }.take(12).map { it.first }

/** An app taken off Recent apps and not opened since launches from Plume with a fresh task. */
internal fun clearTaskOnLaunch(removed: Long, opened: Long) = removed > opened

/** Marks every app in the recent history removed, including entries past the 12-window limit. */
internal fun clearRecentHistory(prefs: SharedPreferences, now: Long) {
    val edit = prefs.edit()
    for (key in prefs.all.keys) if (key.startsWith("t_")) edit.putLong("r_" + key.removePrefix("t_"), now)
    edit.apply()
}

/** A second short release within the Home press interval opens the switcher. */
internal class HomePress {
    private var previous: Long? = null

    fun released(now: Long): Boolean {
        val twice = previous?.let { now >= it && now - it <= 350L } == true
        previous = if (twice) null else now
        return twice
    }

    fun interruptedBy(keyCode: Int) {
        if (keyCode != KeyEvent.KEYCODE_HOME) reset()
    }

    fun reset() { previous = null }
}

/**
 * Recent apps: whether it is open, where Back returns to, Clear all, Remove and the hold menu, and the Home double
 * press that opens it. It shows in the All apps frame ([frame]) with its strip of [windows].
 */
internal class RecentApps(private val a: MainActivity, private val frame: AllApps, private val windows: RecentWindows) {
    var isOpen = false
        private set

    /** Opened from the All apps shortcut: Back returns to All apps with that shortcut focused. */
    internal var openedFromAllApps = false
        private set

    /** Home pressed twice (Plume as the home app, without the Home service). */
    val homePress = HomePress()

    /** Where Back returns: the view and its tag, so a rebuilt tile is found again. */
    private var back: Pair<WeakReference<View>, String?>? = null

    /** Clear all, small, at the end of the title's line. Made again only for another look. */
    private var clear: View? = null
    private var clearRev = -1

    private fun clearButton(): View {
        clear?.let { if (clearRev == a.lookRev) return it else frame.header.removeView(it) }
        clearRev = a.lookRev
        return a.pill(a.getString(R.string.recent_clear_all), small = true) { clearAll() }.also { button ->
            frame.header.addView(button, FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.END or Gravity.CENTER_VERTICAL).apply { marginEnd = a.dp(48) })
            button.nextFocusLeftId = button.id
            button.nextFocusRightId = button.id
            button.nextFocusUpId = button.id
            clear = button
        }
    }

    /** Open, or rebuild while open; [at] selects that window (after a Remove), else the one selected stays. */
    fun open(at: Int = -1, fromAllApps: Boolean = false) {
        val selected = if (isOpen) a.currentFocus?.tag else null
        a.activeMenu?.dismiss()
        a.setupDialog?.dismiss()
        // Back from Recent apps returns focus to where it was (a menu is its own window: then its icon).
        if (!isOpen) {
            back = a.currentFocus?.let { WeakReference(it) to (it.tag as? String) }
            openedFromAllApps = fromAllApps
        }
        val opening = !isOpen
        isOpen = true
        val list = recentApps(a.homeApps.sortedApps().filter { !it.pkg.startsWith(HDMI) },
            removed = { a.prefs.getLong("r_${it.pkg}", 0) }) { a.prefs.getLong("t_${it.pkg}", 0) }
        val clear = clearButton()
        clear.visibility = if (list.isNotEmpty()) View.VISIBLE else View.GONE
        frame.frame(recent = true, empty = list.isEmpty())
        windows.hide()
        val focus = (selected as? String)?.takeIf { pkg -> list.any { it.pkg == pkg } }
            ?: list.getOrNull(if (at >= 0) minOf(at, list.size - 1) else 0)?.pkg
        windows.show(list, focus, opening, clear) { card, pkg, index -> remove(card, pkg, index) }
        // The title and the empty text sit on the wallpaper: one colour picked against it once laid out (see fitInk).
        val title = frame.title
        val info = frame.info
        a.allApps.post {
            if (!isOpen) return@post
            val color = a.inkBehind(listOf(title, if (list.isEmpty()) info else title))
            for (v in listOf(title, info)) a.ink(v, color)
        }
        frame.reveal(recent = true)
        val row = windows.row
        val first = (row.getChildAt(if (at >= 0) minOf(at, row.childCount - 1) else 0) as? ViewGroup)?.getChildAt(0)
        val target = selected?.let { row.findViewWithTag<View>(it) } ?: first ?: row.getChildAt(0) ?: info
        target.requestFocus()
    }

    /** Off screen for All apps: no windows, no Clear all. */
    fun hide() {
        isOpen = false
        openedFromAllApps = false
        windows.hide()
        clear?.visibility = View.GONE
    }

    /** Closed: returns where Back goes (null when Recent apps was not open). */
    fun close(): Pair<WeakReference<View>, String?>? {
        val to = back.takeIf { isOpen }
        back = null
        isOpen = false
        openedFromAllApps = false
        windows.clear()
        return to
    }

    /** Remove: the window fades and shrinks away, then the strip closes the gap from the next window. */
    private fun remove(card: View, pkg: String, index: Int) {
        forget(pkg)
        val done = { open(at = index) }
        if (!a.homeApps.animationsOn() || !ValueAnimator.areAnimatorsEnabled()) return done()
        card.animate().alpha(0f).scaleX(SIDE_WINDOW).scaleY(SIDE_WINDOW).setDuration(180).setInterpolator(EASE)
            .withEndAction { if (isOpen) done() }.start()
    }

    /**
     * Hold OK on a recent window: open it, or take it off the list. No "Close app": Android 14 and newer don't let one
     * app stop another, and on a Google TV with Android 12 killBackgroundProcesses was refused ("Invalid packageName").
     */
    fun menu(v: View, pkg: String) {
        val app = a.homeApps.sortedApps().firstOrNull { it.pkg == pkg } ?: return
        val at = windows.indexOf(v)
        a.holdMenu(v, listOf(
            a.getString(R.string.recent_open) to { a.launch(app) },
            a.getString(R.string.recent_remove) to { forget(pkg); open(at = at) },
        ))
    }

    /** Off the list, with its saved picture, until it is opened again; that launch clears the task (see [clearTaskOnLaunch]). */
    private fun forget(pkg: String) {
        a.prefs.edit().putLong("r_$pkg", System.currentTimeMillis()).apply()
        RecentPreviews.remove(a, pkg)
    }

    private fun clearAll() {
        clearRecentHistory(a.prefs, System.currentTimeMillis())
        RecentPreviews.clear(a)
        open()
    }
}
