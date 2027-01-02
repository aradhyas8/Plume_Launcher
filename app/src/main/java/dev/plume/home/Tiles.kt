package dev.plume.home

import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.Outline
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.Rect
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.InsetDrawable
import android.graphics.drawable.LayerDrawable
import android.os.SystemClock
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import dev.plume.MainActivity
import dev.plume.MainActivity.Companion.ACCENTS
import dev.plume.MainActivity.Companion.DECELERATE
import dev.plume.MainActivity.Companion.FLAT_ICONS
import dev.plume.MainActivity.Companion.GLYPHS
import dev.plume.MainActivity.Companion.GREYSCALE
import dev.plume.MainActivity.Companion.HDMI
import dev.plume.MainActivity.Companion.INK_MARK
import dev.plume.MainActivity.Companion.ROW_TILES
import dev.plume.R
import dev.plume.ui.FROSTED
import dev.plume.ui.dp
import dev.plume.ui.fittingLabel
import dev.plume.wallpaper.glassActive
import java.lang.ref.WeakReference

/** The icon styles, in the order the setting steps through them. */
internal val ICON_STYLE_KEYS = listOf("mono", "colour", "banner", "bannermono")

/** Banner and Monochrome banner: the row shows the apps' own pictures in 16:9 tiles. */
internal fun isBannerStyle(style: String) = style.startsWith("banner")

/** The style a stored choice means. Before styles, Colour was an on/off setting ([oldColour]): it decides until a style is picked. */
internal fun iconStyleOf(stored: String?, oldColour: Boolean) =
    stored?.takeIf { it in ICON_STYLE_KEYS } ?: if (oldColour) "colour" else "mono"

/** [art] is a banner-shaped icon pack picture; it skips the size check, as packs ship small artwork. */
internal fun MainActivity.bannerTile(a: App, art: Drawable? = null): View? {
    val w = homeApps.bannerWidth()
    val banner = bannerSource(a, art, w?.let { bannerReadWidth(it) } ?: 0) ?: return null
    // Drawn once, centre-cropped, at the tile's exact size: a row of banners then costs ~80 KB each, not the
    // banner's own size, and the full-size banner isn't kept. An icon-size column's width isn't known until layout.
    val bmp = w?.let { bannerBitmap(banner, it) }
    // Monochrome banner: grey at rest, in colour while selected, as the marks brighten in dark mode.
    val grey = homeApps.iconStyle() == "bannermono"
    val rest = if (dark) 0.8f else 1f
    val pic = ImageView(this).apply {
        bmp?.let { setImageBitmap(it) }
        scaleType = ImageView.ScaleType.FIT_XY
        if (grey) { colorFilter = GREYSCALE; alpha = rest }
    }
    // A colour banner rests dimmed a little, so the selected one, risen out of the row, also stands out in
    // brightness. The dim fades over the same 160 ms as the lift.
    val dim = View(this).apply { setBackgroundColor(Color.BLACK); alpha = if (grey) 0f else look.bannerDim }
    val col = FrameLayout(this).apply {
        addView(pic, MATCH_PARENT, MATCH_PARENT)
        addView(dim, MATCH_PARENT, MATCH_PARENT)
        tag = a.pkg
        setOnClickListener { launch(a) }
    }
    if (w == null) {
        // An icon-size column banner fills the column: rasterize once the column's box is measured, not at a row
        // tile width.
        val onLayout = object : View.OnLayoutChangeListener {
            override fun onLayoutChange(v: View, left: Int, top: Int, right: Int, bottom: Int,
                                        oldLeft: Int, oldTop: Int, oldRight: Int, oldBottom: Int) {
                val width = homeApps.bannerWidth() ?: return
                if (right - left != width) return
                v.removeOnLayoutChangeListener(this)
                bannerBitmap(banner, width)?.let { pic.setImageBitmap(it) }
            }
        }
        col.addOnLayoutChangeListener(onLayout)
    }
    // In an icon column only the gap is above it, and 2 dp of that stay free when it is moved.
    val column = homeApps.iconColumn()
    style(col, dp(look.shape.tileRadius), card = false, lift = partLift(look.focus.lift, BANNER_LIFT), rise = !column,
        top = if (column) ICON_ROW_GAP - 2 else BLEED_TOP) { focused ->
        if (!grey) dim.animate().alpha(if (focused) 0f else look.bannerDim).setDuration(look.focus.duration).start()
        if (!grey) return@style
        pic.colorFilter = if (focused) null else GREYSCALE
        pic.animate().alpha(if (focused) 1f else rest).setDuration(look.focus.duration).start()
    }
    return col
}

/** The banner to draw for [a]: [art] when given, else the app's own, unless that is too small to stay sharp. Null for an input. */
private fun MainActivity.bannerSource(a: App, art: Drawable?, wide: Int = 0): Drawable? {
    if (a.pkg.startsWith(HDMI)) return null
    val own = if (art == null) AppPictures.read(this, a.pkg, banner = true, wide = wide) else null
    val banner = art ?: own ?: homeApps.appBanner(a) ?: return null
    if (art == null && own == null && banner.intrinsicWidth in 1 until homeApps.rowTileWidth(ROW_TILES)) return null
    return banner
}

