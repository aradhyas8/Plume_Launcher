package dev.plume.home

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.Outline
import android.graphics.Typeface
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.ViewOutlineProvider
import android.view.ViewTreeObserver
import android.widget.ImageView
import android.widget.TextView
import dev.plume.MainActivity
import dev.plume.R
import dev.plume.settings.readSettings
import dev.plume.settings.settingsFor
import dev.plume.theme.Change
import dev.plume.theme.Fill
import dev.plume.theme.Motion
import dev.plume.theme.Node
import dev.plume.theme.NodeType
import dev.plume.theme.Pack
import dev.plume.theme.Template
import dev.plume.theme.Tone
import dev.plume.theme.applyTo
import dev.plume.theme.themeSettingKey
import dev.plume.ui.CLEAR
import dev.plume.ui.FittingLabel
import dev.plume.ui.dp
import dev.plume.wallpaper.glassActive
import kotlin.math.abs

/** What one list item shows and does. */
internal class ItemValues(val key: String, val name: String, val icon: Mark, val banner: (() -> Drawable?)? = null)

/** A picture and how to colour it. [mono]: takes the node's colour, or [tint] when set; else [filter] is its own (a mono style's greyscale). */
internal class Mark(val drawable: Drawable, val mono: Boolean, val tint: Int? = null, val filter: ColorFilter? = null)

/** The biggest picture file a theme may bring, in px. */
private const val MAX_PICTURE_W = 1920
private const val MAX_PICTURE_H = 1080

/** The opposite of [ink]: text on a shape that is filled with it. */
internal fun onInk(ink: Int) = if ((ink shr 8 and 0xFF) > 0x80) 0xFF111214.toInt() else Color.WHITE

/** How far a [w] x [h] picture can be halved and still cover [toW] x [toH]; 0 is a side that takes the picture's own size. */
internal fun pictureSample(w: Int, h: Int, toW: Int, toH: Int): Int {
    var sample = 1
    while ((toW > 0 || toH > 0) && w / (sample * 2) >= maxOf(toW, 1) && h / (sample * 2) >= maxOf(toH, 1)) sample *= 2
    return sample
}

/** The theme's own parts on screen. Only a theme that has some gets one. */
internal class Parts(val a: MainActivity, val pack: Pack) {
    val data: HomeData = HomeData(a, liveNames(pack.layout))
    /** Nodes with an action, in tree order; tag R.id.themePart holds the String key. */
    val controls: MutableList<View> = mutableListOf()
    /** In tree order. */
    val lists: MutableList<ItemList> = mutableListOf()

    /** The nodes of one control or one item, [view]; or all the others, with no view. */
    private class Group(val view: View?, val item: ItemValues?) {
        val nodes = ArrayList<Bound>() // in tree order, the control itself first
        var control: Bound? = null
        var focused = false
        var selected = false
        val banner by lazy(LazyThreadSafetyMode.NONE) { item?.banner?.invoke() }
    }

    /** One node with its view, and what the view shows now, so only what changed is set. */
    private class Bound(val view: View, val node: Node, val group: Group, val lifts: Boolean) {
        val part = node.part!!
        val names = part.names()
        var now: Change? = null
        var text: String? = null
        var src: String? = null
        var mark: Mark? = null
        var asset: String? = null // the picture file wanted
        var picture: String? = null // the same, with the size it was asked in
        var radius = 0
        var paint: Any? = null
        var frosted = false
        var ink: Int? = null
        var hue: Int? = null // the plain colour it has, or is changing to
        /** An item that moves itself with focus: its list's style() puts it back at rest, so it is placed each time. */
        val replaced = view === group.view && group.item != null && node.testsFocus()
        /** An item its list lifts: size and height are the list's. */
        val lifted = view === group.view && group.item != null && !node.testsFocus()
        var place = if (lifted) Place(scale = Float.NaN, y = Float.NaN) else Place()

