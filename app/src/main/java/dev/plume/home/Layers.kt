package dev.plume.home

import android.graphics.Rect
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.widget.FrameLayout
import dev.plume.MainActivity
import dev.plume.theme.Change
import dev.plume.theme.Layer
import dev.plume.theme.Layers
import dev.plume.theme.Motion
import dev.plume.ui.dp
import kotlin.math.abs

/** The steps from the selected item to item [i], ahead first; with [loop] also the other way round. */
private fun layerSpots(i: Int, selected: Int, count: Int, loop: Boolean): List<Int> =
    if (loop) Math.floorMod(i - selected, count).let { listOf(it, it - count) } else listOf(i - selected)

/** Whether an item only passes through [place]. The selected one always shows. */
private fun Map<Int, Layer>.passing(place: Int) = place != 0 && this[place]?.look?.visible == false

/**
 * The place item [i] of [count] rests at; null when the table has none for it. In a loop an item can stand on either side:
 * ahead of the selected one first, and at a place it only passes through last.
 */
internal fun layerPlace(i: Int, selected: Int, count: Int, layers: Layers): Int? {
    val spots = layerSpots(i, selected, count, layers.loop).filter { it == 0 || it in layers.places }
    return spots.firstOrNull { !layers.places.passing(it) } ?: spots.firstOrNull()
}

/** How many steps the selection goes from [from] to [to]. Round a loop: the way [dir] says, without a key (0) the shorter one. */
internal fun layerStep(from: Int, to: Int, count: Int, loop: Boolean, dir: Int): Int {
    if (!loop) return to - from
    val ahead = Math.floorMod(to - from, count)
    return if (dir < 0 || dir == 0 && ahead > count - ahead) ahead - count else ahead
}

/** What an item does on a step: it leaves by place [out], then stands at [from] at once, then goes [to] its place. Null: not that part. */
internal data class Turn(val out: Int? = null, val from: Int? = null, val to: Int? = null)

/**
 * Whether nothing of [v] is in the window, nor of the [shadow] round it. Boxes do not clip, so a child can stand far outside
 * its box: each counts, unless the corners of the box cut it.
 */
internal fun outOfSight(v: View, shadow: Int, room: Rect = Rect()): Boolean {
    if (!v.isAttachedToWindow) return false
    if (v.visibility != View.VISIBLE) return true
    room.set(-shadow, -shadow, v.width + shadow, v.height + shadow)
    if (v.parent.getChildVisibleRect(v, room, null)) return false
    return v !is ViewGroup || v.clipToOutline || (0 until v.childCount).all { outOfSight(v.getChildAt(it), shadow, room) }
}

/**
 * The turn of an item that rested at [was] and rests at [now] (null: not shown) after the selection went [step] on, in a table
 * from [first] to [last]. [out]: the place it is still on its way out by, so it can still be seen and must not jump. An item that
 * changes sides leaves by the place at the edge and stands at its new one once it is out of sight. The selected item does not
 * wait for that: it comes back from where it is.
 */
internal fun layerTurn(was: Int?, out: Int?, now: Int?, step: Int, first: Int, last: Int): Turn {
    val leave = was?.let { (it - step).coerceIn(first, last) }
    val enter = now?.let { (it + step).coerceIn(first, last) }
    return when {
        out != null && now == null -> Turn(out = out)
        out != null -> if (enter == out || now == 0) Turn(to = now) else Turn(out, enter, now) // it turns back, or goes on out
        now == null -> Turn(out = leave)
        was != null && now == was - step -> Turn(to = now)
        was == null || now == 0 -> Turn(from = enter, to = now)
        else -> Turn(if (step > 0) first else last, enter, now) // the edge: the place next to it can be in sight
    }
}

/** The order to draw items in that stand at [places], as their indexes: the highest last. */
internal fun layerOrder(places: List<Int?>, table: Map<Int, Layer>): IntArray =
    places.indices.sortedWith(compareBy({ places[it]?.let { p -> table[p]?.z ?: -abs(p) } ?: Int.MIN_VALUE }, { places[it] })).toIntArray()

