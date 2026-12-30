package dev.plume.cue

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Outline
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.ClipDrawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.text.TextUtils
import android.util.AttributeSet
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import dev.plume.R
import kotlin.math.abs
import kotlin.math.roundToInt

/** All of Cue's colours and shared sizes. */
internal object CueLook {
    const val WHITE = 0xFFFFFFFF.toInt()
    const val DIM = 0xCCFFFFFF.toInt()
    const val SLATE = 0xFF39414F.toInt()
    const val GAME = 0xFF1B1F26.toInt()
    const val TIMER = 0xFF8A4B00.toInt()
    const val TIMER_FILL = 0xFFC46A00.toInt()
    const val REST_TIMER = 0xFFAD5A00.toInt()
    const val REST_DRAIN = 0xFF7A4000.toInt()
    const val BUTTON = 0x40000000
    const val FOCUS_INK = 0xFF111214.toInt()
    const val NOTE = 0x1FFFFFFF
    const val CAPSULE = 0xFF0B0D10.toInt()
    const val SHADOW = 6
    const val REST_H = 40
    const val CARD_H = 144
    const val WIDE = 420
    const val RIGHT = 18
    const val TOP = 14
    const val OVERLAY_TOP = 24
    const val OVERLAY_MARGIN = 12
}

private val MEDIUM = Typeface.create("sans-serif-medium", Typeface.NORMAL)
private val REGULAR = Typeface.create("sans-serif", Typeface.NORMAL)
private val LIGHT = Typeface.create("sans-serif-light", Typeface.NORMAL)

private class Look(
    val surface: Int, val fill: Int? = null,
    val art: Int, val radius: Int, val inset: Int, val top: Int, val gap: Int,
    val title: Float, val face: Typeface, val spacing: Float = 0f,
    val restWidth: Int = 0, val minWidth: Int = 0,
    val padStart: Int = 0, val padTop: Int = 0, val padEnd: Int = CueLook.RIGHT,
    val artistTop: Int = 4, val moreTop: Int = 4, val capsule: Boolean = false, val titleEnd: Int = 0,
)

/** The one place a kind picks its surface, picture and type. */
private fun look(item: CueItem, open: Boolean, cover: Boolean, tone: Int?): Look = when (item.kind) {
    CueKind.MEDIA, CueKind.MEDIA_PAUSED -> when {
        cover && open -> Look(tone ?: CueLook.SLATE, null, -1, 0, 0, 0, 20, 20f, MEDIUM, padTop = CueLook.TOP, titleEnd = 24)
        cover -> Look(tone ?: CueLook.SLATE, null, 40, 0, 0, 0, 10, 15f, MEDIUM, padEnd = 0)
        open -> Look(CueLook.SLATE, null, 72, 16, 20, CueLook.TOP, 14, 20f, MEDIUM, padTop = CueLook.TOP, titleEnd = 24)
        else -> Look(CueLook.SLATE, null, 28, 8, 6, 0, 10, 15f, MEDIUM, padEnd = 0)
    }
    CueKind.TIMER, CueKind.STOPWATCH -> if (open)
        Look(CueLook.TIMER, CueLook.TIMER_FILL, 0, 0, 0, 0, 0, 62f, LIGHT, -1.5f / 62f, padStart = 22, padTop = 11, padEnd = 22, moreTop = 7)
    else Look(CueLook.REST_DRAIN, CueLook.REST_TIMER, 20, 0, 14, 0, 10, 17f, MEDIUM, minWidth = 118, padEnd = 16)
    CueKind.TIMER_DONE -> if (open)
        Look(CueLook.TIMER_FILL, null, 0, 0, 0, 0, 0, 50f, LIGHT, -1f / 50f, padStart = 22, padTop = 16, padEnd = 22, moreTop = 10)
    else Look(CueLook.REST_TIMER, null, 20, 0, 14, 0, 10, 15f, MEDIUM, minWidth = 156, padEnd = 16)
    CueKind.SPORTS, CueKind.SPORTS_LIVE -> if (open)
        Look(CueLook.GAME, null, 80, 0, 20, 24, 8, 48f, MEDIUM, padTop = 28, artistTop = 16,
            capsule = item.leftScore != null && item.rightScore != null)
    else Look(CueLook.GAME, null, 28, 0, 12, 0, 6, 18f, MEDIUM, restWidth = 244, padEnd = 0)
    else -> if (open) Look(CueLook.SLATE, null, 64, 14, 20, CueLook.TOP, 16, 20f, MEDIUM, padTop = CueLook.TOP)
    else Look(CueLook.SLATE, null, 32, 8, 4, 0, 8, 15f, MEDIUM, padEnd = 16)
}

