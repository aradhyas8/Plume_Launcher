package dev.plume.settings

import android.animation.ValueAnimator
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.ViewOutlineProvider
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import dev.plume.MainActivity
import dev.plume.R
import dev.plume.cue.CueView
import dev.plume.home.editable
import dev.plume.theme.Prop
import dev.plume.home.ink
import dev.plume.home.inkFor
import dev.plume.home.showsFocus
import dev.plume.home.style
import dev.plume.ui.focusPlate
import dev.plume.ui.panelShadow
import dev.plume.ui.label
import dev.plume.ui.OptionArt
import dev.plume.ui.dp
import dev.plume.wallpaper.Bing
import dev.plume.wallpaper.ShowsWall
import dev.plume.wallpaper.currentWallpaper
import dev.plume.wallpaper.folderPhotos
import dev.plume.wallpaper.glassActive
import dev.plume.wallpaper.glassLook
import dev.plume.wallpaper.mediaPhotoThumb
import dev.plume.wallpaper.packDir
import dev.plume.wallpaper.photoKey
import dev.plume.wallpaper.savedPhotoSelection
import dev.plume.wallpaper.VIDEO_SHUFFLE
import dev.plume.wallpaper.shuffleCatalogFiles
import dev.plume.wallpaper.videoPoster
import dev.plume.wallpaper.videoScenes
import dev.plume.wallpaper.wallpaperDir
import java.io.File
import dev.plume.MainActivity.Companion.AREA_ALL
import dev.plume.MainActivity.Companion.AREA_CLOCK
import dev.plume.MainActivity.Companion.AREA_APPS
import dev.plume.MainActivity.Companion.AREA_SHOWS
import dev.plume.MainActivity.Companion.DECELERATE
import dev.plume.MainActivity.RowStyle
import dev.plume.MainActivity.Companion.TOGGLE_ON
import dev.plume.MainActivity.Companion.TOGGLE_OFF
import dev.plume.MainActivity.Companion.CHOSEN
import dev.plume.ui.DARK_BG
import dev.plume.ui.DARK_TEXT_2
import dev.plume.theme.Component
import dev.plume.home.component
import dev.plume.home.ShowRows

/** A component-backed row is available only while its property can be edited, or while the theme reads its Plume setting. */
internal fun MainActivity.showPropertyRow(row: Int): Boolean {
    if (readsSharedRow(row)) return true
    // The name stands over a row that has a title and holds every show.
    if (row == R.string.row_name) return component(Component.CARDS)?.title != false && homeCards.cardsMode() == ShowRows.MIXED
    val prop = sharedSourceOf(row)?.prop ?: when (row) {
        R.string.app_rows -> Prop.APP_ROWS
        R.string.row_position -> Prop.ROW_ALIGN
        R.string.app_names -> Prop.NAMES
        R.string.show_row -> Prop.CARDS_SHOW
        R.string.cards_rows -> Prop.CARDS_ROWS
        R.string.apps_when_hidden -> Prop.CARDS_DROP
        else -> return true
    }
    return editable(prop) && (row != R.string.row_size || !homeApps.iconColumn() || homeApps.bannerStyle())
}

/** Where [area] sits on the screen, with some room around it; null when it has no part on screen. */
internal fun MainActivity.areaBounds(area: Int?): RectF? {
    val views = when (area) {
        // Past the edges by the window's corner radius, so the round corners fall off screen and no corner stays dim.
        AREA_ALL -> return RectF(0f, 0f, settingsScrim.width.toFloat(), settingsScrim.height.toFloat()).apply { inset(-dp(16).toFloat(), -dp(16).toFloat()) }
        AREA_CLOCK -> listOfNotNull<View>(layout.clock.column)
        AREA_APPS -> listOfNotNull<View>(layout.appScroll)
        // "On Down" hides the row by sliding it out, still VISIBLE, so isShown below can't tell.
        AREA_SHOWS -> if (homeCards.rowShow() == "down" && !homeCards.rowOut) return null
            else listOfNotNull<View>(layout.watchTitle, layout.watchScroll)
        else -> return null
    }.filter { it.isShown && it.height > 0 }
    if (views.isEmpty()) return null
    val at = IntArray(2)
    settingsScrim.getLocationInWindow(at)
    val (ox, oy) = at[0] to at[1]
    return views.map { v ->
        v.getLocationInWindow(at)
        RectF(
            (at[0] + v.paddingLeft - ox).toFloat(), (at[1] + v.paddingTop - oy).toFloat(),
            (at[0] + v.width - v.paddingRight - ox).toFloat(), (at[1] + v.height - v.paddingBottom - oy).toFloat(),
        )
    }.reduce { a, b -> a.apply { union(b) } }.apply { inset(-dp(14).toFloat(), -dp(10).toFloat()) }
}