/** The next of [count] items from [at], [d] ways on, that is [shown]; -1 when there is none, or none before the end without [loop]. */
internal fun nextItem(at: Int, d: Int, count: Int, loop: Boolean, shown: (Int) -> Boolean): Int {
    if (at !in 0 until count || d == 0) return -1
    var i = at
    repeat(count - 1) {
        i += d
        if (loop) i = Math.floorMod(i, count) else if (i !in 0 until count) return -1
        if (shown(i)) return i
    }
    return -1
}

/**
 * Items one over the other, each where [layers] says for its steps from the selected one (`items: "layers"`). Each item stands in
 * a box of its own that is moved, so the item's own focus lift goes on inside it. [build] makes item i; only those near the
 * selected one exist, and those that cannot be seen hold no picture.
 */
internal class LayerBox(private val a: MainActivity, private val parts: Parts, private val layers: Layers, private val build: (Int) -> View) : FrameLayout(a) {
    private class Slot(val box: FrameLayout) {
        var root: View? = null
        var rest: Int? = null // the place it rests at once everything stands
        var at: Int? = null // the place it is at or moves to now
        var out: Int? = null // the place it leaves by, on its way
        var from: Int? = null // where it stands after that
        var pictures = true
    }

    private val room = Rect()
    private var slots = emptyList<Slot>()
    private var order = IntArray(0)
    private val rule = layers.motion ?: Motion()
    private val first = minOf(0, layers.places.keys.minOrNull() ?: 0)
    private val last = maxOf(0, layers.places.keys.maxOrNull() ?: 0)
    private val mirror = if (a.resources.configuration.layoutDirection == LAYOUT_DIRECTION_RTL) -1 else 1

    val count: Int get() = slots.size
    var selected = 0
        private set

    init {
        clipChildren = false
        clipToPadding = false
        isChildrenDrawingOrderEnabled = true
        setOnHierarchyChangeListener(object : OnHierarchyChangeListener {
            override fun onChildViewAdded(parent: View, child: View) = Unit
            override fun onChildViewRemoved(parent: View, child: View) {
                parts.mover.drop(child)
                (child as ViewGroup).getChildAt(0)?.let(parts::release)
            }
        })
    }

    // A scroller lets its content be as wide as it likes; the layers stand in what is seen.
    override fun onMeasure(widthSpec: Int, heightSpec: Int) {
        val w = MeasureSpec.getSize(widthSpec)
        val free = MeasureSpec.getMode(widthSpec) == MeasureSpec.UNSPECIFIED && w > 0
        super.onMeasure(if (free) MeasureSpec.makeMeasureSpec(w, MeasureSpec.EXACTLY) else widthSpec, heightSpec)
    }

    override fun getChildDrawingOrder(count: Int, position: Int) = if (order.size == count) order[position] else position

    /** [count] new items with [at] selected, at their places at once. Focus that was inside goes to the selected one. */
    fun reset(count: Int, at: Int) {
        val old = childCount
        val focus = hasFocus()
        selected = at
        slots = List(count) { Slot(box().apply { visibility = INVISIBLE }) }
        for (s in slots) addView(s.box, LayoutParams(0, 0))
        for (k in slots.indices) {
            val s = slots[k]
            s.rest = layerPlace(k, at, count, layers)
            tidy(k)
            s.rest?.let { go(k, it, null) } ?: hide(k)
        }
        // Before the old ones go, or Android would put focus on the first view of Home in between.
        if (focus) root(at)?.requestFocus()
        removeViews(0, old)
        reorder()
    }

    /** Selects item [i], from where everything is now; focus that is inside goes with it. [dir]: the way of the key, 0 without one. */
    fun select(i: Int, dir: Int = 0) {
        if (i == selected || i !in slots.indices) return
        val step = layerStep(selected, i, slots.size, layers.loop, dir)
        selected = i
        // The new one first, and focus with it: hiding the one that has focus would send it out of here.
        turn(i, step)
        if (hasFocus()) root(i)?.requestFocus()
        for (k in slots.indices) if (k != i) turn(k, step)
        reorder()
        if (a.look.glass.active != null) a.glass.kick(rule.delay + 100 + (rule.spring?.let { (6000 / it).toLong() } ?: rule.duration?.toLong() ?: a.look.focus.duration))
    }

