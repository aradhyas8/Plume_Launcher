package dev.plume.allapps

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Rect
import android.graphics.drawable.GradientDrawable
import android.util.AttributeSet
import android.util.LruCache
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import dev.plume.HomeOverride
import dev.plume.MainActivity
import dev.plume.MainActivity.Companion.EASE
import dev.plume.R
import dev.plume.home.App
import dev.plume.home.launch
import dev.plume.ui.pill
import dev.plume.ui.label
import dev.plume.ui.decode
import dev.plume.home.style
import dev.plume.ui.dp

/** Recent apps: scale of the windows beside the selected one. */
internal const val SIDE_WINDOW = 0.78f

/** Focus changes center windows explicitly instead of letting the scroller jump to their edges. */
class RecentWindowStrip(context: Context, attrs: AttributeSet?) : HorizontalScrollView(context, attrs) {
    override fun computeScrollDeltaToGetChildRectOnScreen(rect: Rect): Int = 0
}

/**
 * Recent apps' strip of windows: one frosted window per app, where the strip is and its glide, and the window art.
 * [open] says whether Recent apps is still on screen when a late callback runs. Views are looked up on first use.
 */
internal class RecentWindows(private val a: MainActivity, private val open: () -> Boolean) {
    private val strip by lazy { a.findViewById<RecentWindowStrip>(R.id.recentWindows) }
    val row by lazy { a.findViewById<LinearLayout>(R.id.recentWindowRow) }

    /** Recent apps' full-size Continue Watching art, apart so it never pushes the row's posters out. */
    private val art = object : LruCache<String, Bitmap>(6 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount
    }

    /** Where the strip is, in windows from the first (fractional while it moves); see [place]. */
    private var at = 0f
    private var motion: ValueAnimator? = null

    /** Empty the strip and hide it. */
    fun hide() {
        row.removeAllViews()
        strip.visibility = View.GONE
    }

    /** Empty the strip. */
    fun clear() = row.removeAllViews()

    /** The packages of the windows, in order. */
    fun packages() = (0 until row.childCount).mapNotNull { (row.getChildAt(it) as ViewGroup).getChildAt(0).tag as? String }

    /** The index of the window [v], or -1. */
    fun indexOf(v: View) = (0 until row.childCount).indexOfFirst { (row.getChildAt(it) as ViewGroup).getChildAt(0) === v }

    /**
     * The windows for [list], starting at [focus] without motion. [opening]: they settle in from slightly smaller,
     * as Plume's sheets do. [clear] is the Clear all button above them; [onRemove] gets a window's card, package and index.
     */
    fun show(list: List<App>, focus: String?, opening: Boolean, clear: View, onRemove: (View, String, Int) -> Unit) {
        strip.visibility = if (list.isEmpty()) View.GONE else View.VISIBLE
        build(list, focus, clear, onRemove)
        if (opening) strip.apply {
            val animate = a.homeApps.animationsOn() && ValueAnimator.areAnimatorsEnabled()
            alpha = if (animate) 0f else 1f
            scaleX = if (animate) 0.94f else 1f
            scaleY = scaleX
            animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(if (animate) 220 else 0).setInterpolator(EASE).start()
        }
    }

    /** Back: the windows shrink away, then [done] runs. */
    fun leave(done: () -> Unit) {
        strip.animate().alpha(0f).scaleX(0.94f).scaleY(0.94f).setDuration(150).setInterpolator(EASE)
            .withEndAction { strip.alpha = 1f; strip.scaleX = 1f; strip.scaleY = 1f; done() }.start()
    }