/** The plate under a focused settings row: brighter than a menu's [plate], as the panel is bigger and seen from the sofa. */
internal fun MainActivity.panelPlate(radius: Int) = GradientDrawable().apply {
    cornerRadius = dp(radius).toFloat()
    setColor(if (dark) (if (glassActive()) 0x47FFFFFF else 0x5CFFFFFF) else if (glassActive()) 0xEBFFFFFF.toInt() else Color.WHITE)
}

/** The plate under the focused row: a white veil in dark, a white card in light (its shadow is the view's elevation). */
internal fun MainActivity.plate(radius: Int) = GradientDrawable().apply {
    cornerRadius = dp(radius).toFloat()
    setColor(if (dark) (if (glassActive()) 0x2EFFFFFF else 0x1FFFFFFF) else if (glassActive()) 0xC7FFFFFF.toInt() else Color.WHITE)
    if (dark) setStroke(1, 0x14FFFFFF) // 1px, a hairline that catches the light
}

/** How much a row grows with focus where its plate is solid. */
private const val ROW_LIFT = 1.03f

/** The plate and ink of a named settings row in focus, or null for glass focus. */
private fun MainActivity.rowPlate() = focusPlate(homePack.settingsFocus, dark, look.glass, homePack.style)

/** The colours of what is on a settings row. */
private fun MainActivity.rowLook(focused: Boolean) = if (focused) rowPlate()?.look ?: look else look

/** The shadow of a settings row's text; it would smudge text on the solid plate. */
private fun MainActivity.rowShadow(t: TextView) { if (homePack.settingsFocus == "glass") t.panelShadow(look) }

/** The filled twin of an outlined Material Symbols icon (ms_x has ms_x_fill), or the icon itself. */
internal fun MainActivity.filled(res: Int) =
    resources.getIdentifier(resources.getResourceEntryName(res) + "_fill", "drawable", packageName).takeIf { it != 0 } ?: res

internal fun MainActivity.icon(res: Int, size: Int, color: Int) = ImageView(this).apply {
    setImageResource(res)
    setColorFilter(color)
    layoutParams = LinearLayout.LayoutParams(dp(size), dp(size))
}

/** A settings group's title, like "Home screen". Not focusable. */
internal fun MainActivity.groupTitle(text: String) = label(text, 13f, look).apply {
    typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    setTextColor(look.valueInk())
    panelShadow(look)
    setPadding(dp(16), dp(18), dp(16), dp(4))
}

/**
 * Focus fades the plate in and lights the row; the row's own parts restyle themselves in [onFocus]. A row that gives its
 * [name] does so with [rowLook], so its plate may be solid.
 */
