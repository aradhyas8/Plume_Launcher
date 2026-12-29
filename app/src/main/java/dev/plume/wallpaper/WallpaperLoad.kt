package dev.plume.wallpaper

import android.content.ContentUris
import android.content.Context
import android.content.SharedPreferences
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.TransitionDrawable
import android.media.MediaMetadataRetriever
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.provider.Settings
import android.widget.ImageView
import dev.plume.MainActivity
import dev.plume.R
import dev.plume.ui.decode
import dev.plume.home.Luminance
import dev.plume.home.fitInk
import dev.plume.home.luminanceOf
import dev.plume.home.style
import dev.plume.home.modeNow
import dev.plume.home.repaintFocus
import dev.plume.ui.Backdrop
import dev.plume.ui.GLASS_GREY
import dev.plume.ui.GLASS_H
import dev.plume.ui.GLASS_W
import dev.plume.ui.GlassBox
import dev.plume.ui.GlassDrawable
import dev.plume.ui.GlassSpec
import dev.plume.ui.CLEAR
import dev.plume.ui.FROSTED
import dev.plume.ui.GlassLook
import dev.plume.ui.dp
import dev.plume.ui.glassBlur
import dev.plume.ui.glassScreen
import dev.plume.ui.glassSharp
import dev.plume.ui.glassSpecOf
import dev.plume.ui.lookOf
import dev.plume.ui.meanColour
import dev.plume.wallpaper.Bing
import dev.plume.wallpaper.PHOTOS
import dev.plume.wallpaper.ShowsWall
import dev.plume.wallpaper.UHD_HEIGHT
import dev.plume.wallpaper.UHD_WIDTH
import dev.plume.wallpaper.fitWallpaper
import dev.plume.wallpaper.folderPhotos
import dev.plume.wallpaper.packFileName
import dev.plume.wallpaper.packPhotoName
import dev.plume.wallpaper.pickFolderPhoto
import dev.plume.wallpaper.videoScenes
import java.io.File
import java.io.IOException
import java.lang.ref.WeakReference
import dev.plume.MainActivity.Companion.WALLPAPER_NAMES
import dev.plume.MainActivity.Companion.PHOTO_EVERY
import dev.plume.settings.showPanelGlass

// ---------- wallpapers ----------
// Shown as they are: Plume never paints over the picture, the text and the glass adapt to it instead.
// Your own go in Android/data/dev.plume/files/wallpapers/ (adb push, no permission needed). A folder on the TV
// (MediaStore, so USB drives too) shows its photos in shuffled turns, one decoded at a time.
// Decoded off the UI thread. Full colour, not RGB_565:
// 565 rounds a smooth sky's 1-2 level JPEG ripples into visible grey and green blocks.

internal fun MainActivity.wallpaperDir() = getExternalFilesDir("wallpapers")

/** A plain choice first (just the theme's base colour, no image), then pictures. */
internal fun MainActivity.wallpaperChoices(forDark: Boolean): List<Pair<String, String>> =
    listOf(plainWallpaper(forDark).let { wallpaperName(it) to it }) +
        (wallpaperName(Bing.CHOICE) to Bing.CHOICE) +
        (wallpaperName(ShowsWall.CHOICE) to ShowsWall.CHOICE) +
        (wallpaperDir()?.listFiles { f -> f.extension.lowercase() in setOf("jpg", "jpeg", "png", "webp") }
            ?.sortedBy { it.name }?.map { it.nameWithoutExtension to "file:${it.name}" } ?: emptyList()) +
        listOfNotNull(currentWallpaper(forDark).takeIf { it.startsWith("folder:") }?.let { wallpaperName(it) to it })

// Light gets a soft white (the light ground colour), not #FFFFFF: pure white glares on a TV.
internal fun MainActivity.plainWallpaper(forDark: Boolean) = if (forDark) "plain:Pure black" else "plain:Soft white"

internal fun MainActivity.currentWallpaper(forDark: Boolean = dark) =
    prefs.getString(if (forDark) "wp_dark" else "wp_light", null)?.let { movedWallpaper(it) } ?: Bing.CHOICE

/** Keep installed pack photos; only unavailable legacy choices fall back to a plain colour. */
internal fun MainActivity.movedWallpaper(choice: String): String {
    val file = choice.removePrefix("pack:")
    if (choice.startsWith("pack:") && packFileName(file) && File(packDir(), file).isFile) return choice
    return when (choice) {
        "res:Rockies (day)", "res:Mist (day)", "res:Porcelain Dunes",
        "pack:niteroi.webp", "pack:valencia-mist.webp", "pack:muralla-roja.webp",
        "pack:porcelain-dunes.webp", "pack:glacier-silk.webp", "pack:rose-limestone.webp",
        "pack:sage-tide.webp", "pack:lilac-haze.webp" -> plainWallpaper(false)
        "res:Rockies (dusk)", "res:Peak (dusk)", "pack:hemisferic.webp",
        "pack:light-trails.webp", "pack:t-centralen.webp", "pack:obsidian-dunes.webp",
        "pack:petrol-current.webp", "pack:copper-eclipse.webp", "pack:indigo-ridge.webp",
        "pack:aubergine-fold.webp" -> plainWallpaper(true)
        else -> choice
    }
}

