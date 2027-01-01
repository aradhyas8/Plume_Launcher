package dev.plume.theme

import java.io.File
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The sample themes in `app/src/debug/assets/themes` are the examples for theme authors, so they must pass the
 * same checker as a user's file, in every state a setting can take, and keep every file they point to.
 */
class SamplePacksTest {
    private val themes: File = listOf(File("src/debug/assets/themes"), File("app/src/debug/assets/themes")).first { it.isDirectory }

    private val vocab = ThemeFileTest.VOCAB.copy(icons = setOf(
        "apps", "history", "hdmi", "inputs", "timer", "wifi", "ethernet", "settings", "tune", "moon", "sun", "home",
        "play", "pause", "movie", "tv", "check", "left", "right", "palette", "cloud", "globe", "music", "volume", "grid", "carousel", "landscape", "previous", "next", "stop",
    ))

    private fun file(pack: String) = File(themes, "$pack/theme.json")

    private fun json(pack: String) = JSONObject(file(pack).readText())

    /** Every string value anywhere in [value] under the key [name]. */
    private fun values(value: Any?, name: String, out: MutableList<String> = mutableListOf()): List<String> {
        when (value) {
            is JSONObject -> value.keys().forEach { k -> if (k == name && value.get(k) is String) out += value.getString(k) else values(value.get(k), name, out) }
            is JSONArray -> for (i in 0 until value.length()) values(value.get(i), name, out)
        }
        return out
    }

    private val packs = listOf("board", "desk", "atlas", "harbor")

    /** Every object anywhere in [value] under the key [name]. */
    private fun objects(value: Any?, name: String, out: MutableList<JSONObject> = mutableListOf()): List<JSONObject> {
        when (value) {
            is JSONObject -> value.keys().forEach { k -> if (k == name && value.get(k) is JSONObject) out += value.getJSONObject(k) else objects(value.get(k), name, out) }
            is JSONArray -> for (i in 0 until value.length()) objects(value.get(i), name, out)
        }
        return out
    }

    @Test fun everySamplePassesTheCheckerInEverySettingState() {
        for (pack in packs) ThemeFile.check(file(pack).readBytes(), pack, vocab)
    }

    @Test fun theSamplesUseOnlyTheirOwnFoldersAndStayInsideTheLimits() {
        for (pack in packs) {
            assertTrue("$pack/theme.json is over 64 KB", file(pack).length() <= ThemeFile.MAX_FILE)
            for (src in (values(json(pack), "src") + values(json(pack), "mask")).filter { !it.startsWith("icon:") && !it.startsWith("{") }) {
                assertTrue("$pack: \"$src\" is not a picture file name", Regex("[a-z0-9_-]{1,64}\\.(webp|png)").matches(src))
                val picture = File(themes, "$pack/$src")
                assertTrue("$pack/$src is missing", picture.isFile)
                assertTrue("$pack/$src is over 64 KB", picture.length() <= 64 * 1024)
                val (w, h) = size(picture.readBytes())
                assertTrue("$pack/$src is ${w}x$h, over 1920x1080", w <= 1920 && h <= 1080)
            }
            // A preview comes after the pack is final; when it is there it keeps the Themes page's 8 KB budget.
            File(themes, "$pack/preview.webp").takeIf { it.exists() }?.let { assertTrue("$pack/preview.webp over 8 KB", it.length() <= 8 * 1024) }
        }
    }

    @Test fun boardBuildsItsControlsFromOneComponentUsedManyTimes() {
        val used = values(json("board"), "use")
        assertTrue("one component, used at least three times: $used", used.size >= 3 && used.toSet().size == 1)
        val actions = mutableListOf<String>()
        fun walk(v: Any?) {
            when (v) {
                is JSONObject -> {
                    if (v.optString("use") == "control") actions += v.getString("action")
                    v.keys().forEach { walk(v.get(it)) }
                }
                is JSONArray -> for (i in 0 until v.length()) walk(v.get(i))
            }
        }
        walk(json("board").getJSONObject("layout"))
        assertEquals("each use gives different values", actions.size, actions.toSet().size)
    }

