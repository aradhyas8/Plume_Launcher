package dev.plume.home

import dev.plume.MainActivity.Companion.HDMI
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.provider.Settings
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.PopupWindow
import android.widget.Toast
import dev.plume.MainActivity
import dev.plume.MainActivity.RowStyle
import dev.plume.R
import dev.plume.home.App
import dev.plume.home.AppPictures
import dev.plume.home.Prog
import dev.plume.home.rimCard
import dev.plume.home.tile
import dev.plume.ui.label
import dev.plume.ui.dp
import dev.plume.wallpaper.UploadServer
import java.io.File
import java.io.IOException
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.roundToInt
import dev.plume.wallpaper.lanAddress
import dev.plume.wallpaper.qrBitmap
import dev.plume.wallpaper.glassActive
import dev.plume.wallpaper.glassSurface
import dev.plume.settings.unlock
import dev.plume.settings.locked
import dev.plume.settings.openLauncherSettings
import dev.plume.settings.showPanel
import dev.plume.settings.showPage
import dev.plume.settings.page
import dev.plume.settings.closeLauncherSettings
import dev.plume.settings.settingsRow
import dev.plume.settings.renderSettings
import dev.plume.settings.settings
import dev.plume.settings.settingsPlaced
import dev.plume.settings.showThemeSettings
import dev.plume.theme.Act

internal fun MainActivity.fireHold(v: View) {
    holdFired = true
    v.cancelLongPress()
    v.isPressed = false
    onHold(v)
}

/** What holding OK does depends on what's focused. */
internal fun MainActivity.onHold(v: View) {
    val tag = v.tag as? String
    when {
        recents.isOpen -> if (tag != null && v.parent?.parent === recentWindows.row) recents.menu(v, tag)
        allApps.visibility == View.VISIBLE && tag != null -> unlock { // grid: pin to the front of the row (unhiding it)
            homeApps.putInRow(tag, true)
            homeApps.saveOrder(listOf(tag) + homeApps.sortedApps().map { it.pkg }.filter { it != tag })
            closeAllApps()
            (homeApps.viewFor(tag) ?: homeApps.host?.getChildAt(0))?.requestFocus() // show the app just pinned
        }
        v.parent === layout.topBar -> homeTop.topMenu(v)
        v.parent === homeApps.host -> appMenu(v)
        v.getTag(R.id.watchRow) is Prog -> watchMenu(v, v.getTag(R.id.watchRow) as Prog)
        v === isl.cue -> isl.hold()
        // Any other view on Home (a theme can bring its own): at least a way to Plume settings. Not over a panel, a menu or an edit.
        settingsScrim.visibility != View.VISIBLE && allApps.visibility != View.VISIBLE && activeMenu == null && setupDialog == null &&
            !homeApps.editing && !homeTop.editing && v.isShown -> {
            val part = parts?.partOf(v)
            if (part?.action?.act == Act.OPEN) return runAction(part.action, v) // a button of a panel: held is pressed
            val rows = listOfNotNull(
                if (part?.label?.live.orEmpty().any { it.startsWith("clock.") }) AppAction(R.drawable.ms_partly_cloudy_day, getString(R.string.section_clock_weather)) {
                    unlock { showPanel(); renderSettings(R.string.date_format) }
                } else null,
                if (part != null && homePack.states.settings().isNotEmpty()) AppAction(R.drawable.ms_palette, getString(if (settingsPlaced()) R.string.section_theme else R.string.theme_settings)) {
                    unlock { showPanel(); showThemeSettings(-1) }
                } else null,
                AppAction(R.drawable.ic_tune, getString(R.string.plume_settings)) { unlock { openLauncherSettings() } },
            )
            holdMenu(v, rows.map { it.name to it.run }, icons = rows.map { it.icon })
        }
    }
}

