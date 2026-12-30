package dev.plume.wallpaper

import dev.plume.screensaver.aerialScreensaverOn
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Outline
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.media.tv.TvContract
import android.net.ConnectivityManager
import android.os.SystemClock
import android.provider.Settings
import android.text.InputType
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.ViewOutlineProvider
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.VideoView
import dev.plume.MainActivity
import dev.plume.R
import dev.plume.home.Prog
import dev.plume.home.Watch
import dev.plume.home.appName
import dev.plume.home.channelKey
import dev.plume.home.ink
import dev.plume.ui.panelShadow
import dev.plume.ui.label
import dev.plume.ui.openStream
import dev.plume.home.tile
import dev.plume.screensaver.aerialScenes
import dev.plume.ui.Qr
import dev.plume.ui.dp
import dev.plume.wallpaper.Bing
import dev.plume.wallpaper.PackPhoto
import dev.plume.wallpaper.ShowsWall
import dev.plume.wallpaper.Tmdb
import dev.plume.wallpaper.TmdbKeyTransfer
import dev.plume.wallpaper.UploadServer
import dev.plume.wallpaper.VideoScene
import dev.plume.wallpaper.downloadVideoScene
import dev.plume.wallpaper.folderPhotos
import dev.plume.wallpaper.importVideoWallpaper
import dev.plume.wallpaper.importWallpaper
import dev.plume.wallpaper.packFileName
import dev.plume.wallpaper.validVideo
import dev.plume.wallpaper.videoScenes
import java.io.File
import java.io.IOException
import java.util.concurrent.atomic.AtomicBoolean
import dev.plume.MainActivity.RowStyle
import dev.plume.MainActivity.Companion.PHOTO_EVERY
import dev.plume.MainActivity.Companion.AREA_ALL
import dev.plume.MainActivity.Companion.WALLPAPER_CARD
import dev.plume.MainActivity.Companion.REPO
import dev.plume.MainActivity.Companion.PACK_URL
import dev.plume.MainActivity.Companion.DECELERATE
import dev.plume.ui.DARK_BG
import dev.plume.MainActivity.Companion.CHOSEN
import dev.plume.MainActivity.Companion.WATCH_NEXT
import dev.plume.MainActivity.Companion.TV_LISTINGS
import dev.plume.MainActivity.Companion.FETCH_DEAD
import dev.plume.MainActivity.Companion.FETCH_NETWORK
import dev.plume.MainActivity.Companion.FETCH_OK
import dev.plume.MainActivity.Companion.SHOW_MAX
import dev.plume.MainActivity.Companion.READ_PHOTOS
import dev.plume.MainActivity.Companion.MEDIA_REQUEST
import dev.plume.settings.applySharedPrefs
import dev.plume.settings.wallpaperThumb
import dev.plume.settings.icon
import dev.plume.settings.panelFocus
import dev.plume.settings.renderSettings
import dev.plume.settings.page
import dev.plume.settings.showPage
import dev.plume.settings.groupTitle
import dev.plume.settings.toggle
import dev.plume.settings.textField

internal fun MainActivity.wallpaperPickerOpen() = settingsScrim.visibility == View.VISIBLE && lastSettings == R.string.wallpaper

internal fun MainActivity.pickWallpaper(forDark: Boolean, focusOn: String? = null) {
    lastSettings = R.string.wallpaper
    val current = currentWallpaper(forDark)
    val active = getString(R.string.wall_in_use)
    val summary = LinearLayout(this).apply {
        id = View.generateViewId()
        gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(10), dp(8), dp(10), dp(8))
        addView(wallpaperThumb(current, forDark, true), LinearLayout.LayoutParams(dp(104), dp(59)))
        addView(LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), 0, 0, 0)
            addView(label(active, 12f, look).apply { setTextColor(look.valueInk()); panelShadow(look) })
            addView(label(wallpaperName(current), 17f, look).apply {
                setTextColor(look.focusInk())
                typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                panelShadow(look)
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
            })
            if (current.startsWith("folder:") || current == ShowsWall.CHOICE) {
                val interval = getString(PHOTO_EVERY.getValue(photoEvery()))
                val count = if (current.startsWith("folder:")) savedPhotoSelection().size else 0
                val detail = if (count > 0) {
                    resources.getQuantityString(R.plurals.photo_count, count, count) + " · " + interval
                } else interval
                addView(label(detail, 12f, look).apply { setTextColor(look.valueInk()); panelShadow(look) })
            }
        }, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
        addView(icon(R.drawable.ms_chevron_right, 20, look.iconInk(false)))
        setOnClickListener { pickActiveWallpaper(forDark) }
        val idle = GradientDrawable().apply { cornerRadius = dp(12).toFloat(); setColor(look.ink(.06f)) }
        panelFocus(this, 12, null, AREA_ALL) { if (!it) background = idle }
        background = idle
    }
    val categories = listOf(
        Tile(getString(R.string.wall_my_photos), cover = R.drawable.wall_cover_photos, captionIcon = R.drawable.ms_photo_library) { pickMyPhotos(forDark) },
        Tile(getString(R.string.wall_collection), help = R.string.help_built_in, cover = R.drawable.wall_cover_collection, captionIcon = R.drawable.ms_landscape) { pickBuiltIn(forDark) },
        Tile(getString(R.string.aerial_views), cover = R.drawable.wall_cover_aerial, captionIcon = R.drawable.ms_movie) { pickVideoWallpaper(forDark) },
        Tile(getString(R.string.wall_automatic), cover = R.drawable.wall_cover_automatic, captionIcon = R.drawable.ms_shuffle) { pickAutomaticWallpaper(forDark) },
    )
    val entry = when (focusOn) {
        getString(R.string.built_in) -> getString(R.string.wall_collection)
        getString(R.string.manage_videos) -> getString(R.string.aerial_views)
        getString(R.string.my_uploads), getString(R.string.choose_from_tv) -> getString(R.string.wall_my_photos)
        else -> focusOn ?: getString(R.string.wall_my_photos)
    }
    wallGrid(getString(R.string.wallpaper), listOf(R.string.wall_browse to categories), forDark, "", entry,
        listOf(active to summary), columns = 2, tileHeight = 86) { renderSettings(WALLPAPER_CARD) }
}

internal fun MainActivity.pickActiveWallpaper(forDark: Boolean) {
    val current = currentWallpaper(forDark)
    val back = { pickWallpaper(forDark, getString(R.string.wall_in_use)) }
    val again = { pickActiveWallpaper(forDark) }
    val rows = mutableListOf<Triple<String, String, () -> Unit>>()
    if (current.startsWith("folder:")) {
        rows += page(getString(R.string.wall_edit_photos)) { openPhotoFolder(forDark, current, again, edit = true) }
    }
    if (current.startsWith("folder:") || current == ShowsWall.CHOICE) {
        rows += page(getString(R.string.folder_photo_changes), getString(PHOTO_EVERY.getValue(photoEvery()))) { pickPhotoEvery(again) }
    }
    if (current.startsWith("folder:")) {
        rows += page(getString(R.string.wall_shuffle_now)) { nextPhoto(); scheduleWallpaperTick(); again() }
    }
    if (current == ShowsWall.CHOICE) {
        rows += page(getString(R.string.wp_sources), getString(R.string.n_on, wpSourceList().count { wpSourceOn(it.first) })) { pickWpSources(back = again) }
        rows += page(getString(R.string.tmdb_artwork), getString(if (Tmdb.key(this) == null) R.string.off else R.string.on)) { configureTmdb(back = again) }
    }
    val preview = wallpaperThumb(current, forDark, true)
    val controls = rows.ifEmpty {
        listOf(page(getString(R.string.wall_preview)) { previewWallpaper(current, again) })
    }
    val styles = controls.map { (title) ->
        RowStyle(icon = when (title) {
            getString(R.string.wall_edit_photos) -> R.drawable.ms_photo_library
            getString(R.string.folder_photo_changes) -> R.drawable.ms_schedule
            getString(R.string.wall_shuffle_now) -> R.drawable.ms_shuffle
            getString(R.string.wp_sources) -> R.drawable.ms_filter_list
            getString(R.string.tmdb_artwork) -> R.drawable.ms_landscape
            else -> R.drawable.ms_play_circle
        })
    }
    showPage(wallpaperName(current), controls, top = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        addView(preview, LinearLayout.LayoutParams(MATCH_PARENT, dp(145)))
    }, styles = styles, crumb = getString(R.string.wallpaper), back = back)
}

