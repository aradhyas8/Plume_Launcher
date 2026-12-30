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
    /** Loaded faces by theme id, then by the exact release file they came from. */
    private val fonts = HashMap<String, HashMap<String, Typeface>>()
    @Suppress("DEPRECATION") // longVersionCode needs Android 9
    private val app by lazy { context.packageManager.getPackageInfo(context.packageName, 0).versionCode }

    /** Every folder name, in the APK and installed; folders without a theme file are filtered by the caller. Not on the UI thread. */
    fun ids(): List<String> = (context.assets.list(THEMES)?.toList().orEmpty() + folder(context).list()?.toList().orEmpty()).distinct()

    /** Every theme but [inUse], the one on screen, is read from its newest release from now on. */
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

    /** The release of [id] in use failed: true when an older one takes its place, false when there is none or the theme is in the APK. */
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
     * The font [file] of theme [id], or null when it cannot be loaded; the system face is the fallback. The cache is
     * keyed by the exact release file, so an update or a rollback never reuses another release's face.
     */
    fun typeface(id: String, file: String): Typeface? {
        if (!ThemeFile.ID.matches(id) || !ThemeFile.FONT.matches(file)) return null
        val bundled = bundled(id)
        val zip = if (bundled) null else release(id) ?: return null
        val source = if (zip == null) null else ThemePackage.fontFile(zip, file) ?: return null
        val key = if (source == null) "asset:$id/$file"
        else "${source.absolutePath}|${source.length()}|${source.lastModified()}"
        synchronized(fonts) { fonts[id]?.get(key)?.let { return it } }
        val loaded = try {
            if (source == null) Typeface.createFromAsset(context.assets, "$THEMES/$id/$file")
            else Typeface.createFromFile(source)
        } catch (_: Exception) {
            null
        } ?: return null
        synchronized(fonts) { fonts.getOrPut(id) { HashMap() }[key] = loaded }
        return loaded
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
