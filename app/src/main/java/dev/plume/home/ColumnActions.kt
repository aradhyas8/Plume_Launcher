package dev.plume.home

import android.animation.ValueAnimator
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Outline
import android.graphics.Rect
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.transition.Fade
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.ViewOutlineProvider
import android.view.ViewTreeObserver
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.PopupWindow
import dev.plume.MainActivity
import dev.plume.MainActivity.Companion.DECELERATE
import dev.plume.MainActivity.Companion.INK_MARK
import dev.plume.ui.DARK_TEXT
import dev.plume.ui.dp
import dev.plume.ui.fittingLabel
import dev.plume.ui.label
import dev.plume.ui.panelShadow

/** One thing to do with a held app: its mark, its name and what it does. */
internal class AppAction(val icon: Int, val name: String, val run: () -> Unit)

private const val PANE_INSET = 6 // from the pane's edge to the app's tile and to the actions
private const val PANE_ROUND = 22
private const val PANE_CLEAR = 8 // between the pane and the shows, and under the held app
private const val ACTION_HEIGHT = 44
private const val ACTION_ROUND = 16
private const val ACTION_ICON = 22
private const val ROOM = 16 // around the pane in its window, for its shadow and the app's lift

/**
 * Holding OK on an app in an icon-size column: the column becomes the app's [actions]. The app goes to the top of the
 * column, the others make way, and the actions take their place, so nothing beside the column is covered.
 * Up and Down choose, OK does it, and Back, Left or Right brings the column back with the focus on the app.
 * With Plume's or the system's animations off everything is in its place at once.
 */
internal fun MainActivity.columnActions(app: View, actions: List<AppAction>) {
    val host = homeApps.host ?: return
    val scroll = layout.appScroll ?: return
    val root = window.decorView
    val moves = homeApps.animationsOn() && ValueAnimator.areAnimatorsEnabled()
    fun ms(time: Long) = if (moves) time else 0L // at 0 an animation is at its end as it starts
    val line = homeApps.iconRows()
    val tile = if (line) (app as ViewGroup).getChildAt(0) else app
    // A picture of the tile, as the menu is a window of its own over Home. One that can't be drawn gets the plain menu.
    // Its plain mark is in the wallpaper's ink, which can be white on a light pane: it takes the pane's ink for the picture.
    val mark = ((tile as? ViewGroup)?.getChildAt(0) as? ImageView)?.takeIf { it.tag == INK_MARK }
    mark?.setColorFilter(look.fg)
    val picture = try {
        Bitmap.createBitmap(tile.width, tile.height, Bitmap.Config.ARGB_8888).also { tile.draw(Canvas(it)) }
    } catch (_: IllegalArgumentException) {
        return holdMenu(app, actions.map { it.name to it.run }, icons = actions.map { it.icon })
    } finally {
        mark?.setColorFilter(appsInk)
    }

    // The column's first place, whatever it is scrolled to, in the window.
    val at = IntArray(2).also { scroll.getLocationInWindow(it) }
    val left = at[0] + scroll.paddingLeft
    val top = at[1] + scroll.paddingTop
    val (tileX, tileY) = if (line) tile.left to tile.top else 0 to 0
    val shows = layout.watchScroll?.takeIf { it.isShown }?.let { it.getLocationInWindow(at); at[0] + it.paddingLeft }
    val right = minOf(left + scroll.width - scroll.paddingLeft - scroll.paddingRight + dp(PANE_CLEAR),
        (shows?.takeIf { it > left + tileX + tile.width } ?: Int.MAX_VALUE) - dp(PANE_CLEAR))

    var menu: PopupWindow? = null
    val pane = menuSurface(PANE_ROUND, PANE_ROUND).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(PANE_INSET), dp(PANE_INSET) + tile.height + dp(PANE_CLEAR), dp(PANE_INSET), dp(PANE_INSET))
    }
    val rows = actions.map { a -> actionRow(a, if (line) tile.width else dp(ACTION_HEIGHT + 2 * PANE_CLEAR)) { menu?.dismiss() } }
    rows.forEach { pane.addView(it, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT)) }
    rows.first().let { it.nextFocusUpId = it.id }
    rows.last().let { it.nextFocusDownId = it.id }
    val width = right - left - tileX + dp(PANE_INSET)
    pane.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY), View.MeasureSpec.UNSPECIFIED)
    val paneBox = Rect(0, 0, width, pane.measuredHeight).apply { offset(left + tileX - dp(PANE_INSET), top + tileY - dp(PANE_INSET)) }
    val up = maxOf(0, paneBox.bottom - (root.height - dp(PANE_CLEAR))) // big text on a low column: the pane goes up as far as it must
    paneBox.offset(0, -up)

    // The app as it is drawn now, on its way to the top.
    val held = heldApp(app, tile, picture, line)
    val rest = Rect(left, top - up, left + app.width, top - up + app.height)
    val from = app.top - scroll.scrollY + up
    val box = Rect(paneBox).apply { union(rest); union(Rect(rest).apply { offset(0, from) }); inset(-dp(ROOM), -dp(ROOM)) }
    box.intersect(0, 0, root.width, root.height)
    fun place(r: Rect) = FrameLayout.LayoutParams(r.width(), r.height()).apply { leftMargin = r.left - box.left; topMargin = r.top - box.top }
    val content = FrameLayout(this).apply {
        clipChildren = false
        addView(pane, place(paneBox))
        addView(held, place(Rect(rest).apply { this.right = minOf(this.right, paneBox.right) }))
    }

    menu = PopupWindow(content, box.width(), box.height(), true).apply {
        if (moves) exitTransition = Fade().setDuration(120)
        setOnDismissListener {
            if (activeMenu === this) activeMenu = null
            app.alpha = 1f
            host.animate().alpha(1f).setDuration(ms(100)).start()
            glass.kick(260) // the tiles' frost comes back with them
        }
    }
    activeMenu = menu
    menu.showAtLocation(app, Gravity.NO_GRAVITY, box.left, box.top)
    rows.first().requestFocus()

    pane.alpha = 0f
    pane.animate().alpha(1f).setDuration(ms(120)).start()
    rows.forEach { it.alpha = 0f; it.animate().alpha(1f).setStartDelay(ms(80)).setDuration(ms(120)).start() }
    held.apply {
        translationZ = pane.elevation + 1 // a solid pane has a shadow, and would lie over the app
        translationY = from + app.translationY
        scaleX = app.scaleX
        scaleY = app.scaleY
        animate().translationY(0f).scaleX(1f).scaleY(1f).setDuration(ms(160)).setInterpolator(DECELERATE).start()
    }
    glass.kick(260)
    // The column goes once the app's picture is on screen, so the app never blinks.
    content.viewTreeObserver.addOnPreDrawListener(object : ViewTreeObserver.OnPreDrawListener {
        override fun onPreDraw(): Boolean {
            content.viewTreeObserver.removeOnPreDrawListener(this)
            if (activeMenu === menu) {
                app.alpha = 0f
                host.animate().alpha(0f).setDuration(ms(100)).start()
            }
            return true
        }
    })
}

