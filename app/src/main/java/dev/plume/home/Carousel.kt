package dev.plume.home

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Outline
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.ViewOutlineProvider
import android.view.animation.PathInterpolator
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import dev.plume.MainActivity
import dev.plume.MainActivity.Companion.CARDS_AHEAD
import dev.plume.MainActivity.Companion.DECELERATE
import dev.plume.R
import dev.plume.ui.SnapScrollView
import dev.plume.ui.dp
import kotlin.math.floor
import kotlin.math.roundToInt

/** A narrow panel's width and a wide panel's width, as parts of the panels' height (the approved mockup's shapes). */
private const val NARROW = 0.34f
private const val WIDE = 1.4f
/** The fewest panels across (one wide, two narrow): the selection always has a neighbour on each side to show. */
private const val MIN_ACROSS = 3
/** At most this many pagination dots; a longer list moves the indicator along them in proportion. */
internal const val DOTS = 5
private const val EXPAND_MS = 270L
/** A press that lands while the panels still move: a shorter turn, so held or rapid keys keep up. */
private const val RETARGET_MS = 160L
/** How dark a narrow panel's art goes, so the wide one leads. */
private const val DIM = 0.3f

/** Panel sizes in px for one box: every panel is [height] tall, and the narrow ones plus one wide fill the box exactly. */
internal data class PanelSizes(val narrow: Int, val wide: Int, val height: Int)

/**
 * The sizes that fill a [box] px wide and at most [maxHeight] px tall, with [gap] px between panels. The space decides
 * the count: panels as tall as the height allows, as long as at least [MIN_ACROSS] fit across; a box too wide for that
 * height takes more narrow panels instead of stretching the wide one. Panels keep their shapes (narrow and wide as
 * parts of the height) and the row always fills its width; the wide panel only absorbs rounding.
 */
internal fun panelSizes(box: Int, gap: Int, maxHeight: Int): PanelSizes {
    // Narrow panels that fit beside one wide panel at the full height; more panels only make them shorter.
    val tallest = maxHeight.toFloat()
    val side = kotlin.math.ceil((box - WIDE * tallest) / (NARROW * tallest + gap)).toInt().coerceAtLeast(MIN_ACROSS - 1)
    val h = minOf(((box - side * gap) / (side * NARROW + WIDE)).toInt(), maxHeight).coerceAtLeast(1)
    val narrow = (h * NARROW).roundToInt().coerceAtLeast(1)
    return PanelSizes(narrow, maxOf(narrow, box - side * (narrow + gap)), h)
}

/**
 * Panel [i]'s width with the selection at [at] (fractional while it moves). Only the two panels around [at] are wider
 * than narrow, and their widths always add up to one wide plus one narrow, so the row's total width never changes.
 */
internal fun panelWidth(i: Int, at: Float, s: PanelSizes): Int {
    val k = floor(at).toInt()
    val first = s.wide - ((s.wide - s.narrow) * (at - k)).roundToInt()
    return when (i) {
        k -> first
        k + 1 -> s.wide + s.narrow - first
        else -> s.narrow
    }
}

/** The scroll that centres the wide panel at [at] in a [box] px viewport, clamped so the row's ends stay at its edges. */
internal fun carouselScroll(at: Float, count: Int, s: PanelSizes, gap: Int, box: Int): Int {
    val total = (count - 1) * (s.narrow + gap) + s.wide
    val centre = at * (s.narrow + gap) + s.wide / 2f
    return (centre - box / 2f).roundToInt().coerceIn(0, maxOf(0, total - box))
}

/**
 * The text's opacity for a panel [e] of the way from narrow (0) to wide (1): none until it is half open, then up to
 * full, so a half-open panel never shows half-faded, clipped text.
 */
internal fun textAlpha(e: Float): Float = ((e - 0.5f) * 2f).coerceIn(0f, 1f)