/**
 * Glass: the tiles are see-through over a blur of the wallpaper (a setting, on by default since 1.6).
 * The stored style is Frosted or Clear; the old on/off switch is read until a style is picked.
 */
internal fun MainActivity.glassSpec() = glassSpecOf(prefs.getString("glass_style", null), prefs.getBoolean("glass", true))

/**
 * The style, the theme and what is behind the home screen: all that glass depends on. A video is never captured
 * to blur (that fails on TVs that play video on a hardware overlay, and redrawing costs frames): it gets a tint.
 */
internal fun MainActivity.glassLook() = GlassLook(glassSpec(), dark, Backdrop.of(currentWallpaper()), prefs.getInt("glass_hue", GLASS_GREY),
    coloured = prefs.getString("theme", null) == "wallpaper")

/** Glass needs something behind it: with a plain background the tiles stay as they are. */
internal fun MainActivity.glassActive() = glassLook().active != null

/** The name of the current style, for the settings row. */
internal fun MainActivity.glassName() = when (glassSpec()) {
    null -> R.string.off
    CLEAR -> R.string.glass_clear
    else -> R.string.glass_frosted
}

/** A glass surface in this theme: the blurred wallpaper under it, a tint, a hairline rim and a little light on top. */
internal fun MainActivity.glassSurface(round: Float, flatRight: Boolean = false): GlassBox = GlassBox(this).also { styleGlass(it.glass, round, flatRight) }

internal fun MainActivity.styleGlass(g: GlassDrawable, round: Float, flatRight: Boolean = false) {
    g.round = round
    g.flatRight = flatRight
    g.ref = findViewById(R.id.root) // the wallpaper the blur shows, also for a menu in its own window
    g.wash = glassLook().wash()
    g.highlight = if (dark) 0x26FFFFFF else 0x66FFFFFF
    g.setBlur(surfaceBlur)
    glassSurfaces.removeAll { it.get() == null }
    if (glassSurfaces.none { it.get() === g }) glassSurfaces.add(java.lang.ref.WeakReference(g)) // the panel is styled again and again
}

internal fun MainActivity.frostedBlur(): Bitmap? = if (glassLook().active == FROSTED) surfaceBlur
    else glassPixels?.let { Bitmap.createBitmap(glassBlur(it, FROSTED.radius, dark), GLASS_W, GLASS_H, Bitmap.Config.ARGB_8888) }

/** The blurs of [screen] for [look]: [blur] under the tiles, [surface] under menus, dialogs and the panel. */
internal class Frost(val screen: IntArray, val look: GlassLook, val blur: Bitmap, val surface: Bitmap)

/** [look] has a style. On any thread. */
internal fun frostOf(screen: IntArray, look: GlassLook): Frost {
    fun blur(radius: Int) = Bitmap.createBitmap(glassBlur(screen, radius, look.dark), GLASS_W, GLASS_H, Bitmap.Config.ARGB_8888)
    val tiles = look.active!!.radius
    val surfaces = if (look.active == CLEAR) 4 else FROSTED.radius
    val blur = blur(tiles)
    return Frost(screen, look, blur, if (tiles == surfaces) blur else blur(surfaces))
}

/**
 * Brings everything glass paints in line with [glassLook] and [glassPixels]. Call it whenever the style, the theme
 * or the shown wallpaper changes; it does nothing when none did. Light and dark change here too, on the same screen:
 * [mode] is the one to show, [wantDark] from a settings page that is drawn again right after.
 */
internal fun MainActivity.applyGlass(mode: Boolean = modeNow()) {
    val was = glassShown
    val look = lookOf(mode, glassLook(), homePack.style)
    val px = glassPixels
    // The layer's own values first: cheap, and a new screen (a theme change) has none yet even when the look
    // matches what its tiles were built for.
    glass.lens = look.glass.lens
    glass.grain = look.glass.active?.grain == true
    glass.edge = look.glass.active?.edge ?: 0
    glass.shade = look.glass.active?.shade ?: 0
    if (look.glass.active != CLEAR) { // 2 MB, kept only for Clear
        sharpPixels = null
        cover?.now?.sharp = null
    }
    if (was != null && was.first == look && was.second === px) return
    glassShown = look to px
    glass.setSharp(sharpPixels?.takeIf { look.glass.active == CLEAR }, io)
    // Made once for a picture and a look: a recreated screen, a cover and a wallpaper that comes back bring theirs along.
    val frost = if (px == null || look.glass.active == null) null else
        listOf(cover?.now?.frost, wpFrost, retainedWallpaper?.frost).firstOrNull { it != null && it.screen === px && it.look == look.glass }
            ?: frostOf(px, look.glass)
    glass.setBlurBitmap(frost?.blur)
    surfaceBlur = frost?.surface
    if (cover?.now == null) {
        wpFrost = frost
        retainedWallpaper?.takeIf { it.screen === px }?.frost = frost
    } else if (look.glass.active == CLEAR && sharpPixels == null) cover?.make() // it was made for another style
    behind?.fit()
    glassSurfaces.forEach { it.get()?.setBlur(surfaceBlur) } // menus and cards that are open, and the panel
    frostedCard?.get()?.setBlur(frostedBlur())
    if (was?.first != look) refreshHome(mode) // the card tints and which tiles get frost follow the whole look
    showPanelGlass()
    wide?.dress()
    if (was != null && was.first.dark != mode) {
        cover?.modeChanged()
        fitInk(fade = false)
        repaintFocus() // what was only coloured again looks as it does at rest
    }
}

