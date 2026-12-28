package dev.plume.home

import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import dev.plume.MainActivity
import dev.plume.R
import dev.plume.home.Prog
import dev.plume.home.tile

/** The apps row's stop id, for the cards' entry rule, which reads the component focus is leaving (§4.5, Q4). */
internal const val APPS_ID = "apps"

/**
 * One component in the home screen's navigation (design/theme-engine-v2-plan.md §4.5): its viewport, the view focus
 * enters it on, the views it owns, and what its own keys do.
 *
 * It is generic in the view it hands back, so [navFlow] runs in the JVM unit tests on plain strings, with no Android
 * framework behind it.
 */
internal class Stop<T>(
    val id: String,
    /** The component's visible viewport in window coordinates; null when it is not there: GONE, INVISIBLE, empty or 0 px. */
    val box: () -> Box?,
    /**
     * The view focus lands on, its last one while that is alive else its first. [from] is the id of the component focus
     * is leaving; [key] is the key focus arrives with (a rule such as Q4 can depend on it).
     */
    val entry: (from: String, key: Int) -> T?,
    /** Whether [v] is one of this component's own views. */
    val owns: (T) -> Boolean,
    /** Rule 1: the view [key] moves focus to inside the component; null at its edge, or on a key it does not use. */
    val step: (T, Int) -> T?,
    /** Rule 5: the component's own edge rule; null passes the key on. */
    val edge: (T, Int) -> T?,
)

/** What [navFlow] decided. The caller applies it, so the flow itself has no side effects and a unit test can read it. */
internal sealed class Nav<out T> {
    /** The view to focus, when the decision names one. */
    abstract val view: T?

    /** Rule 1, 3 or 5 moved focus to a view. */
    class Focus<T>(override val view: T) : Nav<T>()

    /** Rule 2: hide the revealed show:"down" component and focus [view], where it was revealed from. */
    class Unreveal<T>(override val view: T?) : Nav<T>()

    /** Rule 4: reveal [stop] and focus its entry, [view]. */
    class Reveal<T>(val stop: Stop<T>, override val view: T?) : Nav<T>()

    /** No rule claimed the key: Android's own focus search handles it. */
    object None : Nav<Nothing>() {
        override val view: Nothing? get() = null
    }
}

/**
 * §4.5's five rules, in order, over the home screen's stops. It is pure: deciding only, with the side effects left to
 * the caller, is what lets NavFlowTest run it on fake stops in the JVM.
 *
 * [srcBox] is the focused view's own box, clipped to its component's viewport. [revealed] is the show:"down" component
 * on show, [revealedFrom] the component it was revealed from, [hidden] a show:"down" component still hidden. Classic
 * has no show:"down" component yet (T2b brings them), so it passes neither.
 */
internal fun <T> navFlow(
    stops: List<Stop<T>>,
    focused: T?,
    key: Int,
    srcBox: Box? = null,
    revealed: Stop<T>? = null,
    revealedFrom: String? = null,
    hidden: Stop<T>? = null,
): Nav<T> = navFlowOf(stops, focused, key, { srcBox }, revealed, revealedFrom, hidden)

/** [navFlow] with the source box read on demand: a key that rule 1 or 2 takes reads no box at all. */
internal fun <T> navFlowOf(
    stops: List<Stop<T>>,
    focused: T?,
    key: Int,
    srcBox: () -> Box?,
    revealed: Stop<T>? = null,
    revealedFrom: String? = null,
    hidden: Stop<T>? = null,
): Nav<T> {
    // The component the focus is in, with its view: a rule is a component's business only while focus is inside it.
    val inStop = focused?.let { v -> stops.firstOrNull { it.owns(v) }?.let { it to v } }
    val from = inStop?.first?.id ?: ""
    // 1. The component the focus is in moves it, by its own rules.
    if (inStop != null) inStop.first.step(inStop.second, key)?.let { return Nav.Focus(it) }
    // 2. Up out of a revealed show:"down" component goes back where it came from, and the component hides again.
    if (key == KeyEvent.KEYCODE_DPAD_UP && revealed != null && inStop != null && revealed.owns(inStop.second))
        return Nav.Unreveal(stops.firstOrNull { it.id == revealedFrom }?.entry(revealed.id, key))
    // 3. The box that lies that way. Each box is read now, once per component, so nothing is stale during a slide.
    val dir = focusDir(key)
    if (dir != 0) srcBox()?.let { src ->
        val boxes = stops.mapNotNull { stop -> stop.box()?.let { stop to it } }.filter { it.first !== inStop?.first }
        nextBox(boxes.map { it.second }, src, dir)?.let { hit ->
            boxes.firstOrNull { it.second === hit }?.first?.entry(from, key)?.let { return Nav.Focus(it) }
        }
    }
    // 4. Down, with a show:"down" component hidden, reveals it and focus goes to its entry.
    if (key == KeyEvent.KEYCODE_DPAD_DOWN && hidden != null) return Nav.Reveal(hidden, hidden.entry(from, key))
    // 5. The component's own edge rule: focus stays, or the key is passed on.
    if (inStop != null) inStop.first.edge(inStop.second, key)?.let { return Nav.Focus(it) }
    return Nav.None
}