        private val tones = (part.whens.map { it.set } + part.base).flatMap { listOf(it.color, (it.fill as? Fill.Plain)?.tone) } + part.track
        /** A shape that can be filled with ink. */
        val inkCard = node.type == NodeType.SHAPE && (Tone.Ink in tones || Tone.OnInk in tones)
        /** It has to match the ink card it is on, so both measure the same place. */
        val onCard = inkCard || Tone.OnInk in tones
        /** Its colour is measured on the wallpaper; ink is what a part has without a colour. */
        val inked = onCard || Tone.Ink in tones ||
            part.base.color == null && (node.type == NodeType.TEXT || node.type == NodeType.IMAGE || node.type == NodeType.PROGRESS)
    }

    /** When a change shows. NOW: at once. OWN: over the node's own motion, if it has one. FOCUS: that, or the style's focus time. */
    private enum class Pace { NOW, OWN, FOCUS }

    val mover = Mover(a)
    private val leaving = HashSet<View>() // on their way out: still drawn, but gone for everything else
    /** The theme's panel that is open; null: none. */
    var panel: String? = null
        private set

    private val groups = LinkedHashMap<View?, Group>()
    private val states = HashMap(pack.values)
    private var styled = false // the first look is known: before it nothing can be drawn
    private var inkQueued = false
    private var itemInk: Int? = null // a rebuilt item starts in the last one's colour, not in a flash of the theme's
    private val pictures = HashMap<String, Bitmap?>() // by file and size; null: it failed
    private val asked = HashSet<String>()

    private fun all() = groups.values.flatMap { it.nodes }

    // ---------- building ----------

    /** TEXT, IMAGE, SHAPE, PROGRESS and LIST nodes. */
    fun leaf(node: Node): View {
        val part = node.part!!
        return when (node.type) {
            NodeType.TEXT -> {
                // A long name can scroll; a time that ticks never does, so it stays the view that ticks without a layout.
                val ticks = part.names().any { it.startsWith("clock.") || it.startsWith("timer.") }
                (if (part.fit == "scroll" && !ticks) FittingLabel(a) else PartText(a)).apply {
                    typeface = when (part.face) {
                        "light" -> Typeface.create("sans-serif-light", Typeface.NORMAL)
                        "medium" -> Typeface.create("sans-serif-medium", Typeface.NORMAL)
                        "bold" -> Typeface.create("sans-serif", Typeface.BOLD)
                        else -> Typeface.create("sans-serif", Typeface.NORMAL)
                    }
                    textSize = part.size.toFloat()
                    maxLines = part.lines
                    ellipsize = TextUtils.TruncateAt.END
                    includeFontPadding = false
                    if (ticks) fontFeatureSettings = "tnum" // every digit as wide as the next
                    gravity = Gravity.CENTER_VERTICAL or when (part.align) {
                        "center" -> Gravity.CENTER_HORIZONTAL
                        "end" -> Gravity.END
                        else -> Gravity.START
                    }
                }
            }
            NodeType.IMAGE -> ImageView(a).apply { adjustViewBounds = true }
            NodeType.PROGRESS -> PartBar(a, part.shape == "ring", a.dp(part.thickness).toFloat())
            NodeType.LIST -> ItemList(a, this, node, if (node.fixedId) node.name else "#${lists.size}").also { lists += it }.view
            else -> Bare(a).apply { elevation = a.dp(part.shadow).toFloat() }
        }
    }