private fun View.dp(v: Int) = (v * resources.displayMetrics.density).toInt()

private fun View.vis(show: Boolean) {
    val want = if (show) View.VISIBLE else View.GONE
    if (visibility != want) visibility = want
}

private fun TextView.cueText(text: String, size: Float, color: Int, face: Typeface, gravity: Int = Gravity.START) {
    if (this.text.toString() != text) this.text = text
    val px = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, size, resources.displayMetrics)
    if (abs(textSize - px) > 0.5f) setTextSize(TypedValue.COMPLEX_UNIT_SP, size)
    if (currentTextColor != color) setTextColor(color)
    if (typeface !== face) typeface = face
    if (this.gravity != gravity) this.gravity = gravity
}

private fun ImageView.roundClip(radius: Int) {
    val r = dp(radius).toFloat()
    outlineProvider = object : ViewOutlineProvider() {
        override fun getOutline(v: View, o: Outline) = o.setRoundRect(0, 0, v.width, v.height, r)
    }
    clipToOutline = true
}

private fun ImageView.tile(size: Int, radius: Int, icon: Int, white: Boolean) {
    background = GradientDrawable().apply { cornerRadius = dp(radius).toFloat(); setColor(CueLook.NOTE) }
    clipToOutline = false
    outlineProvider = null
    setImageResource(icon)
    if (white) setColorFilter(CueLook.WHITE) else clearColorFilter()
    scaleType = ImageView.ScaleType.FIT_CENTER
    val p = dp(size / 4)
    setPadding(p, p, p, p)
}

private class State {
    var surface = 0
    var fill: Int? = null
    var radius = 0
    var clip: ClipDrawable? = null
    var key: String? = null
    var kind: CueKind? = null
    var open = false
    var picture: Bitmap? = null
    var picture2: Bitmap? = null
    var photo: Bitmap? = null
    var actions: List<CueAction>? = null
    var tone: Int? = null
    var cover = false
    var bar = false
    var px = -1
    var icon = 0
    var mono = false
    var capsule = false
}

/** Sizes for [open] (the tile) or the pill at rest. */
private fun cueShape(root: ViewGroup, open: Boolean, look: Look) = with(root) {
    val top = findViewById<LinearLayout>(R.id.cueTop)
    val art = findViewById<ImageView>(R.id.cueArt)
    val text = findViewById<LinearLayout>(R.id.cueText)
    val title = findViewById<TextView>(R.id.cueTitle)
    val artist = findViewById<TextView>(R.id.cueArtist)
    val more = findViewById<View>(R.id.cueMore)
    val actions = findViewById<View>(R.id.cueActions)
    val art2 = findViewById<ImageView>(R.id.cueArt2)
    val app = findViewById<ImageView>(R.id.cueApp)
    val W = if (open) (layoutParams?.width?.takeIf { it > 0 } ?: dp(CueLook.WIDE)) else 0
    (top.layoutParams as LinearLayout.LayoutParams).apply {
        width = when { !open && look.restWidth > 0 -> dp(look.restWidth); open -> ViewGroup.LayoutParams.MATCH_PARENT; else -> ViewGroup.LayoutParams.WRAP_CONTENT }
        height = dp(if (open) CueLook.CARD_H else CueLook.REST_H)
    }
    top.gravity = if (open) Gravity.TOP else Gravity.CENTER_VERTICAL
    top.minimumWidth = dp(look.minWidth)
    val aw = if (look.art < 0) minOf(dp(144), (W - dp(214)).coerceAtLeast(0)) else dp(look.art)
    val ah = if (look.art < 0) ViewGroup.LayoutParams.MATCH_PARENT else dp(look.art)
    val artTop = dp(if (open) look.top else 0)
    (art.layoutParams as LinearLayout.LayoutParams).apply {
        width = aw; height = ah; marginStart = dp(look.inset); marginEnd = dp(look.gap); topMargin = artTop
    }
    (art2.layoutParams as LinearLayout.LayoutParams).apply {
        width = dp(if (look.art > 0) look.art else 28); height = width
        marginStart = 0; marginEnd = dp(look.inset); topMargin = artTop
    }
    (text.layoutParams as LinearLayout.LayoutParams).apply {
        width = if (open || look.restWidth > 0) 0 else ViewGroup.LayoutParams.WRAP_CONTENT
        height = if (open) ViewGroup.LayoutParams.MATCH_PARENT else ViewGroup.LayoutParams.WRAP_CONTENT
        weight = if (open || look.restWidth > 0) 1f else 0f
    }
    text.setPaddingRelative(dp(if (open) look.padStart else 0), dp(if (open) look.padTop else 0), dp(if (open) look.padEnd else 0), 0)
    (title.layoutParams as LinearLayout.LayoutParams).width = if (open) ViewGroup.LayoutParams.MATCH_PARENT else ViewGroup.LayoutParams.WRAP_CONTENT
    title.maxWidth = if (open) Int.MAX_VALUE else dp(260)
    title.setPaddingRelative(0, 0, dp(if (open) look.titleEnd else 0), 0)
    (artist.layoutParams as LinearLayout.LayoutParams).apply {
        width = if (look.capsule) dp(110) else ViewGroup.LayoutParams.WRAP_CONTENT
        height = if (look.capsule) dp(28) else ViewGroup.LayoutParams.WRAP_CONTENT
        gravity = if (look.capsule) Gravity.CENTER_HORIZONTAL else Gravity.NO_GRAVITY
        topMargin = dp(if (open) look.artistTop else 0)
    }
    (more.layoutParams as LinearLayout.LayoutParams).apply {
        width = if (open) ViewGroup.LayoutParams.MATCH_PARENT else ViewGroup.LayoutParams.WRAP_CONTENT
        topMargin = dp(if (open) look.moreTop else 0)
    }
    (actions.layoutParams as LinearLayout.LayoutParams).topMargin = dp(if (look.face === LIGHT) 0 else 6)
    (app.layoutParams as LinearLayout.LayoutParams).apply {
        width = dp(20); height = dp(20); marginStart = -dp(38); marginEnd = dp(CueLook.RIGHT); topMargin = dp(16)
    }
}