/**
 * [navFlow] while a theme's panel is open, over the panel's own [stops]: a direction with nothing in it keeps focus, so
 * neither a rule nor Android's own search gets out to the Home behind.
 */
internal fun <T : Any> panelFlow(stops: List<Stop<T>>, focused: T, key: Int, srcBox: Box?): T? =
    panelFlowOf(stops, focused, key) { srcBox }

/** [panelFlow] with the source box read on demand. */
internal fun <T : Any> panelFlowOf(stops: List<Stop<T>>, focused: T, key: Int, srcBox: () -> Box?): T? =
    navFlowOf(stops, focused, key, srcBox).view ?: focused.takeIf { focusDir(key) != 0 }

/** The key as a [View.FOCUS_LEFT] and friends direction, or 0 for a key that does not move focus. */
internal fun focusDir(key: Int) = when (key) {
    KeyEvent.KEYCODE_DPAD_LEFT -> View.FOCUS_LEFT
    KeyEvent.KEYCODE_DPAD_UP -> View.FOCUS_UP
    KeyEvent.KEYCODE_DPAD_RIGHT -> View.FOCUS_RIGHT
    KeyEvent.KEYCODE_DPAD_DOWN -> View.FOCUS_DOWN
    else -> 0
}

/** Whether [to] lies [key]'s way from [from], by [nextBox]'s rule. */
internal fun liesToward(key: Int, from: Box, to: Box): Boolean = focusDir(key).let { it != 0 && nextBox(listOf(to), from, it) != null }

/**
 * The key [v] moved focus to, or null to let Android handle it. The three components are stops in §4.5's flow, so
 * moving between them is their boxes' business; each row's own keys stay its own.
 */
internal fun MainActivity.homeNav(v: View, key: Int): View? {
    wide?.finish() // the boxes are read from the screen: not while Home still grows back from the wide settings
    parts?.takeIf { it.panel != null }?.let { own ->
        val goal = Goal(parts?.mover, own.stops(), v)
        return panelFlowOf(goal.stops, v, key, goal::src)
    }
    val cue = isl.cue
    val goal = Goal(parts?.mover, homeStops(homeTop.stop()), v)
    val stops = goal.stops
    val src = { goal.src().let { at -> if (key == KeyEvent.KEYCODE_DPAD_RIGHT && homeApps.endsGrid(v)) at?.toEndOf(stops[0].box()) else at } }
    val top = stops[2] // homeStops' order
    val cueStop = stops.firstOrNull { it.id == CUE_ID }
    val cards = stops[1].takeIf { homeCards.overlay && homeCards.rowShow() == "down" && homeCards.watchList.isNotEmpty() }
    val hidden = cards?.takeUnless { homeCards.rowOut }
    fun reveal(stop: Stop<View>, from: String?): View? {
        homeCards.revealedFrom = from
        homeCards.revealedFromCue = v === cue
        homeCards.rowOut = true
        homeCards.placeRow(animate = false)
        return stop.entry(from.orEmpty(), KeyEvent.KEYCODE_DPAD_DOWN) // a reveal only happens on Down
    }
    // Cue owns its keys until Down leaves its bottom control. Down goes to the box under the Cue (apps, cards, or a
    // revealed overlay), never back up to the bar; apps-first is only the fallback when no box lies below.
    if (v === cue) {
        fun out(k: Int) = when (val move = navFlowOf(stops.filter { it !== top && it !== cueStop }, null, k, src, hidden = hidden)) {
            is Nav.Focus -> move.view
            is Nav.Reveal -> reveal(move.stop, null)
            else -> null
        }
        // Without a top bar Cue is a stop of its own, so its edges leave by the box that lies that way, like any component.
        return isl.key(key, beyond = { k -> if (cueStop != null) out(k) else null }) {
            out(key) ?: homeApps.entry() ?: homeCards.first() ?: hidden?.let { reveal(it, null) }
        }
    }
    val owner = stops.firstOrNull { it.owns(v) }
    val revealed = cards?.takeIf { homeCards.rowOut }
    return when (val move = navFlowOf(stops, v, key, src, revealed, homeCards.revealedFrom, hidden)) {
        is Nav.Reveal -> reveal(move.stop, owner?.id)
        is Nav.Unreveal -> move.view ?: homeFallback(cue.takeIf { homeCards.revealedFromCue })
        else -> move.view
    }
}

