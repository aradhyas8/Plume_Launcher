package dev.plume.home

import android.content.Context
import android.graphics.Typeface
import android.text.TextUtils.TruncateAt
import android.view.Gravity
import android.view.LayoutInflater
import android.view.SurfaceView
import android.view.View
import android.view.ViewGroup
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.FrameLayout
import android.widget.GridLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextClock
import android.widget.TextView
import dev.plume.R
import dev.plume.theme.Anchor
import dev.plume.theme.Component
import dev.plume.theme.Gravity as SlotGravity
import dev.plume.theme.Insets
import dev.plume.theme.Items
import dev.plume.theme.Node
import dev.plume.theme.NodeType
import dev.plume.theme.Size
import dev.plume.theme.SizeMode
import dev.plume.ui.CrossfadeLabel
import dev.plume.ui.FittingLabel
import dev.plume.ui.SnapScrollView
import kotlin.math.abs
import kotlin.math.roundToInt

internal fun buildHome(root: FrameLayout, glass: View, node: Node?) = with(root.context) {
    val content = when (node?.type) {
        null, NodeType.SPACER -> column().apply { node?.let { addNode(it) } }
        else -> container(node)
    }.apply { id = R.id.content }
    val photo = SurfaceView(this).apply {
        id = R.id.photoWallpaper
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        visibility = View.GONE
    }
    val wallpaper = ImageView(this).apply {
        id = R.id.wallpaper
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        scaleType = ImageView.ScaleType.CENTER_CROP
    }
    // The shell starts with video; photo goes behind it and glass sits between the still and the content.
    root.addView(photo, 0, fullFrame())
    root.addView(wallpaper, 2, fullFrame())
    root.addView(glass, 3, fullFrame())
    root.addView(content, 4, fullFrame())
}

private fun fullFrame() = FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT)
private fun Context.px(dp: Int) = dimensionPixels(dp, resources.displayMetrics.density)
private fun dimensionPixels(dp: Int, density: Float): Int = when {
    dp == 0 -> 0
    else -> (abs(dp) * density).roundToInt().coerceAtLeast(1) * if (dp < 0) -1 else 1
}

internal fun homeExtent(size: Size, weight: Float, default: Int, density: Float): Int = when {
    size.dp != null -> dimensionPixels(size.dp, density)
    size.mode == SizeMode.FILL -> MATCH_PARENT
    weight > 0f -> 0
    else -> default
}

private fun Context.column() = Line(this).apply { orientation = Line.VERTICAL }
private typealias Line = LinearLayout

private fun ViewGroup.unclip() { clipChildren = false; clipToPadding = false }

private fun View.inset(p: Insets) = with(context) {
    setPaddingRelative(px(p.start), px(p.top), px(p.end), px(p.bottom))
}

private fun ViewGroup.LayoutParams.margins(c: Context, m: Insets) {
    if (m == Insets.ZERO) return
    (this as ViewGroup.MarginLayoutParams).apply {
        topMargin = c.px(m.top); bottomMargin = c.px(m.bottom)
        marginStart = c.px(m.start); marginEnd = c.px(m.end)
    }
}

private fun line(w: Int = WRAP_CONTENT, h: Int = WRAP_CONTENT, weight: Float = 0f) =
    LinearLayout.LayoutParams(w, h, weight)

private fun Context.container(node: Node): ViewGroup {
    val host = when (node.type) {
        NodeType.DOCK -> FrameLayout(this)
        NodeType.GRID -> GridLayout(this).apply { columnCount = node.columns }
        NodeType.ROW -> Line(this)
        else -> column()
    }
    host.unclip()
    host.inset(node.padding)
    val children = node.children
    // Clock and end-aligned icon strip share a baseline in classic; Cue overlays that whole header.
    var at = 0
    while (at < children.size) {
        val child = children[at++]
        val next = children.getOrNull(at)
        if (node.type == NodeType.DOCK && child.component == Component.CLOCK && child.gravity == SlotGravity.START &&
            next?.component == Component.TOP_BAR && next.gravity == SlotGravity.END) {
            val header = Line(this)
            header.addView(clockBlock(child), line(0, WRAP_CONTENT, 1f).apply { margins(this@container, child.margin) })
            header.topIcons()
            host.addView(header, FrameLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT, node.anchor.bits()))
            at++
        } else host.addNode(child, node.takeIf { it.type == NodeType.DOCK }?.anchor)
    }
    return host
}

private fun Anchor.bits() = when (this) {
    Anchor.TOP -> Gravity.TOP
    Anchor.BOTTOM -> Gravity.BOTTOM
    Anchor.START -> Gravity.START
    Anchor.END -> Gravity.END
    Anchor.CENTER -> Gravity.CENTER
}

