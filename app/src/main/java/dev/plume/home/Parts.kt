package dev.plume.home

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.Outline
import android.graphics.Typeface
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.TransitionDrawable
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.ViewOutlineProvider
import android.view.ViewTreeObserver
import android.widget.ImageView
import android.widget.TextView
import dev.plume.MainActivity
import dev.plume.R
import dev.plume.settings.readSettings
import dev.plume.settings.chosenSettings
import dev.plume.settings.settingsAfter
import dev.plume.settings.storeSettings
import dev.plume.theme.Change
import dev.plume.theme.Fill
import dev.plume.theme.Motion
import dev.plume.theme.Node
import dev.plume.theme.NodeType
import dev.plume.theme.Pack
import dev.plume.theme.Part
import dev.plume.theme.Template
import dev.plume.theme.Tone
import dev.plume.theme.applyTo
import dev.plume.theme.themeSettingKey
import dev.plume.ui.Accent
import dev.plume.ui.BLUR_W
import dev.plume.ui.Bake
import dev.plume.ui.CLEAR
import dev.plume.ui.FittingLabel
import dev.plume.ui.accentOf
import dev.plume.ui.baked
import dev.plume.ui.dp
import dev.plume.ui.onTrack
import dev.plume.ui.readable
import dev.plume.wallpaper.glassActive
import java.lang.ref.WeakReference
import kotlin.math.abs

/** The opposite of [ink]: text on a shape that is filled with it. */
internal fun onInk(ink: Int) = if ((ink shr 8 and 0xFF) > 0x80) 0xFF111214.toInt() else Color.WHITE

/** Every tone a part can take. */
private fun Part.tones() = (whens.map { it.set } + base).flatMap { listOf(it.color, (it.fill as? Fill.Plain)?.tone) } + track

private fun Node.accented(): Boolean = Tone.Accent in part?.tones().orEmpty() || item?.accented() == true || children.any { it.accented() }

/** Whether the theme's Home or All apps drawer item uses the accent. */
internal fun Pack.accented(): Boolean = layout.accented() || drawerItem?.accented() == true