internal fun MainActivity.pickAutomaticWallpaper(forDark: Boolean, focusOn: String? = null) {
    val tiles = listOf(Bing.CHOICE, ShowsWall.CHOICE).map { choice ->
        Tile(wallpaperName(choice), choice) {
            setWallpaper(forDark, choice)
            previewWallpaper(choice) { pickAutomaticWallpaper(forDark, choice) }
        }
    }
    wallGrid(getString(R.string.wall_automatic), listOf(null to tiles), forDark, currentWallpaper(forDark), focusOn,
        columns = 2, tileHeight = 94) { pickWallpaper(forDark, getString(R.string.wall_automatic)) }
}

internal fun MainActivity.pickMyPhotos(forDark: Boolean, focusOn: String? = null) {
    val rows = listOf(
        page(getString(R.string.wall_tv_photos)) { browsePhotoFolders(forDark) },
        page(getString(R.string.my_uploads)) { pickUploads(forDark) },
        page(getString(R.string.add_from_phone)) {
            uploadWallpaper(forDark, applyPhoto = false) { pickUploads(forDark, getString(R.string.add_from_phone)) }
        },
    )
    val styles = listOf(
        RowStyle(icon = R.drawable.ms_folder, sub = getString(R.string.wall_tv_photos_detail)),
        RowStyle(icon = R.drawable.ms_photo_library, sub = getString(R.string.help_my_uploads)),
        RowStyle(icon = R.drawable.ms_add_photo_alternate, sub = getString(R.string.wall_phone_detail)),
    )
    showPage(getString(R.string.wall_my_photos), rows, focus = rows.indexOfFirst { it.first == focusOn },
        styles = styles, crumb = getString(R.string.wallpaper)) {
        pickWallpaper(forDark, getString(R.string.wall_my_photos))
    }
}

/** A tile in the wallpaper grid: a [choice]'s picture (for a tile that opens more, the one in use there) or an [icon]. */
internal class Tile(val name: String, val choice: String? = null, val icon: Int? = null, val help: Int? = null,
                         val cover: Int? = null, val checked: Boolean = false, val hideLabel: Boolean = false,
                         val captionIcon: Int? = null, val detail: String? = null,
                         val action: () -> Unit)

/** Focus [focusOn] by choice or label. If it is gone, focus the active wallpaper. */
internal fun MainActivity.wallGrid(title: String, groups: List<Pair<Int?, List<Tile>>>, forDark: Boolean, current: String, focusOn: String?,
                     extras: List<Pair<String, View>> = emptyList(), columns: Int = 3, tileHeight: Int = 62,
                     footer: List<View> = emptyList(), crumb: String = getString(R.string.plume_settings), back: () -> Unit) {
    var focus = extras.firstOrNull { it.first == focusOn }?.second
    var selected: View? = null
    val grid = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        extras.forEach { (_, view) -> addView(view) }
        for ((name, tiles) in groups) {
            name?.let {
                addView(groupTitle(getString(it)).apply { setPadding(dp(16), dp(10), dp(16), dp(2)) })
            }
            for (i in tiles.indices step columns) tiles.subList(i, minOf(i + columns, tiles.size)).let { line ->
                addView(LinearLayout(context).apply {
                    line.forEach { t ->
                        val chosen = t.checked || (t.choice != null && t.choice == current)
                        val help = t.help ?: if (t.icon == null && t.captionIcon == null) R.string.help_wp_tile else null
                        val v = wallpaperTile(t, forDark, chosen, help, tileHeight)
                        if (focusOn != null && focus == null && (t.choice == focusOn || t.name == focusOn)) focus = v
                        if (chosen && selected == null) selected = v
                        addView(v, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
                    }
                    repeat(columns - line.size) { addView(View(context), LinearLayout.LayoutParams(0, 0, 1f)) }
                })
            }
        }
        footer.forEach { addView(it) }
    }
    showPage(title, emptyList(), top = grid, crumb = crumb) { back() }
    findViewById<TextView>(R.id.settingsHelp).setLines(2)
    (focus ?: selected ?: grid.getFocusables(View.FOCUS_DOWN).firstOrNull())?.requestFocus()
}

internal fun MainActivity.packDir() = File(filesDir, "wallpaper-pack")

/** Include local files even when GitHub is unavailable or no longer lists them. */
internal fun MainActivity.packFiles() = (packCatalog.map { it.file } +
    packDir().listFiles { f -> f.isFile && packFileName(f.name) }.orEmpty().map { it.name }).distinct().sorted()

internal fun MainActivity.packSize(photos: List<PackPhoto>) = String.format(java.util.Locale.ROOT, "%.1f MB", photos.sumOf { it.size } / 1_000_000.0)

/** Refresh only on entry. Existing downloads update by content; new photos wait for OK. */
internal fun MainActivity.pickBuiltIn(forDark: Boolean, focusOn: String? = null, refresh: Boolean = true) {
    var active = true
    val current = currentWallpaper(forDark)
    val missing = packCatalog.filter { !File(packDir(), it.file).isFile }
    val choices = packFiles().map { "pack:$it" } + plainWallpaper(forDark)
    val get = if (missing.isEmpty()) emptyList() else listOf(
        Tile(getString(R.string.get_wallpaper_pack, packSize(missing)), icon = R.drawable.ms_photo_library, help = R.string.help_wallpaper_pack) {
            downloadPack(missing) { if (it) refreshPackPage?.invoke() }
        })
    wallGrid(getString(R.string.built_in), listOf(null to choices.map { c ->
        Tile(wallpaperName(c), c, help = R.string.help_wallpaper_pack.takeIf { c.startsWith("pack:") }) {
            val photo = packCatalog.firstOrNull { "pack:${it.file}" == c }
            if (photo != null && !File(packDir(), photo.file).isFile) {
                downloadPack(listOf(photo)) { ok ->
                    if (ok && active) {
                        previewPhotoChoice(forDark, c, listOf(c)) { pickBuiltIn(forDark, c) }
                    }
                }
            } else {
                active = false // A pending download must not replace this newer selection.
                previewPhotoChoice(forDark, c, listOf(c)) { pickBuiltIn(forDark, c) }
            }
        }
    } + get), forDark, current, focusOn) { pickWallpaper(forDark, getString(R.string.built_in)) }
    refreshPackPage = { if (wallPreview == null && photoPreview == null) pickBuiltIn(forDark, focusOn, false) }
    pageExit = { active = false; refreshPackPage = null }
    if (refresh && !packBusy && (packCheckedAt == 0L || SystemClock.elapsedRealtime() - packCheckedAt > 24 * 3600_000L)) {
        packBusy = true
        io.execute {
            val changed = mutableSetOf<String>()
            var updateFailed = false
            val catalog = try {
                // shortcut: GitHub's directory API supports 1,000 entries; use the tree API for a larger pack.
                val entries = org.json.JSONArray(openStream("https://api.github.com/repos/$REPO/contents/wallpapers?ref=main").use { it.readBytes().decodeToString() })
                require(entries.length() < 1000)
                val photos = (0 until entries.length()).mapNotNull { i ->
                    val entry = entries.getJSONObject(i)
                    if (entry.optString("type") != "file" || !packFileName(entry.getString("name"))) null
                    else PackPhoto(entry.getString("name"), entry.getLong("size"), entry.getString("sha"))
                }
                require(photos.map { it.file }.distinct().size == photos.size)
                val updates = photos.filter { File(packDir(), it.file).isFile && !it.current(packDir()) }
                if (updates.isNotEmpty()) ui.post { if (!isDestroyed) toast(getString(R.string.downloading_wallpapers, packSize(updates))) }
                for (photo in updates) {
                    try {
                        if (photo.download(packDir()) { openStream(PACK_URL + photo.file + "?v=" + photo.sha) }) changed += "pack:${photo.file}"
                    } catch (e: Exception) {
                        updateFailed = true
                        android.util.Log.w("Plume", "wallpaper update: ${photo.file}", e)
                    }
                }
                photos
            } catch (e: Exception) {
                android.util.Log.w("Plume", "wallpaper catalogue", e)
                null
            }
            ui.post {
                packBusy = false
                if (isDestroyed) return@post
                if (catalog != null && !updateFailed) packCheckedAt = SystemClock.elapsedRealtime()
                val newCatalog = catalog != null && catalog != packCatalog
                if (catalog != null) packCatalog = catalog
                for (c in changed) { thumbCache.remove("$c|false"); thumbCache.remove("$c|true") }
                if (currentWallpaper() in changed) loadWallpaper()
                if (updateFailed || (catalog == null && packFiles().isEmpty())) toast(getString(R.string.wallpapers_failed), long = true)
                // Rebuild the grid only when it would look different; a rebuild blanks every picture for a moment.
                if (newCatalog || changed.isNotEmpty()) refreshPackPage?.invoke()
            }
        }
    }
}

