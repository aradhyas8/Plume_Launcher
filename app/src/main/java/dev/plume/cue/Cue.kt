package dev.plume.cue

import android.content.Context
import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * Cue's shared model. Each source (music, timers, alerts, sports, weather, system) turns what it knows into
 * [CueItem]s; the home screen asks every source for its items, [cueArrange] orders them, and Cue shows
 * the first in its pill and the rest in the open tile. Plain Kotlin apart from the picture types, so the
 * rules can be tested without Android.
 */

/** What an item is. A lower [rank] wins the pill; items of the same rank go newest first. */
internal enum class CueKind(val rank: Int) {
    CALL(0), TIMER_DONE(1), ALERT(2), MEDIA(4), SPORTS_LIVE(5),
    TIMER(6), STOPWATCH(6), UPDATE(7), SPORTS(8), WEATHER(9), MEDIA_PAUSED(11),
}

/**
 * A button in open Cue: a drawable [icon], or a short [label] when there is no fitting icon. [id] names it among its
 * item's buttons, so the cursor stays on it when others come, go or move. A button that changes its face but not its job
 * (Pause and Play) keeps one [id].
 */
internal class CueAction(
    val icon: Int = 0, val label: String? = null, val description: String? = null, val id: String = label ?: "$icon", val run: () -> Unit,
)

/**
 * One thing to show. Times are wall-clock milliseconds (System.currentTimeMillis()).
 * [key] is stable while the thing lasts: the same key is the same item, updated. [icon] is a drawable for the round
 * picture when there is no [image] or [imageUri]; [mono] tints it with Cue's ink. [image2Uri] is a second
 * picture shown at the end of the pill (the other team's logo). [progress] (0..1) draws the bar. [tick]: how often the
 * text changes, in ms (a timer: 1000; "Rain in 20 min": 60000; 0: never), so Cue asks again that often while it
 * is shown, and no more. Before [peekUntil] Cue opens by itself to show the item, without taking focus. After
 * [until] the item is gone.
 */
internal class CueItem(
    val key: String,
    val kind: CueKind,
    val title: String,
    val sub: String? = null,
    val icon: Int = 0,
    val mono: Boolean = true,
    val image: Bitmap? = null,
    val imageUri: String? = null,
    val image2Uri: String? = null,
    val progress: Float? = null,
    val tick: Long = 0L,
    val since: Long = 0L,
    val until: Long = Long.MAX_VALUE,
    val peekUntil: Long = 0L,
    val actions: List<CueAction> = emptyList(),
    val description: String? = null,
    val photo: Bitmap? = null, // a camera's snapshot, shown wide above the text when open
    val leftScore: String? = null,
    val rightScore: String? = null,
    val clock: String? = null,
) {
    /** What Cue shows of it: the same text and times mean nothing to redraw. */
    val shown get() = "$key|$kind|$title|$sub|$leftScore|$rightScore|$clock|$progress|$since|$until|$peekUntil"
}

/** The items still current at [now] (and an alert someone has open), the pill's first: lowest rank, then newest. */
internal fun cueArrange(items: List<CueItem>, now: Long): List<CueItem> =
    items.filter { now < it.until || it.key == CueAlerts.held }.sortedWith(compareBy<CueItem> { it.kind.rank }.thenByDescending { it.since })

/** The item Cue opens by itself for at [now], if any: the newest one still peeking. */
internal fun cuePeek(items: List<CueItem>, now: Long): CueItem? =
    items.filter { now < it.peekUntil && now < it.until }.maxByOrNull { it.since }

/** "4:05", "1:02:03", whole seconds. A [countdown] rounds up, so it shows 0:01 until it is really over; a stopwatch rounds down. */
internal fun cueClock(ms: Long, countdown: Boolean = true): String {
    val s = (ms.coerceAtLeast(0L) + if (countdown) 999 else 0) / 1000
    return if (s >= 3600) "%d:%02d:%02d".format(s / 3600, s / 60 % 60, s % 60) else "%d:%02d".format(s / 60, s % 60)
}

/**
 * A cover's colour onto a solid surface that keeps white text at 6:1 and 80% white at 4.5:1. A grey cover stays
 * grey; a colour keeps its hue, at half or less saturation and in a dark value, darkened further if it must.
 */
internal fun cueAccent(mean: Int): Int {
    val r = (mean shr 16 and 0xFF) / 255f
    val g = (mean shr 8 and 0xFF) / 255f
    val b = (mean and 0xFF) / 255f
    val max = maxOf(r, g, b)
    val min = minOf(r, g, b)
    var l = (max + min) / 2f
    var s = 0f
    var h = 0f
    if (max != min) {
        val d = max - min
        s = if (l > 0.5f) d / (2f - max - min) else d / (max + min)
        h = when (max) {
            r -> ((g - b) / d + if (g < b) 6f else 0f)
            g -> (b - r) / d + 2f
            else -> (r - g) / d + 4f
        } / 6f
    }
    s = if (s < 0.12f) 0f else s.coerceIn(0.36f, 0.50f)
    l = l.coerceIn(0.22f, 0.34f)
    val rgb = hsl(h, s, l)
    var out = pack(rgb)
    var k = 0
    while (k < 24 && (contrast(out, 0xFFFFFFFF.toInt()) < 6.0 || contrast(out, white80(out)) < 4.5)) {
        rgb[0] *= 0.94f
        rgb[1] *= 0.94f
        rgb[2] *= 0.94f
        out = pack(rgb)
        k++
    }
    return out
}