internal fun MainActivity.wallpaperName(choice: String) = when {
    choice == Bing.CHOICE -> getString(R.string.bing_daily)
    choice == ShowsWall.CHOICE -> getString(R.string.shows_wallpaper)
    choice == VIDEO_SHUFFLE -> getString(R.string.video_shuffle)
    choice.startsWith("video:") -> videoScenes(this).firstOrNull { "video:${it.file}" == choice }?.name
        ?: choice.removePrefix("video:").substringBeforeLast('.')
    choice.startsWith("folder:") -> getString(R.string.folder_name, choice.substringAfter(':').substringAfter(':'))
    choice.startsWith("photo:") -> getString(R.string.wall_single_photo)
    choice.startsWith("pack:") -> packPhotoName(choice.removePrefix("pack:"))
    else -> choice.substringAfter(':').substringBeforeLast('.').let { n -> WALLPAPER_NAMES[n]?.let { getString(it) } ?: n }
}

/**
 * TVs that capture the 4K layer correctly but show it black on the panel. Software cannot detect this, so each one is
 * listed after a check on the TV itself; remove one when its panel shows the layer.
 */
internal fun showsUhdLayerBlack(manufacturer: String, device: String) =
    manufacturer.equals("Hisense", ignoreCase = true) && device in setOf("lushan", "hengshan")

@Suppress("DEPRECATION") // defaultDisplay is the fallback on Android 8 and 9.
internal fun MainActivity.supportsUhdWallpaper(): Boolean {
    if (showsUhdLayerBlack(Build.MANUFACTURER, Build.DEVICE)) return false
    val mode = if (Build.VERSION.SDK_INT >= 30) display?.mode else windowManager.defaultDisplay.mode
    if (mode == null || mode.physicalWidth < UHD_WIDTH || mode.physicalHeight < UHD_HEIGHT) return false
    val memory = getSystemService(android.app.ActivityManager::class.java)
    return !memory.isLowRamDevice && memory.memoryClass >= 192
}

/**
 * The last wallpaper [showWallpaper] put on screen, handed across a recreate through
 * [MainActivity.onRetainNonConfigurationInstance] so the new screen's first frame paints it instead of bare
 * ground while the same picture decodes again. Bitmaps and pixels only: no Activity, Context, View or Drawable,
 * so nothing here keeps an old screen alive, and the record is dropped as soon as a plain wallpaper shows.
 */
internal class RetainedWallpaper(
    val choice: String,
    val glassSpec: GlassSpec?,
    val allowUhd: Boolean,
    val shown: Bitmap,
    val uhd: Bitmap?,
    val screen: IntArray?,
    val sharp: Bitmap?,
    val thumb: Bitmap?,
    val luminance: Luminance?,
    var frost: Frost? = null,
)