/** [app] drawn again for the menu's window: its [picture], and its name in the pane's ink when it has one. */
private fun MainActivity.heldApp(app: View, tile: View, picture: Bitmap, line: Boolean) = LinearLayout(this).apply {
    gravity = Gravity.CENTER_VERTICAL
    if (line) setPadding(app.paddingLeft, 0, 0, 0)
    addView(ImageView(context).apply {
        setImageBitmap(picture)
        clipToOutline = true // the tile clips itself on Home, not in its picture
        outlineProvider = object : ViewOutlineProvider() {
            override fun getOutline(v: View, o: Outline) = o.setRoundRect(0, 0, v.width, v.height, dp(look.shape.tileRadius).toFloat())
        }
    }, LinearLayout.LayoutParams(tile.width, tile.height))
    val name = if (line) (app as ViewGroup).getChildAt(1) else null
    if (name != null) addView(fittingLabel(app.contentDescription.toString(), look.type.tileLabelSize.toFloat(), look).apply {
        gravity = Gravity.CENTER_VERTICAL
        panelShadow(look)
        setActive(true)
    }, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f).apply {
        marginStart = (name.layoutParams as ViewGroup.MarginLayoutParams).marginStart
        marginEnd = dp(PANE_INSET)
    })
}

/** One action: its icon under the middle of the app's tile ([tileWidth]), its name under the app's. Solid while focused. */
private fun MainActivity.actionRow(action: AppAction, tileWidth: Int, dismiss: () -> Unit): View {
    val icon = ImageView(this).apply { setImageResource(action.icon) }
    val name = label(action.name, 14f, look).apply { maxLines = 2 }
    val solid = GradientDrawable().apply { cornerRadius = dp(ACTION_ROUND).toFloat(); setColor(look.fg) }
    return LinearLayout(this).apply {
        id = View.generateViewId()
        gravity = Gravity.CENTER_VERTICAL
        minimumHeight = dp(ACTION_HEIGHT)
        val side = (tileWidth - dp(ACTION_ICON)) / 2
        addView(icon, LinearLayout.LayoutParams(dp(ACTION_ICON), dp(ACTION_ICON)).apply { marginStart = side; marginEnd = side + dp(16) })
        addView(name, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f).apply { marginEnd = dp(PANE_INSET) })
        isFocusable = true
        isClickable = true
        fun paint(focused: Boolean) {
            background = if (focused) solid else null
            val ink = if (dark) 0xFF111214.toInt() else DARK_TEXT
            name.setTextColor(if (focused) ink else look.restInk())
            name.typeface = Typeface.create(if (focused) "sans-serif-medium" else "sans-serif", Typeface.NORMAL)
            if (focused) name.setShadowLayer(0f, 0f, 0f, 0) else name.panelShadow(look)
            icon.setColorFilter(if (focused) ink else look.iconInk(false))
        }
        paint(false)
        setOnFocusChangeListener { _, focused -> paint(focused) }
        setOnClickListener { dismiss(); action.run() }
        setOnKeyListener { _, code, e ->
            val side = code == KeyEvent.KEYCODE_DPAD_LEFT || code == KeyEvent.KEYCODE_DPAD_RIGHT
            if (side && e.action == KeyEvent.ACTION_UP) dismiss() // on the way up, as Back: a held key must not go on over Home
            side
        }
    }
}
