package dev.plume.home

import android.content.Context
import android.graphics.Outline
import android.graphics.Rect
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.widget.FrameLayout
import android.widget.GridLayout
import android.widget.ScrollView
import android.widget.LinearLayout
import android.widget.TextClock
import android.widget.TextView
import dev.plume.R
import dev.plume.theme.Component
import dev.plume.theme.Horizontal
import dev.plume.theme.Items
import dev.plume.theme.Insets
import dev.plume.theme.Node
import dev.plume.theme.NodeType
import dev.plume.theme.Pack
import dev.plume.theme.SizeMode
import dev.plume.theme.Vertical
import dev.plume.ui.CrossfadeLabel
import dev.plume.ui.FittingLabel
import dev.plume.ui.SnapScrollView
import dev.plume.ui.Space
import dev.plume.ui.TurnRow
import dev.plume.ui.dp
import dev.plume.wallpaper.BehindStack

/** Asks for no size of its own. A plain View takes all it is offered, which would blow up a row or a card that wraps the rest. */
internal class Bare(ctx: Context) : View(ctx) {
    override fun onMeasure(widthSpec: Int, heightSpec: Int) = setMeasuredDimension(resolveSize(0, widthSpec), resolveSize(0, heightSpec))
}

/**
 * Builds a theme's layout tree into native views (design §4.2, §4.4): row/column to LinearLayout,
 * stack to FrameLayout, spacer to a [Bare] View, and each component to the block the rows already
 * expect, with the same ids and internal sizes the old XML home had. Prefs still drive component
 * behaviour; theme component properties (defaults, locks) land with T3.
 */
/** A scroller's room past its row on each side, in dp: a focused tile or card grows into it unclipped. */
internal const val BLEED_SIDE = 16

/** A scroller's room above (and below) its row, in dp, for the focus rise. */
internal const val BLEED_TOP = 24

/**
 * The empty space outside a child's box on each side, in dp: its parent's padding (and the parent's own room) at the
 * parent's edges, the gap between siblings, plus the child's margin. A scroller bleeds along its scroll axis only into
 * this, so scrolled content never slides over a neighbour.
 */
internal fun childRoom(parent: Node, room: Insets, index: Int): Insets {
    val p = parent.padding ?: Insets.ZERO
    val gap = parent.gap ?: 0
    val first = index == 0
    val last = index == parent.children.lastIndex
    val edge = Insets(room.top + p.top, room.start + p.start, room.bottom + p.bottom, room.end + p.end)
    val r = when (parent.type) {
        NodeType.ROW -> edge.copy(start = if (first) edge.start else gap, end = if (last) edge.end else gap)
        NodeType.COLUMN -> edge.copy(top = if (first) edge.top else gap, bottom = if (last) edge.bottom else gap)
        else -> edge
    }
    val m = parent.children[index].margin ?: return r
    return Insets(r.top + m.top, r.start + m.start, r.bottom + m.bottom, r.end + m.end)
}

internal object HomeBuilder {

    fun buildHome(ctx: Context, pack: Pack, parts: Parts? = null): ViewGroup {
        val root = buildNode(ctx, pack.layout, parent = null, space = pack.style.space, room = Insets.ZERO, parts = parts) as ViewGroup
        root.id = R.id.content
        return root
    }

    /** One item of a list or of the apps, [node], showing [item]. Its params are a row's; its list sets its own. */
    fun buildItem(ctx: Context, node: Node, space: Space, parts: Parts, item: ItemValues): View =
        buildNode(ctx, node, NodeType.ROW, space, Insets.ZERO, parts, item = item)