    /** Called from HomeBuilder for each node with a part. [owner]: the control or item it belongs to, itself included. */
    fun bind(view: View, node: Node, owner: View?, item: ItemValues?) {
        val group = groups.getOrPut(owner) { Group(owner, item) }
        val action = node.part!!.action
        // The normal lift, unless the control changes with focus itself.
        val b = Bound(view, node, group, lifts = action != null && !node.testsFocus())
        group.nodes += b
        if (item != null) b.ink = itemInk
        // One thing that fades needs no buffer to fade in. A text that scrolls fades its edges, and does.
        val part = b.part
        if ((view is PartText || view is ImageView || node.type == NodeType.SHAPE) &&
            (part.motion != null || part.enter != null || part.exit != null || part.whens.any { it.set.alpha != null })) view.forceHasOverlappingRendering(false)
        if (node.type == NodeType.IMAGE) {
            view.outlineProvider = object : ViewOutlineProvider() {
                override fun getOutline(v: View, o: Outline) {
                    o.setRoundRect(0, 0, v.width, v.height, b.radius.toFloat())
                    o.alpha = 0f // it only cuts the corners
                }
            }
        }
        if (node.type == NodeType.IMAGE || b.lifts || b.replaced) view.addOnLayoutChangeListener { _, l, t, r, bottom, ol, ot, or, ob ->
            if (r - l == or - ol && bottom - t == ob - ot) return@addOnLayoutChangeListener
            if (b.asset != null) view.post { load(b) }
            if (b.replaced && group.focused) view.post { b.now?.let { move(b, it, null) } } // after style()'s own listener
            if (b.lifts && group.focused && view !in leaving) b.now?.let { move(b, it, rule(b, Pace.FOCUS)) } // focus can land before the first layout
        }
        if (action == null) return
        group.control = b
        view.setTag(R.id.themePart, if (node.fixedId) node.name else "#${controls.size}")
        controls += view
        view.isFocusable = true
        view.setOnClickListener { a.runAction(action, view) }
        view.setOnLongClickListener { if (!a.holdFired) a.fireHold(view); true }
        view.setOnFocusChangeListener { _, _ -> focus(group, a.showsFocus(view), group.selected) }
    }

    /** Builds an item's tree, not focusable; the caller styles it and adds focus. */
    fun item(node: Node, item: ItemValues): View {
        val root = HomeBuilder.buildItem(a, node, pack.style.space, this, item)
        groups[root]?.let { update(it.nodes, Pace.NOW) }
        queueInk()
        return root
    }

    /** Re-reads the item's conditions. */
    fun itemFocus(root: View, focused: Boolean, selected: Boolean) {
        groups[root]?.let { focus(it, focused, selected) }
    }

    /** Forget the views under [root] (a list is built again). */
    fun release(root: View) {
        val gone = groups[root]?.let { listOf(it) } ?: groups.values.filter { it.view?.inside(root) == true }
        for (g in gone) {
            groups.remove(g.view)
            for (b in g.nodes) {
                mover.drop(b.view)
                leaving -= b.view
                if (b.frosted) a.glass.remove(b.view)
            }
        }
    }

    private fun View.inside(root: View): Boolean = this === root || (parent as? View)?.inside(root) == true

    // ---------- changes ----------

    fun state(name: String): String? = states[name]

    /** A plain state: update the views. A setting: save it, then recreate(). */
    fun setState(name: String, value: String) {
        val state = pack.states.firstOrNull { it.name == name } ?: return
        if (value !in state.values || states[name] == value) return
        if (state.title != null) {
            val next = settingsFor(pack.states, a.prefs.all, pack.id, name, value)
            val read = a.readSettings(pack.id, next)
            if (read.isFailure) {
                android.util.Log.w("PlumeTheme", "Setting not stored for \"${pack.id}\": ${read.exceptionOrNull()?.message}")
                return a.toast(a.getString(R.string.theme_setting_failed))
            }
            // The start value is not stored, as Plume settings does it.
            val key = themeSettingKey(pack.id, name)
            a.prefs.edit().apply { if (value == state.values.first()) remove(key) else putString(key, value) }.apply()
            return a.recreate()
        }
        states[name] = value
        update(all().filter { name in it.names }, Pace.FOCUS)
        queueInk() // what moved stands on another part of the wallpaper
    }

    /** Shows the panel [name], over Home. */
    fun openPanel(name: String) {
        panel = name
        update(all().filter { it.part.panel != null || "panel" in it.names }, Pace.FOCUS)
    }