/** The theme's own parts on screen. Only a theme that has some gets one. */
internal class Parts(val a: MainActivity, val pack: Pack) {
    /** The theme uses the accent somewhere; without it no picture is looked at for one. */
    val accented = pack.accented()
    val data: HomeData = HomeData(a, pack.liveNames() + if (pack.layout.accented()) setOf(SHOW_PICTURE) else emptySet())
    private val bar = data.used.any { it.startsWith("topBar.") }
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
        var far = false // see showPictures
        var place: Int? = null // in layers: the steps from the selected item
        val banner by lazy(LazyThreadSafetyMode.NONE) { item?.banner?.invoke() }
        val own by lazy(LazyThreadSafetyMode.NONE) { item?.own?.invoke()?.let { Mark(it, mono = false) } }
    }

    /** One node with its view, and what the view shows now, so only what changed is set. */
    private class Bound(val view: View, val node: Node, val group: Group, val lifts: Boolean) {
        val part = node.part!!
        private val tones = part.tones()
        val accent = Tone.Accent in tones
        /** The accent outside items is the selected show's. */
        val names = part.names() + if (accent && group.item == null) setOf(SHOW_PICTURE) else emptySet()
        var now: Change? = null
        var text: String? = null
        var src: String? = null
        var mark: Mark? = null
        /** Reads the picture wanted, at least as big as a size in px (0: any), off the UI thread; null: there is none to read. */
        var read: ((Context, Int, Int) -> Bitmap?)? = null
        var uri: String? = null // the show's picture that [read] reads
        var picture: String? = null // the picture asked for: [src] with its size and what is baked in
        var radius = 0
        var paint: Any? = null
        var frosted = false
        var ink: Int? = null
        var hue: Int? = null // the plain colour it has, or is changing to
        /** An item that moves itself with focus: its list's style() puts it back at rest, so it is placed each time. */
        val replaced = view === group.view && group.item != null && node.testsFocus()
        /** An item its list lifts: size and height are the list's. */
        val lifted = view === group.view && group.item != null && !node.testsFocus()
        /** Its look follows focus: by its own conditions, or as the control or item itself, a name that scrolls or glass that lights up. */
        val followsFocus = "focused" in names || view === group.view || view is FittingLabel ||
            node.type == NodeType.SHAPE && (part.base.fill == null || (part.whens.map { it.set } + part.base).any { it.fill === Fill.Glass })
        /** Shown against its conditions, as focus is in it. */
        var kept = false
        var place = if (lifted) Place(scale = Float.NaN, y = Float.NaN) else Place()

        /** A shape that can be filled with ink. */
        val inkCard = node.type == NodeType.SHAPE && (Tone.Ink in tones || Tone.OnInk in tones)
        /** It has to match the ink card it is on, so both measure the same place. */
        val onCard = inkCard || Tone.OnInk in tones
        /** Its colour is measured on the wallpaper; ink is what a part has without a colour. */
        val inked = onCard || Tone.Ink in tones || accent ||
            part.base.color == null && (node.type == NodeType.TEXT || node.type == NodeType.IMAGE || node.type == NodeType.PROGRESS)
    }

    /** When a change shows. NOW: at once. OWN: over the node's own motion, if it has one. FOCUS: that, or the style's focus time. */
    private enum class Pace { NOW, OWN, FOCUS }

    val mover = Mover(a)
    private val leaving = HashSet<View>() // on their way out: still drawn, but gone for everything else
    /** The theme's panel that is open; null: none. */
    var panel: String? = null
        private set
    /** Where focus was when the panel opened, and goes back to when it closes. */
    var panelFrom: HomeRef? = null
        private set
    /** What TalkBack must not read behind the open panel, with the importance each view had. */
    private var hushed: List<Pair<View, Int>> = emptyList()

    private val groups = LinkedHashMap<View?, Group>()
    private val states = HashMap(pack.values)
    /** The states that follow focus, and the views of the nodes they name. */
    private val following = pack.states.filter { it.focus }.associateBy { it.name }
    private val areas = HashMap<String, View>()
    private var followed = false // the first place focus is found in is no move
    private val refocused = Runnable { followFocus(if (followed) Pace.FOCUS else Pace.NOW) }
    private var styled = false // the first look is known: before it nothing can be drawn
    private var inkQueued = false
    private var itemInk: Int? = null // a rebuilt item starts in the last one's colour, not in a flash of the theme's
    /** The activity's picture cache and decoder; views own the pictures still on screen. */
    private val pictures = ThemePictures(a.applicationContext, a.themeAssets, a.pictures, a.io, a.posterIo, a.ui)
    val cachedPictureBytes: Int get() = a.pictures.cachedBytes
    private val asked = HashSet<String>() // on their way
    private val failed = HashSet<String>() // uris
    private var online = true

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
                        "medium" -> pack.style.fonts["medium"]?.let { a.themeAssets.typeface(pack.id, it) }
                            ?: Typeface.create("sans-serif-medium", Typeface.NORMAL)
                        "bold" -> pack.style.fonts["bold"]?.let { a.themeAssets.typeface(pack.id, it) }
                            ?: Typeface.create("sans-serif", Typeface.BOLD)
                        else -> pack.style.fonts["regular"]?.let { a.themeAssets.typeface(pack.id, it) }
                            ?: Typeface.create("sans-serif", Typeface.NORMAL)
                    }
                    textSize = part.size.toFloat()
                    if (part.spacing != 0f) letterSpacing = part.spacing
                    maxLines = part.lines
                    if (part.small != null) (this as? PartText)?.small(part.small.toFloat())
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

    /** The nodes with an id, for `inkFrom`. */
    private val places = HashMap<String, View>()

    /** Called from HomeBuilder for each node outside items that has an id. */
    fun area(name: String, view: View) {
        if (following.values.any { name in it.values }) areas[name] = view
        places[name] = view
    }

    /** Called from HomeBuilder for each node with a part. [owner]: the control or item it belongs to, itself included. */
    fun bind(view: View, node: Node, owner: View?, item: ItemValues?) {
        val group = groups.getOrPut(owner) { Group(owner, item) }
        val action = node.part!!.action
        // The normal lift, unless the control changes with focus itself.
        val b = Bound(view, node, group, lifts = action != null && !node.testsFocus())
        group.nodes += b
        if (item != null) b.ink = itemInk
        // One thing that fades needs no buffer to fade in. A text that scrolls fades its edges, and does. A bar lies on its track:
        // on its own pale one that shows by a sixteenth at most, on a colour of the theme's more, so that one keeps the buffer.
        val part = b.part
        if ((view is PartText || view is ImageView || view is PartBar && part.track == null || node.type == NodeType.SHAPE) &&
            (part.motion != null || part.enter != null || part.exit != null || part.whens.any { it.set.alpha != null })) view.forceHasOverlappingRendering(false)
        if (view is ViewGroup) { // a container cuts what is in it to its rounded corners
            b.radius = a.dp(part.radius ?: 0)
            view.clipToOutline = part.radius != null
        }
        if (node.type == NodeType.IMAGE || view.clipToOutline) {
            view.outlineProvider = object : ViewOutlineProvider() {
                override fun getOutline(v: View, o: Outline) {
                    o.setRoundRect(0, 0, v.width, v.height, b.radius.toFloat())
                    o.alpha = 0f // it only cuts the corners
                }
            }
        }
        if (node.type == NodeType.IMAGE || b.lifts || b.replaced) view.addOnLayoutChangeListener { _, l, t, r, bottom, ol, ot, or, ob ->
            if (r - l == or - ol && bottom - t == ob - ot) return@addOnLayoutChangeListener
            if (b.read != null) view.post { load(b) }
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

    /** In layers: the item stands [place] steps from the selected one. Only the nodes that test it change. */
    fun itemPlace(root: View, place: Int, animate: Boolean) {
        val group = groups[root]?.takeIf { it.place != place } ?: return
        group.place = place
        val nodes = group.nodes.filter { "place" in it.names }
        if (nodes.isNotEmpty()) update(nodes, if (animate) Pace.FOCUS else Pace.NOW)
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

    /** The part of the control [v]; null for anything else. */
    fun partOf(v: View): Part? = groups[v]?.control?.part

    /** A plain state: update the views. A setting: save it, then build Home again with it. */
    fun setState(name: String, value: String) {
        val state = pack.states.firstOrNull { it.name == name } ?: return
        if (value !in state.values || states[name] == value) return
        if (state.title != null) {
            val next = settingsAfter(pack.states, a.chosenSettings(), name, value)
            val read = a.readSettings(pack.id, next)
            if (read.isFailure) {
                android.util.Log.w("PlumeTheme", "Setting not stored for \"${pack.id}\": ${read.exceptionOrNull()?.message}")
                return a.toast(a.getString(R.string.theme_setting_failed))
            }
            if (!a.storeSettings(next)) return a.toast(a.getString(R.string.theme_setting_failed))
            return a.showPack(read.getOrThrow())
        }
        states[name] = value
        update(all().filter { name in it.names }, Pace.FOCUS)
        queueInk() // what moved stands on another part of the wallpaper
    }

    /** Shows the panel [name] over Home, in place of the one that is open, and puts focus in it. */
    fun openPanel(name: String) {
        if (panel == name) return
        val view = panelView(name) ?: return
        if (panel == null) panelFrom = a.focusRef(a.currentFocus)
        unhush()
        panel = name
        update(all().filter { it.part.panel != null || "panel" in it.names }, Pace.FOCUS)
        changed("media")
        hushed = hushAround(view, a.layout.content)
        panelEntry()?.requestFocus()
    }

    /** Hides the open panel and gives focus back; false when none was open. */
    fun closePanel(): Boolean {
        val view = panel?.let(::panelView) ?: return false
        val from = panelFrom
        panel = null
        panelFrom = null
        unhush()
        fun back() = a.homeViewFor(from)?.takeIf(::takesFocus)?.requestFocus() == true
        // Before the panel goes, or the rule for a view that hides would first put focus on what comes next in the theme.
        val moved = back()
        update(all().filter { it.part.panel != null || "panel" in it.names }, Pace.FOCUS)
        changed("media")
        // What it was opened from can itself be hidden while a panel is open, or be gone.
        if (!moved && !back() && a.currentFocus.let { it == null || !it.isShown || it.inside(view) }) a.homeFallback(null)?.requestFocus()
        return true
    }

    private fun panelView(name: String): View? = all().firstOrNull { it.part.panel == name }?.view

    /** The first control or list item of the open panel. */
    fun panelEntry(): View? = panel?.let(::panelView)?.let(::firstIn)

    private fun unhush() {
        for ((v, importance) in hushed) v.importantForAccessibility = importance
        hushed = emptyList()
    }

    /** Whether [v] may have focus: it is not on its way out, and not under an open panel. */
    fun takesFocus(v: View): Boolean = v.isFocusable && v.isShown && !leaving(v) &&
        (panel == null || groups[null]?.nodes?.firstOrNull { it.part.panel == panel }?.let { v.inside(it.view) } != false)

    /** Whether [v], or a node it is in, is on its way out: still on screen, but no longer there for focus and counts. */
    fun leaving(v: View): Boolean = leaving.isNotEmpty() && (v in leaving || (v.parent as? View)?.let { leaving(it) } == true)

    /** Whether a node that reads live value [name] is on screen. */
    fun shows(name: String): Boolean = all().any { name in it.names && it.view.isShown }

    /** Whether [v] is visible on Home and not inside any panel. */
    fun onHome(v: View): Boolean {
        if (leaving(v)) return false
        for (x in generateSequence(v) { it.parent as? View }) {
            if (x.visibility != View.VISIBLE) return false
            if (all().any { it.view === x && it.part.panel != null }) return false
        }
        return true
    }

    /** [groups]: "clock", "weather", "timer", "media", "network", "apps", "inputs", "controls", "show", "shows", "lists", "showLists", "topBar", "cue", "settings", "menu". */
    fun changed(vararg groups: String) {
        if (a.parts !== this) return
        val names = data.changed(groups)
        // A list tests `empty` on its own items: another list of the same source may change while the shared numbers do not.
        if (styled) {
            if (names.isEmpty() && lists.none { it.node.part?.source?.storedName in groups }) a.followCards() // most keys: no node to look for
            else update(all().filter { b -> b.names.any { it in names } || "empty" in b.names && b.part.source?.storedName in groups }, Pace.OWN)
        }
        val back = "network" in groups && !online && a.netCaps != null
        if ("network" in groups) online = a.netCaps != null
        if (back && !republishing) retryPictures()
        if ("inputs" in groups) queueFollow() // Home is shown, or the first apps are there: neither has to move focus to tell of it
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
        if (following.isNotEmpty() || bar || data.used.any { it.endsWith(".selected") }) a.window.decorView.viewTreeObserver.addOnGlobalFocusChangeListener(picked)
        data.start()
        changed("clock", "weather", "timer", "media", "network", "inputs", "controls", "show", "shows", "lists", "showLists", "topBar", "cue", "settings")
        followFocus(Pace.NOW)
        mover.on = true // only now: what changed while Home was hidden is there at once
    }

    /** Home hidden. */
    fun stop() {
        a.window.decorView.viewTreeObserver.removeOnGlobalFocusChangeListener(picked)
        a.ui.removeCallbacks(refocused)
        data.stop()
        mover.on = false
        mover.finish()
    }

    /** Which app, input or control has focus, for "2 of 5", and which area, for the states that follow it. */
    private val picked = ViewTreeObserver.OnGlobalFocusChangeListener { _, now ->
        queueFollow()
        if (bar) changed("topBar")
        val group = now?.let(::groupOf) ?: return@OnGlobalFocusChangeListener
        val tag = (if (group == "apps") now.tag else now.getTag(R.id.themePart)) as? String
            ?: return@OnGlobalFocusChangeListener
        data.select(group, tag)
        changed(group)
    }

    /** Follows focus once it has settled: a row that is built again lets go of it and takes it back. */
    private fun queueFollow() {
        if (following.isEmpty() || a.parts !== this) return
        a.ui.removeCallbacks(refocused)
        a.ui.post(refocused)
    }

    /** The states that follow focus go to where it is. In none of their nodes, they stay. */
    private fun followFocus(pace: Pace) {
        if (a.parts !== this || following.isEmpty() || a.apps.isEmpty()) return // before the first apps are read, focus only stands in for them
        followed = followed || areas.values.any { it.hasFocus() }
        val moved = following.values.filter { state ->
            val now = state.values.firstOrNull { areas[it]?.hasFocus() == true } ?: states[state.name]
            states.put(state.name, now) != now
        }
        // What stayed only because focus was in it goes now.
        val nodes = all().filter { b -> moved.any { it.name in b.names } || b.kept && !b.view.hasFocus() }
        if (nodes.isEmpty()) return a.homeCards.followCover()
        update(nodes, pace)
        queueInk()
    }

    /** "apps", "inputs" or "controls" for an app or list item; null for anything else. */
    private fun groupOf(v: View): String? {
        val row = v.parent ?: return null
        if (row === a.homeApps.host) return "apps"
        val key = (v.getTag(R.id.themePart) as? String)?.let(::listKeyOf)
        return lists.firstOrNull { it.key == key && v !in controls }?.node?.part?.source?.storedName
    }

    private fun focus(group: Group, focused: Boolean, selected: Boolean) {
        val turned = group.focused != focused
        val picked = group.selected != selected
        if (!turned && !picked) return
        group.focused = focused
        group.selected = selected
        val nodes = group.nodes.filter { turned && it.followsFocus || picked && "selected" in it.names }
        if (nodes.isNotEmpty()) update(nodes, Pace.FOCUS)
        // The lift moves its glass, also when the list does the lift. A hidden plate has nothing to follow.
        if (a.look.glass.active != null && group.nodes.any { it.frosted && it.view.isShown }) a.glass.kick(a.look.focus.duration + 100)
    }

    private fun value(b: Bound, name: String): String? = when (name) {
        "focused" -> b.group.focused.toString()
        "selected" -> b.group.selected.toString()
        "empty" -> ((lists.firstOrNull { it.view === b.view }?.count ?: 0) == 0).toString() // items a theme hides do not count
        "place" -> b.group.place?.toString()
        "item.name" -> b.group.item?.name
        "item.episode" -> b.group.item?.episode
        "item.left" -> b.group.item?.left
        "item.started" -> b.group.item?.let { (it.progress != null).toString() }
        "item.progress" -> b.group.item?.progress?.toString()
        else -> value(name)
    }

    /** What is the same for the whole Home. */
    fun value(name: String): String? = when (name) {
        "dark" -> a.dark.toString()
        "glass" -> when (a.look.glass.active) { null -> "off"; CLEAR -> "clear"; else -> "frosted" }
        "panel" -> panel ?: "none"
        else -> states[name] ?: data.text(name)
    }

    private fun Template.text(b: Bound) = render { value(b, it) }

    private var republishing = false

    /** An item a theme hides or shows changes the counts and places of its group: they are read again, once, so no condition can loop. */
    private fun update(nodes: List<Bound>, pace: Pace) {
        val roots = nodes.map { it.view }.filter { groups[it]?.item != null }
        val seen = roots.map { it.visibility }
        refresh(nodes, pace)
        if (a.parts === this) a.followCards()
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
            NodeType.IMAGE -> image(b, c.src, plain = c.color === Tone.None)
            NodeType.PROGRESS -> c.value?.text(b)?.toFloatOrNull()?.also { (b.view as PartBar).share = it.coerceIn(0f, 1f) } != null
            else -> true
        }
        paint(b, if (hidden) Pace.NOW else pace)
        (b.view as? FittingLabel)?.setActive(b.group.focused)
        val control = b.group.control
        if (control == null) b.part.label?.let { b.view.contentDescription = it.text(b) }
        else if (b === control || b.node.type == NodeType.TEXT) control.view.contentDescription =
            control.part.label?.text(control) ?: b.group.nodes.firstOrNull { it.text != null }?.text
        val closed = b.part.panel != panel && b.part.panel != null
        val hide = !there || c.visible == false || closed
        // A node that tests a state that follows focus waits until focus has left it: else two could hide each other without end.
        b.kept = hide && !closed && b.view.hasFocus() && b.names.any { it in following }
        if (hide && !b.kept && !hiddenByFocus(b, c)) return false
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
        val me = WeakReference(this)
        a.layout.root?.post { // after the layout
            val parts = me.get() ?: return@post
            parts.inkQueued = false
            if (parts.a.parts === parts) parts.fitInk(fade = false)
        }
    }

    /**
     * Measures the wallpaper behind each node that needs it; the nodes of one control or item, on one ink card, or in one
     * container with `inkFrom`, share one colour.
     */
    fun fitInk(fade: Boolean) {
        val cards = groups[null]?.nodes.orEmpty().filter { it.inkCard }.map { it.view.parent }
        val sources = groups[null]?.nodes.orEmpty().mapNotNull { b -> b.part.inkFrom?.let { places[it] }?.let { b.view to it } }.toMap()
        val seen = HashMap<View, Int?>()
        // A sheet, or All apps without glass, covers the wallpaper: its items take the theme's text colour.
        val covered = a.homePack.sheetApps || !a.glassActive()
        fun inDrawer(v: View) = generateSequence(v) { it.parent as? View }.any { it === a.allApps }
        mover.atEnd { for (b in all()) if (b.inked && b.now != null && !leaving(b.view)) {
            val own = b.group.view ?: b.view
            val card = if (b.onCard && cards.isNotEmpty()) generateSequence(own.parent) { it.parent }.firstOrNull { it in cards } else null
            val from = if (sources.isEmpty()) null else generateSequence(b.view) { it.parent as? View }.firstNotNullOfOrNull { sources[it] }?.takeIf { it.isShown && it.width > 0 }
            val base = from ?: card as? View ?: if (b.group.view == null) (b.view.parent as? View ?: b.view) else own
            val plain = covered && b.group.item != null && inDrawer(own)
            seen.getOrPut(base) { if (!base.isShown || base.width <= 0) null else if (plain) a.fg else a.inkBehind(listOf(base)) }?.let { b.ink = it }
            if (b.group.item != null && !plain) itemInk = b.ink // Home's items sit on the wallpaper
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
        Tone.Accent -> accent(b)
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
                val track = b.part.track?.let { color(it, b) }
                val color = color(tone, b).let { if (tone === Tone.Accent && track != null) onTrack(it, track) else it }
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
                    mark.mono -> mark.tint ?: own ?: a.fg // a mark is only a shape: drawn as it is, it would be black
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
        v.background = when (fill) {
            is Fill.Plain -> GradientDrawable().apply {
                cornerRadius = r.toFloat()
                tint(b, color!!, pace) { setColor(it) }
            }
            is Fill.Gradient -> gradient(*fill.colors.toIntArray())
            Fill.Glass -> a.glassFill(r, lit)
        }
        if (color == null) untint(b)
        if (frosted) a.glass.add(v, r.toFloat()) else if (b.frosted) a.glass.remove(v)
        b.frosted = frosted
        v.isActivated = lit && frosted // the glass layer gives it a focused tile's light
    }

    // ---------- pictures ----------

    /** Shows [src]; false when its live picture is missing or cannot be read. [plain]: an app's icon keeps its own colours. */
    private fun image(b: Bound, src: Template?, plain: Boolean): Boolean {
        val live = src?.live?.firstOrNull()
        val name = live ?: src?.render { null } ?: return false
        // A hidden banner is not made: that reads the app's banner on the UI thread, for each app. Other hidden pictures still load ahead.
        if (live == "item.banner" && b.now?.visible == false) return false
        val banner = if (live == "item.banner") b.group.banner ?: return false else null
        val coverBmp = if (live == "media.cover") a.isl.music?.image else null
        if (live == "media.cover" && coverBmp == null) {
            b.picture?.let(pictures::release)
            b.read = null
            b.picture = null
            b.uri = null
            b.mark = null
            (b.view as ImageView).setImageDrawable(null)
            b.src = null
            return false
        }
        val cover = coverBmp?.let { BitmapDrawable(a.resources, it) }
        val uri = when (live) {
            "item.picture" -> b.group.item?.picture ?: return false
            SHOW_PICTURE -> data.text(live) ?: return false
            else -> null
        }
        val own = plain && (live == "item.icon" || live == "show.icon")
        val key = uri ?: (if (live == null || live.startsWith("item.")) name else name + (data.text(live) ?: return false)) + if (own) " own" else ""
        if (key == b.src) return uri !in failed
        b.src = key
        b.uri = uri
        val icon = if (!own) null else if (live == "item.icon") b.group.own else a.homeCards.show?.pkg?.let(a::ownIcon)?.let { Mark(it, mono = false) }
        b.mark = icon ?: if (live == "item.icon") b.group.item?.icon else if (uri == null && live != null || name.startsWith("icon:")) data.picture(name) else null
        val part = b.part
        val theme = pack.id
        val baked = part.blur != null || part.fade != null || part.mask != null
        val store = pictures
        b.read = when {
            uri != null -> { ctx, w, h ->
                // The width that also covers the height, if the picture is no wider than 16:9. Full colour, twice the memory,
                // only where 565 would show: under a bake, or over the whole screen.
                val screen = ctx.resources.displayMetrics.widthPixels
                val wide = maxOf(w, h * 16 / 9).takeIf { it > 0 } ?: screen
                store.decodeUri(uri, wide, if (baked || (if (w > 0) w else wide) >= screen) Bitmap.Config.ARGB_8888 else Bitmap.Config.RGB_565, exact = true)
            }
            banner is BitmapDrawable && baked -> { _, _, _ -> banner.bitmap }
            coverBmp != null && baked -> { _, _, _ -> coverBmp }
            live == null && b.mark == null -> { _, w, h -> store.themeFile(theme, name, w, h) }
            else -> null
        }
        b.picture = null
        val v = b.view as ImageView
        v.scaleType = if (b.mark == null && part.crop == "fill") ImageView.ScaleType.CENTER_CROP else ImageView.ScaleType.FIT_CENTER
        b.radius = if (b.mark == null) radius(b) else radius(b, own = 0)
        v.clipToOutline = b.radius > 0
        v.invalidateOutline()
        if (b.read != null) {
            if (v.visibility != View.VISIBLE) v.setImageDrawable(null) // it does not come back with the picture it left with
            load(b)
        } else (banner ?: cover ?: b.mark?.drawable)?.let { d ->
            // One drawable cannot be in two views: the second node with the same picture gets a copy.
            v.setImageDrawable(if (d.callback == null || d.callback === v) d else d.constantState?.newDrawable(a.resources) ?: d)
        }
        return uri !in failed
    }

    /**
     * Shows [b]'s picture at the size it has on screen: from memory, or read off the UI thread while the view stays as it is.
     * [unseen]: one that failed before its view had a size is read at its own; once it shows, its layout asks for the right one.
     */
    private fun load(b: Bound, unseen: Boolean = false) {
        val read = b.read ?: return
        if (b.group.far) return
        val v = b.view as ImageView
        fun side(given: Int, now: Int) = if (given == WRAP_CONTENT) 0 else if (given > 0) given else now.takeIf { it > 0 }
        val w = side(v.layoutParams.width, v.width) ?: if (unseen) 0 else return // not laid out yet: its layout listener asks again
        val h = side(v.layoutParams.height, v.height) ?: if (unseen) 0 else return
        val part = b.part
        val uri = b.uri
        val fill = part.crop == "fill"
        val rtl = v.layoutDirection == View.LAYOUT_DIRECTION_RTL
        val fade = part.fade
        val bake = if (part.blur == null && fade == null && part.mask == null) null else Bake(part.blur,
            (if (rtl) fade?.end else fade?.start) ?: 0f, fade?.top ?: 0f, (if (rtl) fade?.start else fade?.end) ?: 0f, fade?.bottom ?: 0f, part.mask)
        // A theme's file alone stays as it is read; what cross-fades has to have the node's shape.
        val cut = uri != null || bake != null || part.motion != null
        val banner = if (uri == null && b.src == "item.banner") System.identityHashCode(b.group.banner) else 0 // one name for every app
        val theme = pack.id // two themes can have a file of the same name
        val key = "$theme ${b.src} $w $h" + if (cut) " $fill $bake $banner" else ""
        if (key == b.picture) return
        b.picture = key
        val file = uri == null && banner == 0
        pictures.cached(key)?.let { return put(b, it) }
        if (a.isDestroyed || !asked.add(key)) return
        val ctx = a.applicationContext
        val name = b.src
        val small = if (part.blur != null && w > BLUR_W * 2) BLUR_W * 2f / w else 1f // a blur needs few pixels: read no more
        val store = pictures
        val colour = uri != null && pack.layout.accented() && !store.hasAccent(uri)
        val ui = Handler(Looper.getMainLooper())
        val me = WeakReference(this) // a slow server must not hold a Home that is gone
        store.background(local = file) {
            var accent: Accent? = null
            val bmp = attempt("Picture $name") {
                read(ctx, (w * small).toInt(), (h * small).toInt())?.let { pic ->
                    if (colour) accent = accentOf(pic)
                    if (cut) baked(pic, w, h, fill, bake, { store.themeSize(theme, bake!!.mask!!) }) { mw, mh -> store.themeMask(theme, bake!!.mask!!, mw, mh) } else pic
                }
            }
            ui.post { me.get()?.takeIf { !it.a.isDestroyed }?.arrived(key, uri, bmp, accent, colour) }
        }
    }

    private fun arrived(key: String, uri: String?, bmp: Bitmap?, accent: Accent?, colour: Boolean) {
        if (a.parts !== this) return
        asked -= key
        // Only what still wants this picture, and is not a far layer item: a late load must not refill what was let go.
        val wanted = all().filter { it.picture == key && !it.group.far }
        if (bmp != null && wanted.isNotEmpty()) pictures.retain(key, bmp)
        // Only what still wants this picture: another one may be on its way to a view by now.
        if (bmp != null || uri == null) for (b in wanted) put(b, bmp)
        if (uri == null) return
        if (if (bmp == null) failed.add(uri) else failed.remove(uri)) update(all().filter { it.uri == uri }, Pace.OWN)
        if (colour && bmp != null) coloured(uri, accent)
    }

    /** Shows [bmp] in [b]: with a motion of the theme's own the old picture goes over into it. */
    private fun put(b: Bound, bmp: Bitmap?) {
        val v = b.view as ImageView
        val next = bmp?.let { BitmapDrawable(a.resources, it) }
        val old = v.drawable.let { if (it is TransitionDrawable) it.getDrawable(1) else it }
        val rule = b.part.motion
        val ms = if (rule == null || next == null || old == null || !v.isShown || !a.resumed || !a.homeApps.animationsOn()) 0
            else ((rule.spring?.let { 6000 / it } ?: (rule.duration ?: a.look.focus.duration).toFloat()) *
                Settings.Global.getFloat(a.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)).toInt()
        if (ms <= 0) return v.setImageDrawable(next)
        val whole = b.part.crop == "fill" && !bmp!!.hasAlpha()
        // A picture that covers the old one fades in over it; any other lets the old one go meanwhile.
        val fade = TransitionDrawable(arrayOf(old, next)).apply {
            isCrossFadeEnabled = !whole
            if (b.part.crop != "fill") for (i in 0..1) setLayerGravity(i, Gravity.CENTER)
        }
        v.setImageDrawable(fade)
        val delay = rule!!.delay.toLong()
        v.postDelayed({ if (v.drawable === fade) fade.startTransition(ms) }, delay)
        v.postDelayed({ if (v.drawable === fade) v.setImageDrawable(next) }, delay + ms) // lets the old picture go
    }

    /** Off: the item [root] is far from the selected one and lets its pictures go. On: it loads them again. */
    fun showPictures(root: View, on: Boolean) {
        val group = groups[root] ?: return
        if (group.far == !on) return
        group.far = !on
        // A picture still wanted by another active item stays cached; the far item's own copies go.
        val keep = if (on) emptySet() else all().filter { !it.group.far && it.picture != null && it.read != null }.mapTo(HashSet()) { it.picture!! }
        for (b in group.nodes) if (b.read != null) {
            if (on) load(b) else {
                b.picture?.takeIf { it !in keep }?.let { pictures.release(it) }
                b.picture = null
                (b.view as ImageView).setImageDrawable(null)
            }
        }
    }

    /** Pictures that failed get one more try; they stay hidden until it works. */
    fun retryPictures() {
        if (failed.isEmpty()) return
        val (images, others) = failed.partition { uri -> all().any { it.uri == uri } }
        for (b in all()) if (b.uri in images) {
            b.picture = null
            load(b, unseen = true)
        }
        failed -= others.toSet() // read for their colour alone: painting asks for it again
        for (b in all()) if (b.accent && accentUri(b) in others) paint(b, Pace.OWN)
    }

    // ---------- the accent ----------

    private fun accent(b: Bound): Int {
        val ink = b.ink ?: a.fg
        val item = b.group.item
        val dark = onInk(ink) != Color.WHITE // light ink: the ground behind it is dark
        item?.accent?.let { return readable(it, dark) }
        val uri = accentUri(b) ?: return ink
        if (!pictures.hasAccent(uri)) askAccent(uri)
        return pictures.accent(uri)?.let { if (dark) it.onDark else it.onPale } ?: ink
    }

    private fun accentUri(b: Bound) = if (b.group.item == null) data.text(SHOW_PICTURE) else b.group.item.picture

    /** The colour of a picture that no image shows: it is read small, only for that. Others bring it along (see [load]). */
    private fun askAccent(uri: String) {
        if (uri in failed || !asked.add("accent $uri")) return
        a.ui.post { // the images of this change know by then what they show
            if (a.isDestroyed || a.parts !== this) return@post
            if (pictures.hasAccent(uri) || uri in failed || all().any { it.uri == uri && !it.group.far && it.view.isShown }) {
                asked -= "accent $uri"
                return@post
            }
            val store = pictures
            val ui = Handler(Looper.getMainLooper())
            val me = WeakReference(this)
            store.background(local = false) {
                var accent: Accent? = null
                val read = attempt("Accent of $uri") { store.decodeUri(uri, 64)?.also { accent = accentOf(it) } } != null
                ui.post {
                    val parts = me.get()?.takeIf { !it.a.isDestroyed && it.a.parts === it } ?: return@post
                    parts.asked -= "accent $uri"
                    if (read) parts.coloured(uri, accent) else parts.failed += uri
                }
            }
        }
    }

    private fun coloured(uri: String, accent: Accent?) {
        if (a.parts !== this) return
        pictures.rememberAccent(uri, accent)
        for (b in all()) if (b.accent && accentUri(b) == uri) paint(b, Pace.OWN)
    }
}