internal fun MainActivity.loadWallpaper(decodedUpload: Bitmap? = null) {
    val choice = currentWallpaper()
    if (wallpaperFadeRunning) {
        // Finish the visible blend before loading the latest selection.
        if (decodedUpload != null || pendingWallpaperLoad?.first != choice) {
            pendingWallpaperLoad?.second?.recycle()
            pendingWallpaperLoad = choice to decodedUpload
        }
        return
    }
    if (choice == VIDEO_SHUFFLE && videoWallpaper.updateShuffle(wallpaperDir()?.let { shuffleCatalogFiles(videoScenes(this), it) }.orEmpty())) return
    val view = findViewById<ImageView>(R.id.wallpaper)
    if (resumed && choice == Bing.CHOICE) Bing.refresh(applicationContext, prefs)
    val video = choice.startsWith("video:")
    val videoShuffle = choice == VIDEO_SHUFFLE
    val slideshow = choice.startsWith("folder:")
    val load = ++wallpaperLoad
    videoSceneLoad++
    view.alpha = 1f
    if (!video) videoWallpaper.clear()
    if (choice.startsWith("plain:")) { // the root's ground colour shows through
        retainedWallpaper = null
        photoWallpaper.clear()
        view.setImageDrawable(null)
        glassPixels = null
        applyGlass() // open menus and the panel lose their frost too
        wpThumb = null
        wpLuminance = null
        fitInk()
        return
    }
    val allowUhd = !video && supportsUhdWallpaper()
    // A recreated screen (a pack or theme switch) shows the picture the last one showed: put it back
    // synchronously, before the first frame, instead of decoding the same one again behind bare ground.
    // First load of this screen only, and only when the retained key still matches this load.
    if (decodedUpload == null && load == 1) {
        val retained = retainedWallpaper
        if (retained != null && retained.choice == choice &&
            retained.glassSpec == glassSpec() && retained.allowUhd == allowUhd) {
            wpThumb = retained.thumb
            wpLuminance = retained.luminance
            glassPixels = retained.screen
            sharpPixels = retained.sharp
            applyGlass()
            view.setImageBitmap(retained.shown)
            val retainedUhd = retained.uhd
            if (retainedUhd != null) {
                val fallback = view.drawable
                photoWallpaper.show(retainedUhd) { drewUhd ->
                    if (!isDestroyed && (view.drawable === fallback || (view.drawable == null && load == wallpaperLoad))) {
                        view.setImageDrawable(if (drewUhd) null else fallback)
                    }
                }
            } else {
                photoWallpaper.clear()
            }
            fitInk()
            return
        }
    }
    val appContext = applicationContext
    val dir = wallpaperDir()
    val pack = packDir()
    val homePrefs = prefs
    val deckRef = deck
    val groundColor = ground
    val clearGlass = glassSpec() == CLEAR
    val handler = ui
    val activityRef = WeakReference(this)
    val allowedUpload = decodedUpload
    val shuffleFiles = if (videoShuffle) dir?.let { shuffleCatalogFiles(videoScenes(appContext), it) }.orEmpty() else null
    val firstScene = shuffleFiles?.firstOrNull()
    val videoFile = when {
        videoShuffle -> firstScene
        video -> dir?.let { File(it, choice.removePrefix("video:")) }
        else -> null
    }
    val videoDecoderOwner = if (videoShuffle) Any() else null
    fun launchLoad() {
    io.execute {
        val photo = if (slideshow) try { folderPhotoFor(appContext, choice, homePrefs, deckRef) } catch (_: Exception) { null } else null
        val videoAssets = if (videoShuffle) try { videoFile?.let { appContext.videoAssets(it) } } catch (_: Exception) { null } catch (_: OutOfMemoryError) { null } else null
        val bmp = allowedUpload ?: try {
            if (video) {
                if (videoShuffle) videoAssets?.poster
                else videoFile?.let { appContext.videoPoster(it) }
            } else decodeWallpaperChoice(appContext, choice, allowUhd, slideshow, photo, pack, dir)
        } catch (_: Exception) {
            null
        } catch (_: OutOfMemoryError) {
            if (allowUhd) try {
                decodeWallpaperChoice(appContext, choice, false, slideshow, photo, pack, dir)
            } catch (_: Exception) {
                null
            } catch (_: OutOfMemoryError) {
                null
            } else null
        }
        // Kept even with glass off, so turning it on needs no second decode.
        val screen = bmp?.let { glassScreen(it, groundColor) }
        val sharp = if (bmp != null && !video && clearGlass) glassSharp(bmp, groundColor) else null
        val thumb = bmp?.let { Bitmap.createScaledBitmap(it, 64, maxOf(1, 64 * it.height / it.width), true) }
        val luminance = videoAssets?.meta?.luminance() ?: luminanceOf(listOfNotNull(thumb))
        // Nothing reads the pixels from here on: keep the picture in graphics memory only, not once more in the process.
        val shown = bmp?.let { inGraphicsMemory(it) }
        val loaded = LoadedWallpaper(photo, bmp, screen, sharp, thumb, luminance, shown, bmp == null && fromMediaStore(choice),
            shuffleFiles, firstScene)
        handler.post {
            videoDecoderOwner?.let { releaseVideoDecoder(it) }
            val activity = activityRef.get() ?: return@post
            if (activity.isDestroyed || load != activity.wallpaperLoad) return@post
            if (loaded.folderPending) {
                activity.folderPending = true
                activity.scheduleFolderRetry()
            } else {
                activity.folderPending = false
                activity.folderRetries = 0
                activity.ui.removeCallbacks(activity.folderRetryTask)
            }
            activity.applyLoadedWallpaper(load, choice, video, slideshow, allowUhd, loaded)
        }
    }
    }
    if (videoDecoderOwner != null) useVideoDecoder(videoDecoderOwner) { launchLoad() } else launchLoad()
}

/** [b] in graphics memory only, not once more in the process; [b] itself where that fails. */
internal fun inGraphicsMemory(b: Bitmap): Bitmap = try {
    b.copy(Bitmap.Config.HARDWARE, false)?.also { b.recycle() } ?: b
} catch (_: Exception) {
    b
} catch (_: OutOfMemoryError) {
    b
}