internal fun MainActivity.downloadPack(photos: List<PackPhoto>, done: (Boolean) -> Unit) {
    if (packBusy) return toast(getString(R.string.downloading))
    packBusy = true
    toast(getString(R.string.downloading_wallpapers, packSize(photos)))
    io.execute {
        val changed = mutableSetOf<String>()
        val ok = try {
            for (photo in photos) {
                if (photo.download(packDir()) { openStream(PACK_URL + photo.file + "?v=" + photo.sha) }) changed += "pack:${photo.file}"
            }
            true
        } catch (e: Exception) {
            android.util.Log.w("Plume", "wallpaper download", e)
            false
        }
        ui.post {
            packBusy = false
            if (isDestroyed) return@post
            if (currentWallpaper() in changed) loadWallpaper()
            if (!ok) {
                toast(getString(R.string.wallpapers_failed), long = true)
                refreshPackPage?.invoke()
            }
            done(ok)
        }
    }
}

/** Your uploaded photos and videos, as choices; videos are the MP4s that are not catalogue scenes. */
internal fun MainActivity.ownUploads(forDark: Boolean, scenes: List<VideoScene>): List<Pair<String, File?>> {
    val photos = wallpaperChoices(forDark).filter { it.second.startsWith("file:") }.map { it.second to null as File? }
    val videos = wallpaperDir()?.listFiles { f -> f.extension.equals("mp4", true) }
        ?.filterNot { f -> scenes.any { it.file == f.name } }?.sortedBy { it.name }.orEmpty().map { "video:${it.name}" to it }
    return photos + videos
}

/** Your uploads: OK uses one; the last tiles remove a photo or a video. */
internal fun MainActivity.pickUploads(forDark: Boolean, focusOn: String? = null) {
    val current = currentWallpaper(forDark)
    val uploads = ownUploads(forDark, videoScenes(this))
    val photos = wallpaperChoices(forDark).filter { it.second.startsWith("file:") }
    val videos = uploads.mapNotNull { it.second }
    var photoRequest = 0
    val tiles = uploads.map { (choice, video) ->
        Tile(wallpaperName(choice), choice, help = R.string.wall_apply_photo_hint.takeIf { video == null }) {
            val request = ++photoRequest
            if (video != null) previewVideo(forDark, video) { pickUploads(forDark, choice) }
            else if (choice != currentWallpaper(forDark)) {
                val allowUhd = supportsUhdWallpaper()
                io.execute {
                    val decoded = decodeWallpaperBitmap(allowUhd) { decodeWallpaper(choice, it) }
                    ui.post {
                        if (isDestroyed || request != photoRequest) {
                            decoded?.recycle()
                            return@post
                        }
                        if (decoded == null) {
                            toast(getString(R.string.wall_photo_unavailable), long = true)
                            return@post
                        }
                        setWallpaper(forDark, choice, decodedUpload = decoded)
                        pickUploads(forDark, choice)
                    }
                }
            }
        }
    } + listOf(Tile(getString(R.string.add_from_phone), icon = R.drawable.ms_add_photo_alternate) {
        uploadWallpaper(forDark, applyPhoto = false) { pickUploads(forDark, getString(R.string.add_from_phone)) }
    }) +
        listOfNotNull(
            if (photos.isEmpty()) null else Tile(getString(R.string.remove_photo_row), icon = R.drawable.ms_delete) { removeWallpaper(photos, forDark) },
            if (videos.isEmpty()) null else Tile(getString(R.string.remove_video), icon = R.drawable.ms_delete) {
                removeVideo(forDark, videos) { pickUploads(forDark, getString(R.string.remove_video)) }
            },
        )
    wallGrid(getString(R.string.my_uploads), listOf(null to tiles), forDark, current, focusOn) {
        pickMyPhotos(forDark, getString(R.string.my_uploads))
    }
    pageExit = { photoRequest++ }
}

