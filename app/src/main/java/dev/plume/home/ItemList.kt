package dev.plume.home

import android.graphics.Rect
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.FrameLayout
import android.widget.GridLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import dev.plume.MainActivity
import dev.plume.R
import dev.plume.theme.Act
import dev.plume.theme.Action
import dev.plume.theme.Items
import dev.plume.theme.Node
import dev.plume.theme.Size
import dev.plume.theme.SizeMode
import dev.plume.theme.Source
import dev.plume.ui.SnapScrollView
import dev.plume.ui.dp
import kotlin.math.abs

/** At most this many items exist as Views; a source with more shows the first of them. */
internal const val MAX_LIST_ITEMS = 12

/** Whether the item's own look changes with focus: then Plume adds no lift of its own, or the two would stack. */
internal fun Node.testsFocus(): Boolean = part?.whens?.any { "focused" in it.tests } == true || children.any { it.testsFocus() }

/** Whether the item draws its own name, so Plume's name under a tile would say it twice. */
internal fun Node.showsName(): Boolean {
    val texts = part?.let { p -> listOfNotNull(p.base.text) + p.whens.mapNotNull { it.set.text } }.orEmpty()
    return texts.any { "item.name" in it.live } || children.any { it.showsName() }
}

/**
 * One item of a theme: the author's tree from [parts], with Plume's focus, hold and click on its root. It lifts as a tile
 * does, unless the item tests `focused` itself. [top]: the room above it in dp, for its rise. [selected]: whether this item is the one its list enters on.
 */
internal fun MainActivity.itemView(parts: Parts, node: Node, values: ItemValues, top: Int, selected: (View) -> Boolean, onClick: () -> Unit): View {
    val root = parts.item(node, values)
    val lifts = !node.testsFocus()
    style(root, dp(look.shape.tileRadius), card = false, lift = if (lifts) look.focus.lift else 1f, rise = lifts, top = top, sheen = false, shadow = false, own = true) { focused ->
        parts.itemFocus(root, focused, focused || selected(root))
    }
    root.clipToOutline = false // the item draws its own corners; Plume's would cut its shadow and lift
    (root as? ViewGroup)?.descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
    root.contentDescription = root.contentDescription?.takeIf { it.isNotBlank() } ?: values.name
    root.setOnClickListener { onClick() }
    return root
}

/** A `list` node: the scroller and its items. Item root tag R.id.themePart holds "<list key>|<item key>". */
internal class ItemList(val a: MainActivity, val parts: Parts, val node: Node, val key: String) {
    private class Entry(val values: ItemValues, val run: (View) -> Unit)

    private val item = node.item!!
    private val items = node.items ?: Items.ROW
    private val columns = node.columns ?: 1
    private val source = node.part?.source
    private val group = if (source == Source.INPUTS) "inputs" else "controls"
    private val host: ViewGroup = when (items) {
        Items.GRID -> GridLayout(a).apply { columnCount = columns }
        else -> LinearLayout(a).apply { orientation = if (items == Items.ROW) LinearLayout.HORIZONTAL else LinearLayout.VERTICAL }
    }.apply {
        clipChildren = false
        clipToPadding = false
    }
    /** The items share the width of the list, instead of each being as wide as its own content. */
    private val fills = items != Items.ROW && item.width.mode == SizeMode.FILL && (node.width != Size.WRAP || node.weight != null)
    private var shown: List<Pair<String, String>>? = null // what the items were built from: key and name
    private var selectedKey: String? = null // the item focus entered last: where it comes back to