private fun MainActivity.bannerReadWidth(w: Int) = kotlin.math.ceil(w * look.focus.lift).toInt()

/** Banner-shaped art from the icon pack, unless the person uploaded a banner of their own. */
private fun MainActivity.packBanner(a: App): Drawable? =
    a.launch.component?.flattenToString()?.takeIf { !a.pkg.startsWith(HDMI) && !AppPictures.has(this, a.pkg, banner = true) }
        ?.let { iconPack?.banner(resources, it) }

/** An item's banner for [a]: the same picture a banner tile shows, baked 16:9 at [w] px; null when the app has none. */
internal fun MainActivity.appBannerDrawable(a: App, w: Int): Drawable? =
    bannerSource(a, packBanner(a), bannerReadWidth(w))?.let { bannerBitmap(it, w) }?.let { BitmapDrawable(resources, it) }

/** The banner centre-cropped into a 16:9 [w]-wide bitmap, or null when that leaves nothing to draw. */
private fun bannerBitmap(banner: Drawable, w: Int): Bitmap? {
    val h = w * 9 / 16
    if (w <= 0 || h <= 0) return null
    val bw = banner.intrinsicWidth.takeIf { it > 0 } ?: w
    val bh = banner.intrinsicHeight.takeIf { it > 0 } ?: h
    val scale = maxOf(w.toFloat() / bw, h.toFloat() / bh)
    val dw = (bw * scale).toInt()
    val dh = (bh * scale).toInt()
    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    (banner as? BitmapDrawable)?.isFilterBitmap = true
    banner.setBounds((w - dw) / 2, (h - dh) / 2, (w - dw) / 2 + dw, (h - dh) / 2 + dh)
    banner.draw(Canvas(bmp))
    return bmp
}

/** What picture an app gets and which rule gave it: [appTile] sizes and backs the tile by the rule. */
private class AppPicture(val mark: Mark, val logo: Pair<Int, Boolean>? = null, val accent: Int? = null)

/**
 * The picture of an app, by the row's rules in order: the icon pack's, the person's upload, an input's mark, a brand
 * logo, the icon's own symbol, then its icon (grey unless Colour). [onColour]: the tile has the app's colour behind it.
 */
private fun MainActivity.appPicture(a: App, labeled: Boolean, bannerRow: Boolean, onColour: Boolean): AppPicture {
    val component = if (a.pkg.startsWith(HDMI)) null else a.launch.component?.flattenToString()
    component?.let { iconPack?.icon(resources, it) }?.let { packed ->
        // A person's uploaded icon keeps precedence over a globally selected pack.
        if (labeled || bannerRow || !AppPictures.has(this, a.pkg, banner = false)) {
            val drawable = homeApps.customIcon(a.pkg) ?: packed
            val colour = homeApps.colourIcons()
            if (!colour) drawable.colorFilter = GREYSCALE
            return AppPicture(Mark(drawable, false, filter = if (colour) null else GREYSCALE))
        }
    }
    val logo = LOGOS[a.pkg]
    // Colour mode keeps the same marks, tinted with the brand colour (or the colour the app's icon is mostly).
    val colour = homeApps.colourIcons()
    val uploaded = if (!labeled && !a.pkg.startsWith(HDMI) && !isBannerStyle(homeApps.iconStyle())) AppPictures.read(this, a.pkg, banner = false) else null
    val custom = uploaded?.apply { if (!colour) colorFilter = GREYSCALE } ?: homeApps.customIcon(a.pkg)
    if (custom != null) return AppPicture(Mark(custom, false, filter = if (uploaded != null && !colour) GREYSCALE else null))
    if (a.pkg.startsWith(HDMI)) return AppPicture(Mark(a.icon, true, BRAND_COLOURS[hdmiIcon(a.label, true)]?.takeIf { colour }))
    if (logo != null) return AppPicture(Mark(getDrawable(logo.first)!!, true, BRAND_COLOURS[a.pkg]?.takeIf { colour }), logo = logo)
    cachedGlyph(a)?.let { g ->
        val accent = cachedAccent(a)
        return AppPicture(Mark(g, true, if (colour) accent else null), accent = accent)
    }
    // A copy: greying the shared icon itself would keep it grey after switching to colour.
    val copy = a.icon.constantState?.newDrawable(resources) ?: a.icon
    val ownColour = colour || onColour
    return AppPicture(Mark(if (ownColour) copy else copy.mutate().apply { colorFilter = GREYSCALE }, false,
        filter = if (ownColour) null else GREYSCALE))
}

/** The picture of [a] for a theme's own tile: the home row's rules, without the banner and the name. */
internal fun MainActivity.appMark(a: App): Mark = appPicture(a, labeled = false, bannerRow = false, onColour = false).run {
    // A wordmark is the middle third of a square picture: alone, it can be as wide as the node.
    if (logo?.second == true) Mark(InsetDrawable(mark.drawable, 0f, -1f, 0f, -1f), mark.mono, mark.tint, mark.filter) else mark
}