private fun decodeWallpaperChoice(context: Context, choice: String, allowUhd: Boolean, slideshow: Boolean,
    photo: Long?, pack: File, dir: File?): Bitmap? = when {
    slideshow -> photo?.let { decodeMediaPhotoFor(context, it, allowUhd) }
    else -> decodeWallpaperFor(context, choice, allowUhd, pack, dir)
}

private class LoadedWallpaper(
    val photo: Long?, val bmp: Bitmap?, val screen: IntArray?, val sharp: Bitmap?, val thumb: Bitmap?, val luminance: Luminance?, val shown: Bitmap?,
    val folderPending: Boolean, val shuffleFiles: List<File>?, val firstScene: File?,
)

/** The decoded picture comes back on the UI thread: apply it only to the screen that asked for this load. */
private fun MainActivity.applyLoadedWallpaper(load: Int, choice: String, video: Boolean, slideshow: Boolean, allowUhd: Boolean, loaded: LoadedWallpaper) {
    val photo = loaded.photo
    val bmp = loaded.bmp
    val screen = loaded.screen
    val sharp = loaded.sharp
    val thumb = loaded.thumb
    val shown = loaded.shown
    val shuffle = choice == VIDEO_SHUFFLE
    val view = findViewById<ImageView>(R.id.wallpaper)
    if (photo != null && bmp != null && photo != prefs.getLong(photoKey(), -1)) {
        prefs.edit().putLong(photoKey(), photo).apply()
    }
    wpThumb = thumb
    wpLuminance = loaded.luminance
    if (!shuffle) {
        // The glass is tinted with the wallpaper's mean colour; kept, so the next start has it before the picture.
        thumb?.let { t -> prefs.edit().putInt("glass_hue", meanColour(IntArray(t.width * t.height).also { t.getPixels(it, 0, t.width, 0, 0, t.width, t.height) })).apply() }
    }
    fitInk()
    val uhd = shown?.takeIf { allowUhd && it.width == UHD_WIDTH && it.height == UHD_HEIGHT }
    val oldSurfacePhoto = photoWallpaper.photo
    val old = view.drawable ?: oldSurfacePhoto?.let { BitmapDrawable(resources, it) }
        ?: ColorDrawable(ground).takeIf { choice.startsWith("file:") && wallpaperPickerOpen() }
    fun showWallpaper() {
        glassPixels = screen
        sharpPixels = sharp
        applyGlass()
        view.setImageBitmap(shown)
        if (shown != null) retainedWallpaper = null // a video or a slideshow keeps none: the photo before it can go
        if (shown != null && !video && !slideshow)
            retainedWallpaper = RetainedWallpaper(choice, glassSpec(), allowUhd, shown, uhd, screen, sharp, thumb, loaded.luminance,
                wpFrost?.takeIf { it.screen === screen })
        if (uhd != null) {
            val fallback = view.drawable
            photoWallpaper.show(uhd) { drewUhd ->
                if (!isDestroyed && (view.drawable === fallback || (view.drawable == null && load == wallpaperLoad))) {
                    view.setImageDrawable(if (drewUhd) null else fallback)
                }
            }
        } else {
            photoWallpaper.clear()
        }
    }
    if (video && !shuffle && thumb != null) {
        val ctx = applicationContext
        val dir = wallpaperDir()
        val handler = ui
        val activityRef = WeakReference(this)
        io.execute {
            val luminance = luminanceOf(videoFrames(File(dir, choice.removePrefix("video:")), thumb.width, thumb.height))
            if (luminance != null) handler.post {
                val activity = activityRef.get() ?: return@post
                if (!activity.isDestroyed && load == activity.wallpaperLoad) { activity.wpLuminance = luminance; activity.fitInk() }
            }
        }
    }
    fun showVideo() {
        if (!video) return
        if (shuffle) videoWallpaper.showShuffle(loaded.shuffleFiles.orEmpty(), resumed, loaded.firstScene)
        else videoWallpaper.show(File(wallpaperDir(), choice.removePrefix("video:")), resumed)
    }
    val duration = (800 * Settings.Global.getFloat(contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)).toInt()
    if (old == null || shown == null || duration <= 0) {
        showWallpaper()
        showVideo()
        return
    }
    // Soft change from one photo to the next; then drop the old one so only one stays in memory.
    val fade = TransitionDrawable(arrayOf(old, BitmapDrawable(resources, shown))).apply { isCrossFadeEnabled = true }
    view.setImageDrawable(fade)
    if (oldSurfacePhoto != null) photoWallpaper.clear()
    wallpaperFadeRunning = true
    fade.startTransition(duration)
    ui.postDelayed({
        wallpaperFadeRunning = false
        if (isDestroyed) return@postDelayed
        showWallpaper()
        pendingWallpaperLoad?.let { (pendingChoice, decoded) ->
            pendingWallpaperLoad = null
            if (pendingChoice == currentWallpaper()) {
                loadWallpaper(decoded)
            } else {
                decoded?.recycle()
                loadWallpaper()
            }
        }
    }, duration.toLong())
    showVideo()
}