/** One wallpaper in the grid: its picture (or an icon for an action), its name, and a check on the one in use. */
internal fun MainActivity.wallpaperTile(tile: Tile, forDark: Boolean, chosen: Boolean, help: Int?, height: Int): View {
    val pic: View = if (tile.cover != null) ImageView(this).apply {
        background = GradientDrawable().apply { cornerRadius = dp(8).toFloat(); setColor(look.ink(.08f)) }
        clipToOutline = true
        scaleType = ImageView.ScaleType.CENTER_CROP
        setImageResource(tile.cover)
    } else if (tile.choice != null) wallpaperThumb(tile.choice, forDark, big = height > 62) else FrameLayout(this).apply {
        background = GradientDrawable().apply { cornerRadius = dp(8).toFloat(); setColor(look.ink(.07f)); setStroke(1, look.ink(.14f)) }
        addView(icon(tile.icon!!, 26, look.valueInk()), FrameLayout.LayoutParams(dp(26), dp(26), Gravity.CENTER))
    }
    val frame = FrameLayout(this).apply {
        addView(pic, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        if (tile.hideLabel) alpha = .87f
        if (chosen) addView(icon(R.drawable.ms_check, 18, Color.WHITE).apply {
            setPadding(dp(4), dp(4), dp(4), dp(4))
            background = GradientDrawable().apply {
                cornerRadius = dp(5).toFloat()
                setColor(0xD9232228.toInt())
            }
        }, FrameLayout.LayoutParams(dp(24), dp(22), Gravity.BOTTOM or Gravity.END).apply {
            setMargins(0, 0, dp(6), dp(6))
        })
    }
    val name = label(tile.name, if (height > 70) 15f else 13f, look).apply {
        maxLines = if (tile.captionIcon != null || tile.detail != null) 1 else 2
        ellipsize = TextUtils.TruncateAt.END
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        setTextColor(look.restInk())
        panelShadow(look)
    }
    val smallIcon = tile.captionIcon?.let { icon(it, 16, look.iconInk(false)) }
    return LinearLayout(this).apply {
        id = View.generateViewId()
        orientation = LinearLayout.VERTICAL
        if (tile.hideLabel) clipToPadding = false
        setPadding(dp(6), dp(5), dp(6), dp(if (tile.hideLabel) 5 else 8))
        addView(frame, LinearLayout.LayoutParams(MATCH_PARENT, dp(height)))
        if (tile.hideLabel) {
            contentDescription = if (chosen) getString(R.string.wall_checked, tile.name) else tile.name
        } else {
            addView(LinearLayout(context).apply {
                gravity = Gravity.CENTER_VERTICAL
                smallIcon?.let {
                    addView(it, LinearLayout.LayoutParams(dp(16), dp(16)).apply { marginEnd = dp(6) })
                }
                addView(name, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
                tile.detail?.let {
                    addView(label(it, 12f, look).apply {
                        setTextColor(look.valueInk())
                        setPadding(dp(6), 0, 0, 0)
                        panelShadow(look)
                    })
                }
            }, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = dp(7) })
        }
        setOnClickListener { tile.action() }
        panelFocus(this, 12, help?.let { getString(it) }, AREA_ALL) { focused ->
            name.setTextColor(if (focused) look.focusInk() else look.restInk())
            smallIcon?.setColorFilter(look.iconInk(focused))
            if (tile.hideLabel) {
                background = null
                frame.animate().cancel()
                val scale = if (focused) 1.06f else 1f
                frame.animate().scaleX(scale).scaleY(scale).alpha(if (focused) 1f else .87f)
                    .setDuration(if (homeApps.animationsOn()) 120 else 0).start()
                translationZ = if (focused) dp(5).toFloat() else 0f
            }
        }
        // The panel turns Left and Right into a row's step; in the grid they move between pictures.
        tag = { d: Int -> focusSearch(if (d < 0) View.FOCUS_LEFT else View.FOCUS_RIGHT)?.requestFocus(); Unit }
    }
}

/** A random live scene: played at once when it's on the TV, downloaded first when not. */
internal fun MainActivity.surpriseVideo(forDark: Boolean, back: () -> Unit) {
    val dir = wallpaperDir() ?: return
    val scene = videoScenes(this).randomOrNull() ?: return
    val file = File(dir, scene.file)
    if (file.isFile && validVideo(file)) previewVideo(forDark, file, back)
    else downloadVideo(forDark, scene, file, back)
}

/** Settings is about to open another screen: come back to row [at] after it ([dream]: the screensaver, which ends with Home). */
internal fun MainActivity.returnTo(at: Int, dream: Boolean = false) = prefs.edit().putInt("return_settings", at).putBoolean("return_dream", dream).apply()

internal fun MainActivity.previewWallpaper(choice: String, back: (() -> Unit)? = null) {
    wallPreview = choice
    previewBack = back
    settingsScrim.animate().alpha(0f).setDuration(220).setInterpolator(DECELERATE).start()
    toast(getString(R.string.wp_preview_hint))
}

internal fun MainActivity.endWallPreview() {
    val choice = wallPreview ?: return
    wallPreview = null
    settingsScrim.animate().alpha(1f).setDuration(220).setInterpolator(DECELERATE).start()
    previewBack?.invoke() ?: pickWallpaper(dark, choice)
    previewBack = null
}

internal class PhotoPreview(
    val layer: ImageView, val controls: TextView, val choices: List<String>,
    val apply: (String) -> Unit, val back: () -> Unit,
    var index: Int = 0, var shown: Boolean = false, var generation: Int = 0,
)

internal fun MainActivity.previewPhotoChoice(forDark: Boolean, choice: String, photos: List<String>, selected: Set<Long> = emptySet(), back: () -> Unit) {
    if (photos.isEmpty() || photoPreview != null) return
    val root = findViewById<FrameLayout>(R.id.root)
    val layer = ImageView(this).apply {
        scaleType = ImageView.ScaleType.CENTER_CROP
        visibility = View.INVISIBLE
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
    }
    root.addView(layer, root.indexOfChild(findViewById<View>(R.id.content)), FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
    val controls = label("", 15f, look).apply {
        gravity = Gravity.CENTER
        setTextColor(Color.WHITE)
        background = GradientDrawable().apply { setColor(0xE6222026.toInt()); cornerRadius = dp(12).toFloat() }
        setPadding(dp(20), dp(10), dp(20), dp(10))
        visibility = View.INVISIBLE
    }
    root.addView(controls, FrameLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).apply {
        bottomMargin = dp(24)
    })
    val preview = PhotoPreview(layer, controls, photos, { shown ->
        val id = shown.takeIf { it.startsWith("photo:") }?.substringAfter(':')?.toLongOrNull()
        setWallpaper(forDark, choice, selected, id.takeIf { choice.startsWith("folder:") })
    }, back)
    photoPreview = preview
    showPhotoPreview(preview)
}

internal fun MainActivity.showPhotoPreview(preview: PhotoPreview) {
    val photo = preview.choices[preview.index]
    val generation = ++preview.generation
    preview.shown = false
    if (preview.layer.visibility == View.VISIBLE) preview.controls.text = getString(R.string.wall_loading_photo)
    io.execute {
        val color = if (photo.startsWith("plain:")) if (dark) DARK_BG else 0xFFF3F5F7.toInt() else null
        val bitmap = if (color == null) runCatching { decodeWallpaper(photo) }.getOrNull() else null
        ui.post {
            if (isDestroyed || photoPreview !== preview || generation != preview.generation) return@post
            if (bitmap == null && color == null) {
                finishPhotoPreview(false)
                toast(getString(R.string.wall_photo_unavailable), long = true)
                return@post
            }
            preview.layer.setBackgroundColor(color ?: Color.BLACK)
            preview.layer.setImageBitmap(bitmap)
            preview.layer.visibility = View.VISIBLE
            preview.controls.text = if (preview.choices.size == 1) getString(R.string.wall_preview_apply)
                else getString(R.string.wall_preview_apply_multiple, preview.index + 1, preview.choices.size)
            preview.controls.visibility = View.VISIBLE
            preview.shown = true
            settingsScrim.animate().alpha(0f).setDuration(180).start()
        }
    }
}

internal fun MainActivity.finishPhotoPreview(apply: Boolean, returnToPicker: Boolean = true) {
    val preview = photoPreview ?: return
    photoPreview = null
    val root = findViewById<FrameLayout>(R.id.root)
    root.removeView(preview.layer)
    root.removeView(preview.controls)
    settingsScrim.animate().alpha(1f).setDuration(180).start()
    if (apply) preview.apply(preview.choices[preview.index])
    if (returnToPicker) preview.back()
}

internal fun MainActivity.cleanUnusedVideoWallpapers(dir: File) {
    val light = prefs.getString("wp_light", null)
    val dark = prefs.getString("wp_dark", null)
    // Every downloaded catalog scene is part of the active shuffle playlist.
    if (light == VIDEO_SHUFFLE || dark == VIDEO_SHUFFLE) return
    // Scenes the Aerial Views screensaver plays share this folder: keep them while it's on.
    val screensaver = if (aerialScreensaverOn()) aerialScenes(this).map { it.file }.toSet() else emptySet()
    val catalogFiles = videoScenes(this).map { it.file }.toSet() - screensaver
    dir.listFiles { f -> f.extension.equals("mp4", true) }?.forEach { file ->
        val choice = "video:${file.name}"
        if (file.name in catalogFiles && choice != light && choice != dark) {
            file.delete()
        }
    }
}

internal fun MainActivity.pickVideoWallpaper(forDark: Boolean, focusOn: String? = null) {
    fun returnToControl(id: Int) = pickVideoWallpaper(forDark, getString(id))
    val dir = wallpaperDir() ?: return
    val current = currentWallpaper(forDark)
    val allScenes = videoScenes(this)
    val currentScene = allScenes.firstOrNull { "video:${it.file}" == current }
    val files = dir.listFiles { f -> f.extension.equals("mp4", true) }?.sortedBy { it.name } ?: emptyList()
    val own = files.filterNot { file -> allScenes.any { it.file == file.name } }
    val shuffleFiles = shuffleCatalogFiles(allScenes, dir)
    val shuffle = current == VIDEO_SHUFFLE
    val keepOne = prefs.getBoolean("video_keep_one", false)

    val rows = listOf(
        page(getString(R.string.surprise_me)) { surpriseVideo(forDark) { returnToControl(R.string.surprise_me) } },
        page(getString(R.string.video_shuffle), if (shuffle) CHOSEN else if (shuffleFiles.isEmpty()) "" else resources.getQuantityString(R.plurals.n_scenes, shuffleFiles.size, shuffleFiles.size)) {
            if (shuffleFiles.isNotEmpty()) setWallpaper(forDark, VIDEO_SHUFFLE)
        },
    ) + allScenes.groupBy { it.category }.entries.sortedByDescending { it.value.size }.map { (kind, list) ->
        page(kind, if (currentScene?.category == kind) CHOSEN else resources.getQuantityString(R.plurals.n_scenes, list.size, list.size)) {
            pickVideoScenesList(forDark, kind, list.sortedBy { it.name }) { pickVideoWallpaper(forDark, kind) }
        }
    } + listOf(
        page(getString(R.string.add_from_phone)) { uploadWallpaper(forDark) { returnToControl(R.string.add_from_phone) } },
    ) + own.map { file ->
        page(file.nameWithoutExtension, if (current == "video:${file.name}") CHOSEN else "") {
            previewVideo(forDark, file) { pickVideoWallpaper(forDark, file.nameWithoutExtension) }
        }
    } + listOf(
        page(getString(R.string.video_keep_one), if (shuffle) "" else toggle(keepOne)) {
            if (!shuffle) {
                val next = !keepOne
                prefs.edit().putBoolean("video_keep_one", next).apply()
                if (next) cleanUnusedVideoWallpapers(dir)
                returnToControl(R.string.video_keep_one)
            }
        }
    ) + if (files.isEmpty()) emptyList() else listOf(page(getString(R.string.remove_video)) {
        removeVideo(forDark, files) { returnToControl(R.string.remove_video) }
    })

    val styles = rows.map { r ->
        when (r.first) {
            getString(R.string.video_keep_one) -> RowStyle(
                sub = getString(if (shuffle) R.string.video_keep_one_shuffle else R.string.video_keep_one_desc),
                enabled = !shuffle,
            )
            getString(R.string.video_shuffle) -> RowStyle(
                sub = getString(if (shuffleFiles.isEmpty()) R.string.video_shuffle_empty else R.string.video_shuffle_desc),
                enabled = shuffleFiles.isNotEmpty(),
            )
            else -> null
        }
    }

    val initialIndex = when {
        currentScene != null -> rows.indexOfFirst { it.first == currentScene.category }.coerceAtLeast(0)
        current.startsWith("video:") -> rows.indexOfFirst { it.first == wallpaperName(current) }.coerceAtLeast(0)
        else -> 0
    }

    val focus = rows.indexOfFirst { it.first == focusOn }.takeIf { it >= 0 } ?: initialIndex
    showPage(getString(R.string.video_wallpapers), rows, focus, styles = styles,
        top = label(getString(R.string.video_sources_credit), 13f, look).apply { maxLines = 2; setPadding(dp(14), dp(4), dp(14), dp(12)) }) {
        pickWallpaper(forDark, getString(R.string.manage_videos))
    }
}

internal fun MainActivity.pickVideoScenesList(forDark: Boolean, title: String, scenes: List<VideoScene>, focusOn: String? = null, onBack: () -> Unit) {
    val dir = wallpaperDir() ?: return
    val current = currentWallpaper(forDark)
    val rows = scenes.map { item ->
        val file = File(dir, item.file)
        page(item.name, if (current == "video:${file.name}") CHOSEN else "") {
            val back = { pickVideoScenesList(forDark, title, scenes, item.name, onBack) }
            if (file.isFile && validVideo(file)) previewVideo(forDark, file, back)
            else downloadVideo(forDark, item, file, back)
        }
    }
    val initialIndex = rows.indexOfFirst { it.first == (focusOn ?: wallpaperName(current)) }.coerceAtLeast(0)
    showPage(title, rows, initialIndex) {
        onBack()
    }
}

internal fun MainActivity.downloadVideo(forDark: Boolean, item: VideoScene, file: File, onBack: () -> Unit) {
    val cancelled = AtomicBoolean(false)
    val status = label(getString(R.string.video_downloading, 0), 16f, look).apply {
        gravity = Gravity.CENTER_HORIZONTAL
        setPadding(0, dp(24), 0, dp(12))
    }
    val progressBar = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
        layoutParams = LinearLayout.LayoutParams(MATCH_PARENT, dp(4)).apply {
            setMargins(dp(14), 0, dp(14), dp(24))
        }
        max = 100
        progress = 0
        isIndeterminate = false
        progressDrawable = homeCards.progressBarDrawable()
    }
    val topBox = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER_HORIZONTAL
        addView(status)
        addView(progressBar)
    }
    showPage(item.name, listOf(page(getString(R.string.cancel)) { onBack() }), top = topBox) {
        onBack()
    }
    pageExit = { cancelled.set(true) }
    io.execute {
        val ok = downloadVideoScene(item, file, cancelled) { pct ->
            ui.post {
                if (!cancelled.get()) {
                    status.text = getString(R.string.video_downloading, pct)
                    progressBar.progress = pct
                }
            }
        }
        ui.post {
            if (cancelled.get() || isDestroyed) return@post
            if (ok) previewVideo(forDark, file, onBack)
            else { toast(getString(R.string.video_download_failed), long = true); onBack() }
        }
    }
}