internal fun MainActivity.panelFocus(v: View, radius: Int, help: String?, area: Int?, name: CharSequence? = null, onFocus: (Boolean) -> Unit) {
    val plate = if (name != null) rowPlate() else null
    val solid = plate != null
    // Known once the row is in its window: the settings panel's, or a menu's or a dialog's own.
    val lit by lazy {
        val p = plate
        if (p != null) GradientDrawable().apply { cornerRadius = dp(radius).toFloat(); setColor(p.color) }
        else if (v.rootView === window.decorView) panelPlate(radius) else plate(radius)
    }
    v.isFocusable = true
    v.isClickable = true
    v.setOnFocusChangeListener { _, _ ->
        val focused = showsFocus(v)
        v.background = if (focused) lit else null
        if (focused) ValueAnimator.ofInt(0, 255).apply {
            duration = 140
            interpolator = DECELERATE
            addUpdateListener { lit.alpha = it.animatedValue as Int }
        }.start()
        if (solid && v.parent === settingsList) v.animate().scaleX(if (focused) ROW_LIFT else 1f).scaleY(if (focused) ROW_LIFT else 1f).setDuration(160).setInterpolator(DECELERATE).start()
        if (!dark || solid) { // the white card needs a shadow to stand off the near-white panel
            v.outlineProvider = ViewOutlineProvider.BACKGROUND
            v.elevation = if (focused) dp(3).toFloat() else 0f
        }
        onFocus(focused)
        if (focused) {
            showHelp(help)
            if (v.rootView === window.decorView) { // not a menu's row
                settingsArea = area
                wide?.tell(name ?: "", help)
                parts?.changed("settings")
            }
            // Posted: when the panel first opens, the scrim has no size yet in this frame.
            if (wide == null) settingsScrim.post { if (v.hasFocus()) spotlight.show(areaBounds(area)) }
        }
    }
}

internal fun MainActivity.settingsRow(title: String, value: String, step: ((Int) -> Unit)? = null, style: RowStyle? = null, action: () -> Unit): View {
    if (style?.header == true) return groupTitle(title)
    if (style?.hero == true) return heroRow(title, value, style, action)
    val wrap = LinearLayout.LayoutParams.WRAP_CONTENT
    val options = style?.choices
    // Choices that would squeeze the title go under it, across the row.
    val stacked = style?.art != null || options != null && (options.size > 2 || title.length + options.sumOf { it.first.length } > 26)
    val restyle = mutableListOf<(Boolean) -> Unit>()
    val name = label(title, 16f, look).apply { setTextColor(look.restInk()); rowShadow(this) }
    val sub = style?.sub?.let { label(it, 13f, look).apply { setTextColor(look.valueInk()); rowShadow(this) } }
    // A team's or an event's logo, fetched once and kept (see CueView.logo); else the row's icon.
    val iconView = style?.logo?.let { url -> ImageView(this).apply { isl.logo(url, this) } } ?: style?.icon?.let { icon(it, 24, look.iconInk(false)) }
    val lead = style?.lead?.let { d ->
        ImageView(this).apply {
            setImageDrawable(d)
            setColorFilter(if (dark) DARK_TEXT_2 else fg)
        }.also { v ->
            restyle += { focused ->
                val plate = if (focused) rowPlate() else null
                v.setColorFilter(plate?.look?.iconInk(true) ?: if (dark) DARK_TEXT_2 else fg)
            }
        }
    }
    val line = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        lead?.let { addView(it, LinearLayout.LayoutParams(dp(20), dp(20)).apply { marginEnd = dp(12) }) }
        iconView?.let { addView(it, LinearLayout.LayoutParams(dp(24), dp(24)).apply { marginEnd = dp(16) }) }
        addView(LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            addView(name)
            sub?.let { addView(it, LinearLayout.LayoutParams(wrap, wrap).apply { topMargin = dp(2) }) }
        }, LinearLayout.LayoutParams(0, wrap, 1f))
    }
    val end = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
    fun endIcon(res: Int, size: Int) = icon(res, size, look.valueInk()).also { v ->
        end.addView(v, LinearLayout.LayoutParams(dp(size), dp(size)).apply { marginStart = dp(6) })
        restyle += { f -> v.setColorFilter(rowLook(f).valueInk(f)) }
    }
    style?.thumb?.let { (choice, forDark) ->
        end.addView(wallpaperThumb(choice, forDark), LinearLayout.LayoutParams(dp(80), dp(45)))
    }
    var below: View? = null
    when {
        options != null -> {
            val (view, paint) = if (style.art != null) artChoices(style.art, options, value) else choices(options, value, stacked)
            restyle += paint
            if (stacked) below = view else end.addView(view)
        }
        value == TOGGLE_ON || value == TOGGLE_OFF -> {
            val (view, paint) = switch(value == TOGGLE_ON)
            restyle += paint
            end.addView(view, LinearLayout.LayoutParams(dp(44), dp(24)))
        }
        value == CHOSEN -> endIcon(R.drawable.ms_check, 22)
        else -> {
            val opens = value.endsWith("›") // a row that opens a page ends in a chevron, not the "›" character
            val text = value.removeSuffix("›").trim()
            if (text.isNotEmpty()) {
                val shown = label(text, 15f, look).apply { setTextColor(look.valueInk()); rowShadow(this) }
                end.addView(shown, LinearLayout.LayoutParams(wrap, wrap).apply { marginStart = dp(16) })
                restyle += { f ->
                    val ink = rowLook(f).valueInk(f)
                    shown.setTextColor(ink)
                    // A row stepped with Left and Right shows its arrows while focused.
                    if (step != null && style?.enabled != false) shown.setCompoundDrawablesRelative(if (f) arrow(R.drawable.ms_chevron_left, ink) else null, null,
                        if (f) arrow(R.drawable.ms_chevron_right, ink) else null, null)
                }
            }
            if (opens) endIcon(R.drawable.ms_chevron_right, 22)
        }
    }
    if (style?.ext == true) endIcon(R.drawable.ms_open_in_new, 18)
    if (end.childCount > 0) line.addView(end, LinearLayout.LayoutParams(wrap, wrap).apply { marginStart = dp(12) })
    if (style?.enabled == false) line.alpha = 0.45f
    return LinearLayout(this).apply {
        id = View.generateViewId()
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(16), dp(if (stacked) 12 else 6), dp(16), dp(if (stacked) 14 else 6))
        minimumHeight = dp(if (sub != null) 68 else if (homePack.floatSettings) 50 else 56)
        addView(line, LinearLayout.LayoutParams(MATCH_PARENT, wrap))
        below?.let { addView(it, LinearLayout.LayoutParams(MATCH_PARENT, wrap).apply { topMargin = dp(10); marginStart = if (iconView != null) dp(40) else 0 }) }
        setOnClickListener { if (style?.enabled != false) action() }
        panelFocus(this, if (homePack.floatSettings) 15 else 12, style?.help, style?.area, title) { focused ->
            val on = rowLook(focused)
            // The title glides to bright rather than snapping, so moving through the list feels smooth.
            ValueAnimator.ofArgb(name.currentTextColor, if (focused) on.focusInk() else look.restInk()).apply {
                duration = 160
                interpolator = DECELERATE
                addUpdateListener { a -> name.setTextColor(a.animatedValue as Int) }
            }.start()
            if (style?.logo == null) iconView?.let { v -> style?.icon?.let { v.setImageResource(if (focused) filled(it) else it) }; v.setColorFilter(on.iconInk(focused)) }
            sub?.setTextColor(on.valueInk(focused))
            restyle.forEach { it(focused) }
        }
        tag = if (style?.enabled == false) null else step // dispatchKeyEvent calls it for Left (-1) and Right (+1)
    }
}

