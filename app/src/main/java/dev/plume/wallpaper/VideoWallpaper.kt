package dev.plume.wallpaper

import android.content.Context
import android.media.MediaExtractor
import android.media.MediaPlayer
import android.view.SurfaceHolder
import android.view.SurfaceView
import dev.plume.R
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.atomic.AtomicBoolean
import java.util.zip.GZIPInputStream

/** Videos stay in Plume's wallpaper folder; no player runs after the home screen stops. */
internal class VideoWallpaper(
    private val surface: SurfaceView,
    private val onFrame: () -> Unit,
    private val onError: () -> Unit,
    private val onScene: (File, (Boolean) -> Unit) -> Unit = { _, done -> done(true) },
) : SurfaceHolder.Callback {
    private var player: MediaPlayer? = null
    private var file: File? = null
    private var active = false
    private var ready = false
    private var rendered = false // the player has shown a frame of the current file
    private var shuffle = false
    private var shuffleFiles: List<File> = emptyList()
    private val deck = ShuffleDeck<File>()
    private var current: File? = null
    private var lastPlayed: File? = null
    private val failed = mutableSetOf<File>()
    private var failures = 0
    private var errorReported = false
    private var preparing = false
    private var generation = 0

    /**
     * Something stands in front of the video: it does not play, whoever asks, until nothing does. A video on screen waits
     * where it is: taking its player down and making a new one holds up the UI thread, for 190 ms on a TV, in the middle of a move.
     */
    var held = false
        set(v) {
            if (field == v) return
            field = v
            try {
                player?.takeIf { rendered }?.let {
                    if (v) it.pause() else { it.start(); onFrame() }
                    return
                }
            } catch (_: IllegalStateException) {} // it failed a moment ago
            release()
            if (active && ready) start() // not while held
        }

    init { surface.holder.addCallback(this) }

    fun show(file: File, play: Boolean) {
        if (shuffle || this.file != file) {
            release()
            shuffle = false
            shuffleFiles = emptyList()
            current = null
            lastPlayed = null
            failed.clear()
            failures = 0
            errorReported = false
            deck.reset(emptyList(), previous = null)
            this.file = file
        } else if (play && rendered) onFrame() // same video, already on screen: the caller covered it with the picture again
        active = play
        surface.visibility = android.view.View.VISIBLE
        if (ready && active) start()
    }

    /** Keeps an already-running playlist alive on reloads; only the file list is refreshed. */
    fun updateShuffle(files: List<File>): Boolean {
        if (!shuffle) return false
        val currentValid = current?.let { it.isFile && it in files } == true
        if (!currentValid) return false
        val before = shuffleFiles.toSet()
        shuffleFiles = files
        failed.retainAll(files.toSet())
        if (files.any { it.isFile && it !in failed && it !in before }) {
            failures = 0
            errorReported = false
        }
        return true
    }

    fun showShuffle(files: List<File>, play: Boolean, initial: File? = null) {
        val currentValid = shuffle && current?.let { it.isFile && it in files } == true
        if (!currentValid) {
            release()
            shuffle = true
            file = null
            current = null
            lastPlayed = null
            failed.clear()
            failures = 0
            errorReported = false
            deck.reset(files.filter { it.isFile }, previous = null)
        }
        val before = shuffleFiles.toSet()
        shuffleFiles = files
        failed.retainAll(files.toSet())
        if (currentValid && files.any { it.isFile && it !in failed && it !in before }) {
            failures = 0
            errorReported = false
        }
        if (initial != null && initial.isFile && initial in files && (current == null || current !in files)) {
            current = initial
            lastPlayed = initial
            deck.remove(initial)
        }
        active = play
        surface.visibility = if (files.isEmpty()) android.view.View.GONE else android.view.View.VISIBLE
        if (ready && active) start()
    }

    fun pause() {
        active = false
        release()
    }

    fun resume() {
        active = true
        if (ready) start()
    }

    fun clear() {
        pause()
        shuffle = false
        file = null
        shuffleFiles = emptyList()
        current = null
        lastPlayed = null
        failed.clear()
        failures = 0
        errorReported = false
        deck.reset(emptyList(), previous = null)
        surface.visibility = android.view.View.GONE
    }

    override fun surfaceCreated(holder: SurfaceHolder) { ready = true; if (active) start() }
    override fun surfaceDestroyed(holder: SurfaceHolder) { ready = false; release() }
    override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) = Unit

    private fun start() {
        if (held || player != null || preparing) return
        if (shuffle) {
            val target = current?.takeIf { it.isFile && it in shuffleFiles } ?: nextScene()
            if (target == null) { failPlaylist(); return }
            preparing = true
            val token = generation
            onScene(target) { ok ->
                preparing = false
                if (token != generation || !active || !ready) return@onScene
                if (ok) startPlayer(target) else failScene()
            }
            return
        }
        val target = file?.takeIf { it.isFile } ?: return onError()
        startPlayer(target)
    }

    private fun nextScene(): File? {
        val valid = shuffleFiles.filter { it.isFile && it !in failed }.toSet()
        if (valid.isEmpty()) return null
        repeat(shuffleFiles.size + 1) {
            val candidate = deck.next() ?: run {
                deck.reset(valid.toList(), previous = lastPlayed)
                deck.next()
            } ?: return null
            if (candidate in valid) {
                current = candidate
                lastPlayed = candidate
                return candidate
            }
        }
        return null
    }

    private fun startPlayer(target: File) {
        if (player != null) return
        val gen = ++generation
        try {
            val p = MediaPlayer()
            player = p
            p.setOnPreparedListener { mp ->
                if (gen != generation || player !== mp) return@setOnPreparedListener
                mp.isLooping = !shuffle
                mp.setVolume(0f, 0f)
                mp.start()
            }
            p.setOnInfoListener { mp, what, _ ->
                if (gen == generation && player === mp && what == MediaPlayer.MEDIA_INFO_VIDEO_RENDERING_START) {
                    rendered = true
                    failures = 0
                    onFrame()
                }
                false
            }
            p.setOnCompletionListener { mp ->
                if (gen != generation || player !== mp || !shuffle) return@setOnCompletionListener
                release()
                current = null
                start()
            }
            p.setOnErrorListener { mp, _, _ ->
                if (gen == generation && player === mp) failScene()
                true
            }
            p.setDataSource(target.path)
            p.setDisplay(surface.holder)
            p.prepareAsync()
        } catch (_: Exception) {
            failScene()
        }
    }

    private fun failScene() {
        val bad = current ?: file
        release()
        if (!shuffle) { onError(); return }
        if (bad != null) failed += bad
        current = null
        failures++
        if (failures < shuffleFiles.size) start() else failPlaylist()
    }

    private fun failPlaylist() {
        surface.visibility = android.view.View.GONE
        if (!errorReported) {
            errorReported = true
            onError()
        }
    }

    private fun release() {
        generation++
        preparing = false
        player?.release()
        player = null
        rendered = false
    }
}