private fun hsl(h: Float, s: Float, l: Float): FloatArray {
    val q = if (l < 0.5f) l * (1f + s) else l + s - l * s
    val p = 2f * l - q
    fun channel(t0: Float): Float {
        var t = t0
        if (t < 0f) t += 1f
        if (t > 1f) t -= 1f
        return when {
            t < 1f / 6f -> p + (q - p) * 6f * t
            t < 0.5f -> q
            t < 2f / 3f -> p + (q - p) * (2f / 3f - t) * 6f
            else -> p
        }
    }
    return floatArrayOf(channel(h + 1f / 3f), channel(h), channel(h - 1f / 3f))
}

private fun pack(rgb: FloatArray): Int =
    (0xFF shl 24) or (rgb[0].coerceIn(0f, 1f) * 255f + 0.5f).toInt().shl(16) or
        (rgb[1].coerceIn(0f, 1f) * 255f + 0.5f).toInt().shl(8) or (rgb[2].coerceIn(0f, 1f) * 255f + 0.5f).toInt()

private fun white80(surface: Int): Int {
    fun mix(c: Int) = (c * 0.2f + 255f * 0.8f + 0.5f).toInt().coerceIn(0, 255)
    return (0xFF shl 24) or (mix(surface shr 16 and 0xFF) shl 16) or (mix(surface shr 8 and 0xFF) shl 8) or mix(surface and 0xFF)
}

private fun contrast(a: Int, b: Int): Double {
    val la = luminance(a)
    val lb = luminance(b)
    return (maxOf(la, lb) + 0.05) / (minOf(la, lb) + 0.05)
}

private fun luminance(c: Int): Double {
    fun channel(v: Int): Double {
        val x = v / 255.0
        return if (x <= 0.04045) x / 12.92 else Math.pow((x + 0.055) / 1.055, 2.4)
    }
    return 0.2126 * channel(c shr 16 and 0xFF) + 0.7152 * channel(c shr 8 and 0xFF) + 0.0722 * channel(c and 0xFF)
}

/** Cue's sizes and choices, shared by its view and its settings. */
internal const val CUE_ROUND = 20 // dp; the rest pill is 40 high, so it stays a full pill
internal const val CUE_ROUND_OPEN = 26 // dp; the open card is softly round
internal const val CUE_IDLE_MS = 5 * 60_000L // paused this long, the pill steps aside
internal val CUE_TIMERS = listOf(1, 2, 3, 5, 10, 15, 20, 30, 45, 60, 90, 120) // minutes Plume settings offers
internal val CUE_RECENT = listOf(1, 5, 10, 30) // the timer icon's lengths before people start their own

/** The timer icon's lengths after a [used] timer: it comes first, a repeat is not listed twice, at most 4. */
internal fun islRecent(list: List<Int>, used: Int) = (listOf(used) + (list - used)).take(4)
internal const val CUE_ALERT_MS = 2_000L // how long an alert takes the pill, on Home and over apps ("Alert time")
internal val CUE_ALERT_TIMES = listOf(2_000L, 4_000L, 6_000L, 10_000L)
internal val CUE_IDLES = listOf(60_000L, CUE_IDLE_MS, 0L) // "Hide music when paused"; 0 is Never

/** An app's name, or null when it is gone or hidden from Plume. */
internal fun appLabel(ctx: Context, pkg: String): String? = try {
    ctx.packageManager.run { getApplicationLabel(getApplicationInfo(pkg, 0)).toString() }
} catch (e: Exception) {
    null
}

/**
 * JSON from Cue's web sources (scores, weather), on the calling thread. Only a generic User-Agent goes with
 * the request: no account, no device id.
 */
internal fun cueJson(url: String): JSONObject {
    val c = (URL(url).openConnection() as HttpURLConnection).apply {
        connectTimeout = 5000
        readTimeout = 5000
        setRequestProperty("User-Agent", "tvhome-cue")
    }
    return try {
        JSONObject(c.inputStream.use { it.readBytes().decodeToString() })
    } finally {
        c.disconnect()
    }
}

/**
 * Where sources tell the home screen that their items changed. Sources call [changed] from any thread; the home
 * screen sets [listener] while it is shown and gets the call on the main thread. [CueOverlay] hears every change too.
 */
internal object Cue {
    private val main = Handler(Looper.getMainLooper())
    @Volatile var listener: (() -> Unit)? = null

    fun changed() {
        main.post {
            listener?.invoke()
            CueOverlay.update()
        }
    }
}