internal fun MainActivity.arrow(res: Int, color: Int) = getDrawable(res)!!.mutate().apply { setBounds(0, 0, dp(18), dp(18)); setTint(color) }

/** The wallpaper as a big picture at the top of the main list, its name under it: what people change most. */
internal fun MainActivity.heroRow(title: String, name: String, style: RowStyle, action: () -> Unit): View {
    val (choice, forDark) = style.thumb!!
    val t = label(title, 16f, look).apply { setTextColor(look.restInk()); rowShadow(this) }
    val n = label(name, 13f, look).apply { setTextColor(look.valueInk()); rowShadow(this) }
    val chevron = icon(R.drawable.ms_chevron_right, 22, look.valueInk())
    return LinearLayout(this).apply {
        id = View.generateViewId()
        orientation = LinearLayout.VERTICAL
        setPadding(dp(8), dp(8), dp(8), dp(10))
        addView(wallpaperThumb(choice, forDark, big = true).apply {
            (background as GradientDrawable).cornerRadius = dp(10).toFloat() // follows the plate's corner, 8 dp inside it
        }, LinearLayout.LayoutParams(MATCH_PARENT, dp(64)))
        addView(LinearLayout(context).apply {
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(8), dp(10), dp(8), 0) // its arrow under the other rows' arrows
            addView(LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                addView(t)
                addView(n)
            }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            addView(chevron)
        }, LinearLayout.LayoutParams(MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        setOnClickListener { action() }
        panelFocus(this, 18, style.help, style.area, title) { f ->
            val on = rowLook(f)
            t.setTextColor(if (f) on.focusInk() else look.restInk())
            n.setTextColor(on.valueInk(f))
            chevron.setColorFilter(on.valueInk(f))
        }
    }
}

/**
 * Every choice at once. The picked one has an outline and a light tint, never a solid fill, so the focused row stays
 * the brightest thing on the panel. Left and Right still step through them. Returns the view and its focus restyle.
 */
internal fun MainActivity.choices(options: List<Pair<String, Int?>>, picked: String, stacked: Boolean = false): Pair<View, (Boolean) -> Unit> {
    val pills = options.map { (text, iconRes) ->
        label(text, 14f, look).apply {
            gravity = Gravity.CENTER
            // Under the title the choices share the row's width, icon above name, so four of them still fit.
            if (stacked) { maxLines = 2; setPadding(dp(4), dp(6), dp(4), dp(6)) } else setPadding(dp(10), dp(5), dp(10), dp(5))
            rowShadow(this)
            if (text == picked) typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            iconRes?.let { res ->
                val d = getDrawable(if (text == picked) filled(res) else res)!!.mutate().apply { setBounds(0, 0, dp(if (stacked) 20 else 16), dp(if (stacked) 20 else 16)) }
                if (stacked) setCompoundDrawablesRelative(null, d, null, null) else setCompoundDrawablesRelative(d, null, null, null)
                compoundDrawablePadding = dp(if (stacked) 4 else 5)
            }
        }
    }
    val box = LinearLayout(this).apply {
        gravity = Gravity.CENTER_VERTICAL
        pills.forEachIndexed { i, p ->
            addView(p, LinearLayout.LayoutParams(if (stacked) 0 else LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT, if (stacked) 1f else 0f)
                .apply { if (i > 0) marginStart = dp(4) })
        }
    }
    val line = (resources.displayMetrics.density * 1.5f).toInt()
    val paint = { focused: Boolean ->
        val l = rowLook(focused)
        pills.forEachIndexed { i, p ->
            val on = options[i].first == picked
            val c = if (on) (if (focused) l.focusInk() else l.restInk()) else l.valueInk(focused)
            p.setTextColor(c)
            p.compoundDrawablesRelative.filterNotNull().forEach { it.setTint(c) }
            val accent = if (l === look) glassLook().accent() else l.glass.accent()
            p.background = if (!on) null else GradientDrawable().apply {
                cornerRadius = dp(9).toFloat()
                setColor(accent?.let { it and 0xFFFFFF or ((if (focused) 0x4D else 0x33) shl 24) } ?: l.ink(if (focused) .16f else .09f))
                setStroke(line, accent ?: l.ink(if (focused) .85f else .45f))
            }
        }
    }
    paint(false)
    return box to paint
}

/** Choices drawn as small pictures of what they do ([OptionArt]), each with its name under it. */
internal fun MainActivity.artChoices(kind: String, options: List<Pair<String, Int?>>, picked: String): Pair<View, (Boolean) -> Unit> {
    val cells = options.mapIndexed { i, (text, _) ->
        Triple(OptionArt(kind, i, resources.displayMetrics.density), label(text, 13f, look).apply { gravity = Gravity.CENTER; rowShadow(this) }, text == picked)
    }
    val box = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        // More than four do not fit side by side: three on a line.
        cells.chunked(if (cells.size > 4) 3 else 4).forEachIndexed { i, line ->
            addView(LinearLayout(context).apply {
                for ((art, name, _) in line) addView(LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL
                    gravity = Gravity.CENTER_HORIZONTAL
                    addView(View(context).apply { background = art }, LinearLayout.LayoutParams(dp(if (line.size > 3) 68 else 76), dp(42)))
                    addView(name, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(6) })
                }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            }, LinearLayout.LayoutParams(MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { if (i > 0) topMargin = dp(12) })
        }
    }
    val paint = { focused: Boolean ->
        val l = rowLook(focused)
        for ((art, name, on) in cells) {
            art.ink = l.fg
            art.on = on
            art.focused = focused
            art.invalidateSelf()
            name.setTextColor(if (on) (if (focused) l.focusInk() else l.restInk()) else l.valueInk(focused))
            name.typeface = Typeface.create(if (on) "sans-serif-medium" else "sans-serif", Typeface.NORMAL)
        }
    }
    paint(false)
    return box to paint
}