/**
 * The icon from [load] as one small picture, shared by every view that shows [key]'s. An adaptive icon draws its layers again
 * each time its view comes back, in software on the UI thread: 160 ms for an app that brings a layer as big as the screen.
 */
internal fun MainActivity.flatIcon(key: String, load: () -> Drawable): Drawable {
    val flat = FLAT_ICONS[key]?.get() ?: load().let { icon ->
        if (icon !is AdaptiveIconDrawable) return icon
        val size = dp(128) // as big as a theme shows one
        Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888).also {
            icon.setBounds(0, 0, size, size)
            icon.draw(Canvas(it))
            it.setHasMipMap(true) // most views show it much smaller
            FLAT_ICONS[key] = WeakReference(it)
        }
    }
    return BitmapDrawable(resources, flat)
}

/** The icon of [pkg] in its own colours, whatever the icon style: the person's picture, the icon pack's, then the app's. Null for what is no app: an input has a mark only. */
internal fun MainActivity.ownIcon(pkg: String): Drawable? {
    if (pkg.startsWith(HDMI)) return null
    val app = apps.firstOrNull { it.pkg == pkg } ?: return try { flatIcon(pkg) { packageManager.getApplicationIcon(pkg) } } catch (_: PackageManager.NameNotFoundException) { null }
    return AppPictures.read(this, pkg, banner = false)
        ?: app.launch.component?.flattenToString()?.let { iconPack?.icon(resources, it) }
        ?: flatIcon("$pkg own") { app.icon.run { constantState?.newDrawable(resources) ?: this } } // the app's icon is shared
}

/** The home row shows marks only by default (see rowNames); the All apps grid always labels them. */
internal fun MainActivity.appTile(a: App, labeled: Boolean = true, window: Boolean = false, forceName: Boolean = false): View {
    val bannerRow = !labeled && !window && isBannerStyle(homeApps.iconStyle())
    if (bannerRow) {
        // Order: the person's uploaded banner, then banner-shaped pack art, then the app's own banner. All go
        // through bannerTile, so Banner and Monochrome banner treat them the same at every row size.
        bannerTile(a, packBanner(a))?.let { it.contentDescription = a.label; return it }
    }
    // A banner style, an app with no banner: its own colour behind its mark in white, so the row doesn't mix pictures
    // and grey squares. HDMI tiles keep the plain mark.
    val onColour = !labeled && isBannerStyle(homeApps.iconStyle()) && !a.pkg.startsWith(HDMI)
    val pic = appPicture(a, labeled, bannerRow, onColour)
    val mark = pic.mark
    val name = a.label.takeIf { labeled }
    val logo = pic.logo
    val t = when {
        !mark.mono -> tile(name, mark.drawable, false, a.pkg) { launch(a) }
        a.pkg.startsWith(HDMI) -> tile(name, mark.drawable, true, a.pkg, tint = mark.tint) { launch(a) }
        logo != null -> tile(name.takeIf { forceName || !logo.second }, mark.drawable, true, a.pkg,
            wordmarkInset = if (!logo.second) null else if (labeled) dp(28) else homeApps.wordmarkInset(),
            tint = if (onColour && BRAND_COLOURS[a.pkg] != null) Color.WHITE else mark.tint) { launch(a) }
            .also { if (onColour) BRAND_COLOURS[a.pkg]?.let { c -> it.backgroundTintList = ColorStateList.valueOf(homeApps.deepen(c)) } }
        else -> tile(name, mark.drawable, true, a.pkg, tint = if (onColour && pic.accent != null) Color.WHITE else mark.tint) { launch(a) }
            .also { if (onColour && pic.accent != null) it.backgroundTintList = ColorStateList.valueOf(homeApps.deepen(pic.accent)) }
    }
    t.contentDescription = a.label
    return t
}

/**
 * An app as one line of an icon-size column: its square tile ([size] dp), and its name beside it when [named]. The
 * line takes focus and lifts/rises with the theme's focus tokens; the tile brightens to the lit card/glass fill
 * instead of drawing a plate, and with no name the tile still sits at the line's start, so icons line up with and
 * without names. The tile is [appTile]'s, so every icon style, picture and fallback stays as the row has them.
 */