/** Hold OK on a row app: Move (OK places it), Remove from row (stays in All apps), App info. Locked: Open only. */
internal fun MainActivity.appMenu(v: View) {
    val pkg = v.tag as String
    val settings = AppAction(R.drawable.ic_tune, getString(R.string.plume_settings)) { unlock { openLauncherSettings() } } // §4.7: settings from any tile
    val own = homeApps.host?.indexOfChild(v)?.let { it < homeApps.kept } != false // else it is only here as the theme shows all apps
    val actions = if (locked()) listOf(
        AppAction(R.drawable.ms_open_in_new, getString(R.string.open)) { v.performClick() },
        AppAction(R.drawable.ms_lock, getString(R.string.unlock_to_edit)) { unlock { v.requestFocus(); appMenu(v) } },
        settings,
    ) else listOfNotNull(
        if (!own) null else AppAction(R.drawable.ms_swap_horiz, getString(R.string.move)) { homeApps.startEdit(grab = v, once = true) },
        if (!own || !homeApps.hasGroups() || pkg.startsWith(HDMI)) null else AppAction(R.drawable.ms_folder, getString(R.string.group)) { groupMenu(v, pkg) },
        if (pkg.startsWith(HDMI)) null else AppAction(R.drawable.ms_add_photo_alternate, getString(R.string.change_app_picture)) {
            appPictures(pkg, v.contentDescription.toString())
        },
        if (!own) null else AppAction(R.drawable.ms_visibility_off, getString(R.string.remove_from_row)) {
            val i = homeApps.host?.indexOfChild(v) ?: -1
            // An input just unpins: it is in the Sources list anyway, so there is nothing to hide.
            if (pkg.startsWith(HDMI)) prefs.edit().putStringSet("inputs_pinned", pinnedInputs() - pkg).apply()
            else homeApps.putInRow(pkg, false)
            homeApps.renderApps()
            homeApps.host?.let { row -> row.getChildAt(minOf(i, row.childCount - 1))?.requestFocus() }
            toast(getString(R.string.removed_from_row))
        },
        if (pkg.startsWith(HDMI)) null else AppAction(R.drawable.ms_label, getString(R.string.app_info)) {
            openSettings(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", pkg, null))
        },
        if (canUninstall(pkg)) AppAction(R.drawable.ms_delete, getString(R.string.uninstall)) { uninstall(pkg) } else null,
        settings,
    )
    if (homeApps.iconColumn()) columnActions(v, actions) else holdMenu(v, actions.map { it.name to it.run }, icons = actions.map { it.icon })
}

/** The Group entry of a Home app's menu: choose one of the theme's groups or No group. */
private fun MainActivity.groupMenu(v: View, pkg: String) {
    val groups = homeApps.groups()
    fun pick(id: String?) {
        homeApps.setGroup(pkg, id)
        homeApps.renderApps()
        homeApps.viewFor(pkg)?.requestFocus()
    }
    val items = groups.map { group -> group.title to { pick(group.id) } } +
        (getString(R.string.no_group) to { pick(null) })
    holdMenu(v, items)
}

/** Apps the user installed, and system apps that have an update on top. Never Plume or an HDMI tile. */
internal fun MainActivity.canUninstall(pkg: String): Boolean {
    if (pkg == packageName || pkg.startsWith(HDMI)) return false
    return try {
        val flags = packageManager.getApplicationInfo(pkg, 0).flags
        flags and ApplicationInfo.FLAG_SYSTEM == 0 || flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP != 0
    } catch (_: Exception) { false }
}

internal fun MainActivity.appPictures(pkg: String, name: String) {
    if (settingsScrim.visibility != View.VISIBLE) showPanel()
    showPage(getString(R.string.change_app_picture), listOf(
        page(getString(R.string.app_picture_icon), getString(R.string.app_picture_icon_hint)) { unlock { uploadAppPicture(pkg, name, false) } },
        page(getString(R.string.banner), getString(R.string.app_picture_banner_hint)) { unlock { uploadAppPicture(pkg, name, true) } },
        page(getString(R.string.reset_app_picture)) {
            unlock {
                AppPictures.reset(this, pkg)
                homeApps.renderApps()
                appPictures(pkg, name)
            }
        },
    ), crumb = name) {
        closeLauncherSettings()
        homeApps.host?.let { row -> (0 until row.childCount).map { row.getChildAt(it) }.firstOrNull { it.tag == pkg }?.requestFocus() }
    }
}

internal fun MainActivity.uploadAppPicture(pkg: String, name: String, banner: Boolean) {
    val ip = lanAddress() ?: return toast(getString(R.string.connect_network), long = true)
    if (settingsScrim.visibility != View.VISIBLE) showPanel()
    val active = AtomicBoolean(true)
    val status = label(getString(R.string.waiting_app_picture), 14f, look).apply { gravity = Gravity.CENTER; maxLines = 2 }
    val server = try {
        UploadServer(File.createTempFile("app-picture-", ".tmp", cacheDir), imagesOnly = true) { file, _ ->
            if (!active.get()) return@UploadServer null
            val bitmap = AppPictures.fit(file, banner) ?: return@UploadServer null
            val saved = try {
                AppPictures.save(AppPictures.file(this, pkg, banner), bitmap) { active.get() }
            } finally { bitmap.recycle() }
            if (!saved) return@UploadServer null
            ui.post {
                if (!active.get() || isDestroyed) return@post
                homeApps.renderApps()
                status.text = getString(R.string.app_picture_added)
            }
            name
        }
    } catch (_: IOException) { return toast(getString(R.string.upload_failed), long = true) }
    upload = server
    val url = "http://$ip:${server.port}/${server.code}"
    val box = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER_HORIZONTAL
        addView(ImageView(this@uploadAppPicture).apply { setImageBitmap(qrBitmap(url, dp(200))) })
        addView(label(url, 14f, look).apply { gravity = Gravity.CENTER; setPadding(0, dp(12), 0, dp(4)) })
        addView(label(getString(R.string.scan_hint), 12f, look).apply { gravity = Gravity.CENTER; maxLines = 3 })
        addView(status.apply { setPadding(0, dp(12), 0, 0) })
    }
    showPage(getString(if (banner) R.string.banner else R.string.app_picture_icon),
        listOf(page(getString(R.string.done)) { appPictures(pkg, name) }), top = box, crumb = name) { appPictures(pkg, name) }
    pageExit = {
        active.set(false)
        server.stop()
        if (upload === server) upload = null
    }
}