    /** False when none was open. */
    fun closePanel(): Boolean {
        if (panel == null) return false
        panel = null
        update(all().filter { it.part.panel != null || "panel" in it.names }, Pace.FOCUS)
        return true
    }

    /** Whether [v] may have focus: it is not on its way out, and not under an open panel. */
    fun takesFocus(v: View): Boolean = v.isFocusable && v.isShown && !leaving(v) &&
        (panel == null || groups[null]?.nodes?.firstOrNull { it.part.panel == panel }?.let { v.inside(it.view) } != false)

    /** Whether [v], or a node it is in, is on its way out: still on screen, but no longer there for focus and counts. */
    fun leaving(v: View): Boolean = leaving.isNotEmpty() && (v in leaving || (v.parent as? View)?.let { leaving(it) } == true)

    /** [groups]: "clock", "weather", "timer", "network", "apps", "inputs", "controls". */
    fun changed(vararg groups: String) {
        val names = data.changed(groups)
        // A list tests `empty` on its own items: another list of the same source may change while the shared numbers do not.
        if (styled) update(all().filter { b -> b.names.any { it in names } || "empty" in b.names && b.part.source?.storedName in groups }, Pace.OWN)
    }

    /** Look, ink or glass changed: everything again. */
    fun restyle() {
        styled = true
        val all = all()
        for (b in all) b.paint = null
        update(all, Pace.NOW)
        queueInk()
    }

    /** Home shown. */
    fun start() {
        if (!styled) restyle()
        for (list in lists) list.render()
        if (data.used.any { it.endsWith(".selected") }) a.window.decorView.viewTreeObserver.addOnGlobalFocusChangeListener(picked)
        data.start()
        changed("clock", "weather", "timer", "network", "inputs", "controls")
        mover.on = true // only now: what changed while Home was hidden is there at once
    }

    /** Home hidden. */
    fun stop() {
        a.window.decorView.viewTreeObserver.removeOnGlobalFocusChangeListener(picked)
        data.stop()
        mover.on = false
        mover.finish()
    }

    /** Which app, input or control has focus, for "2 of 5". */
    private val picked = ViewTreeObserver.OnGlobalFocusChangeListener { _, now ->
        val group = now?.let(::groupOf) ?: return@OnGlobalFocusChangeListener
        data.selected[group] = (if (group == "apps") now.tag else now.getTag(R.id.themePart)) as? String ?: return@OnGlobalFocusChangeListener
        changed(group)
    }

    /** "apps", "inputs" or "controls" for an app or list item; null for anything else. */
    private fun groupOf(v: View): String? {
        val row = v.parent ?: return null
        if (row === a.homeApps.host) return "apps"
        val key = (v.getTag(R.id.themePart) as? String)?.substringBefore('|')
        return lists.firstOrNull { it.key == key && v !in controls }?.node?.part?.source?.storedName
    }

    private fun focus(group: Group, focused: Boolean, selected: Boolean) {
        if (group.focused == focused && group.selected == selected) return
        group.focused = focused
        group.selected = selected
        update(group.nodes, Pace.FOCUS)
        // The lift moves its glass, also when the list does the lift.
        if (a.look.glass.active != null && group.nodes.any { it.frosted }) a.glass.kick(a.look.focus.duration + 100)
    }

    private fun value(b: Bound, name: String): String? = when (name) {
        "focused" -> b.group.focused.toString()
        "selected" -> b.group.selected.toString()
        "empty" -> ((lists.firstOrNull { it.view === b.view }?.count ?: 0) == 0).toString() // items a theme hides do not count
        "dark" -> a.dark.toString()
        "glass" -> when (a.look.glass.active) { null -> "off"; CLEAR -> "clear"; else -> "frosted" }
        "panel" -> panel ?: "none"
        "item.name" -> b.group.item?.name
        else -> states[name] ?: data.text(name)
    }

    private fun Template.text(b: Bound) = render { value(b, it) }