internal fun MainActivity.previewVideo(forDark: Boolean, file: File, back: () -> Unit) {
    videoWallpaper.pause()
    videoSceneLoad++
    findViewById<ImageView>(R.id.wallpaper).alpha = 1f
    val preview = VideoView(this).apply {
        layoutParams = LinearLayout.LayoutParams(MATCH_PARENT, dp(182)).apply {
            setMargins(dp(14), dp(4), dp(14), dp(14))
        }
        outlineProvider = object : ViewOutlineProvider() {
            override fun getOutline(v: View, outline: Outline) {
                outline.setRoundRect(0, 0, v.width, v.height, dp(14).toFloat())
            }
        }
        clipToOutline = true
        setOnPreparedListener { player -> player.isLooping = true; player.setVolume(0f, 0f); start() }
        setOnErrorListener { _, _, _ -> toast(getString(R.string.video_cannot_play), long = true); true }
    }
    showPage(wallpaperName("video:${file.name}"), listOf(
        page(getString(R.string.use_video)) {
            preview.stopPlayback()
            setWallpaper(forDark, "video:${file.name}")
            back()
        },
        page(getString(R.string.cancel), action = back),
    ), top = preview, back = back)
    val owner = Any()
    videoPreview = preview
    videoPreviewFile = file
    videoPreviewOwner = owner
    pageExit = {
        preview.stopPlayback()
        releaseVideoDecoder(owner)
        if (videoPreview === preview) {
            videoPreview = null
            videoPreviewFile = null
            videoPreviewOwner = null
        }
        if (resumed && currentWallpaper() == VIDEO_SHUFFLE) {
            val files = wallpaperDir()?.let { shuffleCatalogFiles(videoScenes(this@previewVideo), it) }.orEmpty()
            if (videoWallpaper.updateShuffle(files)) videoWallpaper.resume() else loadWallpaper()
        } else if (resumed && currentWallpaper().startsWith("video:")) videoWallpaper.resume()
    }
    useVideoDecoder(owner) {
        if (!resumed || videoPreview !== preview) { releaseVideoDecoder(owner); return@useVideoDecoder }
        preview.setVideoPath(file.path)
        preview.start()
    }
}

internal fun MainActivity.removeVideo(forDark: Boolean, files: List<File>, focus: Int = 0, back: () -> Unit) {
    showPage(getString(R.string.remove_video), files.mapIndexed { index, file ->
        page(wallpaperName("video:${file.name}")) {
            showPage(getString(R.string.delete_photo, wallpaperName("video:${file.name}")), listOf(
                page(getString(R.string.cancel)) { removeVideo(forDark, files, index, back) },
                page(getString(R.string.delete)) {
                    val choice = "video:${file.name}"
                    prefs.edit().apply {
                        if (prefs.getString("wp_light", null) == choice) remove("wp_light")
                        if (prefs.getString("wp_dark", null) == choice) remove("wp_dark")
                    }.apply()
                    videoWallpaper.clear()
                    file.delete()
                    loadWallpaper()
                    back()
                },
            )) { removeVideo(forDark, files, index, back) }
        }
    }, focus, back = back)
}

internal fun MainActivity.setWallpaper(forDark: Boolean, choice: String, selected: Set<Long> = emptySet(), firstPhoto: Long? = null,
                         decodedUpload: Bitmap? = null) {
    applySharedPrefs(mapOf("wp_light" to choice, "wp_dark" to choice), R.string.wallpaper) {
        prefs.edit().putString("wp_dark", choice).putString("wp_light", choice)
            .putLong(photoAtKey(), System.currentTimeMillis()).apply {
                if (firstPhoto == null) remove(photoKey()) else putLong(photoKey(), firstPhoto)
                remove("wp_previous_photo")
                if (selected.isEmpty()) remove("wp_selected_photos")
                else putStringSet("wp_selected_photos", selected.mapTo(mutableSetOf()) { it.toString() })
            }.apply()
        io.execute { deck.clear() }
        scheduleWallpaperTick()
        Bing.dropIfUnused(applicationContext, prefs) // choosing another wallpaper deletes the Bing picture at once
        if (choice == Bing.CHOICE) Bing.refresh(applicationContext, prefs, force = true)
        dropShowsIfUnused()
        if (choice == ShowsWall.CHOICE) {
            prefs.edit().remove("wp_show_key").putLong("wp_show_at", 0).apply()
            refreshShows()
        }
        if (prefs.getBoolean("video_keep_one", false)) {
            wallpaperDir()?.let { cleanUnusedVideoWallpapers(it) }
        }
        updateFeatured()
        loadWallpaper(decodedUpload)
    }
}

// ---------- shows wallpaper (see ShowsWall) ----------