internal fun MainActivity.uninstall(pkg: String) {
    try {
        startActivity(Intent(Intent.ACTION_DELETE, Uri.fromParts("package", pkg, null)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (_: Exception) {
        Toast.makeText(this, getString(R.string.cant_uninstall), Toast.LENGTH_SHORT).show()
    }
}

/** Hold OK on a Continue Watching card: hide the show, or open its app rather than the episode. */
internal fun MainActivity.watchMenu(v: View, p: Prog) {
    val actions = listOfNotNull(
        if (locked()) null else AppAction(R.drawable.ms_visibility_off, getString(R.string.remove_from_cw)) { homeCards.hideWatch(p) },
        if (!locked()) null else AppAction(R.drawable.ms_lock, getString(R.string.unlock_to_edit)) { unlock { v.requestFocus(); watchMenu(v, p) } },
        p.pkg?.let { pkg ->
            AppAction(R.drawable.ms_open_in_new, getString(R.string.open_app)) {
                (packageManager.getLeanbackLaunchIntentForPackage(pkg) ?: packageManager.getLaunchIntentForPackage(pkg))
                    ?.let { startActivity(it) }
                Unit
            }
        },
        AppAction(R.drawable.ic_tune, getString(R.string.plume_settings)) { unlock { openLauncherSettings() } }, // §4.7: settings from any card
    )
    holdMenu(v, actions.map { it.name to it.run }, icons = actions.map { it.icon })
}

/** The card under a menu or the top bar's edit panel: glass, or the theme's solid card. */
internal fun MainActivity.menuSurface(glassRound: Int = 14, solidRound: Int = 12): LinearLayout = if (glassActive()) glassSurface(dp(glassRound).toFloat()) else LinearLayout(this).apply {
    background = if (dark) rimCard(dp(solidRound), false, solid = true) else GradientDrawable().apply {
        cornerRadius = dp(solidRound).toFloat()
        setColor(0xFFF7F8FA.toInt())
    }
    elevation = if (dark) 0f else dp(8).toFloat()
}

/** Menu width: its rows, between the anchor and max(anchor, [minWidth]), never wider than [limit]. */
internal fun menuWidth(measured: Int, anchor: Int, minWidth: Int, limit: Int): Int =
    measured.coerceIn(anchor, maxOf(anchor, minWidth)).coerceAtMost(limit)

/**
 * Where a menu of [w] x [h] stands with `style.menus: "beside"`: centred above a small item; at the end side (or the other side)
 * of one wider than the menu or with no room above; else under it, over it, or at its foot. It keeps [side] and [edge] free.
 * In [rtl] the side after the item in reading direction is tried first. Gives x and y.
 */
internal fun menuBeside(left: Int, top: Int, width: Int, height: Int, w: Int, h: Int, windowW: Int, windowH: Int, side: Int, edge: Int, gap: Int, rtl: Boolean = false): Pair<Int, Int> {
    val x = (left + (width - w) / 2).coerceIn(side, maxOf(side, windowW - side - w))
    val above = top - gap - h
    val below = top + height + gap
    val small = width <= w
    val after = left + width + gap
    val before = left - gap - w
    val fitsAfter = after >= side && after + w <= windowW - side
    val fitsBefore = before >= side && before + w <= windowW - side
    val sideX = when {
        !rtl && fitsAfter -> after
        !rtl && fitsBefore -> before
        rtl && fitsBefore -> before
        rtl && fitsAfter -> after
        else -> null
    }
    val sideY = if (small) top else top + height - h
    val up = small && above >= edge
    val y = when {
        up -> above
        sideX != null -> sideY
        below + h <= windowH - edge -> below
        above >= edge -> above
        else -> sideY
    }
    return (if (up) x else sideX ?: x) to y.coerceIn(edge, maxOf(edge, windowH - edge - h))
}

/** A small Plume-styled menu just above [anchor] (under it when [below]); Back closes it. [rows] builds its rows. */
internal fun MainActivity.popupMenu(anchor: View, below: Boolean = false, rows: (dismiss: () -> Unit) -> List<View>) {
    val list = menuSurface()
    list.orientation = LinearLayout.VERTICAL
    list.setPadding(dp(6), dp(6), dp(6), dp(6))
    val menu = PopupWindow(list, LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT, true)
    activeMenu = menu
    menu.setOnDismissListener { if (activeMenu === menu) activeMenu = null }
    rows { menu.dismiss() }.forEachIndexed { i, row ->
        list.addView(row, LinearLayout.LayoutParams(MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            if (i > 0) topMargin = dp(2)
        })
        row.minimumHeight = dp(40)
    }
    // As wide as the longest item, never narrower than the tile or card it opens from.
    // A very long translation wraps onto two lines instead of stretching across the screen.
    list.measure(View.MeasureSpec.UNSPECIFIED, View.MeasureSpec.UNSPECIFIED)
    val beside = homePack.besideMenus && !below
    // A large anchor (a wide card) must not make a menu wider than the screen.
    menu.width = menuWidth(list.measuredWidth, if (beside) 0 else anchor.width, dp(360), anchor.rootView.width - dp(96))
    list.measure(View.MeasureSpec.makeMeasureSpec(menu.width, View.MeasureSpec.EXACTLY), View.MeasureSpec.UNSPECIFIED)
    val at = IntArray(2).also { anchor.getLocationInWindow(it) }
    menu.elevation = if (dark) 0f else dp(8).toFloat()
    // Over the anchor's left edge, but kept 48 dp inside the window's right edge.
    val x = minOf(at[0], anchor.rootView.width - dp(48) - menu.width).coerceAtLeast(0)
    // Above the anchor, or under it when [below]; never off the top or the bottom of the window.
    val y = (if (below) at[1] + anchor.height + dp(8) else at[1] - list.measuredHeight - dp(8))
        .coerceAtMost(anchor.rootView.height - list.measuredHeight - dp(8)).coerceAtLeast(dp(8))
    val place = if (beside) menuBeside(at[0], at[1], (anchor.width * anchor.scaleX).roundToInt(), (anchor.height * anchor.scaleY).roundToInt(),
        menu.width, list.measuredHeight, anchor.rootView.width, anchor.rootView.height, dp(48), dp(27), dp(24),
        anchor.layoutDirection == View.LAYOUT_DIRECTION_RTL) else x to y
    menu.showAtLocation(anchor, Gravity.NO_GRAVITY, place.first, place.second)
    list.getChildAt(0).requestFocus()
}

/** A menu of [items]. [holds] (by position, null for none) is what holding OK on an item does; [icons] (by position, null for none) goes in front. */
internal fun MainActivity.holdMenu(anchor: View, items: List<Pair<String, () -> Unit>>, below: Boolean = false, holds: List<(() -> Unit)?> = emptyList(), icons: List<Int?> = emptyList()) =
    popupMenu(anchor, below) { dismiss ->
        items.mapIndexed { i, (name, action) ->
            val icon = icons.getOrNull(i)?.takeIf { homePack.custom }
            settingsRow(name, "", style = icon?.let { RowStyle(icon = it) }) { dismiss(); action() }.also { row -> holds.getOrNull(i)?.let { onHoldOk(row) { dismiss(); it() } } }
        }
    }

/**
 * Holding OK on a row in a menu: the first repeat of OK, or the long click on remotes that send no repeats.
 * [holdFired] then keeps the OK that is let go, back on the home screen, from clicking what is under the menu.
 */
internal fun MainActivity.onHoldOk(row: View, run: () -> Unit) {
    var fired = false
    val hold = { if (!fired) { fired = true; holdFired = true; run() } }
    row.setOnKeyListener { _, code, e ->
        val ok = code == KeyEvent.KEYCODE_DPAD_CENTER || code == KeyEvent.KEYCODE_ENTER || code == KeyEvent.KEYCODE_NUMPAD_ENTER
        if (ok && e.action == KeyEvent.ACTION_DOWN && e.repeatCount > 0) { hold(); true } else false
    }
    row.setOnLongClickListener { hold(); true }
}
