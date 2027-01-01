package dev.plume.home

import android.animation.TimeInterpolator
import android.animation.ValueAnimator
import android.graphics.Rect
import android.provider.Settings
import android.view.Choreographer
import android.view.View
import android.view.animation.PathInterpolator
import dev.plume.MainActivity
import dev.plume.MainActivity.Companion.DECELERATE
import dev.plume.theme.Ease
import dev.plume.theme.Edges
import dev.plume.theme.Motion
import kotlin.math.abs
import kotlin.math.exp

/** Where a view stands and how strong it is, in px. NaN: someone else moves that, leave it alone. [z]: its height, so what is drawn over what. */
internal data class Place(
    val alpha: Float = 1f, val scale: Float = 1f, val x: Float = 0f, val y: Float = 0f, val z: Float = 0f, val clip: Edges? = null,
)

/** The focus lift of Plume's own tiles: [DECELERATE] in the style's focus time. */
internal val LIFT = Motion(ease = Ease(1f / 3, 1f, 2f / 3, 1f))

/** A change without a motion of its own. */
internal val PLAIN = Motion()

/** Shows a colour. Not a Kotlin function type: that would box the number on every frame. */
internal fun interface Paints { fun set(color: Int) }

/** The most one frame counts for, in s: after a hitch things go on, they do not jump. */
private const val MAX_FRAME = .05f

// ---------- the maths, without Android ----------

/**
 * Moves value [i] of [now], at [speed], [dt] seconds nearer to [to]: a critically damped spring, solved exactly, so the frame
 * rate makes no difference. It never swings past its end: more speed than would do that is taken off.
 */
internal fun springStep(now: FloatArray, speed: FloatArray, to: FloatArray, i: Int, rate: Float, dt: Float) {
    val d = now[i] - to[i]
    val v = if (d > 0) maxOf(speed[i], -rate * d) else minOf(speed[i], -rate * d)
    val b = v + rate * d
    val e = exp(-rate * dt)
    now[i] = to[i] + (d + b * dt) * e
    speed[i] = (b - rate * (d + b * dt)) * e
}

/** [out] = the way from [from] to [to], [p] of it done. */
internal fun blend(from: FloatArray, to: FloatArray, p: Float, out: FloatArray) {
    for (i in out.indices) out[i] = from[i] + (to[i] - from[i]) * p
}

/** A few values on their way to others. [near]: how close to its end each one counts as there. */
internal abstract class Run(private val near: FloatArray) {
    val now = FloatArray(near.size)
    val to = FloatArray(near.size)
    val speed = FloatArray(near.size) // per second
    private val from = FloatArray(near.size)
    private var curve: TimeInterpolator? = null // null: a spring
    private var rate = 0f
    private var length = 0f // s
    private var at = 0f
    private var wait = 0f
    var moving = false
        private set
    var end: (() -> Unit)? = null
    var until: (() -> Boolean)? = null // asked before each frame: true ends it now, whatever is left of the way

    abstract fun show(values: FloatArray)

    /** From [now] to [to]. A spring takes the speed there is with it, unless it has to wait first. */
    fun start(curve: TimeInterpolator?, seconds: Float, rate: Float, delay: Float) {
        this.curve = curve
        this.rate = rate
        length = seconds
        wait = delay
        at = 0f
        now.copyInto(from)
        if (!moving || delay > 0) speed.fill(0f)
        moving = true
    }

    /** At its end now. */
    fun arrive() {
        moving = false
        speed.fill(0f)
        to.copyInto(now)
        show(now)
    }

    fun halt() { moving = false }

    /** One frame of [dt] s. False: it has arrived. */
    fun step(dt: Float): Boolean {
        var t = dt
        if (wait > 0) {
            wait -= dt
            if (wait > 0) return true
            t = -wait
            wait = 0f
        }
        val curve = curve
        var there = true
        if (curve != null) {
            at += t
            there = at >= length
            if (!there) {
                now.copyInto(speed)
                blend(from, to, curve.getInterpolation(at / length), now)
                for (i in now.indices) speed[i] = if (t > 0) (now[i] - speed[i]) / t else 0f // a spring that takes over goes on with it
            }
        } else for (i in now.indices) {
            springStep(now, speed, to, i, rate, t)
            if (abs(now[i] - to[i]) > near[i] || abs(speed[i]) / 60 > near[i]) there = false
        }
        if (there || until?.invoke() == true) arrive() else show(now)
        return moving
    }

    /** True when there is no way to go. */
    fun there(): Boolean {
        for (i in now.indices) if (abs(now[i] - to[i]) > 0f) return false // NaN is there
        return true
    }
}

// ---------- on screen ----------