internal fun MainActivity.scheduleFolderRetry() {
    if (folderRetries >= 5 || isDestroyed) return
    val delay = when (folderRetries++) {
        0 -> 2_000L
        1 -> 4_000L
        2 -> 8_000L
        else -> 15_000L
    }
    ui.removeCallbacks(folderRetryTask)
    ui.postDelayed(folderRetryTask, delay)
}

private const val VIDEO_META_WIDTH = 32
private const val VIDEO_META_FRAMES = 8
private const val POSTER_CACHE_LIMIT = 64
private const val META_CACHE_LIMIT = 128

internal class VideoAssets(val poster: Bitmap?, val meta: VideoColorMeta?)

private fun Context.videoPosterCache(video: File) = File(cacheDir, "poster-${video.name}-${video.length()}-${video.lastModified()}.jpg")
private fun Context.videoMetaCache(video: File) = File(cacheDir, "meta-${video.name}-${video.length()}-${video.lastModified()}.bin")

private fun readMeta(file: File): VideoColorMeta? = if (!file.isFile) null else try {
    file.inputStream().use { VideoColorMeta.readFrom(it) }
} catch (_: Exception) {
    null
}

internal fun Context.videoAssets(video: File): VideoAssets {
    if (!video.isFile || video.length() <= 0) return VideoAssets(null, null)
    val posterFile = videoPosterCache(video)
    val metaFile = videoMetaCache(video)
    val cachedPoster = if (posterFile.isFile) BitmapFactory.decodeFile(posterFile.path) else null
    val meta = readMeta(metaFile)
    if (cachedPoster != null && meta != null) return VideoAssets(cachedPoster, meta)
    if (posterFile.isFile && cachedPoster == null) posterFile.delete()
    if (metaFile.isFile && meta == null) metaFile.delete()
    return extractVideoAssets(video, posterFile, metaFile, needMeta = true, cachedPoster = cachedPoster)
}

internal fun Context.videoPoster(video: File): Bitmap? {
    if (!video.isFile || video.length() <= 0) return null
    val posterFile = videoPosterCache(video)
    if (posterFile.isFile) BitmapFactory.decodeFile(posterFile.path)?.let { return it }
    if (posterFile.isFile) posterFile.delete()
    return extractVideoAssets(video, posterFile, videoMetaCache(video), needMeta = false, cachedPoster = null).poster
}

/**
 * The poster is the first frame, shown until the video plays. Shuffle also reads the bounded colour samples
 * in the same pass, so it never extracts a video's frames again just to choose text ink.
 */
private fun Context.extractVideoAssets(video: File, posterFile: File, metaFile: File, needMeta: Boolean, cachedPoster: Bitmap?): VideoAssets {
    val r = MediaMetadataRetriever()
    var poster = cachedPoster
    var meta: VideoColorMeta? = null
    return try {
        r.setDataSource(video.path)
        val at = MediaMetadataRetriever.OPTION_CLOSEST_SYNC
        val dw = maxOf(1, resources.displayMetrics.widthPixels)
        val dh = maxOf(1, resources.displayMetrics.heightPixels)
        if (poster == null) {
            poster = if (Build.VERSION.SDK_INT >= 27) r.getScaledFrameAtTime(0, at, dw, dh)
            else r.getFrameAtTime(0, at)?.let { f -> // Android 8.0 has no scaled read: a 4K frame is 33 MB, shrink it
                if (f.width <= dw) f else Bitmap.createScaledBitmap(f, dw, maxOf(1, f.height * dw / f.width), true).also { f.recycle() }
            }
        }
        if (needMeta) {
            val vw = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull()?.coerceAtLeast(1) ?: dw
            val vh = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull()?.coerceAtLeast(1) ?: dh
            val mw = VIDEO_META_WIDTH.coerceAtMost(vw)
            val mh = (mw * vh / vw).coerceIn(1, VideoColorMeta.MAX_SIDE)
            val duration = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            val count = if (duration <= 0L) 1 else VIDEO_META_FRAMES
            val span = (duration - 1L).coerceAtLeast(0L)
            val frames = ArrayList<ByteArray>(count)
            for (i in 0 until count) {
                val t = if (count == 1) 0L else span * i / (count - 1)
                val raw = if (Build.VERSION.SDK_INT >= 27) r.getScaledFrameAtTime(t * 1000, at, mw, mh)
                else r.getFrameAtTime(t * 1000, at)
                val f = raw?.let { b -> if (b.width == mw && b.height == mh) b else Bitmap.createScaledBitmap(b, mw, mh, true).also { s -> if (s !== b) b.recycle() } }
                if (f != null) {
                    val px = IntArray(mw * mh)
                    f.getPixels(px, 0, mw, 0, 0, mw, mh)
                    f.recycle()
                    frames += ByteArray(mw * mh) { j -> (Color.luminance(px[j]).coerceIn(0f, 1f) * 255f).toInt().toByte() }
                }
            }
            if (frames.isNotEmpty()) {
                meta = VideoColorMeta(mw, mh, frames)
                meta?.let { m -> writeCache(metaFile) { out -> m.writeTo(out) } }
                trimVideoCache(metaFile, META_CACHE_LIMIT, "meta-")
            }
        }
        poster?.let { b ->
            writeCache(posterFile) { out -> b.compress(Bitmap.CompressFormat.JPEG, 90, out) }
            trimVideoCache(posterFile, POSTER_CACHE_LIMIT, "poster-")
        }
        VideoAssets(poster, meta)
    } catch (_: Exception) {
        VideoAssets(poster, meta)
    } finally {
        r.release()
    }
}

