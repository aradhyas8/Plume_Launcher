package dev.plume.settings

import android.content.SharedPreferences
import dev.plume.FakePrefs
import dev.plume.home.ICON_STYLE_KEYS
import dev.plume.home.ShowRows
import dev.plume.home.autoAddApps
import dev.plume.home.inRow
import java.lang.reflect.Proxy
import org.junit.Assert.*
import org.junit.Test

class SettingsTransferTest {
    @Test fun exportsOnlyPortablePreferencesAndAppIds() {
        val result = SettingsTransfer.portable(mapOf(
            "theme" to "dark", "row_name" to "My shows", "lock_pin" to "secret", "setup_shown" to true,
            "upd_time" to 123L, "home_off" to false, "keymap" to "k183s4", "ss_folder" to "folder:5:Photos",
            "wp_light" to "video:local.mp4", "order" to "com.netflix.ninja,hdmi:local/HW1,org.videolan.vlc",
            "row_hidden" to setOf("hdmi:local/HW1", "com.spotify.tv.android"), "geo_lat" to 20f,
        ))
        assertEquals(setOf("theme", "row_name", "order", "row_hidden"), result.keys)
        assertEquals("com.netflix.ninja,org.videolan.vlc", result["order"])
        assertEquals(setOf("com.spotify.tv.android"), result["row_hidden"])
    }

    @Test fun validatesNumbersAndConvertsToPreferenceTypes() {
        val result = SettingsTransfer.validate(mapOf("wp_every" to 30L, "geo_manual" to true,
            "geo_city" to "London", "geo_lat" to 51.5, "geo_lon" to -0.1))
        assertEquals(30, result["wp_every"])
        assertEquals(51.5f, result["geo_lat"])
        assertEquals(-0.1f, result["geo_lon"])
    }

    @Test fun rejectsInvalidKnownValuesBeforeImport() {
        for (values in listOf(mapOf("clock_style" to "unknown"), mapOf("clock_size" to "999"),
            mapOf("app_anim" to "true"), mapOf("wp_every" to 1.5), mapOf("geo_manual" to true),
            mapOf("geo_lat" to Double.NaN), mapOf("geo_lon" to 181), mapOf("row_hidden" to listOf(3)),
            mapOf("order" to "hdmi:local"), mapOf("row_name" to "bad\u0000text"), mapOf("row_extras" to listOf("hdmi:local")),
            mapOf("row_apps" to listOf("invalid")))) {
            assertThrows(IllegalArgumentException::class.java) { SettingsTransfer.validate(values) }
        }
    }

    @Test fun ignoresUnknownKeysAndKeepsNoSecrets() {
        assertEquals(mapOf("theme" to "light"), SettingsTransfer.validate(mapOf(
            "theme" to "light", "future_option" to mapOf("a" to true), "lock_pin" to "secret")))
        assertTrue(SettingsTransfer.validate(emptyMap<String, Any>()).isEmpty())
    }

    @Test fun acceptsAllPublishedDisplayChoices() {
        for (style in ICON_STYLE_KEYS) assertEquals(style, SettingsTransfer.validate(mapOf("icon_style" to style))["icon_style"])
        for (align in listOf("left", "centre", "right")) assertEquals(align, SettingsTransfer.validate(mapOf("row_align" to align))["row_align"])
    }

    @Test fun appRowsIsKeptInABackupAndAWrongValueIsRefused() {
        assertEquals(mapOf("app_rows" to "2"), SettingsTransfer.portable(mapOf("app_rows" to "2")))
        for (value in listOf("all", "1", "2", "3", "4")) assertEquals(value, SettingsTransfer.validate(mapOf("app_rows" to value))["app_rows"])
        assertThrows(IllegalArgumentException::class.java) { SettingsTransfer.validate(mapOf("app_rows" to "5")) }
    }

    @Test fun transfersAutoAddAppsSwitchAndDefaultsOnWhenMissing() {
        assertEquals(mapOf("auto_add_apps" to false), SettingsTransfer.portable(mapOf("auto_add_apps" to false)))
        assertThrows(IllegalArgumentException::class.java) { SettingsTransfer.validate(mapOf("auto_add_apps" to "off")) }
        val restored = restoreRow(mapOf("auto_add_apps" to false), emptySet())
        assertEquals(false, restored["auto_add_apps"])
        val oldBackup = restoreRow(mapOf<String, Any>(), emptySet())
        assertFalse(oldBackup.containsKey("auto_add_apps"))
        assertTrue(autoAddApps(FakePrefs()))
    }

