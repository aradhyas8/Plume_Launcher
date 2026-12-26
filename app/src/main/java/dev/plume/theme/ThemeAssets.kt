package dev.plume.theme

import android.content.res.AssetManager
import java.io.FileNotFoundException
import java.io.InputStream

/**
 * The one place that knows where a bundled theme pack's files live (`themes/<id>/...`). A future installed
 * package store can provide the same file access without changing the parser, renderer or settings code.
 */
internal class ThemeAssets(private val assets: AssetManager) {
    /** Every bundled folder name; folders without a theme file are filtered by the caller. */
    fun ids(): List<String> = assets.list(THEMES)?.toList().orEmpty()

    fun json(id: String): ByteArray? = open(id, "theme.json")?.use { it.readBytes() }

    fun open(id: String, file: String): InputStream? = try {
        assets.open("$THEMES/$id/$file")
    } catch (_: FileNotFoundException) {
        null
    }

    private companion object {
        const val THEMES = "themes"
    }
}
