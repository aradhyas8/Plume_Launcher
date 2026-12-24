package dev.plume.remote

import android.content.Intent
import android.view.KeyEvent
import dev.plume.FakePrefs
import dev.plume.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class RemapTest {
    @Test fun muteIsAvailableForBothPressActionsAndKeepsThePhysicalMuteKeyProtected() {
        val prefs = FakePrefs()
        Remap.put(prefs, "k183", "media:mute", "media:mute")
        Remap.reset()
        assertEquals("media:mute", Remap.all(prefs)["k183"]!!.short)
        assertEquals("media:mute", Remap.all(prefs)["k183"]!!.long)
        assertEquals(KeyEvent.KEYCODE_VOLUME_MUTE, Remap.MEDIA.getValue("mute").first)
        assertTrue(Remap.kept(KeyEvent.KEYCODE_VOLUME_MUTE, 0))
    }

    @Before fun fresh() = Remap.reset() // Remap keeps its keys in memory between calls

    @Test fun `an Apps button nobody changed opens Plume's All apps`() {
        for (scan in listOf(580, 0)) { // #443
            val m = Remap.lookup(emptyMap(), KeyEvent.KEYCODE_ALL_APPS, scan)!!
            assertEquals("open:allapps", m.short)
            assertEquals("", m.long) // so a hold does the same
        }
        for (key in listOf(KeyEvent.KEYCODE_APP_SWITCH, KeyEvent.KEYCODE_TV_INPUT, KeyEvent.KEYCODE_PROG_RED, KeyEvent.KEYCODE_UNKNOWN))
            assertEquals(null, Remap.lookup(emptyMap(), key, 580))
    }

    @Test fun `what the user picked for the Apps button wins`() {
        for (id in listOf("k284s580", "k284")) for (action in listOf("none", "app:com.example"))
            assertEquals(action, Remap.lookup(mapOf(id to Remap.Entry(action, "")), KeyEvent.KEYCODE_ALL_APPS, 580)!!.short)
    }

    @Test fun allAppsActionSurvivesSavingAndReloading() {
        val p = FakePrefs()
        assertFalse(Remap.kept(KeyEvent.KEYCODE_ALL_APPS, 580))
        Remap.put(p, "k284s580", "open:allapps", "")
        Remap.reset()
        assertEquals("open:allapps", Remap.lookup(Remap.all(p), KeyEvent.KEYCODE_ALL_APPS, 580)!!.short)
        assertEquals(Intent.ACTION_MAIN to R.string.act_all_apps, Remap.OPEN["allapps"])
    }

    @Test fun putThenAllGivesBackTheSameEntries() {
        val p = FakePrefs()
        Remap.put(p, "k183", "app:com.netflix.ninja", "sys:recents")
        Remap.put(p, "s4001", "media:playpause", "")
        fun check(read: Map<String, Remap.Entry>) {
            assertEquals(listOf("k183", "s4001"), read.keys.toList())
            assertEquals("app:com.netflix.ninja", read["k183"]!!.short)
            assertEquals("sys:recents", read["k183"]!!.long)
            assertEquals("media:playpause", read["s4001"]!!.short)
            assertEquals("", read["s4001"]!!.long)
        }
        check(Remap.all(p)) // from memory
        Remap.reset()
        check(Remap.all(p)) // from the saved string
    }

    @Test fun aKeyWithNoPressAndNoHoldIsForgotten() {
        val p = FakePrefs()
        Remap.put(p, "k183", "app:com.netflix.ninja", "")
        Remap.put(p, "k184", "none", "")
        Remap.put(p, "k183", "", "")
        assertEquals(listOf("k184"), Remap.all(p).keys.toList())
        Remap.reset()
        assertEquals(listOf("k184"), Remap.all(p).keys.toList()) // gone from the saved string too
    }

    @Test fun idUsesBothCodesWhenAvailable() {
        assertEquals("k183s398", Remap.id(KeyEvent.KEYCODE_PROG_RED, 398))
        assertEquals("k183", Remap.id(KeyEvent.KEYCODE_PROG_RED, 0))
        assertEquals("s398", Remap.id(KeyEvent.KEYCODE_UNKNOWN, 398))
    }

    @Test fun lookupDistinguishesButtonsAndKeepsOldMappings() {
        val p = FakePrefs()
        Remap.put(p, "k249s472", "app:rakuten", "")
        Remap.reset()
        val map = Remap.all(p)
        assertEquals("app:rakuten", Remap.lookup(map, 249, 472)?.short)
        assertEquals(null, Remap.lookup(map, 249, 186))
        Remap.put(p, "k249", "app:old", "")
        assertEquals("app:rakuten", Remap.lookup(map, 249, 472)?.short)
        assertEquals("app:old", Remap.lookup(map, 249, 186)?.short)
        assertEquals("app:old", Remap.lookup(map, 249, 0)?.short)
    }

    @Test fun cvteSourceShortcutLeavesRemapsAndOtherKeysAlone() {
        val source = KeyEvent.KEYCODE_TV_INPUT
        val scan = 12
        val remap = Remap.Entry("none", "")
        assertTrue(Remap.cvteSourceKey(source, scan, emptyMap()))
        assertFalse(Remap.cvteSourceKey(KeyEvent.KEYCODE_MENU, scan, emptyMap()))
        assertFalse(Remap.cvteSourceKey(source, scan, mapOf(Remap.id(source, scan) to remap)))
        assertFalse(Remap.cvteSourceKey(source, scan, mapOf(Remap.id(source, 0) to remap)))
    }

    @Test fun keptRefusesKeysThatMustNotChange() {
        assertTrue(Remap.kept(KeyEvent.KEYCODE_BACK, 158))
        assertTrue(Remap.kept(KeyEvent.KEYCODE_POWER, 116))
        assertTrue(Remap.kept(KeyEvent.KEYCODE_VOLUME_UP, 115))
        assertTrue(Remap.kept(KeyEvent.KEYCODE_VOLUME_DOWN, 114))
        assertTrue(Remap.kept(KeyEvent.KEYCODE_VOLUME_MUTE, 113))
        assertTrue(Remap.kept(KeyEvent.KEYCODE_UNKNOWN, 0)) // no code at all: every such key would share one identity
        assertFalse(Remap.kept(KeyEvent.KEYCODE_UNKNOWN, 398)) // a scan code is enough to tell it apart
        assertFalse(Remap.kept(KeyEvent.KEYCODE_PROG_RED, 398))
    }
}