/** A small picture of a wallpaper (plain ones are their colour), decoded small off the UI thread; [big] for the hero card. */
internal fun MainActivity.wallpaperThumb(choice: String, forDark: Boolean, big: Boolean = false) = ImageView(this).apply {
    background = GradientDrawable().apply {
        cornerRadius = dp(if (big) 14 else 8).toFloat()
        setColor(if (choice.startsWith("plain:")) (if (forDark) DARK_BG else 0xFFF3F5F7.toInt()) else look.ink(.08f))
        setStroke(1, look.ink(.16f))
    }
    clipToOutline = true
    if (!choice.startsWith("plain:")) {
        // A picture icon while it loads, and if it can't (Bing not downloaded yet, file gone).
        scaleType = ImageView.ScaleType.CENTER_INSIDE
        setPadding(dp(10), dp(6), dp(10), dp(6))
        setImageResource(R.drawable.ms_wallpaper)
        setColorFilter(look.ink(.4f))
    }
    // Fixed pictures keep their small copy, so a grid opened again shows them at once; Bing, shows and folders change.
    // Shuffle's first scene can change when files are removed: re-read its cached poster instead of pinning a stale thumb.
    val key = "$choice|$big".takeIf { choice != VIDEO_SHUFFLE && listOf("pack:", "file:", "video:", "photo:").any { choice.startsWith(it) } }
    val cached = key?.let { thumbCache.get(it) }
    if (cached != null) {
        scaleType = ImageView.ScaleType.CENTER_CROP
        setPadding(0, 0, 0, 0)
        clearColorFilter()
        setImageBitmap(cached)
    } else if (!choice.startsWith("plain:")) io.execute {
        val bmp = key?.let { thumbCache.get(it) } ?: try {
            // 1920 px wide comes out 120 for a row, 480 for the hero card
            val small = BitmapFactory.Options().apply { inSampleSize = if (big) 4 else 16 }
            when {
                choice == Bing.CHOICE -> BitmapFactory.decodeFile(Bing.file(this@wallpaperThumb).path, small)
                choice == ShowsWall.CHOICE -> BitmapFactory.decodeFile(ShowsWall.file(this@wallpaperThumb).path, small)
                choice.startsWith("file:") -> BitmapFactory.decodeFile(File(wallpaperDir(), choice.removePrefix("file:")).path, small)
                choice.startsWith("pack:") -> BitmapFactory.decodeFile(File(packDir(), choice.removePrefix("pack:")).path, small)
                choice == VIDEO_SHUFFLE -> wallpaperDir()?.let { shuffleCatalogFiles(videoScenes(this@wallpaperThumb), it).firstOrNull() }?.let { videoPoster(it) }?.let { p ->
                    val w = if (big) 480 else 160
                    Bitmap.createScaledBitmap(p, w, maxOf(1, w * p.height / p.width), true).also { if (it !== p) p.recycle() }
                }
                choice.startsWith("video:") -> File(wallpaperDir(), choice.removePrefix("video:")).takeIf { it.isFile }?.let { videoPoster(it) }?.let { p ->
                    val w = if (big) 480 else 160
                    Bitmap.createScaledBitmap(p, w, maxOf(1, w * p.height / p.width), true).also { if (it !== p) p.recycle() }
                }
                choice.startsWith("photo:") -> choice.substringAfter(':').toLongOrNull()?.let { mediaPhotoThumb(it, big) }
                choice.startsWith("folder:") -> {
                    val ids = folderPhotos(contentResolver, choice)
                    val active = choice == currentWallpaper(forDark)
                    val selected = if (active) savedPhotoSelection() else emptySet()
                    val id = prefs.getLong(photoKey(forDark), -1).takeIf { active && it in ids }
                        ?: ids.firstOrNull { selected.isEmpty() || it in selected }
                    id?.let { mediaPhotoThumb(it, big) }
                }
                else -> null
            }
        } catch (e: Exception) {
            null
        }
        if (bmp != null && key != null) thumbCache.put(key, bmp)
        if (bmp != null) ui.post {
            if (isDestroyed) return@post
            scaleType = ImageView.ScaleType.CENTER_CROP
            setPadding(0, 0, 0, 0)
            clearColorFilter()
            setImageBitmap(bmp)
        }
    }
}