internal fun MainActivity.iconRow(a: App, size: Int, named: Boolean): View {
    val tile = appTile(a, labeled = false).apply { isFocusable = false }
    // A wordmark is cropped to fill a wide row tile; a square tile fits it whole inside its inset instead.
    val mark = (tile as? ViewGroup)?.getChildAt(0) as? ImageView
    mark?.takeIf { it.scaleType == ImageView.ScaleType.CENTER_CROP }?.scaleType = ImageView.ScaleType.FIT_CENTER
    val radius = dp(look.shape.tileRadius)
    val rest = tile.background
    val lit = Baked(baked, cardBakeKey(look, lookRev, radius, lit = true),
        GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(look.cardLitTop, look.cardLitBottom)).apply {
            setDither(true)
            cornerRadius = radius.toFloat()
        })
    val name = if (named) fittingLabel(a.label, look.type.tileLabelSize.toFloat(), look).apply { gravity = Gravity.CENTER_VERTICAL } else null
    val line = LinearLayout(this).apply {
        gravity = Gravity.CENTER_VERTICAL
        setPaddingRelative(dp(8), 0, dp(if (named) 12 else 8), 0)
        addView(tile, LinearLayout.LayoutParams(dp(size), dp(size)))
        name?.let { addView(it, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(16) }) }
        tag = a.pkg
        contentDescription = a.label
        setOnClickListener { tile.performClick() }
    }
    // Its icon has the gap and the line's own padding above it; 2 dp of that stay free when it is moved.
    style(line, radius, card = false, top = ICON_ROW_GAP + ICON_ROW_PAD - 2, sheen = false, shadow = false) { focused ->
        tile.background = if (focused) lit else rest
        if (dark) mark?.animate()?.alpha(if (focused) 1f else 0.8f)?.setDuration(look.focus.duration)?.start()
        if (glassActive()) glass.kick(260) // the line's lift moves its frosted tile
        homeApps.paintRow(line)
        name?.setActive(focused && !homeApps.editing) // a name too wide for its line scrolls while selected, not while moving
    }
    line.background = null
    line.clipToOutline = false // no outline or clip around the line; the tile clips itself
    return line
}