private fun writeCache(target: File, write: (java.io.OutputStream) -> Unit) {
    val tmp = File(target.parentFile, target.name + ".tmp")
    try {
        tmp.outputStream().use { write(it) }
        if (target.exists()) target.delete()
        if (!tmp.renameTo(target)) {
            tmp.copyTo(target, overwrite = true)
            tmp.delete()
        }
    } finally {
        if (tmp.exists()) tmp.delete()
    }
}

private fun trimVideoCache(current: File, max: Int, prefix: String) {
    val files = current.parentFile?.listFiles { f -> f.isFile && f.name.startsWith(prefix) } ?: return
    if (files.size <= max) return
    files.sortedBy { it.lastModified() }.take(files.size - max).forEach { if (it != current) it.delete() }
}

internal fun Context.videoColorMeta(video: File): VideoColorMeta? = videoAssets(video).meta

/** Loads the next shuffle scene's poster and colour samples while the player slot is empty. */
internal fun MainActivity.prepareVideoScene(file: File, done: (Boolean) -> Unit) {
    val request = ++videoSceneLoad
    layout.wallpaper?.alpha = 1f
    if (!file.isFile) {
        done(false)
        return
    }
    val appContext = applicationContext
    val handler = ui
    val activityRef = WeakReference(this)
    val owner = Any()
    useVideoDecoder(owner) {
        if (request != videoSceneLoad) {
            releaseVideoDecoder(owner)
            return@useVideoDecoder
        }
        io.execute {
            val assets = try { appContext.videoAssets(file) } catch (_: Exception) { null } catch (_: OutOfMemoryError) { null }
            val poster = assets?.poster
            val thumb = poster?.let { Bitmap.createScaledBitmap(it, 64, maxOf(1, 64 * it.height / it.width), true) }
            val luminance = assets?.meta?.luminance() ?: luminanceOf(listOfNotNull(thumb))
            val shown = poster?.let { inGraphicsMemory(it) }
            handler.post {
                val activity = activityRef.get()
                if (activity == null || activity.isDestroyed || request != activity.videoSceneLoad) {
                    activity?.releaseVideoDecoder(owner)
                    return@post
                }
                if (shown != null) activity.findViewById<ImageView>(R.id.wallpaper)?.setImageBitmap(shown)
                activity.wpThumb = thumb
                activity.wpLuminance = luminance
                activity.fitInk(fade = false)
                done(true)
                activity.releaseVideoDecoder(owner)
            }
        }
    }
}

/**
 * Small frames of a video, one every 4 s (at most 30), read from the file, so the text colour can be one that reads
 * on all of them: the screen cannot be read on TVs that play video on an overlay, and a colour that changed with
 * the picture would flicker. ponytail: read again on every load (a few seconds, off the UI thread); cache if it shows.
 */
internal fun videoFrames(video: File, w: Int, h: Int): List<Bitmap> {
    val r = android.media.MediaMetadataRetriever()
    return try {
        r.setDataSource(video.path)
        val ms = r.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
        val at = android.media.MediaMetadataRetriever.OPTION_CLOSEST_SYNC
        (0L..ms step 4000L).take(30).mapNotNull { t ->
            val f = if (Build.VERSION.SDK_INT >= 27) r.getScaledFrameAtTime(t * 1000, at, w * 4, h * 4) else r.getFrameAtTime(t * 1000, at)
            f?.let { Bitmap.createScaledBitmap(it, w, h, true).also { s -> if (s !== it) it.recycle() } }
        }
    } catch (e: Exception) {
        emptyList()
    } finally {
        r.release()
    }
}

internal inline fun MainActivity.decodeWallpaperBitmap(allowUhd: Boolean, decode: (Boolean) -> Bitmap?): Bitmap? = try {
    decode(allowUhd)
} catch (_: Exception) {
    null
} catch (_: OutOfMemoryError) {
    if (allowUhd) runCatching { decode(false) }.getOrNull() else null
}

internal fun MainActivity.decodeWallpaper(choice: String, allowUhd: Boolean = false): Bitmap? =
    decodeWallpaperFor(this, choice, allowUhd, packDir(), wallpaperDir())

