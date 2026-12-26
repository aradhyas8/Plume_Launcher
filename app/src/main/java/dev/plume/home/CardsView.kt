package dev.plume.home

import android.view.View
import android.view.ViewGroup
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.FrameLayout
import android.widget.LinearLayout
import dev.plume.MainActivity
import dev.plume.MainActivity.Companion.CARDS_AHEAD
import dev.plume.R
import dev.plume.theme.Items
import dev.plume.theme.Layers
import dev.plume.theme.Node
import dev.plume.theme.NodeType
import dev.plume.theme.Size
import dev.plume.ui.SnapScrollView
import dev.plume.ui.dp
import kotlin.math.max

/**
 * A look of the Continue watching row other than its plain cards: [Carousel], or the theme's own ([ThemeCards]). [WatchRow] keeps
 * the shows, the selection and what a card does; a view builds the cards, places them, and says which view of a card takes focus.
 */
internal interface CardsView {
    /** Marks under the cards that show and slide with them. */
    val dots: Carousel.Dots? get() = null

    /** The row's box has another size. */
    fun fit()

    /** The view of card [i] that takes focus, made ready for it; [dir]: the way of the key that goes there, 0 without one. */
    fun at(i: Int, dir: Int = 0): View?

    /** Card [i] is the selected one. */
    fun select(i: Int, dir: Int = 0)

    /** The card for [p], a child of the row's host. */
    fun card(p: Prog, index: Int): View

    /** Fills in what [WatchRow.bindCard] does not know of. */
    fun bind(card: ViewGroup, p: Prog) {}

    /** The row built its cards again from a new list. */
    fun reset() {}

    /** A new list: true when the view put its own cards in place, focus too; false when the row does that. */
    fun renew(): Boolean = false

    /** Pictures that never arrived are tried again: true when the view loads its own; false when the row does. */
    fun retry(): Boolean = false
}

/**
 * `cards.item`: each show is the author's own tree, in a box that is the child of the row's host; the tree's root takes focus.
 * In a row, or one over the other with `items: "layers"`.
 */
internal class ThemeCards(
    private val a: MainActivity, private val row: WatchRow, private val node: Node, line: LinearLayout, private val scroll: SnapScrollView,
) : CardsView {
    private val item = node.item!!
    private val parts = a.parts!!
    private val layers = if (node.items == Items.LAYERS) LayerBox(a, parts, node.layers ?: Layers(emptyMap())) { build(row.watchList[it], it) } else null
    /** What holds the cards. */
    val host: ViewGroup = layers ?: line

    init {
        if (layers != null) stack(layers)
        else line.setOnHierarchyChangeListener(object : ViewGroup.OnHierarchyChangeListener {
            override fun onChildViewAdded(parent: View, child: View) = Unit
            override fun onChildViewRemoved(parent: View, child: View) = parts.release((child as ViewGroup).getChildAt(0))
        })
    }

    /** The layers take the row's place in its scroller, which then neither scrolls nor cuts what stands past it. */
    private fun stack(box: LayerBox) {
        box.id = R.id.watchRow
        scroll.removeAllViews()
        scroll.addView(box, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        scroll.follow = false
        scroll.clipToOutline = false
        val given = node.height != Size.WRAP || node.weight != null && node.parent == NodeType.COLUMN
        if (!given) return // as high as an item
        scroll.setPadding(scroll.paddingLeft, 0, scroll.paddingRight, 0)
        scroll.layoutParams = (scroll.layoutParams as LinearLayout.LayoutParams).apply { topMargin = 0; bottomMargin = 0; height = 0; weight = 1f }
        row.title?.let { t -> t.layoutParams = (t.layoutParams as LinearLayout.LayoutParams).apply { bottomMargin = a.dp(a.homePack.style.space.titleGap) } }
    }

    /** An item without a width is as wide as a plain card. */
    private fun width(i: Int) = item.width.dp?.let { a.dp(it) } ?: row.cardWidth(i)

    override fun fit() {
        if (layers == null) for (i in 0 until host.childCount) root(i)?.let {
            val w = width(i)
            if (it.layoutParams.width != w) it.layoutParams = it.layoutParams.apply { width = w }
        }
    }

    private fun root(i: Int): View? = if (layers != null) layers.root(i) else (host.getChildAt(i) as? ViewGroup)?.getChildAt(0)

    /** In layers only the selected card takes focus, so it is selected first. */
    override fun at(i: Int, dir: Int): View? {
        if (layers != null) select(i, dir)
        return root(i)
    }

    /** Where Left (-1) or Right (1) goes from card [i]: past the cards the theme hides; -1 at the ends. */
    fun next(i: Int, dir: Int): Int = nextItem(i, dir, host.childCount, node.layers?.loop == true) { root(it)?.visibility == View.VISIBLE }

    override fun select(i: Int, dir: Int) {
        val before = row.selected
        if (i == before || i !in row.watchList.indices) return
        row.pick(i)
        layers?.select(i, dir)
        // The card that was selected stops looking so.
        root(before)?.let { parts.itemFocus(it, a.showsFocus(it), false) }
        root(i)?.let { parts.itemFocus(it, a.showsFocus(it), true) }
    }

    override fun card(p: Prog, index: Int): View {
        val root = build(p, index)
        if (layers != null) return layers.standIn(root) // the real ones are its own business
        root.layoutParams = FrameLayout.LayoutParams(width(index), item.height.dp?.let { a.dp(it) } ?: WRAP_CONTENT).apply {
            if (index > 0) marginStart = a.dp(a.look.space.gridGap)
        }
        return FrameLayout(a).apply {
            clipChildren = false
            clipToPadding = false
            layoutParams = LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT)
            addView(root)
        }
    }

    private fun build(p: Prog, i: Int): View {
        val root = a.itemView(parts, item, row.values(p), minOf(BLEED_TOP, a.look.space.titleGap), { row.selected == i }) { row.open(p) }
        root.setTag(R.id.watchRow, p) // holding OK hides it (see onHold)
        if (item.part?.label == null) root.contentDescription =
            listOfNotNull(p.title, a.apps.firstOrNull { it.pkg == p.pkg }?.label, p.episode, p.left).joinToString(", ")
        val own = root.onFocusChangeListener
        root.setOnFocusChangeListener { v, focused ->
            own.onFocusChange(v, focused)
            if (!a.showsFocus(v)) return@setOnFocusChangeListener
            if (host.indexOfChild(root.parent as View) == i) row.addCardsTo(i + CARDS_AHEAD) // not while [renew] still has the old ones
            select(i)
        }
        if (row.selected == i) parts.itemFocus(root, false, true)
        return root
    }

    override fun renew(): Boolean {
        val at = row.selected
        if (layers != null) layers.reset(row.watchList.size, at)
        else {
            val old = host.childCount
            val focus = host.hasFocus()
            for (i in 0..minOf(max(at, 3), row.watchList.size - 1)) host.addView(card(row.watchList[i], i))
            // Before the old ones go, or Android would put focus on the first view of Home in between.
            if (focus) (host.getChildAt(old + at) as? ViewGroup)?.getChildAt(0)?.requestFocus()
            host.removeViews(0, old)
        }
        return true
    }

    override fun retry(): Boolean {
        if (layers != null) layers.retry()
        else for (i in 0 until host.childCount) root(i)?.let { parts.showPictures(it, true) }
        return true
    }
}