/** White card: logo on top, name underneath. With no label the mark sits alone, centred, at one size. */
internal fun MainActivity.tile(label: String?, icon: Drawable, mono: Boolean, tag: String, wordmarkInset: Int? = null, tint: Int? = null, onClick: () -> Unit): View {
    val col = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER
    }
    val img = ImageView(this).apply {
        setImageDrawable(icon.mutate())
        scaleType = ImageView.ScaleType.FIT_CENTER
        if (mono) {
            setColorFilter(tint ?: fg)
            if (tint == null) this.tag = INK_MARK // no explicit tint: fitInk retints it against the wallpaper
        }
    }
    val text = label?.let {
        fittingLabel(it, look.type.tileLabelSize.toFloat(), look).apply {
            gravity = Gravity.CENTER
            setPadding(dp(6), dp(7), dp(6), 0)
        }
    }
    // Same card as light mode; in dark the marks rest slightly dimmed and brighten with focus.
    val restLogo = if (dark) 0.8f else 1f
    val restText = if (dark) 0.65f else 1f
    img.alpha = restLogo
    text?.alpha = restText
    style(col, dp(look.shape.tileRadius), card = true) { focused ->
        text?.setActive(focused) // a name too wide for the tile scrolls while it is selected
        if (!dark) return@style
        img.animate().alpha(if (focused) 1f else restLogo).setDuration(look.focus.duration).start()
        text?.animate()?.alpha(if (focused) 1f else restText)?.setDuration(look.focus.duration)?.start()
    }
    if (text == null) {
        // Icons share one height. Wordmarks sit in a square viewport, so fit them by width instead
        // (crop the empty top and bottom) or they shrink to a sliver.
        if (wordmarkInset != null) {
            img.scaleType = ImageView.ScaleType.CENTER_CROP
            img.setPadding(wordmarkInset, 0, wordmarkInset, 0)
        } else homeApps.insetMark(img)
        col.addView(img, LinearLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
    } else {
        col.addView(img, LinearLayout.LayoutParams(MATCH_PARENT, dp(26)))
        col.addView(text, LinearLayout.LayoutParams(MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
    }
    col.tag = tag
    col.setOnClickListener { onClick() }
    return col
}

/**
 * A mono mark from an adaptive icon's foreground layer (its symbol, without the coloured backplate),
 * cropped to the safe zone. Brightness becomes opacity: the light symbol becomes the mark, and dark
 * details in it (a note inside a circle) become holes, so the mono tint keeps them. Null for old
 * single-layer icons and for photo-like layers that fill the square, which keep the greyscale look.
 */
internal fun MainActivity.glyph(icon: Drawable): Bitmap? {
    val fg = (icon as? AdaptiveIconDrawable)?.foreground ?: return null
    val size = dp(96) // large, so a small symbol is still sharp after trimming and scaling up
    val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    // Layers are 108dp with the symbol inside the middle 72dp; drawing at 1.5x crops to that.
    fg.setBounds(-size / 4, -size / 4, size * 5 / 4, size * 5 / 4)
    fg.draw(Canvas(bmp))
    val px = IntArray(size * size)
    bmp.getPixels(px, 0, size, 0, 0, size, size)
    if (px.count { Color.alpha(it) > 200 } > px.size * 0.7) return null // a picture, not a symbol
    val alpha = FloatArray(px.size) { i ->
        val c = px[i]
        Color.alpha(c) * (0.2126f * Color.red(c) + 0.7152f * Color.green(c) + 0.0722f * Color.blue(c)) / 255f
    }
    val peak = alpha.max().takeIf { it > 0f } ?: return null
    // Stretch so the brightest part is fully opaque: an orange symbol shouldn't look dimmer than a white one.
    for (i in px.indices) px[i] = Color.argb((alpha[i] * 255f / peak).toInt().coerceAtMost(255), 255, 255, 255)
    bmp.setPixels(px, 0, size, 0, 0, size, size)
    // Trim to the visible mark (as a square, centred), so small symbols fill the tile like the logos do.
    val on = px.indices.filter { Color.alpha(px[it]) > 40 }.ifEmpty { return null }
    val l = on.minOf { it % size }; val r = on.maxOf { it % size }
    val t = on.minOf { it / size }; val b = on.maxOf { it / size }
    val side = maxOf(r - l, b - t) + 1
    val x = ((l + r + 1 - side) / 2).coerceIn(0, size - side)
    val y = ((t + b + 1 - side) / 2).coerceIn(0, size - side)
    return Bitmap.createBitmap(bmp, x, y, side, side)
}

/** glyph() walks every pixel, too slow to redo on each row rebuild; kept per app until the app changes. */
internal fun MainActivity.cachedGlyph(a: App): Drawable? {
    val bmp = if (a.pkg in GLYPHS) GLYPHS[a.pkg] else glyph(a.icon).also { GLYPHS[a.pkg] = it }
    return bmp?.let { BitmapDrawable(resources, it) }
}

/**
 * The colour an icon is mostly, for tinting its mark: the biggest hue among its vivid pixels (backplate
 * included, which is where most apps keep their colour). Null if it's all greys, or too close to the
 * card colour to read on it; the mark then stays the theme's mono colour.
 */
internal fun MainActivity.accent(icon: Drawable): Int? {
    val size = 32
    val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    icon.constantState?.newDrawable(resources)?.apply { setBounds(0, 0, size, size) }?.draw(Canvas(bmp)) ?: return null
    val px = IntArray(size * size).also { bmp.getPixels(it, 0, size, 0, 0, size, size) }
    bmp.recycle()
    val hsv = FloatArray(3)
    val buckets = px.filter { Color.alpha(it) > 200 }
        .filter { Color.colorToHSV(it, hsv); hsv[1] > 0.35f && hsv[2] > 0.3f }
        .groupBy { Color.colorToHSV(it, hsv); (hsv[0] / 30).toInt() } // 12 hue buckets
    val top = buckets.values.maxByOrNull { it.size }?.takeIf { it.size > px.size / 20 } ?: return null
    return Color.rgb(top.sumOf { Color.red(it) } / top.size, top.sumOf { Color.green(it) } / top.size, top.sumOf { Color.blue(it) } / top.size)
}

/** accent() per app, kept like GLYPHS; the contrast check is per theme, so it runs on every use. */
internal fun MainActivity.cachedAccent(a: App): Int? {
    val c = if (a.pkg in ACCENTS) ACCENTS[a.pkg] else accent(a.icon).also { ACCENTS[a.pkg] = it }
    val lum = c?.let { Color.luminance(it) } ?: return null
    return c.takeIf { if (dark) lum > 0.08f else lum < 0.6f }
}

/** How much more a banner grows than an icon tile: the theme's lift times this, as growth over 1. */
internal const val BANNER_LIFT = 1.5f

/** How much more a Continue watching card grows than an icon tile. */
internal const val CARD_LIFT = 1.25f

/**
 * The theme's [lift] for a part that grows [part] times as much: Classic's 1.08 gives banners 1.12 and cards 1.1,
 * as they always had, and a theme with no lift (1.0) gets none anywhere.
 */
internal fun partLift(lift: Float, part: Float) = 1 + (lift - 1) * part

/**
 * The scale a focused tile or card of [width] px grows to. It stops short of the gap ([gap] px), so even at the
 * largest size it doesn't cover its neighbours: each side grows by at most 0.6 of the gap, and never past the
 * scroller's [side] bleed, where it would be clipped.
 */
internal fun focusGrow(lift: Float, gap: Float, width: Float, side: Float) = minOf(lift, 1 + minOf(gap * 1.2f, side * 2) / width)

/** Classic's rise in dp: a theme's rise scales the lift-up against it. */
internal const val CLASSIC_RISE = 4

/**
 * How far a focused tile or card of [height] px rises: 6 % of its height, at least [floor] (4 dp), scaled by the
 * theme's [rise] against [CLASSIC_RISE]. Classic is unchanged, a theme's 2 rises half as far and 0 not at all. It
 * stops where the tile, grown to [grow], would leave the [top] room above it (the scroller's bleed, or a row title's gap).
 */
internal fun focusRise(height: Float, grow: Float, floor: Float, rise: Int, top: Float): Float {
    val classic = maxOf(height * 0.06f, floor)
    val scaled = classic * rise / CLASSIC_RISE
    return minOf(scaled, maxOf(0f, top - height * (grow - 1) / 2))
}

/** The room that stays free above a lifted row card, in dp. */
internal const val LIFT_CLEAR = 8

/** The room around the movement hint, in dp: with the 6 dp inside an icon's cell, the marks above it are 16 dp away. */
internal const val HINT_GAP = 10

/**
 * The height of a row card that wants [natural] px and has [room] px for itself and its lift: the tallest one that fits
 * with what it needs above it ([reach] of its height), and never under [least].
 */
internal fun fitCard(natural: Int, room: Int, least: Int, reach: (Float) -> Float): Int {
    var h = natural
    while (h > least && h + reach(h.toFloat()) > room) h--
    return h
}

/** How much higher than a selected one an app or a top bar icon rises while it is being moved, in dp. */
internal const val GRAB_RISE = 6

/**
 * The [extra] rise of a tile being moved, on top of the [risen] px it has as the selected one. Like [focusRise], it
 * stops where the tile, [height] px grown to [grow], would leave the [top] room above it.
 */
internal fun grabRise(height: Float, grow: Float, risen: Float, extra: Float, top: Float) =
    minOf(extra, maxOf(0f, top - height * (grow - 1) / 2 - risen))

/**
 * Whether [v] looks selected. A dialog has its own window, so the view behind it keeps the focus, ready for when the
 * dialog closes; until then only the dialog looks selected. Hold menus are not dialogs: the tile one opened from stays lifted.
 */
internal fun MainActivity.showsFocus(v: View) = v.isFocused && (setupDialog == null || v.rootView !== window.decorView)

/** Draws the focused view again, selected or at rest, after a dialog opened or closed. The focus itself does not move. */
internal fun MainActivity.repaintFocus() {
    currentFocus?.let { it.onFocusChangeListener?.onFocusChange(it, it.isFocused) }
    parts?.changed("topBar")
}

/**
 * tvOS-style focus, no outline: the focused card lifts (scale + shadow). Light mode adds a soft
 * top sheen; dark mode brightens the glass gradient instead (a white sheen would haze it grey).
 * Only transform/alpha/colour change, so it stays on the GPU and costs no re-layout.
 */
internal fun MainActivity.style(v: View, radius: Int, card: Boolean, lift: Float = look.focus.lift, frost: Boolean = true, rise: Boolean = true, top: Int = BLEED_TOP, sheen: Boolean = true, shadow: Boolean = true, own: Boolean = false, onFocus: ((Boolean) -> Unit)? = null) {
    fun gradient(top: Int, bottom: Int) = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(top, bottom)).apply {
        cornerRadius = radius.toFloat()
        setDither(true)
    }
    val sheenLayer = Baked(baked, sheenKey(look, lookRev, radius), gradient(look.sheenTop, look.sheenBottom)).apply { alpha = 0 }
    val rest = if (card) Baked(baked, cardBakeKey(look, lookRev, radius, lit = false), gradient(look.cardRestTop, look.cardRestBottom)) else null
    val lit = if (card) Baked(baked, cardBakeKey(look, lookRev, radius, lit = true), gradient(look.cardLitTop, look.cardLitBottom)) else null
    val frosted = frost && card && glassActive()
    if (frosted) glass.add(v, radius.toFloat(), sheen)
    // [own]: the view's background, elevation and translationZ belong to a theme part, which paints them itself.
    if (!own) v.background = if (dark && card) rimCard(radius, false, frosted = frosted) else rest ?: GradientDrawable().apply { cornerRadius = radius.toFloat() }
    if (!dark && sheen) v.foreground = sheenLayer
    v.clipToOutline = true
    if (!own) v.elevation = if (card) dp(2).toFloat() else 0f
    v.isFocusable = true
    v.isClickable = true
    v.setOnLongClickListener { if (!holdFired) fireHold(v); true }
    // Focus can land before the first layout (cold start, re-render, recreation): finish the lift once measured.
    var pendingFocus: View.OnLayoutChangeListener? = null
    fun applyFocus(focused: Boolean) {
        if (focused && (v.width <= 0 || v.height <= 0)) {
            if (pendingFocus == null) {
                val onLayout = object : View.OnLayoutChangeListener {
                    override fun onLayoutChange(view: View, left: Int, top: Int, right: Int, bottom: Int,
                                                oldLeft: Int, oldTop: Int, oldRight: Int, oldBottom: Int) {
                        if (showsFocus(view) && view.width > 0 && view.height > 0) {
                            view.removeOnLayoutChangeListener(this)
                            pendingFocus = null
                            applyFocus(true)
                        } else if (!showsFocus(view)) {
                            view.removeOnLayoutChangeListener(this)
                            pendingFocus = null
                        }
                    }
                }
                pendingFocus = onLayout
                v.addOnLayoutChangeListener(onLayout)
            }
            return
        }
        pendingFocus?.let { v.removeOnLayoutChangeListener(it); pendingFocus = null }
        val grow = if (focused) focusGrow(lift, dp(look.space.gridGap).toFloat(), v.width.toFloat(), dp(BLEED_SIDE).toFloat()) else 1f
        val h = v.height.toFloat()
        val risen = if (focused && rise) focusRise(h, grow, dp(CLASSIC_RISE).toFloat(), look.focus.rise, dp(top).toFloat()) else 0f
        val held = if (focused && v === homeApps.grabbed) grabRise(h, grow, risen, dp(GRAB_RISE).toFloat(), dp(top).toFloat()) else 0f
        val move = v.animate()
            .scaleX(grow).scaleY(grow)
            .translationY(-risen - held)
        if (!own) move.translationZ(if (focused && shadow) dp(14).toFloat() else 0f)
        move.setDuration(look.focus.duration).setInterpolator(DECELERATE).start()
    }
    // A tile built before the box width is known is laid out once at the fallback size before the row resizes it:
    // finish the lift against the size it finally has, not that transient one.
    v.addOnLayoutChangeListener { view, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom ->
        if (showsFocus(view) && (right - left != oldRight - oldLeft || bottom - top != oldBottom - oldTop)) applyFocus(true)
    }
    var was = false
    v.setOnFocusChangeListener { _, _ ->
        val focused = showsFocus(v)
        sheenLayer.alpha = if (focused) 255 else 0
        if (card && dark) v.background = rimCard(radius, focused, frosted = frosted)
        else if (card) v.background = if (focused) lit else rest
        if (frosted) glass.kick(260) // the lift moves the tile: its blur follows
        // A theme item that tests focus is moved by its own rules in [onFocus], which would cancel this lift before it shows.
        // Focus that stays is relift(): there only this moves it, for a grabbed tile.
        if (!own || rise || focused == was) applyFocus(focused)
        was = focused
        onFocus?.invoke(focused)
    }
}

/**
 * A dark-mode card on true black: near-black glass with a hairline rim, brighter along the top edge as if
 * lit from above. [lit] is the focused look: brighter glass and rim. [solid]: no see-through, for menus and
 * dialogs, which sit over other things and have to stay readable (light mode's are solid too).
 */
internal fun MainActivity.rimCard(radius: Int, lit: Boolean, solid: Boolean = false, frosted: Boolean = false): Drawable {
    val style = if (frosted) look.glass.active ?: FROSTED else null
    val top = if (lit) look.cardLitTop else look.cardRestTop
    val bottom = if (lit) look.cardLitBottom else look.cardRestBottom
    val stops = when {
        solid -> (top or 0xFF000000.toInt()) to (bottom or 0xFF000000.toInt())
        style != null -> (if (lit) look.glass.litTile() else look.glass.tile(false)).let { it to it }
        else -> top to bottom
    }
    val body = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(stops.first, stops.second)).apply {
        cornerRadius = radius.toFloat()
        if (style == null) setStroke(1, if (lit) look.rimSideLit else look.rimSide) // 1px, not 1dp: a hairline stays crisp
        setDither(true) // near black the gradient has ~8 steps; dithered, they don't show as bands
    }
    // Glass has no outline (its sheen and shadow give its shape, see GlassLayer); a solid card keeps its rim.
    if (style != null) return Baked(baked, rimBakeKey(look, lookRev, radius, lit, solid, frosted = true), body)
    return Baked(baked, rimBakeKey(look, lookRev, radius, lit, solid, frosted = false), LayerDrawable(arrayOf(body, ColorDrawable(if (lit) look.rimTopLit else look.rimTop))).apply {
        setLayerGravity(1, Gravity.TOP or Gravity.FILL_HORIZONTAL)
        setLayerHeight(1, 1)
        setLayerInsetLeft(1, radius)
        setLayerInsetRight(1, radius)
    })
}