/** Where the indicator sits among min(count, [DOTS]) dots for the selection at [at]. */
internal fun dotSpot(at: Float, count: Int): Float = if (count <= DOTS) at else at * (DOTS - 1) / (count - 1)

/**
 * The `cards.view: "carousel"` presentation of the Continue Watching row: the selected show is a wide panel, the others
 * narrow ones, and the selection widens and narrows them over [EXPAND_MS] by moving and clipping laid-out panels. Only the look lives here. [WatchRow] keeps
 * the shows, their posters (the same cache and loader), opening, the hold menu, focus steps and restore: a panel is
 * the same column of poster frame, progress, title and details that [WatchRow.bindCard] fills, stacked over the art.
 */
internal class Carousel(private val a: MainActivity, private val row: WatchRow, private val host: LinearLayout, private val scroll: SnapScrollView) {
    /** The selected show's place; it stays expanded when focus leaves the row. */
    internal var selected = 0
        private set
    private var at = 0f
    private var sizes = PanelSizes(1, 1, 1)
    private var box = 1
    private val gap get() = a.dp(a.look.space.gridGap)
    private val block = scroll.parent as LinearLayout
    internal val dots = Dots(a)
    private val anim = ValueAnimator.ofFloat(0f, 1f).apply {
        interpolator = PathInterpolator(0.2f, 0f, 0f, 1f)
        addUpdateListener { at = it.animatedValue as Float; apply() }
        // Not after a cancel: a new press took over from where the motion was and settles itself.
        addListener(object : android.animation.AnimatorListenerAdapter() {
            override fun onAnimationEnd(animation: android.animation.Animator) { if (at == selected.toFloat()) settle() }
        })
    }

    init {
        scroll.follow = false // the selection, not the focus scroll, places the row
        block.gravity = Gravity.CENTER_VERTICAL // the panels sit in the middle of the height the theme gives the cards
        block.addView(dots, LinearLayout.LayoutParams(MATCH_PARENT, a.dp(8)).apply {
            topMargin = a.dp(14) // the scroller's negative bottom margin already puts this right under the panels
        })
        // Sizes come from the box the theme gives the cards, once it is laid out and whenever it changes.
        block.addOnLayoutChangeListener { v, l, t, r, b, ol, ot, or, ob ->
            if (r - l != or - ol || b - t != ob - ot) v.post { fit() }
        }
        // A panel added after the others (cards build ahead) takes its place and look at once (Codex P2).
        host.setOnHierarchyChangeListener(object : ViewGroup.OnHierarchyChangeListener {
            override fun onChildViewAdded(parent: View, child: View) = apply()
            override fun onChildViewRemoved(parent: View, child: View) = Unit
        })
        fit()
    }

    /** New box: new sizes from the cards block's width and height (never the screen's), the same selection, no rebuild. */
    internal fun fit() {
        val lp = scroll.layoutParams as LinearLayout.LayoutParams
        val inner = block.width - block.paddingLeft - block.paddingRight - lp.marginStart - lp.marginEnd - scroll.paddingLeft - scroll.paddingRight
        if (inner <= 0) return // not laid out yet: the layout listener fits it
        box = inner
        val dotsLp = dots.layoutParams as LinearLayout.LayoutParams
        val tall = allotted() - block.paddingTop - block.paddingBottom - scroll.paddingTop - scroll.paddingBottom -
            lp.topMargin - lp.bottomMargin - dotsLp.height - dotsLp.topMargin
        sizes = panelSizes(box, gap, if (tall > 0) tall else Int.MAX_VALUE)
        // One decode serves both shapes: wide enough for 16:9 art to cover the wide panel; narrow ones crop it.
        row.posterWide = maxOf(sizes.wide, sizes.height * 16 / 9)
        settle()
    }