/** [item]'s text, pictures and buttons in [root], open or as the pill. */
internal fun cueBind(
    root: ViewGroup, item: CueItem, open: Boolean, picture: Bitmap?, picture2: Bitmap?,
    picked: Int, tone: Int?, bar: Boolean,
) = with(root) {
    val music = item.kind == CueKind.MEDIA || item.kind == CueKind.MEDIA_PAUSED
    val sports = item.kind == CueKind.SPORTS || item.kind == CueKind.SPORTS_LIVE
    val timerCard = item.kind == CueKind.TIMER || item.kind == CueKind.STOPWATCH || item.kind == CueKind.TIMER_DONE
    val cover = music && picture != null
    val look = look(item, open, cover, tone)
    val st = getTag(R.id.cue) as? State ?: State().also { setTag(R.id.cue, it) }
    val Wpx = if (open) (layoutParams?.width?.takeIf { it > 0 } ?: dp(CueLook.WIDE)) else 0
    var sameActions = st.actions != null && st.actions!!.size == item.actions.size
    if (sameActions) for (i in item.actions.indices) {
        val a = st.actions!![i]; val b = item.actions[i]
        if (a.icon != b.icon || a.label != b.label || a.description != b.description || a.id != b.id) { sameActions = false; break }
    }
    val full = st.key != item.key || st.kind != item.kind || st.open != open || st.picture !== picture ||
        st.picture2 !== picture2 || st.photo !== item.photo || !sameActions || st.tone != tone || st.cover != cover ||
        st.bar != bar || st.px != Wpx || st.icon != item.icon || st.mono != item.mono || st.capsule != look.capsule

    val level = look.fill?.let { ((1f - (item.progress ?: 0f).coerceIn(0f, 1f)) * 10000f).roundToInt() } ?: 10000
    val radius = if (open) CUE_ROUND_OPEN else CUE_ROUND
    if (st.surface != look.surface || st.fill != look.fill || st.radius != radius) {
        val r = dp(radius).toFloat()
        val base = GradientDrawable().apply { cornerRadius = r; setColor(look.surface) }
        val clip = look.fill?.let {
            ClipDrawable(GradientDrawable().apply { cornerRadius = r; setColor(it) }, Gravity.START, ClipDrawable.HORIZONTAL)
        }
        background = if (clip != null) LayerDrawable(arrayOf(base, clip)) else base
        outlineProvider = object : ViewOutlineProvider() {
            override fun getOutline(v: View, o: Outline) = o.setRoundRect(0, 0, v.width, v.height, r)
        }
        clipToOutline = true
        elevation = dp(CueLook.SHADOW).toFloat()
        st.surface = look.surface; st.fill = look.fill; st.radius = radius; st.clip = clip
    }
    if (look.fill != null) st.clip?.level = level

    val scores = sports && item.leftScore != null && item.rightScore != null
    val title = findViewById<TextView>(R.id.cueTitle)
    val artist = findViewById<TextView>(R.id.cueArtist)
    val more = findViewById<LinearLayout>(R.id.cueMore)
    val times = findViewById<LinearLayout>(R.id.cueTimes)
    val elapsed = findViewById<TextView>(R.id.cueElapsed)
    val left = findViewById<TextView>(R.id.cueLeft)
    val progress = findViewById<CueBar>(R.id.cueProgress)
    val actions = findViewById<LinearLayout>(R.id.cueActions)
    val eq = findViewById<EqBars>(R.id.cueEq)

    if (full) {
        cueShape(this, open, look)
        val photo = findViewById<ImageView>(R.id.cuePhoto)
        if (open && item.photo != null) {
            photo.vis(true)
            if (photo.drawable == null || photo.tag !== item.photo) { photo.setImageBitmap(item.photo); photo.tag = item.photo }
        } else {
            photo.vis(false)
            if (photo.drawable != null) { photo.setImageDrawable(null); photo.tag = null }
        }
        val art = findViewById<ImageView>(R.id.cueArt)
        val showArt = look.art != 0 && !(sports && picture == null)
        art.vis(showArt)
        if (showArt) {
            art.setPadding(0, 0, 0, 0)
            art.clearColorFilter()
            art.clipToOutline = false
            art.outlineProvider = null
            when {
                sports -> { art.background = null; art.setImageBitmap(picture); art.scaleType = ImageView.ScaleType.FIT_CENTER }
                picture != null -> {
                    art.background = null; art.setImageBitmap(picture); art.scaleType = ImageView.ScaleType.CENTER_CROP
                    if (look.radius > 0) art.roundClip(look.radius)
                }
                look.radius > 0 -> {
                    val paused = item.kind == CueKind.TIMER && item.actions.any { it.id == "toggle" && it.icon == R.drawable.ic_play }
                    val icon = when {
                        music -> R.drawable.ic_music_note
                        paused -> R.drawable.ic_pause
                        item.icon != 0 -> item.icon
                        else -> R.drawable.ic_music_note
                    }
                    art.tile(look.art, look.radius, icon, item.mono || music || item.icon == 0)
                }
                else -> {
                    val paused = item.kind == CueKind.TIMER && item.actions.any { it.id == "toggle" && it.icon == R.drawable.ic_play }
                    art.background = null
                    art.setImageResource(if (paused) R.drawable.ic_pause else if (item.icon != 0) item.icon else R.drawable.ic_music_note)
                    art.setColorFilter(CueLook.WHITE)
                    art.scaleType = ImageView.ScaleType.FIT_CENTER
                }
            }
        }
        val art2 = findViewById<ImageView>(R.id.cueArt2)
        if (sports && picture2 != null) {
            art2.vis(true)
            art2.setImageBitmap(picture2)
            art2.scaleType = ImageView.ScaleType.FIT_CENTER
            art2.background = null
        } else art2.vis(false)
        eq.vis(music && !open)
        eq.color = CueLook.WHITE
        eq.playing = item.kind == CueKind.MEDIA
        title.letterSpacing = look.spacing
        if (look.capsule) {
            artist.background = GradientDrawable().apply { cornerRadius = dp(14).toFloat(); setColor(CueLook.CAPSULE) }
        } else artist.background = null
        val showMore = open && (bar || item.actions.isNotEmpty())
        more.vis(showMore)
        times.vis(open && bar)
        actions.vis(open && item.actions.isNotEmpty())
        elapsed.vis(false)
        left.vis(open && bar && music)
        progress.color = CueLook.WHITE
        if (open) {
            (more.layoutParams as LinearLayout.LayoutParams).topMargin = dp(
                when { bar -> 4; look.face === LIGHT -> look.moreTop; else -> 22 }
            )
            if (item.actions.isNotEmpty()) buildActions(actions, item, music, timerCard, Wpx < dp(360))
        }
        st.key = item.key; st.kind = item.kind; st.open = open; st.picture = picture; st.picture2 = picture2
        st.photo = item.photo; st.actions = item.actions; st.tone = tone; st.cover = cover; st.bar = bar
        st.px = Wpx; st.icon = item.icon; st.mono = item.mono; st.capsule = look.capsule
        requestLayout()
    }

    val titleText = when {
        scores && open -> "${item.leftScore}    ${item.rightScore}"
        scores -> listOfNotNull(item.leftScore, item.clock, item.rightScore).joinToString("  ")
        !open && (item.kind == CueKind.ALERT || item.kind == CueKind.CALL) -> item.sub ?: item.title
        else -> item.title
    }
    val artistText = when {
        !open || timerCard -> ""
        scores -> item.clock.orEmpty()
        else -> item.sub.orEmpty()
    }
    title.cueText(titleText, look.title, CueLook.WHITE, look.face, if (scores) Gravity.CENTER else Gravity.START)
    artist.vis(open && artistText.isNotEmpty())
    if (artistText.isNotEmpty()) artist.cueText(artistText, 15f, if (scores) CueLook.WHITE else CueLook.DIM,
        if (scores) MEDIUM else REGULAR, if (scores) Gravity.CENTER else Gravity.START)
    if (bar && !music && item.progress != null) progress.fraction = item.progress
    if (open && item.actions.isNotEmpty()) for (i in 0 until actions.childCount) {
        val v = actions.getChildAt(i)
        val on = i == picked
        if (v.isSelected != on) {
            v.isSelected = on
            (v.background as? GradientDrawable)?.setColor(if (on) CueLook.WHITE else CueLook.BUTTON)
            (v as? ImageView)?.setColorFilter(if (on) CueLook.FOCUS_INK else CueLook.WHITE)
            (v as? TextView)?.setTextColor(if (on) CueLook.FOCUS_INK else CueLook.WHITE)
        }
    }
}