    private var republishing = false

    /** An item a theme hides or shows changes the counts and places of its group: they are read again, once, so no condition can loop. */
    private fun update(nodes: List<Bound>, pace: Pace) {
        val roots = nodes.map { it.view }.filter { groups[it]?.item != null }
        val seen = roots.map { it.visibility }
        refresh(nodes, pace)
        if (republishing) return
        val moved = roots.filterIndexed { i, v -> v.visibility != seen[i] }.mapNotNull(::groupOf).toSet()
        if (moved.isEmpty()) return
        republishing = true
        try { changed(*moved.toTypedArray()) } finally { republishing = false }
    }

    private fun refresh(nodes: List<Bound>, pace: Pace) {
        val out = nodes.filter { !update(it, pace) && it.view.visibility != View.GONE }
        if (out.isEmpty()) return
        val gone = out.map { it.view }
        val rules = out.map { if (it.part.exit ?: it.part.enter == null) null else rule(it, pace, crosses = true) }
        out.forEachIndexed { i, b -> if (rules[i] != null) leaving += b.view }
        // Focus leaves before its view does, or Android puts it on whatever comes first: to the nearest control still there.
        val focus = a.currentFocus?.takeIf { f -> gone.any { f.inside(it) } }
        val at = controls.indexOfFirst { focus?.inside(it) == true }
        val moved = at >= 0 && controls.filter { c -> takesFocus(c) && gone.none { c.inside(it) } }
            .minByOrNull { abs(controls.indexOf(it) - at) }?.requestFocus() == true
        out.forEachIndexed { i, b ->
            val rule = rules[i]
            if (rule == null) {
                move(b, b.now!!, null)
                hide(b.view)
            } else if (b.view in leaving) move(b, b.now!!.with((b.part.exit ?: b.part.enter)!!), rule) { if (b.view in leaving) hide(b.view) }
        }
        if (focus != null && !moved) a.homeFallback(null)?.requestFocus()
    }

    private fun hide(v: View) {
        leaving -= v
        v.visibility = View.GONE
    }

    /** Sets what changed on [b]; false when it must not show: then [refresh] takes it away. */
    private fun update(b: Bound, pace: Pace): Boolean {
        val hidden = b.view.visibility != View.VISIBLE
        val c = b.part.whens.applyTo(b.part.base) { value(b, it) }
        b.now = c
        val there = when (b.node.type) {
            NodeType.TEXT -> text(b, c.text?.text(b))
            NodeType.IMAGE -> image(b, c.src)
            NodeType.PROGRESS -> c.value?.text(b)?.toFloatOrNull()?.also { (b.view as PartBar).share = it.coerceIn(0f, 1f) } != null
            else -> true
        }
        paint(b, if (hidden) Pace.NOW else pace)
        (b.view as? FittingLabel)?.setActive(b.group.focused)
        val control = b.group.control
        if (control == null) b.part.label?.let { b.view.contentDescription = it.text(b) }
        else if (b === control || b.node.type == NodeType.TEXT) control.view.contentDescription =
            control.part.label?.text(control) ?: b.group.nodes.firstOrNull { it.text != null }?.text
        if ((!there || c.visible == false || b.part.panel != panel && b.part.panel != null) && !hiddenByFocus(b, c)) return false
        val back = leaving.remove(b.view)
        if (hidden) {
            b.view.visibility = View.VISIBLE
            queueInk()
        }
        val enter = b.part.enter
        val rule = if (hidden && enter == null) null else rule(b, pace, crosses = hidden || back)
        if (hidden && enter != null && rule != null) move(b, c.with(enter), null)
        move(b, c, rule)
        return true
    }