    /**
     * The height the theme gives the cards block: its own when the theme fixes it (a weight, fill or a size), else what
     * its vertical parent has left after the other unweighted children. Never read from the block's own wrapped height,
     * which would only echo the panels.
     */
    private fun allotted(): Int {
        val lp = block.layoutParams
        if (lp.height != WRAP_CONTENT || ((lp as? LinearLayout.LayoutParams)?.weight ?: 0f) > 0f) return block.height
        val parent = block.parent as? LinearLayout ?: return 0
        var h = parent.height - parent.paddingTop - parent.paddingBottom
        if (parent.orientation == LinearLayout.VERTICAL) for (k in 0 until parent.childCount) {
            val v = parent.getChildAt(k)
            val vlp = v.layoutParams as? LinearLayout.LayoutParams ?: continue
            if (v === block || v.visibility == View.GONE || vlp.weight > 0f) continue
            h -= v.height + vlp.topMargin + vlp.bottomMargin
        }
        return h
    }

    /** Moves the selection to [i]; a press during the motion turns it from where it is now (no second animator). */
    internal fun select(i: Int) {
        if (i == selected && !anim.isRunning && at == i.toFloat()) return
        val running = anim.isRunning
        selected = i
        anim.cancel()
        if (!ValueAnimator.areAnimatorsEnabled() || !host.isLaidOut) { at = i.toFloat(); settle(); return }
        // One layout now, none while it moves: every panel that will be wider than narrow on the way is laid out wide,
        // and the motion only moves and clips them (DESIGN-SYSTEM §12).
        val from = floor(minOf(at, i.toFloat())).toInt()
        val to = maxOf(kotlin.math.ceil(at).toInt(), i)
        for (k in 0 until host.childCount) layOut(host.getChildAt(k), if (k in from..to) sizes.wide else panelWidth(k, at, sizes))
        anim.duration = if (running) RETARGET_MS else EXPAND_MS
        anim.setFloatValues(at, i.toFloat())
        anim.start()
    }

    /** After the row was rebuilt: keep the selection where the list allows it, without motion. */
    internal fun reset() {
        anim.cancel()
        selected = selected.coerceIn(0, maxOf(0, row.watchList.size - 1))
        at = selected.toFloat()
        row.addCardsTo(selected)
        settle()
    }

    /** The panel focus enters the row on: the selected one. */
    internal fun panelAt(): View? = (host.getChildAt(selected) as? ViewGroup)?.getChildAt(0)

    /** At rest: every panel laid out at the width it shows (wide or narrow), so focus and checks see true bounds. */
    private fun settle() {
        for (k in 0 until host.childCount) layOut(host.getChildAt(k), panelWidth(k, at, sizes))
        apply()
    }

    private fun layOut(col: View, w: Int) {
        val lp = col.layoutParams as LinearLayout.LayoutParams
        if (lp.width != w || lp.height != sizes.height) { lp.width = w; lp.height = sizes.height; col.layoutParams = lp }
    }

    /**
     * Draws the selection at [at] without a layout: each panel is moved to where it shows and clipped to the width it
     * shows; the art stays centred in it, the text and the logo keep to its left edge. Transforms and the outline only.
     */
    private fun apply() {
        val s = sizes
        var laid = 0 // where the panel is laid out
        var shown = 0 // where it shows
        for (i in 0 until host.childCount) {
            val col = host.getChildAt(i) as? ViewGroup ?: continue
            val lw = (col.layoutParams as LinearLayout.LayoutParams).width.coerceAtLeast(1)
            val w = panelWidth(i, at, s).coerceAtMost(lw)
            val c = (lw - w) / 2f // the clip's left inside the panel: the art's middle shows
            if (i > 0) { laid += gap; shown += gap }
            col.translationX = shown - laid - c
            col.pivotX = c + w / 2f
            (col.getTag(R.id.carouselClip) as? FloatArray)?.let { clip ->
                if (clip[0] != c || clip[1] != w.toFloat()) { clip[0] = c; clip[1] = w.toFloat(); col.invalidateOutline() }
            }
            val e = if (s.wide > s.narrow) ((w - s.narrow).toFloat() / (s.wide - s.narrow)).coerceIn(0f, 1f) else 1f
            for (k in 1..3) col.getChildAt(k)?.translationX = c // progress, title, details keep to the shown left edge
            val t = textAlpha(e)
            col.getChildAt(1)?.alpha = t // progress
            col.getChildAt(2)?.alpha = t // title
            col.getChildAt(3)?.alpha = t * 0.8f // details
            (col.getChildAt(0) as? ViewGroup)?.let { frame ->
                frame.getChildAt(2)?.alpha = (1f - e) * DIM // the narrow panels' dimming
                frame.getChildAt(3)?.alpha = 1f - e // the narrow panel's mark
                frame.getChildAt(4)?.let { it.alpha = e; it.translationX = c } // the wide panel's logo
            }
            laid += lw
            shown += w
        }
        scroll.scrollTo(carouselScroll(at, host.childCount, s, gap, box), 0)
        dots.count = row.watchList.size
        dots.mid = minOf(box, (row.watchList.size - 1).coerceAtLeast(0) * (s.narrow + gap) + s.wide) / 2f // under the panels
        dots.spot = dotSpot(at, row.watchList.size)
        dots.invalidate()
    }