/** A shape's fill with `glass`: the same surface wherever glass is painted, with Glass on or off. */
internal fun MainActivity.glassFill(radius: Int, lit: Boolean = false): Drawable =
    if (look.dark) rimCard(radius, lit, frosted = glassActive())
    else Baked(baked, cardBakeKey(look, lookRev, radius, lit), cardGradient(radius, lit))

private fun MainActivity.cardGradient(radius: Int, lit: Boolean = false) = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
    intArrayOf(if (lit) look.cardLitTop else look.cardRestTop, if (lit) look.cardLitBottom else look.cardRestBottom)).apply {
    cornerRadius = radius.toFloat()
    setDither(true)
}

/** [glassFill] drawn live, for a full-size surface that must not keep a full-screen baked bitmap. */
internal fun MainActivity.directGlassFill(radius: Int): Drawable {
    val body = cardGradient(radius)
    if (!look.dark) return body
    if (glassActive()) return body.apply { setColor(look.glass.tile(false)) }
    body.setStroke(1, look.rimSide)
    return LayerDrawable(arrayOf(body, ColorDrawable(look.rimTop))).apply {
        setLayerGravity(1, Gravity.TOP or Gravity.FILL_HORIZONTAL)
        setLayerHeight(1, 1)
        setLayerInsetLeft(1, radius)
        setLayerInsetRight(1, radius)
    }
}

