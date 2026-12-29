package dev.plume.theme

import android.content.Context
import java.io.File
import java.io.FileNotFoundException
import java.io.InputStream

/**
 * The one place that knows where a theme's files live: `themes/<id>/...` in the APK, else the installed release
 * ([ThemePackage]). Storage is not touched for a file that is in the APK. An installed theme stays on the release it was
 * first read from, so an update never mixes the files of two releases; see [lookAgain].
 */
internal class ThemeAssets(private val context: Context) {
    private val releases = HashMap<String, File>()
    @Suppress("DEPRECATION") // longVersionCode needs Android 9
    private val app by lazy { context.packageManager.getPackageInfo(context.packageName, 0).versionCode }

    /** Every folder name, in the APK and installed; folders without a theme file are filtered by the caller. Not on the UI thread. */
    fun ids(): List<String> = (context.assets.list(THEMES)?.toList().orEmpty() + folder(context).list()?.toList().orEmpty()).distinct()

    /** Every theme but [inUse], the one on screen, is read from its newest release from now on. */
    fun lookAgain(inUse: String) {
        synchronized(releases) { releases.keys.retainAll(setOf(inUse)) }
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
    fun fallBack(id: String, vocab: Vocab): Boolean = synchronized(releases) {
        release(id)?.let { ThemePackage.fallBack(it, app, vocab) }?.also { releases[id] = it } != null
    }

    /** Theme [id] is on screen. */
    fun shown(id: String) { release(id)?.let(ThemePackage::shown) }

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
