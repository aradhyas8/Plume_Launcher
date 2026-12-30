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
import android.text.SpannableString
import android.text.TextUtils
import android.text.style.RelativeSizeSpan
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
private fun look(item: CueItem, open: Boolean, cover: Boolean, scores: Boolean, wide: Boolean, tone: Int?): Look = when (item.kind) {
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
    else Look(CueLook.REST_TIMER, null, 20, 0, 14, 0, 10, 15f, MEDIUM, padEnd = 16)
    CueKind.SPORTS, CueKind.SPORTS_LIVE -> when {
        scores && open && wide -> Look(CueLook.GAME, null, 80, 0, 20, 24, 8, 40f, MEDIUM, padTop = 32, padEnd = 0, artistTop = 16, capsule = true)
        // In a narrow tile, smaller: two three-digit scores still fit between the logos at 300 dp.
        scores && open -> Look(CueLook.GAME, null, 56, 0, 20, 34, 8, 28f, MEDIUM, padTop = 38, padEnd = 0, artistTop = 16, capsule = true)
        scores -> Look(CueLook.GAME, null, 28, 0, 12, 0, 6, 18f, MEDIUM, restWidth = 244, padEnd = 0)
        // No simple score (cricket, a race): its title and detail as text between the logos.
        open -> Look(CueLook.GAME, null, 52, 0, 20, 46, 12, 20f, MEDIUM, padTop = 50, padEnd = 12)
        else -> Look(CueLook.GAME, null, 28, 0, 12, 0, 8, 15f, MEDIUM, padEnd = 12)
    }
    else -> if (open) Look(CueLook.SLATE, null, 64, 14, 20, CueLook.TOP, 16, 20f, MEDIUM, padTop = CueLook.TOP)
    else Look(CueLook.SLATE, null, 32, 8, 4, 0, 8, 15f, MEDIUM, padEnd = 16)
}

private fun View.dp(v: Int) = (v * resources.displayMetrics.density).toInt()

private fun View.vis(show: Boolean) {
    val want = if (show) View.VISIBLE else View.GONE
    if (visibility != want) visibility = want
}

private fun TextView.cueText(text: CharSequence, size: Float, color: Int, face: Typeface, gravity: Int = Gravity.START) {
    if (this.text.toString() != text.toString()) this.text = text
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

/** An icon standing in for a picture, on a soft tile; the timer's ([radius] 0) stands alone. */
private fun ImageView.tile(size: Int, radius: Int, icon: Int, white: Boolean) {
    background = if (radius == 0) null else GradientDrawable().apply { cornerRadius = dp(radius).toFloat(); setColor(CueLook.NOTE) }
    setImageResource(icon)
    if (white) setColorFilter(CueLook.WHITE)
    scaleType = ImageView.ScaleType.FIT_CENTER
    val p = if (radius == 0) 0 else dp(size / 4)
    setPadding(p, p, p, p)
}

/** What a Cue body shows now, kept on it, so a tick changes only its text, fill and bar. */
private class Shown {
    var surface: List<Any?>? = null
    var fill: ClipDrawable? = null
    var body: List<Any?>? = null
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
        marginStart = dp(if (look.capsule) look.gap else 0); marginEnd = dp(look.inset); topMargin = artTop
    }
    (text.layoutParams as LinearLayout.LayoutParams).apply {
        width = if (open || look.restWidth > 0) 0 else ViewGroup.LayoutParams.WRAP_CONTENT
        height = if (open) ViewGroup.LayoutParams.MATCH_PARENT else ViewGroup.LayoutParams.WRAP_CONTENT
        weight = if (open || look.restWidth > 0) 1f else 0f
    }
    text.setPaddingRelative(dp(if (open) look.padStart else 0), dp(if (open) look.padTop else 0), dp(look.padEnd), 0)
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
    // Set again: a start or end margin only counts once the view has resolved it for its layout direction.
    for (v in listOf(top, art, art2, text, title, artist, more, actions)) v.layoutParams = v.layoutParams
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
    val scores = sports && item.leftScore != null && item.rightScore != null
    val width = if (open) (layoutParams?.width?.takeIf { it > 0 } ?: dp(CueLook.WIDE)) else 0
    val look = look(item, open, cover, scores, width >= dp(396), tone)
    contentDescription = item.description ?: listOfNotNull(item.title, item.sub).joinToString(", ")
    val shown = getTag(R.id.cue) as? Shown ?: Shown().also { setTag(R.id.cue, it) }
    val body = listOf(item.key, item.kind, item.icon, item.mono, item.photo, picture, picture2, open, bar, scores, width) +
        item.actions.map { "${it.id}|${it.icon}|${it.label}|${it.description}" }
    val full = body != shown.body

    val surface = listOf(look.surface, look.fill, open)
    if (surface != shown.surface) {
        shown.surface = surface
        val r = dp(if (open) CUE_ROUND_OPEN else CUE_ROUND).toFloat()
        fun solid(colour: Int) = GradientDrawable().apply { cornerRadius = r; setColor(colour) }
        shown.fill = look.fill?.let { ClipDrawable(solid(it), Gravity.START, ClipDrawable.HORIZONTAL) }
        background = shown.fill?.let { LayerDrawable(arrayOf(solid(look.surface), it)) } ?: solid(look.surface)
        outlineProvider = object : ViewOutlineProvider() {
            override fun getOutline(v: View, o: Outline) = o.setRoundRect(0, 0, v.width, v.height, r)
        }
        clipToOutline = true
        elevation = dp(CueLook.SHADOW).toFloat()
    }
    shown.fill?.level = ((1f - (item.progress ?: 0f)) * 10000f).roundToInt().coerceIn(0, 10000) // progress is the time gone

    val title = findViewById<TextView>(R.id.cueTitle)
    val artist = findViewById<TextView>(R.id.cueArtist)
    val more = findViewById<LinearLayout>(R.id.cueMore)
    val times = findViewById<LinearLayout>(R.id.cueTimes)
    val left = findViewById<TextView>(R.id.cueLeft)
    val progress = findViewById<CueBar>(R.id.cueProgress)
    val actions = findViewById<LinearLayout>(R.id.cueActions)
    val eq = findViewById<EqBars>(R.id.cueEq)

    if (full) {
        shown.body = body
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
                else -> {
                    val paused = item.kind == CueKind.TIMER && item.actions.any { it.id == "toggle" && it.icon == R.drawable.ic_play }
                    val icon = if (paused) R.drawable.ic_pause else item.icon.takeIf { it != 0 && !music } ?: R.drawable.ic_music_note
                    art.tile(look.art, look.radius, icon, item.mono || music)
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
        left.vis(open && bar && music)
        progress.color = CueLook.WHITE
        if (open) {
            (more.layoutParams as LinearLayout.LayoutParams).topMargin = dp(
                when { bar -> 4; look.face === LIGHT -> look.moreTop; else -> 22 }
            )
            if (item.actions.isNotEmpty()) buildActions(actions, item, music, timerCard, width < dp(360))
        }
    }

    val titleText: CharSequence = when {
        scores && open -> "${item.leftScore}    ${item.rightScore}"
        scores -> "${item.leftScore}     ${item.clock.orEmpty()}     ${item.rightScore}".let {
            SpannableString(it).apply {
                val at = item.leftScore!!.length + 5
                setSpan(RelativeSizeSpan(0.72f), at, at + item.clock.orEmpty().length, 0)
            }
        }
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