private const val ALPHA = 0
private const val SCALE = 1
private const val X = 2
private const val Y = 3
private const val Z = 4
private const val TOP = 5
private const val START = 6
private const val BOTTOM = 7
private const val END = 8
private val PLACE_NEAR = floatArrayOf(.004f, .0005f, .5f, .5f, .5f, .0005f, .0005f, .0005f, .0005f)
private val COLOR_NEAR = FloatArray(4) { .5f }

/** A view that moves, or stands clipped: a clip is a part of its size, so it is set again when that changes. */
private class Walk(val v: View) : Run(PLACE_NEAR), View.OnLayoutChangeListener {
    var goal: Place? = null
    private var clips = false
    private val box = Rect()

    /** Where the view is, when nothing here moved it last. */
    fun read() {
        now[ALPHA] = v.alpha
        now[SCALE] = v.scaleX
        now[X] = v.translationX
        now[Y] = v.translationY
        now[Z] = v.translationZ
    }

    fun aim(p: Place) {
        goal = p
        to[ALPHA] = p.alpha
        to[SCALE] = p.scale
        to[X] = p.x
        to[Y] = p.y
        to[Z] = p.z
        to[TOP] = p.clip?.top ?: 0f
        to[START] = p.clip?.start ?: 0f
        to[BOTTOM] = p.clip?.bottom ?: 0f
        to[END] = p.clip?.end ?: 0f
        for (i in ALPHA..Z) if (to[i].isNaN() || now[i].isNaN()) now[i] = to[i]
        if (p.clip != null && !clips) {
            clips = true
            v.addOnLayoutChangeListener(this)
        }
    }

    override fun show(values: FloatArray) {
        if (!values[ALPHA].isNaN()) v.alpha = values[ALPHA].coerceIn(0f, 1f) // a curve may go past its end
        if (!values[SCALE].isNaN()) {
            v.scaleX = values[SCALE]
            v.scaleY = values[SCALE]
        }
        if (!values[X].isNaN()) v.translationX = values[X]
        if (!values[Y].isNaN()) v.translationY = values[Y]
        if (!values[Z].isNaN()) v.translationZ = values[Z]
        if (clips) clip(values)
    }

    private fun clip(values: FloatArray) {
        val rtl = v.layoutDirection == View.LAYOUT_DIRECTION_RTL
        box.set((v.width * values[if (rtl) END else START]).toInt(), (v.height * values[TOP]).toInt(),
            v.width - (v.width * values[if (rtl) START else END]).toInt(), v.height - (v.height * values[BOTTOM]).toInt())
        v.clipBounds = box // the view keeps a copy
    }

    /** No longer moving. False: it still stands clipped, so it has to be kept. */
    fun rest(): Boolean {
        if (goal?.clip != null) return false
        unclip()
        return true
    }

    fun unclip() {
        if (!clips) return
        clips = false
        v.removeOnLayoutChangeListener(this)
        v.clipBounds = null
    }

    override fun onLayoutChange(view: View, l: Int, t: Int, r: Int, b: Int, ol: Int, ot: Int, or: Int, ob: Int) {
        if (r - l != or - ol || b - t != ob - ot) clip(now)
    }
}

/** A colour that changes, as its four channels. */
private class Tint : Run(COLOR_NEAR) {
    var goal = 0
    lateinit var paints: Paints

    fun read(color: Int) = split(color, now)

    fun aim(color: Int) {
        goal = color
        split(color, to)
    }

    private fun split(color: Int, into: FloatArray) { for (i in 0..3) into[i] = (color ushr (24 - 8 * i) and 0xFF).toFloat() }

    override fun show(values: FloatArray) {
        var color = 0
        for (i in 0..3) color = color shl 8 or (values[i] + .5f).toInt().coerceIn(0, 255)
        paints.set(color)
    }
}

/**
 * Moves the views of a theme, all of them on one frame callback, which runs only while something moves. A new end for a view
 * replaces the one it was going to: it goes on from where it is.
 */
internal class Mover(private val a: MainActivity) : Choreographer.FrameCallback {
    /** Home is shown. While it is not, every change is at once. */
    var on = false
    private val walks = HashMap<View, Walk>() // what moves or is clipped
    private val tints = HashMap<View, Tint>() // what changes colour
    private val runs = ArrayList<Run>()
    private val done = ArrayList<Run>()
    private val curves = hashMapOf<Ease, TimeInterpolator>(LIFT.ease to DECELERATE)
    private var posted = false
    private var last = 0L // the frame before; 0: none
    private var scale = 1f // the system's animation speed

    /** Something moves or changes colour. */
    val busy get() = runs.isNotEmpty()

    fun moving(v: View) = walks[v]?.moving == true

    fun tinting(v: View) = tints[v]?.moving == true