    @Test fun deskHasOnlyTheComponentsItProvesOptional() {
        val text = file("desk").readText()
        for (component in listOf("apps", "cards", "topBar", "cue")) assertTrue("desk places $component", !text.contains("\"component\": \"$component\""))
        for (lang in listOf("en", "fr", "ar")) assertTrue("desk has no $lang strings", json("desk").getJSONObject("strings").has(lang))
    }

    @Test fun atlasKeepsItsPicturesSmallAndShowsEachNewPart() {
        val text = file("atlas").readText()
        val total = File(themes, "atlas").listFiles { f -> f.name != "theme.json" }!!.sumOf { it.length() }
        assertTrue("atlas pictures are $total bytes, over 60 KB", total <= 60 * 1024)
        assertEquals("one stack behind the wallpaper", 1, Regex("\"behindWallpaper\": true").findAll(text).count())
        for (key in listOf("\"layers\"", "\"loop\": true", "\"paged\": true", "\"panel\"", "\"start\"", "\"mask\"", "\"blur\"", "\"fade\"",
            "\"accent\"", "\"shows\"", "\"view\": \"wide\"", "\"cover\"", "\"open:menu\"")) assertTrue("atlas does not use $key", text.contains(key))
        // The diagonal: both x and y change from one place to the next, on both sides of the selected one.
        val layers = objects(json("atlas"), "layers").single()
        for (place in listOf("-2", "-1", "1", "2")) assertTrue("place $place has no x and y", layers.getJSONObject(place).let { it.has("x") && it.has("y") })
        for (lang in listOf("en", "fr", "ar")) assertTrue("atlas has no $lang strings", json("atlas").getJSONObject("strings").has(lang))
    }

    @Test fun harborUsesEachRefinementAndHasFiveSideControls() {
        val text = file("harbor").readText()
        for (key in listOf("\"size\": [28, 20]", "\"focus\": true", "\"openPower\"", "\"color\": \"none\"", "\"blur\"", "\"layers\"",
            "\"progress\"", "\"place\"", "\"x\": -960")) assertTrue("harbor does not use $key", text.contains(key))
        val states = json("harbor").getJSONObject("states")
        for (name in listOf("area", "zone")) assertTrue("$name does not follow focus", states.getJSONObject(name).optBoolean("focus"))
        assertEquals("one use of side per control", 5, values(json("harbor"), "use").count { it == "side" })
        assertTrue("harbor is over 8 KB", file("harbor").length() <= 8 * 1024)
    }

    @Test fun deskSettingsReadInEachLanguageAndFallBackToEnglish() {
        fun title(locale: String) = ThemeFile.parse(file("desk").readBytes(), "desk", vocab, emptyMap(), locale).states.single { it.name == "size" }.title
        val en = title("en")
        assertTrue("fr is not translated", title("fr") != en && title("fr-CA") == title("fr"))
        assertTrue("ar is not translated", title("ar") != en)
        assertEquals("a language without strings reads English", en, title("de"))
    }

    /** Width and height of a WebP: the lossy, lossless and extended headers. */
    private fun size(b: ByteArray): Pair<Int, Int> {
        fun le(at: Int, n: Int) = (0 until n).sumOf { (b[at + it].toInt() and 0xFF) shl (8 * it) }
        check(String(b, 0, 4) == "RIFF" && String(b, 8, 4) == "WEBP") { "not a WebP file" }
        return when (String(b, 12, 4)) {
            "VP8 " -> (le(26, 2) and 0x3FFF) to (le(28, 2) and 0x3FFF)
            "VP8L" -> { val bits = le(21, 4); ((bits and 0x3FFF) + 1) to (((bits shr 14) and 0x3FFF) + 1) }
            "VP8X" -> (le(24, 3) + 1) to (le(27, 3) + 1)
            else -> error("unknown WebP chunk")
        }
    }
}
