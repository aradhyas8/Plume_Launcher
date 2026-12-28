package dev.plume

import dev.plume.wallpaper.CoverPicture
import dev.plume.wallpaper.PHOTOS
import dev.plume.wallpaper.VideoWallpaper
import dev.plume.wallpaper.coverWallpaper
import dev.plume.wallpaper.pickUploads
import android.app.Instrumentation
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.TransitionDrawable
import android.media.MediaPlayer
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.provider.MediaStore
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import java.io.File
import java.io.OutputStream

/** Run on a test emulator with -e class dev.plume.WallpaperUploadsCheck. */
class WallpaperUploadsCheck(private val runner: Instrumentation) {
    fun run() = with(runner) {
        val prefs = targetContext.getSharedPreferences("home", Context.MODE_PRIVATE)
        val dir = checkNotNull(targetContext.getExternalFilesDir("wallpapers"))
        val prefix = "Wallpaper Test ${SystemClock.uptimeMillis()}"
        val files = ('A'..'D').associateWith { File(dir, "$prefix $it.png") }
        val scale = shell("settings get global animator_duration_scale")
        var launcher: MainActivity? = null
        try {
            checkLatePhoto()
            checkCoveredVideo()
            shell("settings put global animator_duration_scale 2")
            writePhoto(files.getValue('A'), Color.RED)
            files.getValue('B').writeText("Not an image")
            writePhoto(files.getValue('C'), Color.TRANSPARENT)
            writePhoto(files.getValue('D'), Color.BLUE)
            val initial = "file:${files.getValue('A').name}"
            prefs.edit().putBoolean("setup_shown", true).putString("theme", "light")
                .putString("seen_notes", targetContext.packageManager.getPackageInfo(targetContext.packageName, 0).versionName)
                .putBoolean("video_keep_one", false).putString("wp_dark", initial).putString("wp_light", initial).commit()
            val activity = startActivitySync(Intent(targetContext, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) as MainActivity
            launcher = activity
            val wallpaper = activity.findViewById<ImageView>(R.id.wallpaper)
            await("Initial wallpaper did not load") { wallpaper.drawable is BitmapDrawable }
            val list = activity.findViewById<ViewGroup>(R.id.settingsList)
            fun select(photo: Char) {
                val label = checkNotNull(findLabel(list, "$prefix $photo"))
                var tile: View = label
                while (!tile.isClickable) tile = tile.parent as View
                check(tile.performClick())
            }
            runOnMainSync {
                activity.findViewById<View>(R.id.launcherSettings).performClick()
                activity.pickUploads(false, null)
                select('B')
            }
            SystemClock.sleep(300)
            check(prefs.getString("wp_dark", null) == initial && prefs.getString("wp_light", null) == initial)
            val initialDrawable = wallpaper.drawable
            runOnMainSync {
                check(initialDrawable is BitmapDrawable && wallpaper.drawable === initialDrawable)
                select('C')
            }
            await("One press did not start a crossfade") { (wallpaper.drawable as? TransitionDrawable)?.isCrossFadeEnabled == true }
            var firstFade: TransitionDrawable? = null
            runOnMainSync {
                firstFade = wallpaper.drawable as TransitionDrawable
                select('D')
            }
            val latest = "file:${files.getValue('D').name}"
            await("One press did not save the latest photo") { prefs.getString("wp_light", null) == latest }
            runOnMainSync { check(wallpaper.drawable === firstFade) { "New selection interrupted the visible blend" } }
            await("Latest photo did not finish fading in") {
                val bitmap = (wallpaper.drawable as? BitmapDrawable)?.bitmap ?: return@await false
                val sample = bitmap.copy(Bitmap.Config.ARGB_8888, false)
                try { sample.getPixel(0, 0) == Color.BLUE } finally { sample.recycle() }
            }
        } finally {
            runOnMainSync { launcher?.finish() }
            if (scale == "null") shell("settings delete global animator_duration_scale")
            else shell("settings put global animator_duration_scale $scale")
            files.values.forEach { it.delete() }
        }
    }

    /**
     * At boot Home starts before MediaStore can read shared storage, so a chosen photo fails to load (#325). Here the
     * photo cannot be read when Home starts; once it can be, the same screen must show it.
     */
    private fun checkLatePhoto() = with(runner) {
        val prefs = targetContext.getSharedPreferences("home", Context.MODE_PRIVATE)
        val resolver = targetContext.contentResolver
        val row = checkNotNull(resolver.insert(PHOTOS, ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, "Wallpaper Late ${SystemClock.uptimeMillis()}.png")
            put(MediaStore.Images.Media.MIME_TYPE, "image/png")
        })) { "No media row" }
        var launcher: MainActivity? = null
        try {
            // Not a picture yet. Left without a file instead, MediaStore drops the row at the first read.
            checkNotNull(resolver.openOutputStream(row)).use { it.write(0) }
            val choice = "photo:${ContentUris.parseId(row)}"
            prefs.edit().putBoolean("setup_shown", true).putString("theme", "light")
                .putString("seen_notes", targetContext.packageManager.getPackageInfo(targetContext.packageName, 0).versionName)
                .putString("wp_dark", choice).putString("wp_light", choice).commit()
            val activity = startActivitySync(Intent(targetContext, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) as MainActivity
            launcher = activity
            val wallpaper = activity.findViewById<ImageView>(R.id.wallpaper)
            fun shown() = (wallpaper.drawable as? BitmapDrawable)?.bitmap != null
            activity.io.submit {}.get() // the first load is over
            waitForIdleSync()
            runOnMainSync { check(!shown()) { "Photo showed before it could be read" } }
            writePhoto(checkNotNull(resolver.openOutputStream(row)), Color.BLUE)
            await("Photo stayed off the screen once it could be read") { shown() }
        } finally {
            runOnMainSync { launcher?.finish() }
            resolver.delete(row, null, null)
        }
    }