/**
 * Draws [src] once into a bitmap, then only copies that bitmap. Drawn in software, so the dithering is real
 * and free afterwards; dithered on the GPU it costs every pixel on every frame, which tripled app-row jank on
 * the TV. Same look and size share one bitmap, so a row of tiles costs one.
 */
/**
 * Baked bitmaps under a byte budget, oldest first out: a new bitmap evicts from the front until the total fits.
 * [bytes] is one value's size. See [Baked]: a tile whose bitmap was evicted just bakes again.
 */
internal class BakedCache<V>(private val budget: Int = BAKED_BUDGET, private val bytes: (V) -> Int) : LinkedHashMap<String, V>() {
    override fun put(key: String, value: V): V? {
        val old = super.put(key, value)
        while (size > 1 && values.sumOf { bytes(it) } > budget) {
            val oldest = keys.firstOrNull() ?: break
            remove(oldest)
        }
        return old
    }
}

internal class Baked(private val baked: MutableMap<String, Bitmap>, private val key: String, private val src: Drawable) : Drawable() {
    private val paint = Paint(Paint.FILTER_BITMAP_FLAG)
    private var bmp: Bitmap? = null
    private var resizedAt = 0L
    override fun onBoundsChange(b: Rect) {
        src.setBounds(0, 0, b.width(), b.height())
        bmp = if (b.isEmpty) null else baked["$key ${b.width()}x${b.height()}"]
        resizedAt = SystemClock.uptimeMillis()
    }
    override fun draw(c: Canvas) {
        val b = bounds
        if (bmp == null && !b.isEmpty && SystemClock.uptimeMillis() - resizedAt > SETTLE_MS) {
            bmp = baked.getOrPut("$key ${b.width()}x${b.height()}") {
                Bitmap.createBitmap(b.width(), b.height(), Bitmap.Config.ARGB_8888).also { src.draw(Canvas(it)) }
            }
        }
        val m = bmp
        if (m != null) return c.drawBitmap(m, b.left.toFloat(), b.top.toFloat(), paint)
        // Still changing size (Cue opening): a new bitmap and texture upload per frame made every frame of the
        // shape change ~7 ms too long on the TV. Draw it live until the size holds, then bake that size.
        // This instance's alpha and tint go on src only for this draw: the baked bitmap is shared, so it must
        // hold the plain pixels (a sheen at alpha 0 would otherwise bake as a clear bitmap for every tile).
        src.alpha = paint.alpha
        src.colorFilter = paint.colorFilter
        c.save(); c.translate(b.left.toFloat(), b.top.toFloat()); src.draw(c); c.restore()
        src.alpha = 255
        src.colorFilter = null
        invalidateSelf()
    }
    override fun getOutline(o: Outline) { src.getOutline(o); o.offset(bounds.left, bounds.top) }
    override fun setAlpha(a: Int) { if (paint.alpha != a) { paint.alpha = a; invalidateSelf() } }
    override fun getAlpha() = paint.alpha
    override fun setColorFilter(f: ColorFilter?) { paint.colorFilter = f }
    // A tinted tile (Banner style, an app with no banner) is one solid colour in the card's shape.
    override fun setTintList(t: ColorStateList?) { paint.colorFilter = t?.let { PorterDuffColorFilter(it.defaultColor, PorterDuff.Mode.SRC_IN) }; invalidateSelf() }
    @Deprecated("Deprecated in Java") override fun getOpacity() = PixelFormat.TRANSLUCENT
}

