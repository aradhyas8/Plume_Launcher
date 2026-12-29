package dev.plume.theme

import android.content.Context
import java.io.File
import java.io.FileNotFoundException
import java.io.InputStream

/**
 * The one place that knows where a theme's files live: `themes/<id>/...` in the APK, else the installed release
 * ([ThemePackage]). Storage is not touched for a file that is in the APK. An installed theme stays on the release it was
 * first read from for the life of this object, one screen, so an update never mixes the files of two releases.
 */
internal class ThemeAssets(private val context: Context) {
    private val releases = HashMap<String, File>()

    /** Every bundled folder name; folders without a theme file are filtered by the caller. */
    fun ids(): List<String> = context.assets.list(THEMES)?.toList().orEmpty()

    fun json(id: String): ByteArray? = open(id, "theme.json")?.use { it.readBytes() }

    /** Can be reset to its start after a mark, from the APK and from a release. */
    fun open(id: String, file: String): InputStream? = try {
        context.assets.open("$THEMES/$id/$file")
    } catch (_: FileNotFoundException) {
        release(id)?.let { ThemePackage.open(it, file) }
    }

    /** Null for a theme in the APK, also when an installed one has its id: a theme never takes files from both. Several threads ask. */
    private fun release(id: String): File? = synchronized(releases) {
        releases[id] ?: when {
            !ThemeFile.ID.matches(id) || bundled(id) -> null // an id can come from imported settings, and becomes a path here
            else -> ThemePackage.installed(File(folder(context), id))?.also { releases[id] = it }
        }
    }

    private fun bundled(id: String) = try {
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