private fun SlotGravity.bits() = when (this) {
    SlotGravity.START -> Gravity.START
    SlotGravity.END -> Gravity.END
    SlotGravity.CENTER -> Gravity.CENTER
    SlotGravity.TOP_START -> Gravity.TOP or Gravity.START
    SlotGravity.TOP_CENTER -> Gravity.TOP or Gravity.CENTER_HORIZONTAL
    SlotGravity.TOP_END -> Gravity.TOP or Gravity.END
    SlotGravity.BOTTOM_START -> Gravity.BOTTOM or Gravity.START
    SlotGravity.BOTTOM_CENTER -> Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
    SlotGravity.BOTTOM_END -> Gravity.BOTTOM or Gravity.END
}

private fun ViewGroup.addNode(node: Node, anchor: Anchor? = null) = with(context) {
    fun place(view: View, w: Int, h: Int, margin: Insets = node.margin) {
        val horizontal = this@addNode is Line && orientation == Line.HORIZONTAL
        val across = horizontal || node.type == NodeType.SIDEBAR
        val extent = homeExtent(node.size, node.weight, if (across) w else h, resources.displayMetrics.density)
        val width = if (across) extent else w
        val height = if (across) h else extent
        val gravity = node.gravity.bits()
        val params = when (this@addNode) {
            is Line -> line(width, height, node.weight).apply { if (node.gravity != SlotGravity.START) this.gravity = gravity }
            is FrameLayout -> FrameLayout.LayoutParams(width, height, applyAnchor(gravity, anchor))
            else -> GridLayout.LayoutParams().apply { this.width = width; this.height = height; setGravity(gravity) }
        }
        params.margins(this@with, margin)
        addView(view, params)
    }
    when (node.component) {
        Component.CLOCK -> place(clockBlock(node), WRAP_CONTENT, WRAP_CONTENT)
        Component.TOP_BAR -> place(Line(this).apply { inset(node.padding); topIcons() }, WRAP_CONTENT, WRAP_CONTENT)
        Component.CUE -> place(cueBlock(node), WRAP_CONTENT, WRAP_CONTENT)
        Component.APPS, Component.CARDS -> {
            val apps = node.component == Component.APPS
            val host = (this@addNode as? Line)?.takeIf { it.orientation == Line.VERTICAL }
            val rows = host ?: column().apply { unclip() }
            rows.addHomeRow(node, apps, if (host == null) Size.WRAP else node.size, if (host == null) 0f else node.weight)
            if (host == null) place(rows, WRAP_CONTENT, WRAP_CONTENT)
        }
        null -> if (node.type == NodeType.SPACER) place(View(this), MATCH_PARENT, WRAP_CONTENT)
        else place(container(node), MATCH_PARENT, if (node.type == NodeType.SIDEBAR || horizontalColumn(node)) MATCH_PARENT else WRAP_CONTENT)
    }
}

private fun ViewGroup.horizontalColumn(node: Node) = this is Line && orientation == Line.HORIZONTAL && node.type == NodeType.COLUMN

private fun applyAnchor(gravity: Int, anchor: Anchor?): Int = when {
    anchor == null || gravity and Gravity.VERTICAL_GRAVITY_MASK != 0 -> gravity
    anchor == Anchor.CENTER -> gravity or Gravity.CENTER_VERTICAL
    else -> gravity or (anchor.bits() and Gravity.VERTICAL_GRAVITY_MASK)
}

private fun Context.clockBlock(node: Node) = column().apply {
    inset(node.padding)
    addView(TextClock(context).apply {
        face(R.id.clock, 48, "sans-serif-light"); clockLine(); includeFontPadding = false
    }, line())
    addView(Line(context).apply {
        addView(TextClock(context).apply { face(R.id.date, 15); clockLine() }, line(weight = 1f))
        addView(TextView(context).apply {
            face(R.id.weather, 15); maxLines = 1; gravity = Gravity.CENTER_VERTICAL
            compoundDrawablePadding = px(6); visibility = View.GONE
        }, line().apply { marginStart = px(16) })
    }, line().apply { topMargin = px(2) })
    addView(TextView(context).apply {
        face(R.id.featured, 15); maxLines = 1; ellipsize = TruncateAt.END
        maxWidth = px(560); alpha = .7f; visibility = View.GONE
    }, line().apply { topMargin = px(4) })
}

private fun TextClock.clockLine() { maxLines = 1; ellipsize = TruncateAt.END; fontFeatureSettings = "tnum" }

