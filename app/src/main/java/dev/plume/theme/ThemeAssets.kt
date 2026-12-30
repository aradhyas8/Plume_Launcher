package dev.plume.theme

import android.content.Context
import android.graphics.Typeface
import java.io.File
import java.io.FileNotFoundException
import java.io.InputStream

/**
 * The one place that knows where a theme's files live: `themes/<id>/...` in the APK, else the installed release
 * ([ThemePackage]). Storage is not touched for a file that is in the APK. An installed theme stays on the release it was
 * first read from, so an update never mixes the files of two releases; see [lookAgain]. Fonts of an installed release are
 * extracted beside its ZIP when it is installed, so loading a face never unpacks the archive on the UI thread.
 */
internal class ThemeAssets(private val context: Context) {
    private val releases = HashMap<String, File>()
    /** Faces by theme id, then font file name; a null value remembers a failed load. Cleared when the theme's pinned release changes. */
    private val fonts = HashMap<String, HashMap<String, Typeface?>>()
    @Suppress("DEPRECATION") // longVersionCode needs Android 9
    private val app by lazy { context.packageManager.getPackageInfo(context.packageName, 0).versionCode }

    /** Every folder name, in the APK and installed; folders without a theme file are filtered by the caller. Not on the UI thread. */
    fun ids(): List<String> = (context.assets.list(THEMES)?.toList().orEmpty() + folder(context).list()?.toList().orEmpty()).distinct()

    /** Every theme but [inUse], the one on screen, is read from its newest release from now on, and its cached faces are forgotten. */
    fun lookAgain(inUse: String) {
        synchronized(releases) { releases.keys.retainAll(setOf(inUse)) }
        synchronized(fonts) { fonts.keys.retainAll(setOf(inUse)) }
    }

    fun json(id: String): ByteArray? = open(id, "theme.json")?.use { it.readBytes() }

    /** Can be reset to its start after a mark, from the APK and from a release. */
    fun open(id: String, file: String): InputStream? = try {
        context.assets.open("$THEMES/$id/$file")
    } catch (_: FileNotFoundException) {
        release(id)?.let { ThemePackage.open(it, file) }
    }

    /** Null for a theme in the APK, also when an installed one has its id: a theme never takes files from both. Several threads ask. */
    fun release(id: String): File? = synchronized(releases) {
        releases[id] ?: when {
            !ThemeFile.ID.matches(id) || bundled(id) -> null // an id can come from imported settings, and becomes a path here
            else -> ThemePackage.installed(File(folder(context), id), app)?.also { releases[id] = it }
        }
    }

    /** The release of [id] in use failed: true when an older one takes its place (forgetting the faces of the failed one), false when there is none or the theme is in the APK. */
    fun fallBack(id: String, vocab: Vocab): Boolean {
        val fellBack = synchronized(releases) {
            release(id)?.let { ThemePackage.fallBack(it, app, vocab) }?.also { releases[id] = it } != null
        }
        if (fellBack) synchronized(fonts) { fonts.remove(id) }
        return fellBack
    }

    /** Theme [id] is on screen. */
    fun shown(id: String) { release(id)?.let(ThemePackage::shown) }

    /**
     * The font [file] of theme [id], or null when it cannot be loaded; the system face is the fallback. Each face is
     * loaded at most once for the theme's pinned release and file name, a failed load is remembered, and a cache hit
     * touches no file or asset. [lookAgain] and [fallBack] forget a theme's faces when its pinned release changes.
     */
    fun typeface(id: String, file: String): Typeface? {
        if (!ThemeFile.ID.matches(id) || !ThemeFile.FONT.matches(file)) return null
        synchronized(fonts) {
            fonts[id]?.let { faces -> if (faces.containsKey(file)) return faces[file] }
            val loaded = try {
                val face = if (bundled(id)) Typeface.createFromAsset(context.assets, "$THEMES/$id/$file")
                else release(id)?.let { zip -> ThemePackage.fontFile(zip, file) }?.let { Typeface.createFromFile(it) }
                face?.takeIf { it !== Typeface.DEFAULT } // a font it cannot parse returns DEFAULT, not null
            } catch (_: Exception) {
                null
            }
            fonts.getOrPut(id) { HashMap() }[file] = loaded
            return loaded
        }
    }

    fun bundled(id: String) = try {
        context.assets.open("$THEMES/$id/theme.json").close()
        true
    } catch (_: FileNotFoundException) {
        false
    }

    companion object {
        private const val THEMES = "themes"

        /** Where themes are installed. Not in a backup: a new TV gets them again. */
        fun folder(context: Context) = File(context.noBackupFilesDir, THEMES)
    }
}