private fun buildActions(row: LinearLayout, item: CueItem, music: Boolean, timer: Boolean, narrow: Boolean) {
    row.removeAllViews()
    val h = row.context.dp(if (timer) 38 else 40)
    val pad = row.context.dp(if (narrow) 12 else if (timer) 18 else 20)
    item.actions.forEachIndexed { i, a ->
        val big = music && (a.icon == R.drawable.ic_pause || a.icon == R.drawable.ic_play)
        val v: View = if (a.icon != 0) ImageView(row.context).apply {
            setImageResource(a.icon)
            setPadding(row.context.dp(10), row.context.dp(10), row.context.dp(10), row.context.dp(10))
            scaleType = ImageView.ScaleType.FIT_CENTER
            setColorFilter(CueLook.WHITE)
            layoutParams = LinearLayout.LayoutParams(row.context.dp(if (big) 64 else 48), h)
        } else TextView(row.context).apply {
            text = a.label
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            typeface = MEDIUM
            gravity = Gravity.CENTER
            includeFontPadding = false
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            setTextColor(CueLook.WHITE)
            setPadding(pad, 0, pad, 0)
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, h)
        }
        v.background = GradientDrawable().apply { cornerRadius = h / 2f; setColor(CueLook.BUTTON) }
        v.contentDescription = a.description ?: a.label
        row.addView(v, (v.layoutParams as LinearLayout.LayoutParams).apply { if (i > 0) marginStart = row.context.dp(8) })
    }
}