    /** The scroller, in a wrapper that takes the bleed back off its size. */
    val view: View = FrameLayout(a).apply {
        clipChildren = false
        clipToPadding = false
        // Room for the focus lift, as HomeBuilder's scrollers have it: across the scroll all of it, along it no more than
        // the gap holds, or scrolled items would show over what lies beside the list. Negative margins give the room back.
        val gap = node.gap ?: 0
        val along = a.dp(minOf(if (items == Items.ROW) BLEED_SIDE else BLEED_TOP, gap))
        val across = a.dp(if (items == Items.ROW) BLEED_TOP else BLEED_SIDE)
        val scroller: ViewGroup = if (items == Items.ROW) SnapScrollView(a, null).apply {
            isHorizontalScrollBarEnabled = false
            setPadding(along, across, along, across)
        } else object : ScrollView(a) {
            // Focus scrolls the item into the padded area, as the apps column does, so its lift never meets the clip edge.
            override fun computeScrollDeltaToGetChildRectOnScreen(rect: Rect) =
                SnapScrollView.snapDelta(rect.top, rect.bottom, scrollY, paddingTop, height - paddingTop - paddingBottom)
        }.apply {
            isVerticalScrollBarEnabled = false
            clipToOutline = true
            outlineProvider = ViewOutlineProvider.BOUNDS
            setPadding(across, along, across, along)
        }
        scroller.clipToPadding = false
        scroller.clipChildren = false
        val w = if (fills) MATCH_PARENT else WRAP_CONTENT
        scroller.addView(host, FrameLayout.LayoutParams(w, WRAP_CONTENT))
        val x = if (items == Items.ROW) along else across
        val y = if (items == Items.ROW) across else along
        addView(scroller, FrameLayout.LayoutParams(w, WRAP_CONTENT).apply {
            setMargins(-x, -y, -x, -y)
        })
    }

    /** How many items there are. */
    val count: Int get() = visibleChildren().size

    /** The place of the item focus entered last, counted from 1; null before the first focus. */
    val selected: Int? get() = selectedKey?.let(::placeOf)

    /** The place of the item with [itemKey] among those shown, from 1; null when it is hidden or gone. */
    fun placeOf(itemKey: String): Int? = visibleChildren().indexOfFirst { keyOf(it) == itemKey }.takeIf { it >= 0 }?.plus(1)

    private fun entries(): List<Entry> = when (source) {
        Source.INPUTS -> a.sources.sortedBy { it.label.lowercase() }.map { src ->
            Entry(ItemValues(src.pkg, src.label, a.appMark(src))) { a.launch(src) }
        }
        else -> (node.part?.controls ?: emptyList<Act>()).filter { a.actionUsable(it) }.map { act ->
            Entry(ItemValues(act.storedName, a.actionName(act), Mark(a.getDrawable(a.actionIcon(act))!!, mono = true))) { a.runAction(Action(act), it) }
        }
    }.take(MAX_LIST_ITEMS)

    private fun keyOf(v: View) = (v.getTag(R.id.themePart) as? String)?.substringAfter('|')

    private fun visibleChildren(): List<View> = host.shownChildren()

    /** Builds the items again when the source changed; keeps focus and the selected item. */
    fun render() {
        val next = entries()
        val names = next.map { it.values.key to it.values.name }
        if (names == shown) return
        shown = names
        val focus = host.focusedChild
        val focusKey = focus?.let(::keyOf)
        val at = focus?.let { host.indexOfChild(it) } ?: -1
        val box = focus?.let { viewBox(it) }
        for (i in 0 until host.childCount) parts.release(host.getChildAt(i))
        host.removeAllViews()
        val gap = a.dp(node.gap ?: 0)
        val top = if (items == Items.ROW) BLEED_TOP else minOf(BLEED_TOP, node.gap ?: 0) // the room the item's rise has
        next.forEachIndexed { i, entry ->
            val values = entry.values
            val v = a.itemView(parts, item, values, top, { values.key == selectedKey }) { entry.run(host.getChildAt(i)) }
            v.setTag(R.id.themePart, "$key|${values.key}")
            val own = v.onFocusChangeListener
            v.setOnFocusChangeListener { view, focused ->
                own.onFocusChange(view, focused)
                if (a.showsFocus(view)) select(values.key)
            }
            host.addView(v, params(i, gap))
            if (values.key == selectedKey) parts.itemFocus(v, v.isFocused, true)
        }
        if (selectedKey !in next.map { it.values.key }) selectedKey = null
        if (focus != null) {
            val fallback = visibleChildren().minByOrNull { abs(host.indexOfChild(it) - at) }
            (focusKey?.let(::viewFor) ?: fallback ?: near(box) ?: a.homeFallback(null))?.requestFocus()
        }
        parts.changed(group)
    }