    /** One panel: the poster frame (art, fade, marks) with progress, title and details over its bottom. */
    internal fun panel(p: Prog, index: Int): View {
        with(a) {
            val radius = dp(look.shape.cardRadius).toFloat()
            val col = FrameLayout(this).apply {
                clipChildren = false
                layoutParams = LinearLayout.LayoutParams(panelWidth(index, selected.toFloat(), sizes), sizes.height).apply { if (index > 0) marginStart = gap }
                // The shown part, [left, width]: apply() moves it while the panel keeps its layout.
                val clip = floatArrayOf(0f, -1f)
                setTag(R.id.carouselClip, clip)
                outlineProvider = object : ViewOutlineProvider() {
                    override fun getOutline(view: View, outline: Outline) {
                        val l = clip[0].roundToInt()
                        val w = if (clip[1] < 0) view.width else clip[1].roundToInt()
                        outline.setRoundRect(l, 0, l + w, view.height, radius)
                    }
                }
                clipToOutline = true
            }
            val frame = FrameLayout(this)
            val title = TextView(this)
            // The frame neither lifts nor casts a raised shadow (that would draw it over its own text): the whole panel lifts
            // instead, so a selected panel that stays wide still shows when focus comes back to it.
            style(frame, dp(look.shape.cardRadius), card = false, lift = 1f, frost = false, rise = false, sheen = false, shadow = false) { focused ->
                // Capped like the tiles' growth: a big panel must not grow past the gap or the scroller's focus room.
                val lift = if (focused) focusGrow(look.focus.lift.coerceAtMost(1.05f), gap.toFloat(), col.width.toFloat().coerceAtLeast(1f),
                    minOf(scroll.paddingLeft, scroll.paddingRight).toFloat()) else 1f
                col.animate().scaleX(lift).scaleY(lift).setDuration(look.focus.duration).setInterpolator(DECELERATE).start()
                title.isSelected = focused
                title.ellipsize = if (focused) TextUtils.TruncateAt.MARQUEE else TextUtils.TruncateAt.END
                if (focused) {
                    row.lastCard = frame
                    val i = host.indexOfChild(col)
                    row.addCardsTo(i + CARDS_AHEAD)
                    select(i)
                }
            }
            frame.addView(ImageView(this).apply {
                scaleType = ImageView.ScaleType.CENTER_CROP
                setBackgroundColor(MainActivity.DARK_SURFACE)
            }, MATCH_PARENT, MATCH_PARENT)
            // A subtle fade inside the art, under the text and marks only.
            frame.addView(View(this).apply {
                background = GradientDrawable(GradientDrawable.Orientation.BOTTOM_TOP, intArrayOf(0x99000000.toInt(), 0x33000000, 0, 0))
            }, MATCH_PARENT, MATCH_PARENT)
            // The narrow panels' dimming: a plain layer whose alpha follows the width (no colour filter, no redraw of the art).
            frame.addView(View(this).apply { setBackgroundColor(Color.BLACK); alpha = 0f }, MATCH_PARENT, MATCH_PARENT)
            frame.addView(ImageView(this).apply { adjustViewBounds = true },
                FrameLayout.LayoutParams(WRAP_CONTENT, dp(18), Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).apply { bottomMargin = dp(16) })
            frame.addView(ImageView(this).apply { adjustViewBounds = true },
                FrameLayout.LayoutParams(WRAP_CONTENT, dp(24), Gravity.TOP or Gravity.START).apply { topMargin = dp(18); marginStart = dp(18) })
            frame.setOnClickListener { (frame.getTag(R.id.watchRow) as? Prog)?.let { row.open(it) } }
            col.addView(frame, MATCH_PARENT, MATCH_PARENT)
            fun over(bottom: Int, h: Int = WRAP_CONTENT) = FrameLayout.LayoutParams(MATCH_PARENT, h, Gravity.BOTTOM).apply {
                marginStart = dp(18); marginEnd = dp(18); bottomMargin = dp(bottom)
            }
            col.addView(ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
                max = 100
                progressDrawable = row.progressBarDrawable(Color.WHITE)
            }, over(18, dp(3)))
            col.addView(title.apply {
                textSize = 20f
                typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                isSingleLine = true
                ellipsize = TextUtils.TruncateAt.END
                marqueeRepeatLimit = -1
                onArt(this)
            }, over(52))
            col.addView(TextView(this).apply {
                textSize = 14f
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                onArt(this)
            }, over(30))
            row.bindCard(col, p)
            return col
        }
    }

    /** Called by [WatchRow.bindCard] after it filled a panel: the marks on the art, white text, no mark on the details line. */
    internal fun bind(col: ViewGroup, p: Prog) {
        val frame = col.getChildAt(0) as ViewGroup
        (frame.getChildAt(3) as ImageView).setImageDrawable(mark(p.pkg, mono = true))
        (frame.getChildAt(4) as ImageView).setImageDrawable(mark(p.pkg))
        (col.getChildAt(3) as TextView).setCompoundDrawablesRelative(null, null, null, null) // the logo is on the art
    }

    /** The show's source mark, white unless the user wants brand colours ([mono]: always white) or it is the app's own icon. */
    private fun mark(pkg: String?, mono: Boolean = false) = row.sourceIcon(pkg)?.apply {
        if (LOGOS[pkg]?.second == false) { if (mono || !(row.cwColour() && BRAND_COLOURS[pkg] != null)) setTint(Color.WHITE) }
        else if (mono) colorFilter = MainActivity.GREYSCALE
    }

    private fun onArt(v: TextView) {
        v.setTextColor(Color.WHITE)
        v.setShadowLayer(a.dp(3).toFloat(), 0f, a.dp(1).toFloat(), 0x80000000.toInt())
    }

    /** Up to [DOTS] dots under the row with an indicator that slides with the selection; nothing for one show. */
    internal class Dots(ctx: Context) : View(ctx) {
        var count = 0
        var spot = 0f
        var mid = 0f
        var ink = Color.WHITE
            set(v) { field = v; invalidate() }
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

        override fun onDraw(c: Canvas) {
            val n = minOf(count, DOTS)
            if (n < 2) return
            val r = context.dp(3).toFloat()
            val step = context.dp(14).toFloat()
            val pill = context.dp(9).toFloat() // half the indicator's length
            val x0 = mid - (n - 1) * step / 2f
            val cy = height / 2f
            paint.color = ink
            paint.alpha = 140
            for (i in 0 until n) c.drawCircle(x0 + i * step, cy, r, paint)
            paint.alpha = 255
            val x = x0 + spot * step
            c.drawRoundRect(x - pill, cy - r, x + pill, cy + r, r, r, paint)
        }
    }
}
