package dev.plume.wallpaper

import java.io.File
import java.io.IOException
import java.io.InputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import java.nio.file.StandardCopyOption.REPLACE_EXISTING

internal val BUNDLED_PHOTOS = listOf("05_Arctic_Aurora.webp", "03_Coastal_Dusk.webp", "10_Moonlit_Ridge.webp")

internal fun freshStartPrefs(): Map<String, String> = mapOf(
    "theme" to "dark",
    "glass_style" to "frosted",
    "icon_style" to "colour",
    "wp_light" to "pack:05_Arctic_Aurora.webp",
    "wp_dark" to "pack:05_Arctic_Aurora.webp",
    "wp_shared" to "true",
)

/** Copy the bundled photos into the pack folder when missing or changed, replacing each atomically. */
internal fun copyBundledWallpapers(dir: File, open: (String) -> InputStream?): Int {
    var copied = 0
    for (name in BUNDLED_PHOTOS) {
        val data = open(name)?.use { it.readBytes() } ?: continue
        val file = File(dir, name)
        if (file.isFile && file.readBytes().contentEquals(data)) continue
        if (!dir.isDirectory && !dir.mkdirs()) throw IOException("Cannot create $dir")
        val part = File(dir, ".$name.part")
        try {
            part.writeBytes(data)
            Files.move(part.toPath(), file.toPath(), ATOMIC_MOVE, REPLACE_EXISTING)
            copied++
        } finally {
            part.delete()
        }
    }
    return copied
}