    @Test fun appGroupsTravelWithTheBackupAndBadValuesAreRefused() {
        val text = "com.a=watch,com.b=kids"
        assertEquals(mapOf("app_groups" to text), SettingsTransfer.portable(mapOf("app_groups" to text)))
        assertEquals(text, SettingsTransfer.validate(mapOf("app_groups" to text))["app_groups"])
        assertEquals("", SettingsTransfer.validate(mapOf("app_groups" to ""))["app_groups"])
        for (bad in listOf("com.a=Bad!", "hdmi:local/HW1=watch", "com.a", "=watch", "com.a=", "com.a=watch,", 3)) {
            assertThrows(IllegalArgumentException::class.java) { SettingsTransfer.validate(mapOf("app_groups" to bad)) }
        }
        val many = (0 until 513).joinToString(",") { "com.app$it=watch" }
        assertThrows(IllegalArgumentException::class.java) { SettingsTransfer.validate(mapOf("app_groups" to many)) }
        val max = (0 until 512).joinToString(",") { "com.app$it=watch" }
        assertEquals(max, SettingsTransfer.validate(mapOf("app_groups" to max))["app_groups"])
        val restored = restoreRow(mapOf("app_groups" to text), emptySet())
        assertEquals(text, restored["app_groups"])
        val old = restoreRow(mapOf("theme" to "dark"), emptySet(), mapOf("app_groups" to text))
        assertFalse(old.containsKey("app_groups"))
    }

    @Test fun failedCommitRestoresDestinationSettings() {
        val original = mapOf<String, Any>("theme" to "light", "clock_style" to "bold", "lock_pin" to "secret", "wx_time" to 123L)
        val stored = original.toMutableMap()
        var commits = 0
        val prefs = Proxy.newProxyInstance(SharedPreferences::class.java.classLoader, arrayOf(SharedPreferences::class.java)) { _, method, _ ->
            when (method.name) {
                "getAll" -> stored.toMap()
                "edit" -> {
                    val pending = stored.toMutableMap()
                    Proxy.newProxyInstance(SharedPreferences.Editor::class.java.classLoader, arrayOf(SharedPreferences.Editor::class.java)) { editor, call, args ->
                        when (call.name) {
                            "remove" -> { pending.remove(args!![0]); editor }
                            "commit" -> { stored.clear(); stored.putAll(pending); ++commits > 1 }
                            else -> { pending[args!![0] as String] = args[1]; editor }
                        }
                    }
                }
                else -> error("Unexpected preference call")
            }
        } as SharedPreferences
        assertThrows(java.io.IOException::class.java) { SettingsTransfer.restore(prefs, mapOf("theme" to "dark")) }
        assertEquals(original, stored)
        assertEquals(2, commits)
    }

    @Test fun oldBackupMigratesBeforeCachedAppsRender() {
        val stored = restoreRow(mapOf("row_hidden" to listOf("com.maker.phone", "com.user.hidden")), setOf("com.maker.phone"))
        assertEquals(true, stored["extras_moved"])
        assertEquals(setOf("com.user.hidden"), stored["row_hidden"])
        assertFalse(inRow("com.maker.phone", stored["row_hidden"] as Set<String>, extra = true))
    }

    @Test fun backupKeepsVisibilityWhenAppCategoryChangesBetweenTvs() {
        for (sourceExtra in listOf(false, true)) for (destinationExtra in listOf(false, true)) for (shown in listOf(false, true)) {
            val app = "com.example.app"
            val source = SettingsTransfer.portable(mapOf("extras_moved" to true,
                "row_hidden" to if (shown == sourceExtra) setOf(app) else emptySet(),
                "row_apps" to setOf(app),
                "row_extras" to if (sourceExtra) setOf(app) else emptySet()))
            val stored = restoreRow(source, if (destinationExtra) setOf(app) else emptySet())
            assertEquals("sourceExtra=$sourceExtra destinationExtra=$destinationExtra shown=$shown",
                shown, inRow(app, stored["row_hidden"] as Set<String>, destinationExtra))
            assertFalse(stored.containsKey("row_extras"))
            assertFalse(stored.containsKey("row_apps"))
        }
    }

    @Test fun restoreKeepsNewTvMakerAppsOutOfTheRow() {
        val stored = restoreRow(mapOf("extras_moved" to true, "row_apps" to emptySet<String>(),
            "row_extras" to emptySet<String>()), setOf("com.maker.new"))
        assertEquals(emptySet<String>(), stored["row_hidden"])
        assertFalse(inRow("com.maker.new", stored["row_hidden"] as Set<String>, extra = true))
    }