internal fun MainActivity.configureTmdb(receivedKey: String = "", back: () -> Unit) {
    val configured = Tmdb.key(this) != null
    lateinit var field: EditText
    fun save(key: String?) {
        if (!field.isEnabled) return
        if (key != null && !Tmdb.validKey(key)) {
            field.error = getString(R.string.tmdb_key_invalid)
            return
        }
        field.isEnabled = false
        io.execute {
            val error = try {
                if (key != null && !Tmdb.acceptsKey(key)) R.string.tmdb_key_invalid
                else {
                    Tmdb.saveKey(this, key)
                    showFailed.clear()
                    null
                }
            } catch (_: Exception) {
                R.string.tmdb_key_error
            }
            ui.post {
                if (isDestroyed) return@post
                if (error == null) {
                    if (currentWallpaper() == ShowsWall.CHOICE) refreshShows()
                    if (field.isAttachedToWindow) {
                        getSystemService(InputMethodManager::class.java).hideSoftInputFromWindow(field.windowToken, 0)
                        back()
                    }
                } else if (field.isAttachedToWindow) {
                    field.isEnabled = true
                    pendingSettingsFocus = null
                    field.requestFocus()
                    field.error = getString(error)
                }
            }
        }
    }
    field = textField(receivedKey, getString(R.string.tmdb_key), InputType.TYPE_TEXT_VARIATION_PASSWORD,
        EditorInfo.IME_ACTION_DONE) { save(it) }
    field.importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO
    field.isSaveEnabled = false
    val top = (field.parent as LinearLayout).apply {
        addView(label(getString(R.string.tmdb_help), 14f, look).apply {
            maxLines = 4
            setPadding(dp(14), dp(8), dp(14), dp(8))
        }, 0)
        addView(ImageView(context).apply {
            setImageResource(R.drawable.tmdb_logo)
            contentDescription = getString(R.string.tmdb_name)
        }, LinearLayout.LayoutParams(dp(52), dp(38)).apply { marginStart = dp(14); topMargin = dp(10) })
        addView(label(getString(R.string.tmdb_credit), 13f, look).apply {
            maxLines = 4
            setPadding(dp(14), dp(6), dp(14), dp(8))
        })
    }
    val rows = listOfNotNull(
        page(getString(R.string.done)) { save(field.text.toString().trim()) },
        page(getString(R.string.tmdb_from_phone)) {
            if (field.isEnabled) openTmdbKeyQr(field, back)
        },
        if (configured) page(getString(R.string.tmdb_turn_off)) { save(null) } else null,
    )
    showPage(getString(R.string.tmdb_artwork), rows, top = top, crumb = getString(R.string.wallpaper), back = back)
    settingsList.getChildAt(1).nextFocusUpId = field.id
    field.nextFocusDownId = settingsList.getChildAt(1).id
    if (receivedKey.isEmpty()) {
        pendingSettingsFocus = null
        field.requestFocus()
    }
}

internal fun MainActivity.openTmdbKeyQr(field: EditText, back: () -> Unit) {
    val ip = lanAddress() ?: return toast(getString(R.string.connect_network))
    val address = java.net.InetAddress.getByName(ip)
    if (!address.isSiteLocalAddress) return toast(getString(R.string.connect_network))
    val active = AtomicBoolean(true)
    val transfer = try {
        TmdbKeyTransfer(address) { key ->
            ui.post { if (!isDestroyed && active.get()) configureTmdb(key, back) }
        }
    } catch (_: IOException) {
        return toast(getString(R.string.tmdb_phone_unavailable))
    }
    val top = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER_HORIZONTAL
        addView(ImageView(context).apply {
            setImageBitmap(qrBitmap(transfer.url, dp(190), rounded = true))
            contentDescription = getString(R.string.tmdb_from_phone)
        }, LinearLayout.LayoutParams(dp(190), dp(190)))
        addView(label(getString(R.string.tmdb_scan), 14f, look).apply {
            maxLines = 4
            setPadding(dp(14), dp(10), dp(14), dp(6))
        })
    }
    val cancel = { configureTmdb(field.text.toString(), back) }
    showPage(getString(R.string.tmdb_from_phone), listOf(page(getString(R.string.cancel), action = cancel)),
        top = top, crumb = getString(R.string.tmdb_artwork), back = cancel)
    pageExit = {
        active.set(false)
        transfer.stop()
    }
}

internal fun MainActivity.showKey(p: Prog) = "${p.pkg}/${p.title}/${p.image}"

/** Watch Next, then every channel an app publishes: (key, channel id or null for Watch Next, name shown). */
internal fun MainActivity.wpSourceList(): List<Triple<String, Long?, String>> {
    val label = apps.associate { it.pkg to it.label }
    fun app(p: String) = appName(packageManager, label, p) ?: p
    return listOf(Triple(WATCH_NEXT, null as Long?, getString(R.string.watch_next))) +
        watchData.appChannels().distinctBy { (_, p, n) -> channelKey(p, n) }
            .map { (id, p, n) -> Triple(channelKey(p, n), id as Long?, if (n == app(p) || app(p).isBlank()) n else "${app(p)} · $n") }.sortedBy { it.third.lowercase() }
}

/** Only Watch Next is on to start with; "wp_flip" holds the sources switched from there. */
internal fun MainActivity.wpSourceOn(key: String) = (key in prefs.getStringSet("wp_flip", emptySet())!!) != (key == WATCH_NEXT)

internal fun MainActivity.programsFor(s: Triple<String, Long?, String>): List<Prog> {
    val hidden = prefs.getStringSet("hidden_watch", emptySet())!!
    val id = s.second ?: return watchData.readPrograms(TvContract.WatchNextPrograms.CONTENT_URI, hidden).map { it.second }
    return watchData.readPrograms(TvContract.buildPreviewProgramsUriForChannel(id), hidden, "wp$id").map { it.second }
}

internal fun MainActivity.pickWpSources(focus: Int = 0, back: () -> Unit = { pickWallpaper(dark, getString(R.string.wp_sources)) }) {
    io.execute {
        val sources = wpSourceList()
        val counts = sources.map { s -> try { programsFor(s).let { l -> l.count { it.wallpaperArt.isNotEmpty() } to l.size } } catch (e: Exception) { 0 to 0 } }
        ui.post {
            if (isDestroyed) return@post
            showPage(getString(R.string.wp_sources), sources.mapIndexed { i, s ->
                val state = getString(if (wpSourceOn(s.first)) R.string.on else R.string.off)
                page(s.third, "$state · ${getString(R.string.wp_usable, counts[i].first, counts[i].second)}") {
                    val flip = prefs.getStringSet("wp_flip", emptySet())!!
                    prefs.edit().putStringSet("wp_flip", if (s.first in flip) flip - s.first else flip + s.first).apply()
                    pickWpSources(i, back)
                }
            }, focus) {
                prefs.edit().remove("wp_show_key").putLong("wp_show_at", 0).apply()
                refreshShows()
                back()
            }
        }
    }
}

/**
 * Takes the next show's picture from the sources that are on: the first one, after the last shown, that is wide
 * enough and can be fetched. A picture that cannot is left alone for a while and the next one is tried, along the
 * whole list (a run of shows without a picture must not hold the wallpaper). After three network failures in a row
 * it stops until the next time: the network is probably down.
 */
internal fun MainActivity.refreshShows() {
    if (checkSelfPermission(TV_LISTINGS) != PackageManager.PERMISSION_GRANTED) return
    val preferUhd = supportsUhdWallpaper()
    io.execute {
        ShowsWall.migrate(this)
        val key = Tmdb.key(this)
        val list = try {
            wpSourceList().filter { wpSourceOn(it.first) }.flatMap { programsFor(it) }
                .filter { it.wallpaperArt.isNotEmpty() || (key != null && it.tmdbType != "") }
        } catch (e: Exception) {
            emptyList()
        }
        val byKey = list.associateBy { showKey(it) }
        val now = System.currentTimeMillis()
        var chosen: Prog? = null
        var network = 0
        var lookups = 0
        var tmdbAvailable = true
        for (k in ShowsWall.order(byKey.keys.toList(), prefs.getString("wp_show_key", null))) {
            if (ShowsWall.skipped(showFailed, k, now)) continue
            val p = byKey[k] ?: continue
            var result = FETCH_DEAD
            if (key != null && p.tmdbType != "" && tmdbAvailable && lookups < 5) {
                lookups++
                try {
                    val backdrop = Tmdb.backdrop(p.title, p.tmdbType, key, preferUhd)
                    if (backdrop != null) result = fetchShow(backdrop)
                } catch (_: Exception) {
                    tmdbAvailable = false
                    result = FETCH_NETWORK
                }
            }
            if (result != FETCH_OK) {
                for (uri in p.wallpaperArt) {
                    val fetched = fetchShow(uri)
                    if (fetched == FETCH_OK) { result = fetched; break }
                    if (fetched == FETCH_NETWORK) result = fetched
                }
            }
            when (result) {
                FETCH_OK -> { chosen = p; break }
                FETCH_DEAD -> showFailed[k] = now + ShowsWall.DEAD_MS
                else -> {
                    showFailed[k] = now + ShowsWall.NETWORK_MS
                    if (++network >= 3) break
                }
            }
        }
        val edit = prefs.edit().putLong("wp_show_at", System.currentTimeMillis())
        if (chosen != null) {
            edit.putString("wp_show_key", showKey(chosen)).putString("wp_show_title", chosen.title)
        }
        edit.apply()
        ui.post {
            if (isDestroyed) return@post
            if (chosen != null && currentWallpaper() == ShowsWall.CHOICE) loadWallpaper()
            updateFeatured()
        }
    }
}

