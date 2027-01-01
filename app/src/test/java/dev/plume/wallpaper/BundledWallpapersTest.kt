package dev.plume.wallpaper

import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.File
import java.nio.file.Files

class BundledWallpapersTest {
    private fun photo(file: String) = ("RIFF0000WEBP" + file).toByteArray()

    @Test fun threePhotosAndLabels() {
        assertEquals(listOf("05_Arctic_Aurora.webp", "03_Coastal_Dusk.webp", "10_Moonlit_Ridge.webp"), BUNDLED_PHOTOS)
        assertEquals(listOf("Arctic Aurora", "Coastal Dusk", "Moonlit Ridge"), BUNDLED_PHOTOS.map { packPhotoName(it) })
    }

    @Test fun freshStartPrefsAreExact() {
        assertEquals(
            mapOf(
                "theme" to "dark",
                "glass_style" to "frosted",
                "icon_style" to "colour",
                "wp_light" to "pack:05_Arctic_Aurora.webp",
                "wp_dark" to "pack:05_Arctic_Aurora.webp",
                "wp_shared" to "true",
            ),
            freshStartPrefs(),
        )
    }

    @Test fun copiesAllThreeOnceThenIsIdempotent() {
        val dir = Files.createTempDirectory("plume-bundled").toFile()
        try {
            val open: (String) -> ByteArrayInputStream = { name -> ByteArrayInputStream(photo(name)) }
            assertEquals(3, copyBundledWallpapers(dir) { open(it) })
            for (name in BUNDLED_PHOTOS) assertArrayEquals(photo(name), File(dir, name).readBytes())
            assertEquals(setOf(*BUNDLED_PHOTOS.toTypedArray()), dir.list()!!.toSet())
            assertEquals(0, copyBundledWallpapers(dir) { open(it) })

            File(dir, BUNDLED_PHOTOS[0]).writeBytes(photo("changed"))
            assertEquals(1, copyBundledWallpapers(dir) { open(it) })
            assertArrayEquals(photo(BUNDLED_PHOTOS[0]), File(dir, BUNDLED_PHOTOS[0]).readBytes())
        } finally {
            dir.deleteRecursively()
        }
    }
}