    /**
     * Brings [v] to [to] by [rule]; null: at once. [end] runs once when it is there, and never when another move or [drop]
     * comes first. A call with the end it is going to already changes only [end]. As soon as [until]
     * is true it is there.
     */
    fun move(v: View, to: Place, rule: Motion?, end: (() -> Unit)? = null, until: (() -> Boolean)? = null) {
        val time = time(rule)
        val walk = (walks[v] ?: Walk(v)).also { it.until = until }
        if (time > 0 && walk.moving && walk.goal == to) {
            walk.end = end
            return
        }
        if (!walk.moving) walk.read()
        walk.aim(to)
        if (a.look.glass.active != null && a.glass.has { it === v }) a.glass.kick(if (time > 0) time + 100 else 0)
        if (time > 0 && !walk.there()) {
            walks[v] = walk
            return start(walk, rule!!, end)
        }
        stop(walk)
        walk.arrive()
        if (walk.rest()) walks.remove(v) else walks[v] = walk
        end?.invoke()
    }

    /** The same for a plain colour of [v], from [from], or from the one it has now when it is changing already. */
    fun color(v: View, from: Int, to: Int, rule: Motion?, paints: Paints) {
        val tint = tints[v] ?: Tint().also { it.read(from) }
        tint.paints = paints
        val time = time(rule)
        if (time > 0 && tint.moving && tint.goal == to) return tint.show(tint.now)
        tint.aim(to)
        if (time > 0 && !tint.there()) {
            tints[v] = tint
            tint.show(tint.now)
            return start(tint, rule!!, null)
        }
        dropColor(v)
        paints.set(to)
    }

    /** Everything at its end, now. */
    fun finish() {
        for (run in runs.toList()) if (run.moving) {
            runs.remove(run)
            run.arrive()
            arrived(run)
        }
        Choreographer.getInstance().removeFrameCallback(this)
        posted = false
        last = 0
    }

    /** Forgets [v], as it is. */
    fun drop(v: View) {
        walks.remove(v)?.let {
            stop(it)
            it.unclip()
        }
        dropColor(v)
    }

    fun dropColor(v: View) { tints.remove(v)?.let(::stop) }

    /** Runs [block] with every view where it is going to, for one that measures. Nothing is drawn in between. */
    fun atEnd(block: () -> Unit) {
        for (run in runs) if (run is Walk) run.show(run.to)
        block()
        for (run in runs) if (run is Walk) run.show(run.now)
    }

    override fun doFrame(ns: Long) {
        posted = false
        // Glass is drawn behind Home, not by the views: it has to follow what moves, but only that. It is as big as the screen,
        // and so is what the GPU draws again with it. Slow frames make a move last longer than its rule says (MAX_FRAME): to the last one.
        if (a.look.glass.active != null && a.glass.has { walks[it]?.moving == true }) a.glass.invalidate()
        val dt = if (last == 0L) 0f else minOf((ns - last) / 1e9f, MAX_FRAME) / scale
        last = ns
        var i = 0
        while (i < runs.size) if (runs[i].step(dt)) i++ else done += runs.removeAt(i)
        // Only now: an end may start or drop others, also one that is in here.
        for (j in done.indices) if (!done[j].moving) arrived(done[j])
        done.clear()
        if (runs.isEmpty()) last = 0 else post()
    }

    private fun post() {
        if (posted) return
        posted = true
        Choreographer.getInstance().postFrameCallback(this)
    }

    private fun start(run: Run, rule: Motion, end: (() -> Unit)?) {
        val spring = rule.spring
        val curve = if (spring != null) null else curves.getOrPut(rule.ease) { rule.ease.run { PathInterpolator(x1, y1, x2, y2) } }
        if (!run.moving) runs += run
        run.end = end
        run.start(curve, length(rule) / 1000f, spring ?: 0f, rule.delay / 1000f)
        post()
    }

    private fun stop(run: Run) {
        if (run.moving) runs.remove(run)
        run.halt()
        run.end = null
    }

    private fun arrived(run: Run) {
        if (run is Walk && walks[run.v] === run && run.rest()) walks.remove(run.v)
        if (run is Tint) tints.values.remove(run)
        val end = run.end
        run.end = null
        end?.invoke()
    }

    private fun length(rule: Motion): Long = rule.duration?.toLong() ?: a.look.focus.duration

    /** How long [rule] takes, in ms on the clock; 0: no motion now. */
    private fun time(rule: Motion?): Long {
        if (rule == null || !on) return 0
        if (runs.isEmpty()) scale = if (!ValueAnimator.areAnimatorsEnabled()) 0f
            else Settings.Global.getFloat(a.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
        // Plume's own switch leaves the focus lift alone, as it does on Plume's tiles.
        if (scale <= 0f || rule !== LIFT && !a.homeApps.animationsOn()) return 0
        val spring = rule.spring
        return ((rule.delay + if (spring != null) (10_000 / spring).toLong() else length(rule)) * scale).toLong()
    }
}