private fun Context.dp(v: Int) = (v * resources.displayMetrics.density).toInt()

/** Cue's progress: a rounded track with the played part filled, both in [color]. */
internal class CueBar @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) : View(context, attrs) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rect = RectF()
    var color = 0xFFFFFFFF.toInt()
        set(v) { if (field != v) { field = v; invalidate() } }
    var fraction = 0f
        set(v) { val c = v.coerceIn(0f, 1f); if (field != c) { field = c; invalidate() } }

    override fun onDraw(c: Canvas) {
        val h = height.toFloat()
        val r = h / 2
        paint.color = color and 0xFFFFFF or 0x40000000
        rect.set(0f, 0f, width.toFloat(), h)
        c.drawRoundRect(rect, r, r, paint)
        paint.color = color
        rect.right = maxOf(h, width * fraction)
        c.drawRoundRect(rect, r, r, paint)
    }
}

/**
 * Three still bars: tall and uneven while music plays, low while paused. They do not move, because a moving
 * pill made the launcher redraw about 30 times a second on a slow TV.
 */
internal class EqBars @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) : View(context, attrs) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rect = RectF()
    var color = 0xFFFFFFFF.toInt()
        set(v) { if (field != v) { field = v; invalidate() } }
    var playing = false
        set(v) { if (field != v) { field = v; invalidate() } }

    override fun onDraw(c: Canvas) {
        paint.color = color
        val w = width / 6f
        val gap = (width - 3 * w) / 2
        val heights = if (playing) PLAYING else PAUSED
        for (i in 0..2) {
            // Paused bars stay uneven: three equal dots would read as a "more" menu.
            val h = maxOf(w, height * heights[i])
            val x = i * (w + gap)
            rect.set(x, (height - h) / 2, x + w, (height + h) / 2)
            c.drawRoundRect(rect, w / 2, w / 2, paint)
        }
    }

    private companion object {
        val PLAYING = floatArrayOf(0.6f, 1f, 0.75f)
        val PAUSED = floatArrayOf(0.3f, 0.5f, 0.4f)
    }
}