/** Where Right leaves from on the last tile of a [grid], however short its row: the grid's end, so nothing above the grid is on its right. */
internal fun Box.toEndOf(grid: Box?) = if (grid == null) this else maxOf(right, grid.right).let { copy(left = it, right = it) }

/** This stop with its box fixed at [b], however far its view has moved since. */
internal fun <T> Stop<T>.at(b: Box?) = Stop(id, { b }, entry, owns, step, edge)

/**
 * [base]'s stops and [v]'s own box ([src]) as they are when every move of the theme is done, so a key pressed in the middle of
 * a slide picks the target the slide is going to. Nothing is read until the first box is asked for, then all together inside
 * [Mover.atEnd]: a key that rule 1 takes reads none. Only the boxes are read in there; the flow runs outside it, as it has side
 * effects (an entry can select a layer, take focus and start motion). A theme without parts has no such moves.
 */
private class Goal(private val mover: Mover?, private val base: List<Stop<View>>, private val v: View) {
    private var boxes: List<Box?>? = null
    private var at: Box? = null

    private fun read(): List<Box?> = boxes ?: run {
        fun go() {
            val all = base.map { it.box() }
            boxes = all
            at = sourceBox(v, all.getOrNull(base.indexOfFirst { it.owns(v) }))
        }
        if (mover != null) mover.atEnd(::go) else go()
        boxes!!
    }

    val stops = base.mapIndexed { i, s -> Stop(s.id, { read()[i] }, s.entry, s.owns, s.step, s.edge) }

    fun src(): Box? { read(); return at }
}

/**
 * The focused view's own box, clipped to its component's viewport: a tile in a scrolled row lies partly outside it.
 * But the glide can leave the focused tile entirely outside for a moment (SnapScrollView lets focus run a whole row
 * ahead), and an empty clip would leave the key to the component's own edge — Down would stay on the tile instead
 * of reaching the rows below. The viewport itself is then the best evidence of where focus is, so stand it in.
 */
private fun sourceBox(v: View, box: Box?): Box? {
    return viewBox(v)?.clipped(box) ?: box
}

/** The theme's own controls and lists that may take focus now: under an open panel, only those in it. */
private fun Parts.stops(): List<Stop<View>> = controls.filter(::takesFocus).map { controlStop(it) } +
    lists.filter { list -> list.first()?.let(::takesFocus) == true }.map { it.stop() }

/**
 * The stops in the order the flow reads them: apps, cards, the top bar, then the theme's own parts (none in the shipped
 * themes), then Cue when the layout has no top bar to reach it from (see [cueStop]).
 */
private fun MainActivity.homeStops(top: Stop<View>): List<Stop<View>> {
    val base = listOf(homeApps.stop(), homeCards.stop(), top)
    val all = parts?.let { base + it.stops() } ?: base
    return if (top.box() == null) all + cueStop(isl.cue) else all
}

/** Cue's stop id; the one only a layout without a top bar has. */
private const val CUE_ID = "cue"

/**
 * Cue as a stop, for a layout without a top bar: the bar's end icon is the only way in otherwise ([TopRow]'s cueBeside).
 * Focus enters on the pill while it is on screen; its own keys are handled by [homeNav]'s Cue branch, not here.
 */