internal fun MainActivity.showHelp(text: String?) = findViewById<TextView>(R.id.settingsHelp).apply {
    this.text = text
}

internal fun MainActivity.toggle(on: Boolean) = if (on) TOGGLE_ON else TOGGLE_OFF

/** On/off: a filled track with a big knob right when on, an outline with a small knob left when off. */
internal fun MainActivity.switch(on: Boolean): Pair<View, (Boolean) -> Unit> {
    val knob = View(this)
    val track = FrameLayout(this).apply {
        addView(knob, FrameLayout.LayoutParams(dp(if (on) 18 else 12), dp(if (on) 18 else 12), Gravity.CENTER_VERTICAL or if (on) Gravity.END else Gravity.START).apply {
            marginStart = dp(6)
            marginEnd = dp(3)
        })
    }
    val paint = { focused: Boolean ->
        val l = rowLook(focused)
        val c = if (on) (if (focused) l.focusInk() else l.restInk()) else l.valueInk(focused)
        track.background = GradientDrawable().apply {
            cornerRadius = dp(12).toFloat()
            if (on) setColor((if (l === look) glassLook().accent() else l.glass.accent()) ?: c) else setStroke(dp(2), c)
        }
        knob.background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(if (!on) c else if (l.dark) Color.BLACK else Color.WHITE)
        }
    }
    paint(false)
    return track to paint
}