private const val SETTLE_MS = 300L // a size that holds this long is baked

/**
 * Colour mode tints for the bundled marks: Simple Icons' brand hex, except where that's too dark to
 * read on dark cards (PlayStation, Prime Video) or grey (Google Play), where the brand's brighter blue/green is used.
 */
internal val BRAND_COLOURS = mapOf(
    "playstation" to 0xFF0070D1.toInt(),
    "xbox" to 0xFF107C10.toInt(),
    "nintendoswitch" to 0xFFE60012.toInt(),
    "com.netflix.ninja" to 0xFFE50914.toInt(),
    "com.stremio.one" to 0xFF8D3DAF.toInt(),
    "io.gh.reisxd.tizentube.cobalt" to 0xFFFF0000.toInt(),
    "com.google.android.youtube.tv" to 0xFFFF0000.toInt(),
    "com.google.android.youtube.tvmusic" to 0xFFFF0000.toInt(),
    "com.amazon.amazonvideo.livingroom" to 0xFF00A8E1.toInt(),
    "com.spotify.tv.android" to 0xFF1DB954.toInt(),
    "org.videolan.vlc" to 0xFFFF8800.toInt(),
    "com.android.vending" to 0xFF01875F.toInt(),
)

/** Monochrome brand marks (Simple Icons, CC0). `true` = wordmark, shown without a label. */
internal val LOGOS = mapOf(
    "com.netflix.ninja" to (R.drawable.logo_netflix to false),
    "com.stremio.one" to (R.drawable.logo_stremio to false),
    "io.gh.reisxd.tizentube.cobalt" to (R.drawable.logo_youtube to false),
    "com.google.android.youtube.tv" to (R.drawable.logo_youtube to false),
    "com.google.android.youtube.tvmusic" to (R.drawable.logo_youtubemusic to false),
    "com.amazon.amazonvideo.livingroom" to (R.drawable.logo_primevideo to true),
    "com.spotify.tv.android" to (R.drawable.logo_spotify to false),
    "org.videolan.vlc" to (R.drawable.logo_vlcmediaplayer to false),
    "com.android.vending" to (R.drawable.logo_googleplay to false),
)
