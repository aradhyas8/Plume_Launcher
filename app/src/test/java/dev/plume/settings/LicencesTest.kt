package dev.plume.settings

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LicencesTest {
    private fun text(name: String) = File("src/main/assets/licences/$name.txt").readText().replace("\r", "")

    @Test fun everyLicenceShipsWithItsWholeText() {
        for ((name, _, _) in LICENCES) {
            val all = licenceParagraphs(text(name))
            assertTrue(name, all.size > 10 && all.none { "\n" in it })
            // Only spacing and ruled lines may go.
            assertEquals(name, text(name).replace(Regex("[\\s-]"), ""), all.joinToString("").replace(Regex("[\\s-]"), ""))
        }
    }

    @Test fun theAppShowsPlumesOwnLicence() = assertEquals(File("../LICENSE").readText().replace("\r", ""), text("gpl-3.0"))
}