/** Reject mislabeled files and videos outside the TV wallpaper size limit. */
internal fun validVideo(file: File): Boolean {
    if (!file.isFile || file.length() !in 1..VIDEO_LIMIT) return false
    val extractor = MediaExtractor()
    return try {
        extractor.setDataSource(file.path)
        (0 until extractor.trackCount).any { index ->
            val format = extractor.getTrackFormat(index)
            format.getString(android.media.MediaFormat.KEY_MIME) in setOf("video/avc", "video/hevc") &&
                format.getInteger(android.media.MediaFormat.KEY_WIDTH) <= 1920 &&
                format.getInteger(android.media.MediaFormat.KEY_HEIGHT) <= 1080
        }
    } catch (_: Exception) { false } finally { extractor.release() }
}

internal const val VIDEO_LIMIT = 350L * 1024 * 1024

internal data class VideoScene(val source: String, val category: String, val name: String, val file: String, val url: String)

private var cachedScenes: List<VideoScene>? = null

internal fun parseVideoScenes(input: InputStream): List<VideoScene> {
    val list = mutableListOf<VideoScene>()
    GZIPInputStream(input).bufferedReader(Charsets.UTF_8).useLines { lines ->
        for (line in lines) {
            val parts = line.split('\t')
            if (parts.size >= 5) {
                list.add(VideoScene(parts[0], parts[1], parts[2], parts[3], parts[4]))
            }
        }
    }
    return list
}

internal fun videoScenes(context: Context): List<VideoScene> {
    cachedScenes?.let { return it }
    val list = try {
        context.resources.openRawResource(R.raw.video_scenes).use { parseVideoScenes(it) }
    } catch (_: Exception) { emptyList() }
    cachedScenes = list
    return list
}

/** Download on selection only. A partial or oversized file never replaces a saved video. */
internal fun downloadVideoScene(item: VideoScene, destination: File, cancelled: AtomicBoolean, progress: (Int) -> Unit): Boolean {
    val part = File(destination.parentFile, destination.name + ".part")
    var connection: HttpURLConnection? = null
    return try {
        connection = (URL(item.url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 10_000
            readTimeout = 30_000
            instanceFollowRedirects = false
        }
        if (connection.responseCode != 200 || connection.contentLengthLong !in 1..VIDEO_LIMIT) return false
        val needed = connection.contentLengthLong + 20L * 1024 * 1024
        if (destination.parentFile?.let { it.usableSpace < needed } == true) return false
        var count = 0L
        var lastPercent = -1
        connection.inputStream.use { input ->
            part.outputStream().use { output ->
                val bytes = ByteArray(64 * 1024)
                while (true) {
                    if (cancelled.get()) return false
                    val n = input.read(bytes)
                    if (n < 0) break
                    count += n
                    if (count > VIDEO_LIMIT) return false
                    output.write(bytes, 0, n)
                    val percent = (count * 100 / connection.contentLengthLong).toInt()
                    if (percent != lastPercent) { progress(percent); lastPercent = percent }
                }
            }
        }
        if (cancelled.get() || !validVideo(part)) false else part.renameTo(destination)
    } catch (_: IOException) { false } finally { connection?.disconnect(); part.delete() }
}
