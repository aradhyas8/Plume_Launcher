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
import dev.plume.theme.Layers
import dev.plume.theme.Node
import dev.plume.theme.Size
import dev.plume.theme.SizeMode
import dev.plume.theme.Source
import dev.plume.ui.SnapScrollView
import dev.plume.ui.dp
import kotlin.math.abs

/** At most this many items exist as Views; a source with more shows the first of them. */
internal const val MAX_LIST_ITEMS = 12

/**
 * The shows a list holds when they are more than it can: [MAX_LIST_ITEMS] of [count] round the selected one, [at]. [now], those it
 * holds, stay while the selected one still has a neighbour on each side in it, so a step seldom builds the items again.
 */
internal fun showWindow(at: Int, count: Int, now: IntRange): IntRange {
    val size = listItemCount(count)
    val fits = now.count() == size && now.last < count && at in now && (at > now.first || at == 0) && (at < now.last || at == count - 1)
    if (fits) return now
    val from = (at - size / 2).coerceIn(0, count - size)
    return from until from + size
}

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
    /** [stamp]: another one is another look, so the items are built again; [make] runs only then. */
    private class Entry(val key: String, val stamp: String, make: () -> ItemValues, val run: (View) -> Unit = {}) {
        val values by lazy(LazyThreadSafetyMode.NONE, make)
    }

    private val item = node.item!!
    private val items = node.items ?: Items.ROW
    private val columns = node.columns ?: 1
    private val source = node.part?.source
    /** The shows of the cards, or their lists: it follows them. Shows take no focus either. */
    val ofCards = source == Source.SHOWS || source == Source.LISTS
    private val group = (source ?: Source.CONTROLS).storedName
    private var entries = emptyList<Entry>()
    private var window = IntRange.EMPTY
    private val layers = if (items == Items.LAYERS) LayerBox(a, parts, node.layers ?: Layers(emptyMap())) { build(entries[it]) } else null
    private val host: ViewGroup = layers ?: when (items) {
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

    /** The scroller, in a wrapper that takes the bleed back off its size. Layers need none. */
    val view: View = FrameLayout(a).apply {
        clipChildren = false
        clipToPadding = false
        if (layers != null) return@apply addView(layers, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        // Room for the focus lift, as HomeBuilder's scrollers have it: across the scroll all of it, along it no more than
        // the gap holds, or scrolled items would show over what lies beside the list. Negative margins give the room back.
        val gap = node.gap ?: 0
        val along = a.dp(minOf(if (items == Items.ROW) BLEED_SIDE else BLEED_TOP, gap))
        val across = a.dp(if (items == Items.ROW) BLEED_TOP else BLEED_SIDE)
        val scroller: ViewGroup = if (items == Items.ROW) SnapScrollView(a, null).apply {
            isHorizontalScrollBarEnabled = false
            setPadding(along, across, along, across)
            tiles = host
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

    /** How many items there are. In layers all count, also one the theme hides: only those near the selected one are built. */
    val count: Int get() = layers?.count ?: visibleChildren().size

    /** How many items can be reached now: hidden and leaving items do not count. */
    val reachable: Int get() {
        val box = layers
        return if (box == null) visibleChildren().count { !parts.leaving(it) }
            else box.count - box.built().count { it.visibility != View.VISIBLE || parts.leaving(it) }
    }

    /** The place of the item focus entered last, counted from 1; null before the first focus. */
    val selected: Int? get() = selectedKey?.let(::placeOf)

    /** The place of the item with [itemKey] among those shown, from 1; null when it is hidden or gone. */
    fun placeOf(itemKey: String): Int? = (if (layers != null) placeIn(itemKey) else visibleChildren().indexOfFirst { keyOf(it) == itemKey }).takeIf { it >= 0 }?.plus(1)

    private fun entries(): List<Entry> = when (source) {
        Source.SHOWS -> a.homeCards.run {
            window = showWindow(selected, watchList.size, window)
            val colour = cwColour()
            watchList.slice(window).map { Entry(a.cardKey(it), "${it.title}/${it.sub}/${it.progress}/${it.picture}/$colour", { values(it) }) }
        }
        Source.LISTS -> a.homeCards.run {
            cardSources.map { list ->
                Entry(list.key, "${list.title}/${cwColour()}", {
                    val pkg = list.key.substringBefore('/')
                    ItemValues(list.key, list.title, sourceMark(pkg) ?: Mark(a.getDrawable(R.drawable.ic_history)!!, mono = true),
                        own = { a.ownIcon(pkg) })
                }) { pickSource(list.key) }
            }
        }
        Source.INPUTS -> a.sources.sortedBy { it.label.lowercase() }.map { src ->
            Entry(src.pkg, src.label, { ItemValues(src.pkg, src.label, a.appMark(src)) }) { a.launch(src) }
        }
        else -> (node.part?.controls ?: emptyList<Act>()).filter { a.actionUsable(it) }.map { act ->
            Entry(act.storedName, a.actionName(act), { ItemValues(act.storedName, a.actionName(act), Mark(a.getDrawable(a.actionIcon(act))!!, mono = true)) }) {
                a.runAction(Action(act), it)
            }
        }
    }.take(MAX_LIST_ITEMS)

    private fun keyOf(v: View) = (v.getTag(R.id.themePart) as? String)?.let(::itemKeyOf)

    /** Every item that is built, those a theme hides too. */
    private fun roots(): List<View> = layers?.built() ?: (0 until host.childCount).map(host::getChildAt)

    private fun visibleChildren(): List<View> = roots().filter { it.visibility == View.VISIBLE }

    /** Of the cards: the key of the show they are on, or of the list on show. */
    private fun cardsKey(): String? = a.homeCards.run { if (source == Source.SHOWS) show?.let { a.cardKey(it) } else cardCurrent?.key }

    private fun placeIn(itemKey: String?) = entries.indexOfFirst { it.key == itemKey }

    /** Builds the items again when the source changed; keeps focus and the selected item. */
    fun render() {
        val next = entries()
        val names = next.map { it.key to it.stamp }
        if (names == shown) return follow()
        shown = names
        val focus = roots().firstOrNull { it.isFocused }
        val focusKey = focus?.let(::keyOf)
        val at = placeIn(focusKey)
        val box = focus?.let { viewBox(it) }
        entries = next
        if (layers != null) {
            val to = placeIn(focusKey ?: selectedKey).takeIf { it >= 0 } ?: placeIn(cardsKey().takeIf { ofCards }).takeIf { it >= 0 } ?: at.coerceIn(0, maxOf(0, next.size - 1))
            layers.reset(next.size, to)
        } else {
            for (i in 0 until host.childCount) parts.release(host.getChildAt(i))
            host.removeAllViews()
            val gap = a.dp(node.gap ?: 0)
            next.forEachIndexed { i, entry -> host.addView(build(entry), params(i, gap)) }
        }
        if (placeIn(selectedKey) < 0) selectedKey = null
        follow()
        if (focus != null && host.focusedChild == null) {
            val fallback = visibleChildren().minByOrNull { abs(placeIn(keyOf(it)) - at) }
            (focusKey?.let(::viewFor) ?: fallback ?: near(box) ?: a.homeFallback(null))?.requestFocus()
        }
        parts.changed(group)
    }

    private fun build(entry: Entry): View {
        val values = entry.values
        if (source == Source.SHOWS) return parts.item(item, values).apply {
            setTag(R.id.themePart, itemTag(key, values.key))
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS // the cards say it
            if (values.key == selectedKey) parts.itemFocus(this, false, true)
        }
        val top = if (items == Items.ROW || items == Items.LAYERS) BLEED_TOP else minOf(BLEED_TOP, node.gap ?: 0) // the room the item's rise has
        lateinit var v: View
        v = a.itemView(parts, item, values, top, { values.key == selectedKey }) { entry.run(v) }
        v.setTag(R.id.themePart, itemTag(key, values.key))
        val own = v.onFocusChangeListener
        v.setOnFocusChangeListener { view, focused ->
            own.onFocusChange(view, focused)
            if (!a.showsFocus(view)) return@setOnFocusChangeListener
            layers?.select(placeIn(values.key))
            if (!ofCards) select(values.key) // else it is the list on show
            else if (a.homeCards.ownLists) entry.run(view)
        }
        if (values.key == selectedKey) parts.itemFocus(v, v.isFocused, true)
        return v
    }

    /** What the cards are on is the selected item. */
    private fun follow() {
        if (!ofCards) return
        val now = cardsKey()
        if (now == selectedKey) return
        now?.let(::select)
        // Not while the user is on the lists: there the layers are where focus is.
        if (layers != null && !layers.hasFocus()) layers.select(placeIn(now))
        // Without focus nothing else scrolls the shows.
        else if (source == Source.SHOWS) now?.let(::viewFor)?.let { v -> v.post { v.requestRectangleOnScreen(Rect(0, 0, v.width, v.height)) } }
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
        for (v in roots()) when (keyOf(v)) {
            before -> parts.itemFocus(v, a.showsFocus(v), false)
            itemKey -> parts.itemFocus(v, a.showsFocus(v), true)
        }
        parts.changed(group)
    }

    /** The item, ready to take focus: in layers only the selected one does. */
    fun viewFor(itemKey: String): View? =
        if (layers != null) placeIn(itemKey).takeIf { layers.root(it)?.visibility == View.VISIBLE }?.let { layers.select(it); layers.root(it) }
        else visibleChildren().firstOrNull { keyOf(it) == itemKey }

    fun first(): View? = if (layers != null) entry() else visibleChildren().firstOrNull()

    /** The item focus enters the list on: the last one it was on, else the first. */
    private fun entry(): View? =
        if (layers != null) layers.root(layers.selected)?.takeIf { it.visibility == View.VISIBLE } ?: visibleChildren().firstOrNull()?.let { viewFor(keyOf(it)!!) }
        else selectedKey?.let { viewFor(it) } ?: first()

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

    private fun layerStep(k: Int): View? {
        val dir = if (k in forward) 1 else if (k in back) -1 else 0
        val to = nextItem(layers!!.selected, dir, layers.count, node.layers?.loop == true) { layers.root(it)?.visibility == View.VISIBLE }
        if (to >= 0) layers.select(to, dir)
        return layers.root(to)
    }

    /** One navigation stop like the apps row's: its items step by [appStep], and focus stays on its first and last item. */
    fun stop() = Stop<View>(
        id = key,
        box = { viewBox(view)?.takeIf { source != Source.SHOWS && count > 0 } },
        entry = { _, _ -> entry() },
        owns = { v -> if (layers != null) v.parent?.parent === host else v.parent === host },
        step = { v, k ->
            if (layers != null) return@Stop layerStep(k)
            // The lists of cards stand in for the cards title: Down returns to the cards, as it does from the title.
            if (source == Source.LISTS && k == KeyEvent.KEYCODE_DPAD_DOWN && (items == Items.ROW || items == Items.LAYERS) &&
                a.homeCards.canCycle() && a.homeCards.ownLists && parts.onHome(view) && reachable == a.homeCards.cardSources.size
            ) return@Stop a.homeCards.first()
            val kids = visibleChildren()
            val at = appStep(kids.indexOf(v), k, kids.size, items, columns)
            if (at >= 0) kids[at] else null // past its end: what lies that way, else [edge]
        },
        edge = { v, k -> if (k in back || k in forward) v else null },
    )
}
