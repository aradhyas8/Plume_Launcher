package dev.plume.home

import dev.plume.FakePrefs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The light/dark choice for the fixed themes and the wallpaper one (Auto needs a place or the clock: see SunTest). */
class ThemeChoiceTest {
    @Test fun eachFixedThemeIsWhatItSaysAndAnUnsetOrUnknownOneIsLight() {
        assertEquals(false, prefersDark(FakePrefs()))
        assertEquals(false, prefersDark(FakePrefs().apply { values["theme"] = "light" }))
        assertEquals(true, prefersDark(FakePrefs().apply { values["theme"] = "dark" }))
        assertEquals(false, prefersDark(FakePrefs().apply { values["theme"] = "sunset" }))
    }

    @Test fun wallpaperIsDarkOnADarkPictureOnly() {
        for ((hue, dark) in listOf(0xFF101010.toInt() to true, 0xFFDDDDDD.toInt() to false, 0xFF4169E1.toInt() to true, 0xFFF1E0A0.toInt() to false)) {
            assertEquals(Integer.toHexString(hue), dark, prefersDark(FakePrefs().apply {
                values["theme"] = "wallpaper"
                values["glass_hue"] = hue
            }))
        }
    }

    @Test fun aPlaceIsTheLocationOnlyWhenItHasLatitude() {
        assertNull(sunPlace(FakePrefs()))
        val placed = sunPlace(FakePrefs().apply { values["geo_lat"] = 51.5f; values["geo_lon"] = -0.1f })
        assertEquals(51.5, placed!!.first, 0.0)
        assertEquals(-0.1, placed.second, 1e-6)
        // geo_manual is not what makes it a place: the picked city keeps its latitude.
        assertNull(sunPlace(FakePrefs().apply { values["geo_manual"] = true; values["geo_city"] = "London" }))
    }
}