    /** How a change of [b] goes; null: at once. [crosses]: it appears or leaves, by its enter or exit. */
    private fun rule(b: Bound, pace: Pace, crosses: Boolean = false): Motion? {
        // What is not on screen yet, or is just built, has nothing to come from.
        if (pace == Pace.NOW || !b.view.isShown || !b.lifts && (if (b.group.item != null) b.group.view else a.layout.root)?.isLaidOut != true) return null
        return b.part.motion ?: if (b.lifts && pace == Pace.FOCUS && !crosses) LIFT else if (crosses || pace == Pace.FOCUS) PLAIN else null
    }

    /**
     * Whether only focus, or the selection that comes with it, hides the control or item [b] that has focus. It stays then:
     * hiding it would move focus to the next one, which hides too, without end.
     */
    private fun hiddenByFocus(b: Bound, c: Change): Boolean = b.view === b.group.view && b.view.isFocused &&
        listOf("false", "true").any { selected ->
            val rest = b.part.whens.applyTo(b.part.base) { if (it == "focused") "false" else if (it == "selected") selected else value(b, it) }
            rest.visible != false && (c.visible == false || rest.text != c.text || rest.src != c.src || rest.value != c.value)
        }

    private fun text(b: Bound, next: String?): Boolean {
        if (next != null && next != b.text) (b.view as? PartText)?.show(next) ?: run { (b.view as TextView).text = next }
        b.text = next
        return next != null
    }

    /** Size, place and strength, by [rule]. */
    private fun move(b: Bound, c: Change, rule: Motion?, end: (() -> Unit)? = null) {
        val v = b.view
        val lift = b.lifts && b.group.focused && v.width > 0
        val grow = if (!lift) 1f else focusGrow(a.look.focus.lift, a.dp(a.look.space.gridGap).toFloat(), v.width.toFloat(), a.dp(BLEED_SIDE).toFloat())
        val risen = if (!lift) 0f else focusRise(v.height.toFloat(), grow, a.dp(CLASSIC_RISE).toFloat(), a.look.focus.rise, a.dp(BLEED_TOP).toFloat())
        val to = Place(c.alpha ?: 1f, if (b.lifted) Float.NaN else (c.scale ?: 1f) * grow, a.dp(c.x ?: 0).toFloat(),
            if (b.lifted) Float.NaN else a.dp(c.y ?: 0) - risen, if (lift) a.dp(14).toFloat() else 0f, c.clip)
        if (b.replaced) v.animate().cancel()
        if (to == b.place && end == null && (!b.replaced || mover.moving(v))) return // there, or on its way
        b.place = to
        mover.move(v, to, rule, end)
    }

    // ---------- colours ----------

    private fun queueInk() {
        if (inkQueued) return
        inkQueued = true
        a.layout.root?.post { // after the layout
            inkQueued = false
            fitInk(fade = false)
        }
    }

    /** Measures the wallpaper behind each node that needs it; the nodes of one control or item, or on one ink card, share one colour. */
    fun fitInk(fade: Boolean) {
        val cards = groups[null]?.nodes.orEmpty().filter { it.inkCard }.map { it.view.parent }
        val seen = HashMap<View, Int?>()
        mover.atEnd { for (b in all()) if (b.inked && b.now != null && !leaving(b.view)) {
            val own = b.group.view ?: b.view
            val card = if (b.onCard && cards.isNotEmpty()) generateSequence(own.parent) { it.parent }.firstOrNull { it in cards } else null
            val base = card as? View ?: if (b.group.view == null) (b.view.parent as? View ?: b.view) else own
            seen.getOrPut(base) { if (base.isShown && base.width > 0) a.inkBehind(listOf(base)) else null }?.let { b.ink = it }
            if (b.group.item != null) itemInk = b.ink
            if (b.view is TextView) b.paint = null // the shadow can change alone
            // A colour that a condition can change meanwhile must not still be fading, unless the node has its own motion for it.
            paint(b, if (b.part.motion != null && fade || mover.tinting(b.view)) Pace.OWN else Pace.NOW,
                fade && b.part.motion == null && b.group.view == null && b.part.whens.isEmpty())
        } }
    }