    /** [owner]: the control or item the node is inside. */
    private fun buildNode(
        ctx: Context, node: Node, parent: NodeType?, space: Space, room: Insets, parts: Parts?, owner: View? = null, item: ItemValues? = null,
    ): View {
        // Containers never clip: a focused tile's lift and a scroller's bleed may cross their edges. Scrollers clip
        // themselves, to their own box.
        val view = when (node.type) {
            NodeType.ROW -> LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                clipChildren = false
                clipToPadding = false
            }
            NodeType.COLUMN -> LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                clipChildren = false
                clipToPadding = false
            }
            NodeType.STACK -> (if (node.part?.behind == true) BehindStack(parts!!.a, node.part.behindFit) else FrameLayout(ctx)).apply {
                clipChildren = false
                clipToPadding = false
            }
            NodeType.SPACER -> Bare(ctx)
            NodeType.TEXT, NodeType.IMAGE, NodeType.SHAPE, NodeType.PROGRESS, NodeType.LIST -> parts!!.leaf(node)
            null -> componentBlock(ctx, node, space, room)
        }
        view.layoutParams = layoutParams(ctx, node, parent)
        if (item == null && (node.component != null || node.fixedId)) parts?.area(node.name, view)
        val inside = if (node.part?.action != null || (item != null && owner == null)) view else owner
        if (node.part != null && node.component == null) parts!!.bind(view, node, inside, item) // before its children: tree order
        val gap = node.gap
        if ((node.type == NodeType.ROW || node.type == NodeType.COLUMN) && gap != null && gap > 0) {
            // LinearLayout skips dividers next to GONE children, so a hidden component leaves no double gap.
            (view as LinearLayout).apply {
                dividerDrawable = GradientDrawable().apply { setSize(ctx.dp(gap), ctx.dp(gap)) }
                showDividers = LinearLayout.SHOW_DIVIDER_MIDDLE
            }
        }
        if (node.type == NodeType.ROW || node.type == NodeType.COLUMN || node.type == NodeType.STACK) {
            node.padding?.let { (view as ViewGroup).setPaddingRelative(ctx.dp(it.start), ctx.dp(it.top), ctx.dp(it.end), ctx.dp(it.bottom)) }
            val group = view as ViewGroup
            node.children.forEachIndexed { i, child -> group.addView(buildNode(ctx, child, node.type, space, childRoom(node, room, i), parts, inside, item)) }
            if (parts != null) {
                (group as? LinearLayout)?.isBaselineAligned = false // gravity alone places a theme's texts
                // A shape's shadow raises it, and what is higher is drawn later: lift what comes after it as high.
                var z = 0f
                for (i in 0 until group.childCount) group.getChildAt(i).let { z = maxOf(z, it.elevation); it.elevation = z }
            }
        }
        return view
    }

    /** Parent-typed params (§4.4): weight zeroes the main axis; gravity bits go to the parent's gravity. */
    private fun layoutParams(ctx: Context, node: Node, parent: NodeType?): ViewGroup.LayoutParams {
        val weight = node.weight?.toFloat() ?: 0f
        fun dim(size: dev.plume.theme.Size, mainAxis: Boolean): Int = when {
            mainAxis && node.weight != null -> 0
            size.dp != null -> ctx.dp(size.dp)
            size.mode == SizeMode.FILL -> ViewGroup.LayoutParams.MATCH_PARENT
            else -> ViewGroup.LayoutParams.WRAP_CONTENT
        }
        val margin = node.margin
        val gravityBits = gravityBits(node.gravityH(), node.gravityV())
        val lp: ViewGroup.LayoutParams = when (parent) {
            NodeType.ROW -> LinearLayout.LayoutParams(
                dim(node.width, mainAxis = true), dim(node.height, mainAxis = false), weight
            ).apply { gravity = gravityBits }
            NodeType.COLUMN -> LinearLayout.LayoutParams(
                dim(node.width, mainAxis = false), dim(node.height, mainAxis = true), weight
            ).apply { gravity = gravityBits }
            NodeType.STACK -> FrameLayout.LayoutParams(
                dim(node.width, mainAxis = false), dim(node.height, mainAxis = false)
            ).apply { gravity = gravityBits }
            else -> LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
            )
        }
        if (margin != null && lp is ViewGroup.MarginLayoutParams) lp.apply {
            marginStart = ctx.dp(margin.start); topMargin = ctx.dp(margin.top)
            bottomMargin = ctx.dp(margin.bottom); marginEnd = ctx.dp(margin.end)
        }
        return lp
    }

    private fun Node.gravityH() = gravity?.horizontal
    private fun Node.gravityV() = gravity?.vertical

    private fun gravityBits(h: Horizontal?, v: Vertical?): Int {
        var bits = 0
        when (h) {
            Horizontal.START -> bits = bits or Gravity.START
            Horizontal.END -> bits = bits or Gravity.END
            Horizontal.CENTER_HORIZONTAL -> bits = bits or Gravity.CENTER_HORIZONTAL
            null -> Unit
        }
        when (v) {
            Vertical.TOP -> bits = bits or Gravity.TOP
            Vertical.BOTTOM -> bits = bits or Gravity.BOTTOM
            Vertical.CENTER_VERTICAL -> bits = bits or Gravity.CENTER_VERTICAL
            null -> Unit
        }
        return bits
    }

    // Component blocks: the views and sizes activity_main.xml used to declare, built in code.
    private fun componentBlock(ctx: Context, node: Node, space: Space, room: Insets): View = when (node.component!!) {
        Component.CLOCK -> clockBlock(ctx, node.gravity?.horizontal)
        Component.TOP_BAR -> LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            // Wrap-content bounds would clip the focused icon's 1.15x scale at bottom/start edge.
            clipChildren = false
            clipToPadding = false
            LayoutInflater.from(ctx).inflate(R.layout.home_top_icons, this, true)
        }
        Component.APPS -> when (node.items) {
            // AUTO_COLUMNS (0) is not a GridLayout count: AppRow.renderApps sets the real one.
            Items.COLUMN, Items.GRID -> {
                val columns = node.columns?.takeIf { it > 0 } ?: 1
                when {
                    // Icon-size columns keep the box's top.
                    node.iconSize != null -> verticalAppsBlock(ctx, columns, room, bleed = 0)
                    // A fixed box holds whole lines: more bleed than the gap, or bleed below the box, would show a sliver of the next one.
                    node.height?.dp != null && room.top == 0 ->
                        verticalAppsBlock(ctx, columns, room.copy(bottom = 0), bleed = minOf(BLEED_SIDE, space.gridGap))
                    else -> verticalAppsBlock(ctx, columns, room, bleed = BLEED_TOP)
                }
            }
            else -> appsBlock(ctx, space.gridGap, room, node.paged)
        }
        Component.CARDS -> cardsBlock(ctx, space, room)
        Component.CUE -> LinearLayout(ctx).apply {
            id = R.id.cue
            orientation = LinearLayout.VERTICAL
            clipChildren = false
            clipToPadding = false
            visibility = View.GONE
            LayoutInflater.from(ctx).inflate(R.layout.cue_body, this, true)
        }
    }

    private fun text(ctx: Context, family: String, sp: Float): TextView = TextView(ctx).apply {
        typeface = Typeface.create(family, Typeface.NORMAL)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, sp)
        maxLines = 1
    }

    private fun clockBlock(ctx: Context, side: Horizontal?): View = LinearLayout(ctx).apply {
        orientation = LinearLayout.VERTICAL
        gravity = gravityBits(side, null) // its lines stand on the side it stands on itself
        addView(TextClock(ctx).apply {
            id = R.id.clock
            typeface = Typeface.create("sans-serif-light", Typeface.NORMAL)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 48f)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            includeFontPadding = false
            fontFeatureSettings = "tnum"
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        addView(LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = ctx.dp(2) }
            addView(TextClock(ctx).apply {
                id = R.id.date
                typeface = Typeface.create("sans-serif", Typeface.NORMAL)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                fontFeatureSettings = "tnum"
            }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            addView(text(ctx, "sans-serif", 15f).apply {
                id = R.id.weather
                visibility = View.GONE
                gravity = Gravity.CENTER_VERTICAL
                compoundDrawablePadding = ctx.dp(6)
            }, LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { marginStart = ctx.dp(16) })
        })
        addView(text(ctx, "sans-serif", 15f).apply {
            id = R.id.featured
            alpha = 0.7f
            ellipsize = TextUtils.TruncateAt.END
            maxWidth = ctx.dp(560)
            visibility = View.GONE
        }, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = ctx.dp(4) })
    }

    /**
     * One scroller row. Padding gives a focused tile room to grow and rise; the scroller clips to its own box. Across
     * the row, negative margins put that padding outside the component's box, so tiles line up with its edges. Along
     * the row, where content scrolls, they do so only as far as there is [room], or scrolled tiles would slide over a
     * neighbour; the rest of the bleed stays inside the box.
     */
    private fun scroller(ctx: Context, id: Int, top: Int, gone: Boolean, gap: Int, room: Insets): SnapScrollView {
        val side = minOf(BLEED_SIDE, gap) // wider than the gap, the bleed would show a sliver of the next tile
        return SnapScrollView(ctx, null).apply {
            this.id = id
            isHorizontalScrollBarEnabled = false
            isVerticalScrollBarEnabled = false
            clipToPadding = false
            setPaddingRelative(ctx.dp(side), ctx.dp(BLEED_TOP), ctx.dp(side), ctx.dp(BLEED_TOP))
            if (gone) visibility = View.GONE
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                marginStart = -ctx.dp(minOf(side, room.start)); topMargin = ctx.dp(top)
                bottomMargin = ctx.dp(-BLEED_TOP); marginEnd = -ctx.dp(minOf(side, room.end))
            }
        }
    }

    private fun appsBlock(ctx: Context, gap: Int, room: Insets, paged: Boolean): View = LinearLayout(ctx).apply {
        orientation = LinearLayout.VERTICAL
        clipChildren = false
        clipToPadding = false
        addView(scroller(ctx, R.id.appScroll, top = -BLEED_TOP, gone = false, gap = gap, room = room).apply {
            addView(LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                clipChildren = false
                addView(LinearLayout(ctx).apply {
                    id = R.id.groupRow
                    orientation = LinearLayout.HORIZONTAL
                    clipChildren = false
                    visibility = View.GONE
                }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    bottomMargin = ctx.dp(BLEED_TOP)
                })
                addView((if (paged) TurnRow(ctx, room = ctx.dp(BLEED_TOP)) else LinearLayout(ctx)).apply {
                    id = R.id.appRow
                    orientation = LinearLayout.HORIZONTAL
                    clipChildren = false
                }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
                addView(FittingLabel(ctx).apply {
                    id = R.id.rowLabel
                    alpha = 0f
                    gravity = Gravity.CENTER
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                }, LinearLayout.LayoutParams(ctx.dp(200), ctx.dp(20)).apply { topMargin = ctx.dp(4) })
                addView((if (paged) TurnRow(ctx, room = ctx.dp(4), hides = true) else LinearLayout(ctx)).apply {
                    id = R.id.nameRow
                    orientation = LinearLayout.HORIZONTAL
                    visibility = View.GONE
                }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ctx.dp(20)).apply { topMargin = ctx.dp(4) })
            }, FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            if (!paged) tiles = findViewById(R.id.appRow)
        })
    }

    private fun verticalAppsBlock(ctx: Context, columns: Int, room: Insets, bleed: Int): View = LinearLayout(ctx).apply {
        orientation = LinearLayout.VERTICAL
        clipChildren = false
        clipToPadding = false
        // The same bleed as a scroller row, turned: across (the sides) outside the box, along (top and bottom) only as
        // far as there is room. Along the scroll axis the clip reaches the block's room: to the screen edge when the
        // block sits at the root's padding, and never past a gap, so scrolled tiles never pass over a sibling. A
        // negative bottom margin cannot do this: LinearLayout drops negative margins on weighted children.
        addView(object : ScrollView(ctx) {
            // Focus scrolls the tile into the padded area, as the rows do, so its lift never meets the clip edge.
            // ScrollView's own scroll puts it flush with the box, under the padding, after scrolling back up.
            override fun computeScrollDeltaToGetChildRectOnScreen(rect: Rect) =
                SnapScrollView.snapDelta(rect.top, rect.bottom, scrollY, paddingTop, height - paddingTop - paddingBottom)

            // ScrollView's default animates the first-layout focus scroll from a transient tile; that pending
            // animation would otherwise override a recreated Home's restored scroll on the next frame.
            override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
                val smooth = isSmoothScrollingEnabled
                setSmoothScrollingEnabled(false)
                super.onSizeChanged(w, h, oldw, oldh)
                setSmoothScrollingEnabled(smooth)
            }
        }.apply {
            id = R.id.appScroll
            clipChildren = false
            clipToPadding = false
            outlineProvider = object : ViewOutlineProvider() {
                override fun getOutline(view: View, outline: Outline) {
                    val block = view.parent as ViewGroup
                    outline.setRect(0, -ctx.dp(room.top) - view.top, view.width, block.height - view.top + ctx.dp(room.bottom))
                }
            }
            clipToOutline = true
            isVerticalScrollBarEnabled = false
            setPaddingRelative(ctx.dp(BLEED_SIDE), ctx.dp(bleed), ctx.dp(BLEED_SIDE), ctx.dp(bleed))
            addView(GridLayout(ctx).apply {
                id = R.id.appRow
                columnCount = columns
                clipChildren = false
                clipToPadding = false
            }, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f).apply {
            marginStart = -ctx.dp(BLEED_SIDE); marginEnd = -ctx.dp(BLEED_SIDE)
            topMargin = -ctx.dp(minOf(bleed, room.top))
        })
    }

    private fun cardsBlock(ctx: Context, space: Space, room: Insets): View = LinearLayout(ctx).apply {
        orientation = LinearLayout.VERTICAL
        clipChildren = false
        clipToPadding = false
        // Alpha must be set before WatchRow is constructed: it captures it as the title's resting alpha.
        addView(CrossfadeLabel(ctx).apply {
            id = R.id.watchTitle
            alpha = 0.7f
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            setText(R.string.continue_watching)
            visibility = View.GONE
        }, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = ctx.dp(10) })
        // The scroller pads 24 dp above its cards for the focus lift; the title gap is what shows above the cards.
        addView(scroller(ctx, R.id.watchScroll, top = space.titleGap - BLEED_TOP, gone = true, gap = space.gridGap, room = room).apply {
            addView(LinearLayout(ctx).apply {
                id = R.id.watchRow
                orientation = LinearLayout.HORIZONTAL
                clipChildren = false
            }, FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        })
    }
}