    /** The shown control nearest to [box], for focus when the list has no items left. */
    private fun near(box: Box?): View? = box?.let { b ->
        parts.controls.mapNotNull { c -> viewBox(c)?.let { c to it } }
            .minByOrNull { (_, c) -> abs(c.left + c.right - b.left - b.right) + abs(c.top + c.bottom - b.top - b.bottom) }?.first
    }

    private fun size(s: Size, along: Boolean) = when {
        s.dp != null -> a.dp(s.dp)
        s.mode == SizeMode.FILL && !along && items == Items.COLUMN -> MATCH_PARENT
        else -> WRAP_CONTENT
    }

    private fun params(i: Int, gap: Int): ViewGroup.LayoutParams {
        val w = size(item.width, items == Items.ROW)
        val h = size(item.height, items != Items.ROW)
        if (items == Items.GRID) return GridLayout.LayoutParams(
            GridLayout.spec(i / columns), if (fills) GridLayout.spec(i % columns, 1f) else GridLayout.spec(i % columns)
        ).apply {
            width = if (fills) 0 else w // a weight shares what is over: from 0, equal widths
            height = h
            if (i % columns != 0) marginStart = gap
            if (i >= columns) topMargin = gap
        }
        return LinearLayout.LayoutParams(w, h).apply {
            if (i > 0) if (items == Items.ROW) marginStart = gap else topMargin = gap
        }
    }

    /** The item focus entered becomes the selected one; the one before it stops looking selected. */
    private fun select(itemKey: String) {
        if (selectedKey == itemKey) return
        val before = selectedKey
        selectedKey = itemKey
        // Also when it is hidden: a rule on `selected` may have hidden it, and it shows again now.
        (0 until host.childCount).map(host::getChildAt).firstOrNull { keyOf(it) == before }?.let { parts.itemFocus(it, false, false) }
        parts.changed(group)
    }

    fun viewFor(itemKey: String): View? = visibleChildren().firstOrNull { keyOf(it) == itemKey }

    fun first(): View? = visibleChildren().firstOrNull()

    /** The item focus enters the list on: the last one it was on, else the first. */
    private fun entry(): View? = selectedKey?.let { viewFor(it) } ?: first()

    private val forward = when (items) {
        Items.ROW, Items.LAYERS -> setOf(KeyEvent.KEYCODE_DPAD_RIGHT)
        Items.COLUMN -> setOf(KeyEvent.KEYCODE_DPAD_DOWN)
        Items.GRID -> setOf(KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_DPAD_DOWN)
    }
    private val back = when (items) {
        Items.ROW, Items.LAYERS -> setOf(KeyEvent.KEYCODE_DPAD_LEFT)
        Items.COLUMN -> setOf(KeyEvent.KEYCODE_DPAD_UP)
        Items.GRID -> setOf(KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_UP)
    }

    /** One navigation stop like the apps row's: its items step by [appStep], and focus stays on its first and last item. */
    fun stop() = Stop<View>(
        id = key,
        box = { viewBox(view)?.takeIf { count > 0 } },
        entry = { _, _ -> entry() },
        owns = { v -> v.parent === host },
        step = { v, k ->
            val kids = visibleChildren()
            val at = appStep(kids.indexOf(v), k, kids.size, items, columns)
            if (at >= 0) kids[at] else null // past its end: what lies that way, else [edge]
        },
        edge = { v, k -> if (k in back || k in forward) v else null },
    )
}