/** [FETCH_OK] when the picture is on disk now, [FETCH_DEAD] when it will never do (not found, not wide, too big), [FETCH_NETWORK] when it failed this time. */
internal fun MainActivity.fetchShow(uri: String): Int = try {
    val bytes = openStream(uri).use { input -> // stops just past SHOW_MAX: a bigger picture is not read into memory
        val out = java.io.ByteArrayOutputStream()
        val buf = ByteArray(64 * 1024)
        while (out.size() <= SHOW_MAX) { val n = input.read(buf); if (n < 0) break; out.write(buf, 0, n) }
        out.toByteArray()
    }
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    if (bytes.size > SHOW_MAX || !ShowsWall.fits(bounds.outWidth, bounds.outHeight)) {
        FETCH_DEAD
    } else {
        val part = File(filesDir, "shows.part")
        part.writeBytes(bytes)
        if (part.renameTo(ShowsWall.file(this))) FETCH_OK else { part.delete(); FETCH_NETWORK }
    }
} catch (e: java.io.FileNotFoundException) {
    FETCH_DEAD
} catch (e: Exception) {
    FETCH_NETWORK
}

/** No wallpaper uses the shows any more: the picture and what Plume remembers about it go, at once. */
internal fun MainActivity.dropShowsIfUnused() {
    if (currentWallpaper(false) == ShowsWall.CHOICE || currentWallpaper(true) == ShowsWall.CHOICE) return
    ShowsWall.clear(this)
    prefs.edit().remove("wp_show_key").remove("wp_show_at").remove("wp_show_title").apply()
}

/** The show on screen as the wallpaper, or null when another wallpaper is on or no picture was found yet. */
internal fun MainActivity.featuredTitle() = prefs.getString("wp_show_title", null)?.takeIf { currentWallpaper() == ShowsWall.CHOICE && ShowsWall.file(this).exists() }

/** "Featured: …" under the weather: the show whose picture is the wallpaper. */
internal fun MainActivity.updateFeatured() {
    val title = featuredTitle()
    val v = layout.clock.featured ?: return
    v.text = title?.let { getString(R.string.featured_now, it) }.orEmpty()
    v.visibility = if (title == null) View.GONE else View.VISIBLE
}

internal fun MainActivity.pickPhotoEvery(back: () -> Unit = { pickWallpaper(dark, getString(R.string.folder_photo_changes)) }) {
    val rows = PHOTO_EVERY.map { (minutes, name) ->
        page(getString(name), if (minutes == photoEvery()) CHOSEN else "") {
            prefs.edit().putInt("wp_every", minutes).apply()
            scheduleWallpaperTick()
            back()
        }
    }
    showPage(getString(R.string.folder_photo_changes), rows, PHOTO_EVERY.keys.indexOf(photoEvery()), back = back)
}

internal fun MainActivity.browsePhotoFolders(forDark: Boolean, focusOn: String? = null) {
    val back = { pickMyPhotos(forDark, getString(R.string.wall_tv_photos)) }
    if (checkSelfPermission(READ_PHOTOS) != PackageManager.PERMISSION_GRANTED) {
        afterPhotoAccess = { browsePhotoFolders(forDark, focusOn) }
        return requestPermissions(arrayOf(READ_PHOTOS), MEDIA_REQUEST)
    }
    val title = getString(R.string.choose_folder)
    var active = true
    showPage(title, emptyList(), crumb = getString(R.string.wall_my_photos), back = back)
    pageExit = { active = false }
    io.execute {
        val folders = runCatching { photoFolders() }.getOrDefault(emptyList())
        ui.post {
            if (isDestroyed || !active) return@post
            if (folders.isEmpty()) {
                showPage(title, listOf(page(getString(R.string.add_from_phone)) {
                    uploadWallpaper(forDark, applyPhoto = false) { pickUploads(forDark) }
                }), styles = listOf(RowStyle(sub = getString(R.string.wall_no_folders_hint))),
                    crumb = getString(R.string.wall_my_photos), back = back)
                return@post
            }
            val tiles = folders.map { (id, name, count) ->
                val choice = "folder:$id:$name"
                Tile(name, choice, help = R.string.wall_open_folder_hint, captionIcon = R.drawable.ms_folder,
                    detail = count.toString()) {
                    openPhotoFolder(forDark, choice, { browsePhotoFolders(forDark, choice) })
                }
            }
            wallGrid(title, listOf(null to tiles), forDark, "", focusOn, columns = 2, tileHeight = 86,
                crumb = getString(R.string.wall_my_photos), back = back)
        }
    }
}

internal fun MainActivity.openPhotoFolder(forDark: Boolean, choice: String, back: () -> Unit, edit: Boolean = false) {
    if (checkSelfPermission(READ_PHOTOS) != PackageManager.PERMISSION_GRANTED) {
        afterPhotoAccess = { openPhotoFolder(forDark, choice, back, edit) }
        return requestPermissions(arrayOf(READ_PHOTOS), MEDIA_REQUEST)
    }
    val title = choice.substringAfter(':').substringAfter(':')
    var active = true
    showPage(title, emptyList(), crumb = getString(R.string.wall_my_photos), back = back)
    pageExit = { active = false }
    io.execute {
        val ids = runCatching { folderPhotos(contentResolver, choice) }.getOrDefault(emptyList())
        ui.post {
            if (isDestroyed || !active) return@post
            if (ids.isEmpty()) {
                toast(getString(R.string.wall_no_folders_hint), long = true)
                back()
                return@post
            }
            val selected = if (edit) savedPhotoSelection().intersect(ids.toSet()).toMutableSet() else mutableSetOf()
            showPhotoFolder(forDark, choice, title, ids, selected, edit, 0, null, back)
        }
    }
}

internal fun MainActivity.showPhotoFolder(forDark: Boolean, choice: String, title: String, ids: List<Long>, selected: MutableSet<Long>,
                            selecting: Boolean, index: Int, focusOn: String?, back: () -> Unit) {
    val pageSize = 9
    val photoHeight = 63
    val start = index * pageSize
    val visible = ids.subList(start, minOf(ids.size, start + pageSize))
    fun redraw(page: Int = index, focus: String? = focusOn, select: Boolean = selecting) =
        showPhotoFolder(forDark, choice, title, ids, selected, select, page, focus, back)
    val selectLabel = getString(R.string.wall_select_photos)
    val wholeLabel = getString(R.string.wall_whole_folder)
    fun control(name: String, symbol: Int, primary: Boolean = false, action: () -> Unit): View {
        val tint = if (primary) look.focusInk() else look.restInk()
        val surface = GradientDrawable().apply { cornerRadius = dp(10).toFloat(); setColor(look.ink(if (primary) .15f else .06f)) }
        return LinearLayout(this).apply {
            id = View.generateViewId()
            gravity = if (primary) Gravity.CENTER else Gravity.CENTER_VERTICAL
            setPadding(dp(10), 0, dp(10), 0)
            addView(icon(symbol, 18, tint))
            val title = label(name, if (primary) 15f else 13f, look).apply {
                typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                setTextColor(tint)
                panelShadow(look)
                setPadding(dp(7), 0, 0, 0)
            }
            addView(title)
            setOnClickListener { action() }
            panelFocus(this, 10, null, AREA_ALL) { focused ->
                if (!focused) background = surface
                title.setTextColor(if (focused) look.focusInk() else tint)
            }
            background = surface

            tag = { direction: Int ->
                focusSearch(if (direction < 0) View.FOCUS_LEFT else View.FOCUS_RIGHT)?.requestFocus()
                Unit
            }
        }
    }
    val select = if (selecting) {
        label(resources.getQuantityString(R.plurals.wall_selected_count, selected.size, selected.size), 14f, look).apply {
            gravity = Gravity.CENTER_VERTICAL
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            setTextColor(look.focusInk())
            setPadding(dp(6), 0, 0, 0)
        }
    } else control(selectLabel, R.drawable.ms_checklist) { redraw(focus = "photo:" + visible.first(), select = true) }
    val whole = control(wholeLabel, R.drawable.ms_folder) {
        previewPhotoChoice(forDark, choice, ids.shuffled().map { "photo:$it" }) { redraw(focus = wholeLabel) }
    }
    val controls = LinearLayout(this).apply {
        setPadding(dp(6), 0, dp(6), dp(10))
        addView(select, LinearLayout.LayoutParams(0, dp(38), 1f).apply { marginEnd = dp(8) })
        addView(whole, LinearLayout.LayoutParams(0, dp(38), 1.15f))
    }
    val tiles = visible.mapIndexed { i, id ->
        val photo = "photo:$id"
        Tile(getString(R.string.wall_numbered_photo, start + i + 1), photo,
            help = if (selecting) R.string.wall_select_hint else R.string.wall_preview_hint,
            checked = id in selected, hideLabel = true) {
            if (selecting) {
                if (!selected.add(id)) selected.remove(id)
                redraw(focus = photo)
            } else previewPhotoChoice(forDark, photo, listOf(photo)) { redraw(focus = photo) }
        }
    }
    val footer = mutableListOf<View>()
    if (ids.size > pageSize) {
        val missingRows = (pageSize - visible.size) / 3
        if (missingRows > 0) footer += View(this).apply {
            layoutParams = LinearLayout.LayoutParams(MATCH_PARENT, missingRows * (dp(photoHeight) + 2 * dp(5)))
        }
        val previous = getString(R.string.wall_previous_photos)
        val next = getString(R.string.wall_next_photos)
        val paging = LinearLayout(this).apply { setPadding(dp(6), dp(7), dp(6), 0) }
        if (index > 0) paging.addView(control(previous, R.drawable.ms_chevron_left) {
            val page = index - 1
            redraw(page, "photo:" + ids[page * pageSize])
        }, LinearLayout.LayoutParams(0, dp(33), 1f).apply { marginEnd = dp(6) })
        if (start + pageSize < ids.size) paging.addView(control(next, R.drawable.ms_chevron_right) {
            val page = index + 1
            redraw(page, "photo:" + ids[page * pageSize])
        }, LinearLayout.LayoutParams(0, dp(33), 1f))
        footer += paging
    }
    if (selecting && selected.isNotEmpty()) footer += LinearLayout(this).apply {
        setPadding(dp(6), dp(9), dp(6), 0)
        addView(control(getString(R.string.wall_preview_slideshow), R.drawable.ms_play_circle, primary = true) {
            previewPhotoChoice(forDark, choice, selected.shuffled().map { "photo:$it" }, selected.toSet()) { redraw() }
        }, LinearLayout.LayoutParams(MATCH_PARENT, dp(44)))
    }
    val first = "photo:" + visible.first()
    val focus = focusOn ?: first
    val extras = listOf(selectLabel to controls)
    wallGrid(title, listOf(null to tiles), forDark, "", focus.takeUnless { it == wholeLabel }, extras, tileHeight = photoHeight,
        footer = footer, crumb = getString(R.string.wall_my_photos), back = back)
    if (focus == wholeLabel) whole.requestFocus()
}