    @Test fun themeSettingsTravelWithTheBackup() {
        val out = SettingsTransfer.portable(mapOf("theme_set.sample.size" to "small", "theme_set.x" to "y", "theme_pack" to "sample"))
        assertEquals(mapOf("theme_set.sample.size" to "small", "theme_pack" to "sample"), out)
        for (bad in listOf(mapOf("theme_set.sample.size" to "Big Size"), mapOf("theme_set.sample.size" to 3)))
            assertThrows(IllegalArgumentException::class.java) { SettingsTransfer.validate(bad) }
        assertThrows(IllegalArgumentException::class.java) { SettingsTransfer.validate((0..200).associate { "theme_set.p.s$it" to "v" }) }
        assertEquals(200, SettingsTransfer.validate((0 until 200).associate { "theme_set.p.s$it" to "v" }).size)
    }

    @Test fun restoreRemovesThemeSettingsThatAreNotInTheBackup() {
        val stored = restoreRow(mapOf("theme_set.sample.size" to "small"), emptySet(), mapOf("theme_set.sample.look" to "dark", "theme_set.rail.size" to "big"))
        assertEquals("small", stored["theme_set.sample.size"])
        assertFalse(stored.containsKey("theme_set.sample.look"))
        assertFalse(stored.containsKey("theme_set.rail.size"))
    }

    @Test fun themeGroupingShowsAndCueTravelAndAnOldBackupKeepsThem() {
        val all = mapOf("theme_pack" to "sample", "cards_rows" to ShowRows.BY_TITLE, "ch_flip" to setOf("com.a/News"), "hidden_watch" to setOf("com.a/Show one"),
            "isl_on" to false, "isl_idle" to 0L, "isl_alert_ms" to 4_000L, "isl_alert_off" to setOf("com.a"), "isl_alert_privacy" to "app")
        assertEquals(all, SettingsTransfer.portable(all))
        assertEquals(all, restoreRow(mapOf("theme" to "dark"), emptySet(), all).filterKeys { it in all })
        // A new backup always names its theme: what it does not have goes back to the default.
        assertEquals(mapOf("theme_pack" to "other"), restoreRow(mapOf("theme_pack" to "other"), emptySet(), all).filterKeys { it in all })
        for (bad in listOf(mapOf("theme_pack" to "../x"), mapOf("isl_idle" to 5L), mapOf("cards_rows" to "all"), mapOf("ch_flip" to setOf("a\u0000"))))
            assertThrows(IllegalArgumentException::class.java) { SettingsTransfer.validate(bad) }
    }

    @Test fun oneOddAlertAppOrManyHiddenShowsDoNotStopABackup() {
        val out = SettingsTransfer.portable(mapOf("isl_alert_off" to setOf("android", "com.a"), "hidden_watch" to (0..600).map { "com.a/$it" }.toSet()))
        assertEquals(setOf("com.a"), out["isl_alert_off"])
        assertEquals(512, (out["hidden_watch"] as Set<*>).size)
    }

    @Test fun oldBackupWithoutThemeSettingsStillLoads() {
        assertEquals(mapOf("theme" to "dark"), SettingsTransfer.validate(mapOf("theme" to "dark")))
    }

    private fun restoreRow(values: Map<String, *>, extras: Set<String>, before: Map<String, Any?> = emptyMap()): Map<String, Any?> {
        val prefs = mutableMapOf<String, Any?>("extras_moved" to true, "row_hidden" to setOf("com.maker.phone")).apply { putAll(before) }
        val fake = Proxy.newProxyInstance(SharedPreferences::class.java.classLoader, arrayOf(SharedPreferences::class.java)) { _, method, _ ->
            when (method.name) {
                "getAll" -> prefs.toMap()
                "edit" -> Proxy.newProxyInstance(SharedPreferences.Editor::class.java.classLoader, arrayOf(SharedPreferences.Editor::class.java)) { editor, call, args ->
                    when (call.name) {
                        "remove" -> { prefs.remove(args!![0]); editor }
                        "commit" -> true
                        else -> { prefs[args!![0] as String] = args[1]; editor }
                    }
                }
                else -> error("Unexpected preference call")
            }
        } as SharedPreferences
        SettingsTransfer.restore(fake, values, extras)
        return prefs
    }
}