    private fun color(tone: Tone, b: Bound): Int = when (tone) {
        Tone.Ink -> b.ink ?: a.fg
        Tone.OnInk -> onInk(b.ink ?: a.fg)
        Tone.OnGlass -> a.fg
        Tone.None -> Color.TRANSPARENT
        Tone.Accent -> b.ink ?: a.fg
        is Tone.Fixed -> tone.argb
    }

    /** Shows the plain colour [to] with [paints]: over the node's own motion, else at once. */
    private fun tint(b: Bound, to: Int, pace: Pace, paints: Paints) {
        if (b.part.motion == null) return paints.set(to)
        val from = b.hue ?: to
        b.hue = to
        mover.color(b.view, from, to, rule(b, pace), paints)
    }

    /** [b] has no plain colour now: none may still be on its way. */
    private fun untint(b: Bound) {
        if (b.hue != null) mover.dropColor(b.view)
        b.hue = null
    }

    private fun paint(b: Bound, pace: Pace, fade: Boolean = false) {
        val c = b.now ?: return
        val tone = c.color ?: Tone.Ink
        when (val v = b.view) {
            is PartBar -> {
                val color = color(tone, b)
                val track = b.part.track?.let { color(it, b) }
                b.set(color to track) { tint(b, color, pace) { v.colors(it, track ?: ((it and 0xFFFFFF) or ((it ushr 24) / 4 shl 24))) } }
            }
            is TextView -> b.set(tone to color(tone, b)) { (_, color) ->
                if (tone === Tone.Ink) a.ink(v, color, fade) // only ink stands on the wallpaper and needs the shadow
                else {
                    v.setShadowLayer(0f, 0f, 0f, 0)
                    v.setTextColor(color)
                }
                if (b.part.motion != null) tint(b, color, pace) { v.setTextColor(it) }
            }
            is ImageView -> {
                val mark = b.mark
                val own = (if (mark == null) c.color else tone).takeIf { it !== Tone.None }?.let { color(it, b) } // a picture keeps its colours unless the theme gives one
                val filter: Any? = when {
                    mark == null -> own
                    mark.mono -> mark.tint ?: own
                    else -> mark.filter
                }
                b.set(listOf(filter)) { target ->
                    val f = target[0]
                    if (f is Int) return@set tint(b, f, pace) { v.setColorFilter(it) }
                    untint(b)
                    if (f is ColorFilter) v.setColorFilter(f) else v.clearColorFilter()
                }
            }
            else -> if (b.node.type == NodeType.SHAPE) face(b, c.fill ?: Fill.Glass, pace)
        }
    }

    /** Runs [apply] when [next] is not what the view shows already. */
    private inline fun <T : Any> Bound.set(next: T, apply: (T) -> Unit) {
        if (next == paint) return
        paint = next
        apply(next)
    }

    private fun radius(b: Bound, own: Int = pack.style.shape.tileRadius) = a.dp(b.part.radius ?: own)

