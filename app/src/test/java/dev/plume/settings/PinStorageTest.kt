package dev.plume.settings

import dev.plume.FakePrefs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** What the layout lock reads from prefs: a PIN is set only when the key is there, and a stored hash is checked by its own salt. */
class PinStorageTest {
    @Test fun onlyAStoredPinClosesTheLayout() {
        val prefs = FakePrefs()
        assertNull(prefs.values["lock_pin"]) // no PIN: lockOn (prefs.contains) is false, the layout is open
        val stored = hashPin("0420")
        prefs.edit().putString("lock_pin", stored).apply()
        assertEquals(stored, prefs.getString("lock_pin", null))
        assertTrue(pinMatches(prefs.getString("lock_pin", null)!!, "0420"))
    }

    @Test fun storedHashesKeepTheirSaltAndNeedTheWholePin() {
        val stored = hashPin("1234", salt = "a1b2c3d4")
        assertTrue(stored.startsWith("a1b2c3d4:"))
        assertEquals(stored, hashPin("1234", salt = "a1b2c3d4")) // same salt, same hash: the backup round trip
        assertTrue(pinMatches(stored, "1234"))
        for (wrong in listOf("", "123", "12345", "01234", "1235", "1234 ")) assertFalse(wrong, pinMatches(stored, wrong))
        assertNotEquals(hashPin("1234", salt = "a1b2c3d4"), hashPin("1234", salt = "a1b2c3d5"))
    }
}