    /**
     * What a window shows under its title bar: the app's last screen, else its Continue Watching art, else its banner
     * (never stretched past its own size) or icon. Rounded inside the frosted frame, like a window on a pane.
     */
    private fun content(app: App, picture: Bitmap?, uri: String?, wide: Int): View = FrameLayout(a).apply {
        val inner = a.dp(8).toFloat()
        background = GradientDrawable().apply { cornerRadius = inner; setColor(0x26000000) }
        clipToOutline = true
        val image = ImageView(a).apply { importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO }
        if (picture == null && uri == null) {
            val banner = a.homeApps.appBanner(app)?.takeIf { it.intrinsicWidth >= a.dp(120) }
            image.setImageDrawable(banner ?: app.icon)
            image.scaleType = ImageView.ScaleType.FIT_CENTER
            val w = banner?.let { minOf(it.intrinsicWidth, wide / 2) } ?: a.dp(88)
            val h = banner?.let { w * it.intrinsicHeight / maxOf(1, it.intrinsicWidth) } ?: a.dp(88)
            addView(image, FrameLayout.LayoutParams(w, h, Gravity.CENTER))
            return@apply
        }
        image.scaleType = ImageView.ScaleType.CENTER_CROP
        addView(image, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        if (picture != null) return@apply image.setImageBitmap(picture)
        // The window is ~4x a card's width: the card's small RGB_565 poster would be stretched soft and banded.
        val key = "window|$uri"
        image.tag = key
        art.get(key)?.let { return@apply image.setImageBitmap(it) }
        a.posterIo.execute {
            val bmp = try { a.decode(uri!!, wide, Bitmap.Config.ARGB_8888) } catch (e: Exception) { null } ?: return@execute
            art.put(key, bmp)
            a.ui.post { if (image.tag == key) image.setImageBitmap(bmp) }
        }
    }

    /**
     * One position drives the whole strip, so the scroll, each window's size and its pull toward the centre move
     * as one piece: [to] 2.5 is halfway between the third and fourth window.
     */
    private fun place(to: Float, width: Int, gap: Int) {
        at = to
        val rtl = strip.layoutDirection == View.LAYOUT_DIRECTION_RTL
        val count = row.childCount
        strip.scrollTo(((if (rtl) count - 1 - to else to) * (width + gap)).toInt(), 0)
        for (i in 0 until count) {
            val d = i - to
            val far = kotlin.math.abs(d)
            val shrink = width * (1 - SIDE_WINDOW)
            // Smaller side windows leave a hole: pull each one in so every visible gap stays [gap] wide.
            val pull = shrink * (if (far < 1) far / 2 else far - 0.5f)
            row.getChildAt(i).apply {
                val size = 1 - (1 - SIDE_WINDOW) * minOf(far, 1f)
                scaleX = size
                scaleY = size
                translationX = if ((d > 0) != rtl) -pull else pull
            }
        }
    }

    /** Glide the strip to window [to] from wherever it is now; a new press takes over mid-way, with no jump. */
    private fun move(to: Int, width: Int, gap: Int) {
        motion?.cancel()
        val from = at
        if (from == to.toFloat()) return place(from, width, gap)
        if (!a.homeApps.animationsOn() || !ValueAnimator.areAnimatorsEnabled()) return place(to.toFloat(), width, gap)
        a.glass.kick(400) // the frost follows the windows while they move
        motion = ValueAnimator.ofFloat(from, to.toFloat()).apply {
            duration = 300
            interpolator = EASE
            addUpdateListener { place(it.animatedValue as Float, width, gap) }
            start()
        }
    }

    /**
     * Recent apps: one frosted window per app, in the home row's tile style (glass or rim card, the same rise on
     * focus). A title bar with the app's own icon and name sits on the pane; under it, inset and rounded, the app's
     * last screen, its Continue Watching art, or its banner or icon. The selected window sits in the centre, the
     * others smaller beside it. Under the selected window: Remove.
     */
    private fun build(list: List<App>, focus: String?, clear: View, onRemove: (View, String, Int) -> Unit) {
        val allApps = a.allApps
        val containerWidth = allApps.width.takeIf { it > 0 } ?: a.window.decorView.width.takeIf { it > 0 }
            ?: a.resources.displayMetrics.widthPixels
        val containerHeight = allApps.height.takeIf { it > 0 } ?: a.window.decorView.height.takeIf { it > 0 }
            ?: a.resources.displayMetrics.heightPixels
        val width = minOf(containerWidth * 45 / 100, containerHeight * 4 / 5)
        val inset = a.dp(8)
        val bar = a.dp(44)
        val height = bar + (width - inset * 2) * 9 / 16 + inset
        val gap = a.dp(a.look.space.gridGap)
        val edge = (containerWidth - width) / 2
        row.setPadding(edge, a.dp(16), edge, a.dp(8))
        motion?.cancel()
        val previews = a.prefs.getBoolean(HomeOverride.RECENT_PREVIEWS, false)
        for ((index, app) in list.withIndex()) {
            val preview = if (previews) RecentPreviews.get(a, app.pkg) else null
            val image = a.homeCards.watchList.firstOrNull { it.pkg == app.pkg }?.image?.takeIf { preview == null }
            val window = LinearLayout(a).apply {
                orientation = LinearLayout.VERTICAL
                addView(LinearLayout(a).apply {
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(a.dp(14), 0, a.dp(14), 0)
                    addView(ImageView(a).apply {
                        setImageDrawable(app.icon.constantState?.newDrawable(resources) ?: app.icon)
                        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
                    }, LinearLayout.LayoutParams(a.dp(24), a.dp(24)))
                    addView(a.label(app.label, 15f, a.look).apply {
                        setPaddingRelative(a.dp(10), 0, 0, 0)
                        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
                    }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
                }, LinearLayout.LayoutParams(MATCH_PARENT, bar))
                addView(content(app, preview, image, width), LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f).apply {
                    setMargins(inset, 0, inset, inset)
                })
                a.style(this, a.dp(14), card = true)
                setOnClickListener { a.launch(app) }
            }
            window.id = View.generateViewId()
            window.tag = app.pkg
            window.contentDescription = app.label
            // No system shadow: through a see-through pane this large, its corner-to-corner shape shows as a dark X.
            // The glass draws its own shade along the bottom rim (see GlassLayer.light).
            window.elevation = 0f
            window.nextFocusUpId = clear.id
            val card = LinearLayout(a).apply {
                orientation = LinearLayout.VERTICAL
                clipChildren = false
            }
            val actions = LinearLayout(a).apply {
                gravity = Gravity.CENTER
                alpha = 0f
            }
            // No Resume: OK on the window already returns to the app where it was left.
            val buttons = listOf(a.pill(a.getString(R.string.recent_remove)) { onRemove(card, app.pkg, index) })
            for ((i, b) in buttons.withIndex()) {
                actions.addView(b, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    if (i > 0) marginStart = a.dp(12)
                })
                b.nextFocusUpId = window.id
                b.nextFocusDownId = b.id
            }
            buttons.first().nextFocusLeftId = buttons.first().id
            buttons.last().nextFocusRightId = buttons.last().id
            window.nextFocusDownId = buttons.first().id
            card.addView(window, LinearLayout.LayoutParams(MATCH_PARENT, height))
            card.addView(actions, LinearLayout.LayoutParams(MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = a.dp(16) })
            // The buttons show while the window or one of them has focus.
            val showActions = Runnable {
                val on = window.isFocused || buttons.any { it.isFocused }
                actions.animate().alpha(if (on) 1f else 0f).setDuration(160).start()
            }
            for (b in buttons) {
                val pillFocus = b.onFocusChangeListener
                b.setOnFocusChangeListener { v, focused -> pillFocus?.onFocusChange(v, focused); v.post(showActions) }
            }
            val tileFocus = window.onFocusChangeListener // the tile's own rise (see style)
            window.setOnFocusChangeListener { v, focused ->
                tileFocus?.onFocusChange(v, focused)
                v.animate().translationZ(0f).setDuration(0).start() // keeps the tile's rise, drops its shadow lift
                v.post(showActions)
                if (focused) {
                    clear.nextFocusDownId = window.id
                    move(index, width, gap)
                }
            }
            row.addView(card, LinearLayout.LayoutParams(width, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                if (index > 0) marginStart = gap
            })
        }
        // Start where focus will land (see RecentApps.open), without motion; the scroll waits for layout.
        val start = list.indexOfFirst { it.pkg == focus }.coerceAtLeast(0)
        place(start.toFloat(), width, gap)
        strip.post { if (open()) place(at, width, gap) }
    }
}