    /** A shape's fill. Glass is an app tile's surface: lit while its control has focus, a solid card with glass off. */
    private fun face(b: Bound, fill: Fill, pace: Pace) {
        val v = b.view
        val lit = fill === Fill.Glass && b.group.focused
        val color = (fill as? Fill.Plain)?.let { color(it.tone, b) }
        val next = Triple(fill, color, lit)
        if (next == b.paint) return
        b.paint = next
        val r = radius(b)
        val frosted = fill === Fill.Glass && a.glassActive()
        fun gradient(vararg colors: Int) = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, colors).apply {
            cornerRadius = r.toFloat()
            setDither(true)
        }
        val look = a.look
        v.background = when (fill) {
            is Fill.Plain -> GradientDrawable().apply {
                cornerRadius = r.toFloat()
                tint(b, color!!, pace) { setColor(it) }
            }
            is Fill.Gradient -> gradient(*fill.colors.toIntArray())
            Fill.Glass -> if (look.dark) a.rimCard(r, lit, frosted = frosted) else Baked(a.baked, cardBakeKey(look, a.lookRev, r, lit),
                if (lit) gradient(look.cardLitTop, look.cardLitBottom) else gradient(look.cardRestTop, look.cardRestBottom))
        }
        if (color == null) untint(b)
        if (frosted) a.glass.add(v, r.toFloat()) else if (b.frosted) a.glass.remove(v)
        b.frosted = frosted
        v.isActivated = lit && frosted // the glass layer gives it a focused tile's light
    }

    // ---------- pictures ----------

    /** Shows [src]; false when its live picture is missing. */
    private fun image(b: Bound, src: Template?): Boolean {
        val live = src?.live?.firstOrNull()
        val name = live ?: src?.render { null } ?: return false
        val banner = if (live == "item.banner") b.group.banner ?: return false else null
        val key = if (live == null || live.startsWith("item.")) name else name + (data.text(live) ?: return false)
        if (key == b.src) return true
        b.src = key
        b.mark = if (live == "item.icon") b.group.item?.icon else if (live != null || name.startsWith("icon:")) data.picture(name) else null
        b.asset = name.takeIf { live == null && b.mark == null }
        b.picture = null
        val v = b.view as ImageView
        v.scaleType = if (b.mark == null && b.part.crop == "fill") ImageView.ScaleType.CENTER_CROP else ImageView.ScaleType.FIT_CENTER
        b.radius = if (b.mark == null) radius(b) else radius(b, own = 0)
        v.clipToOutline = b.radius > 0
        v.invalidateOutline()
        if (b.asset != null) load(b)
        else (banner ?: b.mark?.drawable)?.let { d ->
            // One drawable cannot be in two views: the second node with the same picture gets a copy.
            v.setImageDrawable(if (d.callback == null || d.callback === v) d else d.constantState?.newDrawable(a.resources) ?: d)
        }
        return true
    }

    /** Shows [b]'s file at the size it has on screen: from memory, or read on the io thread while the view stays as it is. */
    private fun load(b: Bound) {
        val file = b.asset ?: return
        val v = b.view as ImageView
        fun side(given: Int, now: Int) = if (given == WRAP_CONTENT) 0 else if (given > 0) given else now.takeIf { it > 0 }
        val w = side(v.layoutParams.width, v.width) ?: return // not laid out yet: its layout listener asks again
        val h = side(v.layoutParams.height, v.height) ?: return
        val key = "$file $w $h"
        if (key == b.picture) return
        b.picture = key
        if (key in pictures) return v.setImageDrawable(pictures[key]?.let { BitmapDrawable(a.resources, it) })
        if (a.isDestroyed || !asked.add(key)) return
        a.io.execute {
            val bmp = decode(file, w, h)
            a.ui.post {
                if (a.isDestroyed) return@post
                pictures[key] = bmp
                for (x in all()) if (x.picture == key) (x.view as ImageView).setImageDrawable(bmp?.let { BitmapDrawable(a.resources, it) })
            }
        }
    }

    private fun decode(file: String, w: Int, h: Int): Bitmap? {
        val path = "themes/${pack.id}/$file"
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        try {
            a.assets.open(path).use { BitmapFactory.decodeStream(it, null, o) }
            require(o.outWidth in 1..MAX_PICTURE_W && o.outHeight in 1..MAX_PICTURE_H) { "${o.outWidth}x${o.outHeight} px, the most is ${MAX_PICTURE_W}x$MAX_PICTURE_H" }
            o.inJustDecodeBounds = false
            o.inSampleSize = pictureSample(o.outWidth, o.outHeight, w, h)
            return a.assets.open(path).use { BitmapFactory.decodeStream(it, null, o) }
        } catch (e: Exception) {
            android.util.Log.w("PlumeTheme", "Picture $path is left out", e)
        } catch (e: OutOfMemoryError) {
            android.util.Log.w("PlumeTheme", "Picture $path is left out: no memory")
        }
        return null
    }
}