    /** Item [i], built when it was not; null when there is no such item. */
    fun root(i: Int): View? {
        val s = slots.getOrNull(i) ?: return null
        s.root?.let { return it }
        val root = build(i)
        s.root = root
        place(s.box, root)
        tidy(i)
        return root
    }

    fun built(): List<View> = slots.mapNotNull { it.root }

    /** One more box with [root] in it that keeps the size of an item while there are none. */
    fun standIn(root: View): View = box().also { place(it, root) }

    private fun box() = FrameLayout(a).apply {
        clipChildren = false
        clipToPadding = false
    }

    /** The size, margins and gravity of the item's node become its box's. */
    private fun place(box: FrameLayout, root: View) {
        val lp = root.layoutParams as android.widget.LinearLayout.LayoutParams
        box.layoutParams = LayoutParams(lp as MarginLayoutParams).apply {
            val g = maxOf(lp.gravity, 0)
            gravity = if (g and Gravity.RELATIVE_HORIZONTAL_GRAVITY_MASK == 0) g or Gravity.START else g
        }
        box.addView(root, MATCH_PARENT, MATCH_PARENT)
    }

    private fun turn(k: Int, step: Int) {
        val s = slots[k]
        val t = layerTurn(s.rest, s.out, layerPlace(k, selected, slots.size, layers), step, first, last)
        s.rest = t.to
        s.from = t.from
        tidy(k)
        if (t.out != null) {
            if (t.out == s.out) return // still on its way
            s.out = t.out
            go(k, t.out, rule, until = { s.root?.let { outOfSight(it, a.dp(24), room) } == true }, end = {
                if (slots.getOrNull(k) !== s) return@go // built again meanwhile
                s.out = null
                arrive(k)
                reorder()
            })
        } else {
            s.out = null
            arrive(k)
        }
    }

    /** From where it stands, or from its new side, to its place. */
    private fun arrive(k: Int) {
        val to = slots[k].rest ?: return hide(k)
        slots[k].from?.let { go(k, it, null) }
        go(k, to, rule)
    }

    private fun go(k: Int, place: Int, rule: Motion?, end: (() -> Unit)? = null, until: (() -> Boolean)? = null) {
        val s = slots[k]
        val passing = layers.places.passing(place)
        val unseen = s.box.visibility != VISIBLE && passing // nothing to see on the way: no motion
        if (!passing) s.box.visibility = VISIBLE
        s.at = place
        val by = if (unseen) null else rule
        s.root?.let { parts.itemPlace(it, place, animate = by != null) }
        val look = layers.places[place]?.look ?: Change()
        parts.mover.move(s.box, Place(look.alpha ?: 1f, look.scale ?: 1f, a.dp(look.x ?: 0) * mirror.toFloat(), a.dp(look.y ?: 0).toFloat(), clip = look.clip), by,
            end ?: if (passing && by != null) ({ s.box.visibility = INVISIBLE }) else null, until)
    }

    private fun hide(k: Int) {
        slots[k].box.visibility = INVISIBLE
        slots[k].at = null
        tidy(k)
    }

    /** Items as far as one step past the table are ready with their pictures; the others give theirs up once they are gone. */
    private fun tidy(k: Int) {
        val s = slots[k]
        val near = layerSpots(k, selected, slots.size, layers.loop).any { it in first - 1..last + 1 }
        if (near && s.root == null) root(k)
        val root = s.root ?: return
        val on = near || s.at != null
        if (on == s.pictures) return
        s.pictures = on
        parts.showPictures(root, on)
    }

    private fun reorder() {
        order = layerOrder(slots.map { it.at }, layers.places)
        invalidate()
    }
}