/**
 * The ground of what you type in, a text field or a PIN digit: solid [inputSolid] while it is [active], so it stands out
 * on any panel without a rim, and a veil of the ink at [rest]. Its text is [inputInk].
 */
internal fun MainActivity.inputFill(active: Boolean, rest: Float) = GradientDrawable().apply {
    cornerRadius = dp(8).toFloat()
    setColor(if (active) inputSolid() else look.ink(rest))
}

/** Pure black in light mode, not the softer ink: on light glass an empty PIN box needs all the room between it and the panel. */
internal fun MainActivity.inputSolid() = if (dark) Color.WHITE else Color.BLACK

/** What reads on [inputFill]. */
internal fun MainActivity.inputInk(active: Boolean) =
    if (active) inkFor(listOf(floatArrayOf(Color.luminance(inputSolid())))) else look.focusInk()

/** A one-line text box for the top of a settings page, inside its own holder; [done] gets the trimmed text. */
internal fun MainActivity.textField(text: String, hint: String, flags: Int, ime: Int, done: (String) -> Unit): EditText {
    val field = EditText(this).apply {
        id = View.generateViewId()
        setText(text)
        setSelection(text.length)
        this.hint = hint
        textSize = 14f
        isSingleLine = true
        inputType = if (flags and InputType.TYPE_MASK_CLASS == 0) InputType.TYPE_CLASS_TEXT or flags else flags
        imeOptions = ime
        setPadding(dp(14), 0, dp(14), 0)
        val restyle = { on: Boolean ->
            val ink = inputInk(on)
            background = inputFill(on, rest = 0.12f)
            setTextColor(ink)
            setHintTextColor(ink and 0xFFFFFF or 0xBF000000.toInt()) // 75%: quieter than what you type, and still 4.5:1
            // The system's cursor is pale teal, lost on white. Before Android 10 it stays; the fill shows the focus.
            if (Build.VERSION.SDK_INT >= 29) textCursorDrawable = GradientDrawable().apply { setSize(dp(2), 0); setColor(ink) }
        }
        restyle(false)
        setOnFocusChangeListener { _, focused -> restyle(focused) }
        setOnEditorActionListener { v, _, _ -> done(v.text.toString().trim()); true }
    }
    LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(0, dp(4), 0, 0)
        addView(field, LinearLayout.LayoutParams(MATCH_PARENT, dp(44)))
    }
    return field
}