    /**
     * A theme's background over a video wallpaper: the video waits, and the same player goes on from there when the
     * background leaves. When Home stops meanwhile the player goes, and a new one comes only with the video.
     */
    private fun checkCoveredVideo() = with(runner) {
        val prefs = targetContext.getSharedPreferences("home", Context.MODE_PRIVATE)
        val file = File(checkNotNull(targetContext.getExternalFilesDir("wallpapers")), "Wallpaper Test ${SystemClock.uptimeMillis()}.mp4")
        var launcher: MainActivity? = null
        try {
            context.assets.open("wallpaper.mp4").use { from -> file.outputStream().use { from.copyTo(it) } }
            val choice = "video:${file.name}"
            prefs.edit().putBoolean("setup_shown", true).putString("theme", "light")
                .putString("seen_notes", targetContext.packageManager.getPackageInfo(targetContext.packageName, 0).versionName)
                .putString("wp_dark", choice).putString("wp_light", choice).commit()
            val activity = startActivitySync(Intent(targetContext, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) as MainActivity
            launcher = activity
            val still = activity.findViewById<ImageView>(R.id.wallpaper)
            val video = activity.videoWallpaper
            val field = VideoWallpaper::class.java.getDeclaredField("player").apply { isAccessible = true }
            fun player() = field.get(video) as MediaPlayer?
            fun plays() = still.alpha == 0f && player()?.isPlaying == true
            await("The video did not play") { plays() && player()!!.currentPosition > 500 }
            val first = checkNotNull(player())
            runOnMainSync { activity.coverWallpaper(CoverPicture(null, blurred = true)) }
            await("The video was not held under a cover") { video.held }
            var at = 0
            runOnMainSync {
                check(player() === first) { "The player was taken down under a cover" }
                check(!first.isPlaying) { "The video plays under a cover" }
                at = first.currentPosition
            }
            SystemClock.sleep(600)
            runOnMainSync {
                video.resume() // whoever asks
                check(!first.isPlaying && first.currentPosition - at < 200) { "The video went on under a cover: $at to ${first.currentPosition}" }
                activity.coverWallpaper(null)
            }
            await("The video did not go on after the cover") { plays() && first.currentPosition > at + 200 }
            runOnMainSync {
                check(player() === first) { "A new player came after the cover" }
                activity.coverWallpaper(CoverPicture(null, blurred = true))
            }
            await("The video was not held a second time") { video.held }
            runOnMainSync {
                video.pause() // Home stops
                check(player() == null) { "The player stayed when Home stopped" }
                video.resume()
                check(player() == null) { "A player came under a cover" }
                activity.coverWallpaper(null)
            }
            await("The video did not come back after Home stopped under a cover") { plays() }
        } finally {
            runOnMainSync { launcher?.finish() }
            file.delete()
        }
    }

    private fun writePhoto(file: File, colour: Int) = writePhoto(file.outputStream(), colour)

    private fun writePhoto(out: OutputStream, colour: Int) {
        val bitmap = Bitmap.createBitmap(320, 180, Bitmap.Config.ARGB_8888)
        try {
            bitmap.eraseColor(colour)
            if (colour == Color.TRANSPARENT) bitmap.setPixel(160, 90, Color.GREEN)
            out.use { check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) }
        } finally {
            bitmap.recycle()
        }
    }

    private fun findLabel(view: View, text: String): TextView? = when {
        view is TextView && view.text == text -> view
        view is ViewGroup -> (0 until view.childCount).firstNotNullOfOrNull { findLabel(view.getChildAt(it), text) }
        else -> null
    }

    private fun await(message: String, condition: () -> Boolean) {
        val until = SystemClock.uptimeMillis() + 8_000
        do {
            var done = false
            runner.runOnMainSync { done = condition() }
            if (done) return
            SystemClock.sleep(25)
        } while (SystemClock.uptimeMillis() < until)
        error(message)
    }

    private fun shell(command: String): String =
        ParcelFileDescriptor.AutoCloseInputStream(runner.uiAutomation.executeShellCommand(command))
            .bufferedReader().use { it.readText().trim() }
}