private fun TextView.face(viewId: Int, sp: Int, family: String = "sans-serif") {
    id = viewId; textSize = sp.toFloat(); typeface = Typeface.create(family, Typeface.NORMAL)
}

private fun Line.topIcons() {
    topIcon(R.id.wifi, R.string.network_settings, R.drawable.ic_wifi)
    topIcon(R.id.sourcesButton, R.string.sources, R.drawable.ic_sources, hidden = true)
    topIcon(R.id.allAppsButton, R.string.all_apps, R.drawable.ic_apps, padding = 9)
    topIcon(R.id.systemSettings, R.string.settings, R.drawable.ic_settings)
    topIcon(R.id.launcherSettings, R.string.plume_settings, R.drawable.ic_tune)
    topIcon(R.id.timerButton, R.string.isl_timers, R.drawable.ms_timer, hidden = true)
    topIcon(R.id.powerButton, R.string.act_power, R.drawable.ic_power, hidden = true)
    topIcon(R.id.recentsButton, R.string.recent_apps, R.drawable.ic_history, hidden = true)
    topIcon(R.id.screensaverButton, R.string.screensaver, R.drawable.ms_bedtime, hidden = true)
}

private fun Line.topIcon(viewId: Int, desc: Int, icon: Int, hidden: Boolean = false, padding: Int = 8) = with(context) {
    addView(ImageView(this).apply {
        id = viewId; contentDescription = getString(desc); isFocusable = true; setImageResource(icon)
        val p = px(padding)
        setPadding(p, p, p, p)
        if (hidden) visibility = View.GONE
    }, line(px(36), px(36)).apply { if (viewId != R.id.wifi) marginStart = px(8) })
}

private fun Context.cueBlock(node: Node) = column().apply {
    id = R.id.cue; visibility = View.GONE; unclip()
    inset(node.padding.takeUnless { it == Insets.ZERO } ?: Insets(4, 4, 4, 14))
    LayoutInflater.from(context).inflate(R.layout.cue_body, this)
}

private fun Line.addHomeRow(node: Node, apps: Boolean, size: Size, weight: Float) = with(context) {
    val horizontal = !apps || node.items == Items.ROW
    val scroll = if (horizontal) SnapScrollView(this, null) else ScrollView(this).apply { clipChildren = false }
    scroll.id = if (apps) R.id.appScroll else R.id.watchScroll
    scroll.clipToPadding = false
    scroll.isHorizontalScrollBarEnabled = false
    scroll.isVerticalScrollBarEnabled = false
    val row = Line(this).apply {
        id = if (apps) R.id.appRow else R.id.watchRow
        orientation = if (horizontal) Line.HORIZONTAL else Line.VERTICAL
        clipChildren = false
    }
    if (apps) {
        addView(TextView(this).apply {
            face(R.id.appsTitle, 15, "sans-serif-medium"); visibility = View.GONE
        }, line().apply { bottomMargin = px(8) })
        val body = column().apply {
            clipChildren = false
            addView(row, line(if (horizontal) WRAP_CONTENT else MATCH_PARENT))
            addView(FittingLabel(context).apply {
                id = R.id.rowLabel; textSize = 13f; alpha = 0f; gravity = Gravity.CENTER; maxLines = 1
                if (!horizontal) visibility = View.GONE
            }, line(px(200), px(20)).apply { topMargin = px(4) })
            addView(Line(context).apply { id = R.id.nameRow; visibility = View.GONE },
                line(WRAP_CONTENT, px(20)).apply { topMargin = px(4) })
        }
        scroll.addView(body, FrameLayout.LayoutParams(if (horizontal) WRAP_CONTENT else MATCH_PARENT, WRAP_CONTENT))
    } else {
        if (node.title) addView(CrossfadeLabel(this).apply {
            face(R.id.watchTitle, 14, "sans-serif-medium"); alpha = .7f
            setText(R.string.continue_watching); visibility = View.GONE
        }, line().apply { topMargin = px(10) })
        scroll.addView(row, FrameLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT))
        scroll.visibility = View.GONE
    }
    val bleed = if (horizontal) 16 else 0
    val lift = if (horizontal) 24 else 0
    val p = node.padding
    scroll.inset(Insets(p.top + lift, p.start + bleed, p.bottom + lift, p.end + bleed))
    val height = homeExtent(size, weight, WRAP_CONTENT, resources.displayMetrics.density)
    val m = node.margin
    addView(scroll, line(MATCH_PARENT, height, weight).apply {
        margins(context, Insets(m.top - if (apps) lift else 8, m.start - bleed, m.bottom - lift, m.end - bleed))
        if (node.gravity != SlotGravity.START) gravity = node.gravity.bits()
    })
}
