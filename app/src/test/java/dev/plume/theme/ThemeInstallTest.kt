package dev.plume.theme

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayInputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.SequenceInputStream

/** [ThemePackage.install] and the reader, from every state an install that was cut off can leave behind. */
class ThemeInstallTest {
    @get:Rule val folder = TemporaryFolder()

    private val key = PackageBuilder.keys()
    private val root by lazy { File(folder.root, "themes") }
    private val dir by lazy { File(root, "sample") }

    private fun setting(values: String) =
        """{"values":[$values],"setting":{"title":"Size","labels":[${values.split(',').joinToString(",") { "\"Label\"" }}]}}"""

    private fun theme(states: String) =
        """{"schema":1,"id":"sample","name":"Sample","states":{$states},"layout":{"type":"column","children":[{"component":"apps","width":"fill"}]}}""".toByteArray()

    private val size = "\"size\":" + setting("\"small\",\"large\"")

    private fun files(release: Int, states: String = size) = mapOf(
        "manifest.json" to PackageBuilder.manifest("sample", "$release"), "theme.json" to theme(states), "bg.png" to "$release".toByteArray())

    private fun packed(release: Int, states: String = size) = PackageBuilder.sign(PackageBuilder.zip(files(release, states)), key.private)

    private fun install(input: InputStream, saved: Map<String, String> = emptyMap()) =
        ThemePackage.install(input, root, listOf(key.public), setOf("classic"), 11, ThemeFileTest.VOCAB, { id -> if (id == "sample") saved else error(id) }) { 8 to 8 }

    private fun install(release: Int, states: String = size) = install(packed(release, states).inputStream())

    /** Puts a release there without an install. */
    private fun put(release: Int, bytes: ByteArray = PackageBuilder.zip(files(release))) {
        dir.mkdirs()
        File(dir, "$release.zip").writeBytes(bytes)
    }

    private fun inUse(): String? = ThemePackage.installed(dir)?.let { zip -> ThemePackage.open(zip, "bg.png")!!.use { it.readBytes() }.decodeToString() }

    private fun there() = root.walk().filter { it.isFile }.map { it.name }.toSet()

    private fun refused(reason: String, action: () -> Unit) {
        val message = assertThrows(ThemeException::class.java) { action() }.message!!
        assertTrue("\"$reason\" in \"$message\"", message.contains(reason))
    }

    @Test fun anUpdateKeepsOnlyTheReleaseThatWasInUse() {
        assertNull(inUse())
        assertEquals(ThemeManifest("sample", 8, 1), install(8))
        assertEquals("8", inUse())
        install(9)
        assertEquals(setOf("8.zip", "9.zip"), there())
        install(10)
        assertEquals("10", inUse())
        assertEquals(setOf("9.zip", "10.zip"), there())
    }

    @Test fun theSameReleaseAgainChangesNothing() {
        install(1)
        install(2)
        val before = File(dir, "2.zip").readBytes()
        install(2, size + ",\"side\":" + setting("\"left\",\"right\""))
        assertArrayEquals(before, File(dir, "2.zip").readBytes())
        assertEquals("2", inUse())
        assertEquals(setOf("1.zip", "2.zip"), there())
    }

    @Test fun aLowerReleaseIsRefused() {
        install(10)
        refused("older than the installed 10") { install(9) }
        assertEquals(setOf("10.zip"), there())
    }

    @Test fun theNextInstallClearsWhatAPowerCutLeft() {
        root.mkdirs()
        File(root, "package.part").writeBytes(ByteArray(100_000) { 1 })
        assertNull(inUse())
        put(1); put(2); put(3) // renamed, but the old ones not deleted yet
        assertEquals("3", inUse())
        install(4)
        assertEquals("4", inUse())
        assertEquals(setOf("3.zip", "4.zip"), there())
    }

    @Test fun aReleaseThatDoesNotReadNeverKeepsAGoodOneOut() {
        put(7)
        put(8, "broken".toByteArray())
        put(9, PackageBuilder.zip(files(9) - "theme.json"))
        install(8)
        assertEquals("8", inUse())
        assertEquals(setOf("7.zip", "8.zip"), there())
        put(9, "broken".toByteArray()) // now 8 reads, but 9 is the one in use
        install(8)
        assertEquals("8", inUse())
    }

    @Test fun aFailedInstallLeavesTheOldRelease() {
        install(1)
        val before = File(dir, "1.zip").readBytes()
        val good = packed(2)
        val broken = object : InputStream() {
            override fun read(): Int = throw IOException("gone")
        }
        assertThrows(IOException::class.java) { install(SequenceInputStream(ByteArrayInputStream(good, 0, good.size - 50), broken)) }
        refused("not signed") { install(good.copyOf(good.size - 10).inputStream()) }
        assertEquals(setOf("1.zip"), there())
        assertArrayEquals(before, File(dir, "1.zip").readBytes())
    }

    @Test fun anUpdateKeepsEverySettingValueAndStartValue() {
        install(1)
        refused("drops the setting size") { install(2, "") }
        refused("drops the setting size") { install(2, "\"size\":{\"values\":[\"small\",\"large\"]}") }
        refused("drops the value large") { install(2, "\"size\":" + setting("\"small\",\"huge\"")) }
        refused("changes the start value") { install(2, "\"size\":" + setting("\"large\",\"small\"")) }
        assertEquals(setOf("1.zip"), there())
        install(2, "\"size\":" + setting("\"small\",\"huge\",\"large\"") + ",\"side\":" + setting("\"left\",\"right\""))
        assertEquals("2", inUse())
    }

    @Test fun anUpdateIsReadWithTheStoredSettings() {
        // Each value alone reads; only both together leave no component to focus.
        fun pair(when2: String) = """{"schema":1,"id":"sample","name":"Sample","states":{"a":${setting("\"on\",\"off\"")},"b":${setting("\"on\",\"off\"")}},
            "layout":{"type":"column","children":[{"component":"apps","width":"fill","when":[$when2]}]}}""".toByteArray()
        fun packed(release: Int, when2: String) = PackageBuilder.sign(PackageBuilder.zip(files(release) + ("theme.json" to pair(when2))), key.private).inputStream()
        val both = mapOf("a" to "off", "b" to "off")
        install(packed(1, ""), both)
        refused("at least one") { install(packed(2, """{"if":{"a":"off","b":"off"},"set":{"visible":false}}"""), both) }
        assertEquals("1", inUse())
    }

    @Test fun otherFilesAreNoReleases() {
        install(1)
        for (name in listOf("0.zip", "02.zip", "x.zip", "3.zip.tmp", "99999999999.zip", "4294967297.zip")) File(dir, name).writeText("x")
        assertEquals("1", inUse())
        assertNull(ThemePackage.open(ThemePackage.installed(dir)!!, "none.png"))
    }
}