/** Folders page for wallpapers and the screensaver; [onPick] gets "folder:<bucket id>:<name>". */
internal fun MainActivity.pickFolder(back: () -> Unit, onPick: (String) -> Unit) {
    if (checkSelfPermission(READ_PHOTOS) != PackageManager.PERMISSION_GRANTED) {
        afterPhotoAccess = { pickFolder(back, onPick) }
        return requestPermissions(arrayOf(READ_PHOTOS), MEDIA_REQUEST)
    }
    val folders = photoFolders()
    if (folders.isEmpty()) {
        return toast(getString(R.string.no_photos), long = true)
    }
    val rows = folders.map { (id, name, n) ->
        page(name, resources.getQuantityString(R.plurals.photo_count, n, n)) { onPick("folder:$id:$name") }
    }
    showPage(getString(R.string.choose_folder), rows, back = back)
}

internal fun MainActivity.removeWallpaper(own: List<Pair<String, String>>, forDark: Boolean, focus: Int = 0) {
    val back = { pickUploads(forDark, getString(R.string.remove_photo_row)) }
    showPage(getString(R.string.remove_photo_title), own.mapIndexed { index, (name, choice) ->
        page(name) {
            showPage(getString(R.string.delete_photo, name), listOf(
                page(getString(R.string.cancel)) { removeWallpaper(own, forDark, index) },
                page(getString(R.string.delete)) {
                    File(wallpaperDir(), choice.removePrefix("file:")).delete()
                    // A theme showing it falls back to its default.
                    prefs.edit().apply {
                        if (prefs.getString("wp_light", null) == choice) remove("wp_light")
                        if (prefs.getString("wp_dark", null) == choice) remove("wp_dark")
                    }.apply()
                    loadWallpaper()
                    back()
                },
            )) { removeWallpaper(own, forDark, index) }
        }
    }, focus, back = back)
}

/**
 * "Add from phone": a QR code for a page served from this TV. The phone posts a photo, we turn it into a
 * wallpaper and show it at once. The server runs only while this panel is open.
 */
/** Add from phone: one QR page that takes a photo (set at once) or an MP4 video (previewed first). */
internal fun MainActivity.uploadWallpaper(forDark: Boolean, applyPhoto: Boolean = true, back: () -> Unit) {
    val ip = lanAddress() ?: return toast(getString(R.string.connect_network), long = true)
    val dir = wallpaperDir() ?: return
    val active = AtomicBoolean(true)
    val status = label(getString(R.string.waiting_photo), 14f, look).apply { gravity = Gravity.CENTER; maxLines = 2 }
    val server = try {
        UploadServer(File.createTempFile("upload-", ".tmp", cacheDir)) { file, video ->
            if (!active.get()) return@UploadServer null
            val saved = (if (video) importVideoWallpaper(file, dir) else importWallpaper(file, dir)) ?: return@UploadServer null
            ui.post {
                if (isDestroyed || !active.get()) { saved.delete(); return@post }
                if (video) {
                    status.text = getString(R.string.video_added, saved.nameWithoutExtension)
                    previewVideo(forDark, saved) { uploadWallpaper(forDark, applyPhoto, back) }
                } else {
                    if (applyPhoto) setWallpaper(forDark, "file:${saved.name}")
                    status.text = getString(R.string.photo_added, saved.nameWithoutExtension)
                }
            }
            saved.nameWithoutExtension
        }
    } catch (e: IOException) {
        return toast(getString(R.string.upload_failed), long = true)
    }
    upload = server
    val url = "http://$ip:${server.port}/${server.code}"
    val box = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER_HORIZONTAL
        setPadding(0, dp(4), 0, dp(12))
        addView(ImageView(this@uploadWallpaper).apply { setImageBitmap(qrBitmap(url, dp(200))) })
        addView(label(url, 14f, look).apply { gravity = Gravity.CENTER; setPadding(0, dp(12), 0, dp(4)) })
        addView(label(getString(R.string.scan_hint), 12f, look).apply {
            gravity = Gravity.CENTER
            alpha = 0.6f
            maxLines = 3
        })
        addView(status.apply { setPadding(0, dp(12), 0, 0) })
    }
    showPage(getString(R.string.add_from_your_phone), listOf(page(getString(R.string.done), action = back)), top = box, back = back)
    pageExit = {
        active.set(false)
        server.stop()
        if (upload === server) upload = null
    }
}

/** The TV's own address on the home network (IPv4: easy to read and type). */
internal fun MainActivity.lanAddress(): String? {
    val cm = getSystemService(ConnectivityManager::class.java)
    return cm.getLinkProperties(cm.activeNetwork)?.linkAddresses?.map { it.address }
        ?.firstOrNull { it is java.net.Inet4Address && !it.isLoopbackAddress }?.hostAddress
}

/** Whole pixels per module and at least four clear modules around the code. */
internal fun MainActivity.qrBitmap(text: String, maxPx: Int, rounded: Boolean = false): Bitmap {
    val (m, fixed) = Qr.symbol(text)
    val margin = if (rounded) 6 else 4
    val n = m.size + margin * 2
    val px = maxOf(1, maxPx / n)
    val size = n * px
    val bmp = Bitmap.createBitmap(size, size, if (rounded) Bitmap.Config.ARGB_8888 else Bitmap.Config.RGB_565)
    val canvas = Canvas(bmp)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    if (rounded) {
        paint.color = 0xFFF4F8FF.toInt()
        val radius = px * 3f
        canvas.drawRoundRect(0f, 0f, size.toFloat(), size.toFloat(), radius, radius, paint)
        paint.color = 0xFF0D2540.toInt()
    } else {
        canvas.drawColor(Color.WHITE)
        paint.color = Color.BLACK
    }
    for (r in m.indices) for (c in m.indices) if (m[r][c]) {
        val x = ((c + margin) * px).toFloat()
        val y = ((r + margin) * px).toFloat()
        if (rounded && !fixed[r][c]) {
            val radius = px * .28f
            canvas.drawRoundRect(x, y, x + px, y + px, radius, radius, paint)
        } else {
            canvas.drawRect(x, y, x + px, y + px, paint)
        }
    }
    return bmp
}