private fun cueStop(v: View) = Stop<View>(
    id = CUE_ID,
    box = { viewBox(v) },
    entry = { _, _ -> v.takeIf { it.isFocusable && it.isShown } },
    owns = { it === v },
    step = { _, _ -> null },
    edge = { _, _ -> null },
)

/** A theme's own control: its box is the view's own, focus enters on it and stays on it at its edges. */
private fun controlStop(v: View) = Stop<View>(
    id = v.getTag(R.id.themePart) as? String ?: "control",
    box = { viewBox(v) },
    entry = { _, _ -> v.takeIf { it.isFocusable && it.isShown } },
    owns = { it === v },
    step = { _, _ -> null },
    edge = { _, key -> v.takeIf { focusDir(key) != 0 } },
)

/** [v]'s bounds in window coordinates; null when it cannot be seen or has no area (GONE, INVISIBLE, not shown, 0 px). */
internal fun viewBox(v: View?): Box? {
    if (v == null || !v.isShown || v.width == 0 || v.height == 0) return null
    val at = IntArray(2)
    v.getLocationInWindow(at)
    return Box(at[0], at[1], at[0] + v.width, at[1] + v.height)
}

/** How big [v] stands on the screen: its scale and that of everything it is in. */
internal fun shownScale(v: View): Float {
    var scale = 1f
    var at: View? = v
    while (at != null) { scale *= at.scaleX; at = at.parent as? View }
    return scale
}

/**
 * [v]'s box less its padding: what a component shows. A scroller's padding is focus-lift room that its negative margins
 * put outside the component (HomeBuilder's bleed), so its whole box would reach under the components beside it.
 */
internal fun contentBox(v: View?): Box? = viewBox(v)?.let { b ->
    Box(b.left + v!!.paddingLeft, b.top + v.paddingTop, b.right - v.paddingRight, b.bottom - v.paddingBottom)
        .takeIf { it.width > 0 && it.height > 0 }
}

/** Overlays (All apps, launcher settings) sit on top of the home rows; keep focus from slipping behind them. */
internal fun MainActivity.homeFocusable(on: Boolean) {
    findViewById<ViewGroup>(R.id.content).descendantFocusability =
        if (on) ViewGroup.FOCUS_AFTER_DESCENDANTS else ViewGroup.FOCUS_BLOCK_DESCENDANTS
}

internal fun MainActivity.cardKey(p: Prog) = "card|${p.title}|${p.pkg}|${p.intent}"

internal fun MainActivity.focusKey(v: View?): String? =
    (v?.getTag(R.id.watchRow) as? Prog)?.let { cardKey(it) } ?: v?.tag as? String ?: v?.getTag(R.id.themePart) as? String

/** The tile or card that [key] names, with the cards built up to it; null when it left the rows (uninstalled, hidden, off the list). */
internal fun MainActivity.homeViewFor(key: String): View? {
    return homeApps.viewFor(key) ?: homeCards.viewFor(key) ?: parts?.let { partView(it, key) }
}

/**
 * Where a restore lands: [preferred] when it can take focus, else the first usable view of the apps row, the cards row, the top bar,
 * then the theme's own parts (its first control, else its first list item). Under an open panel it stays in the panel.
 */
internal fun MainActivity.homeFallback(preferred: View?): View? {
    fun usable(v: View?) = v?.takeIf { it.isAttachedToWindow && it.isShown && it.isFocusable && parts?.takesFocus(it) != false }
    usable(preferred)?.let { return it }
    parts?.takeIf { it.panel != null }?.let { return it.panelEntry() }
    return usable(homeApps.first()) ?: usable(homeCards.first()) ?: usable(homeTop.first())
        ?: parts?.let { own -> own.controls.firstNotNullOfOrNull { usable(it) } ?: own.lists.firstNotNullOfOrNull { usable(it.first()) } }
}

/** The control, or the list item ("<list key>|<item key>"), that [key] names in [own]; null when it is gone. */
internal fun partView(own: Parts, key: String): View? =
    if ('|' !in key) own.controls.firstOrNull { it.getTag(R.id.themePart) == key }
    else own.lists.firstOrNull { it.key == listKeyOf(key) }?.viewFor(itemKeyOf(key))