private fun decodeWallpaperFor(context: Context, choice: String, allowUhd: Boolean = false, pack: File, dir: File?): Bitmap? {
    if (choice.startsWith("plain:")) return null
    return when {
        choice == Bing.CHOICE -> fitWallpaper(allowUhd) { Bing.file(context).inputStream() }
        choice == ShowsWall.CHOICE -> {
            ShowsWall.migrate(context)
            fitWallpaper(allowUhd) { ShowsWall.file(context).inputStream() }
        }
        choice.startsWith("pack:") -> fitWallpaper(allowUhd) { File(pack, choice.removePrefix("pack:")).inputStream() }
        choice.startsWith("photo:") -> decodeMediaPhotoFor(context, choice.substringAfter(':').toLongOrNull() ?: return null, allowUhd)
        else -> {
            val file = File(dir, choice.removePrefix("file:"))
            fitWallpaper(allowUhd) { file.inputStream() }
        }
    }
}

// ---------- folder wallpapers ----------

internal fun MainActivity.photoKey(forDark: Boolean = dark) = "wp_photo_light"
internal fun MainActivity.photoAtKey(forDark: Boolean = dark) = "wp_photo_at_light"
internal fun MainActivity.photoEvery() = prefs.getInt("wp_every", 30).takeIf { it in PHOTO_EVERY } ?: 30

internal fun MainActivity.scheduleWallpaperTick() {
    ui.removeCallbacks(wallpaperTick)
    ui.post(wallpaperTick)
}

internal fun MainActivity.nextPhoto() {
    val previous = prefs.getLong(photoKey(), -1)
    prefs.edit().remove(photoKey()).putLong("wp_previous_photo", previous).putLong(photoAtKey(), System.currentTimeMillis()).apply()
    loadWallpaper()
}

/** The folder's photo on show now, or the next one in this round's shuffle. Runs on the io thread. */
internal fun MainActivity.folderPhoto(choice: String): Long? = folderPhotoFor(this, choice, prefs, deck)

private fun folderPhotoFor(context: Context, choice: String, prefs: SharedPreferences, deck: ArrayDeque<Long>): Long? {
    val ids = folderPhotos(context.contentResolver, choice)
    val selected = selectedPhotos(prefs)
    val eligible = if (selected.isEmpty()) ids else ids.filter { it in selected }
    val saved = prefs.getLong("wp_photo_light", -1).takeIf { it >= 0 }
    val previous = prefs.getLong("wp_previous_photo", -1)
    val picked = pickFolderPhoto(eligible, saved, deck, previous)
    if (picked != null) deck.remove(picked)
    return picked
}

/** Every folder with photos in it, internal storage and USB drives alike: (bucket id, name, photo count). */
internal fun MainActivity.photoFolders(): List<Triple<String, String, Int>> {
    val found = LinkedHashMap<String, Pair<String, Int>>()
    contentResolver.query(PHOTOS, arrayOf(MediaStore.Images.Media.BUCKET_ID, MediaStore.Images.Media.BUCKET_DISPLAY_NAME),
        null, null, "${MediaStore.Images.Media.BUCKET_DISPLAY_NAME} COLLATE NOCASE")?.use { c ->
        while (c.moveToNext()) {
            val id = c.getString(0) ?: continue
            found[id] = (c.getString(1) ?: "Photos") to (found[id]?.second ?: 0) + 1
        }
    }
    return found.map { (id, v) -> Triple(id, v.first, v.second) }
}

internal fun MainActivity.savedPhotoSelection(): Set<Long> = selectedPhotos(prefs)

private fun selectedPhotos(prefs: SharedPreferences): Set<Long> =
    prefs.getStringSet("wp_selected_photos", emptySet()).orEmpty().mapNotNullTo(mutableSetOf()) { it.toLongOrNull() }

internal fun MainActivity.decodeMediaPhoto(id: Long, allowUhd: Boolean = false): Bitmap? = decodeMediaPhotoFor(this, id, allowUhd)

private fun decodeMediaPhotoFor(context: Context, id: Long, allowUhd: Boolean = false): Bitmap? {
    val uri = ContentUris.withAppendedId(PHOTOS, id)
    return fitWallpaper(allowUhd) { context.contentResolver.openInputStream(uri) ?: throw IOException("gone: $uri") }
}

internal fun MainActivity.mediaPhotoThumb(id: Long, big: Boolean): Bitmap? {
    val uri = ContentUris.withAppendedId(PHOTOS, id)
    val size = if (big) android.util.Size(dp(186), dp(105)) else android.util.Size(dp(112), dp(68))
    if (Build.VERSION.SDK_INT >= 29) return contentResolver.loadThumbnail(uri, size, null)
    @Suppress("DEPRECATION")
    return MediaStore.Images.Thumbnails.getThumbnail(contentResolver, id, MediaStore.Images.Thumbnails.MINI_KIND, null)
}
