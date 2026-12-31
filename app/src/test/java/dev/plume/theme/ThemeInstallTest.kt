package dev.plume.theme

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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

    private var app = 11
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

    private fun install(input: InputStream, saved: Map<String, String> = emptyMap(), expected: Pair<String, Int>? = null) =
        ThemePackage.install(input, root, listOf(key.public), setOf("classic"), app, ThemeFileTest.VOCAB, { id -> if (id == "sample") saved else error(id) }, { 8 to 8 }, expected)

    private fun install(release: Int, states: String = size) = install(packed(release, states).inputStream())

    private fun fontSize() = """{"schema":1,"id":"sample","name":"Sample","style":{"font":{"regular":"body.ttf","medium":"title.ttf"}},"layout":{"type":"column","children":[{"component":"apps","width":"fill"}]}}""".toByteArray()

    private fun fontFiles(release: Int, mark: Int) = mapOf(
        "manifest.json" to PackageBuilder.manifest("sample", "$release"), "theme.json" to fontSize(),
        "bg.png" to "$release".toByteArray(), "body.ttf" to PackageBuilder.font(mark), "title.ttf" to PackageBuilder.font(mark + 10),
    )

    private fun installFont(release: Int, mark: Int) =
        ThemePackage.install(PackageBuilder.sign(PackageBuilder.zip(fontFiles(release, mark)), key.private).inputStream(), root,
            listOf(key.public), setOf("classic"), app, ThemeFileTest.VOCAB, { emptyMap() }, { 8 to 8 })

    private fun fontInUse(name: String) = ThemePackage.installed(dir, app)?.let { ThemePackage.fontFile(it, name)?.readBytes() }

    /** Puts a release there without an install. */
    private fun put(release: Int, bytes: ByteArray = PackageBuilder.zip(files(release))) {
        dir.mkdirs()
        File(dir, "$release.zip").writeBytes(bytes)
    }

    private fun inUse(): String? = ThemePackage.installed(dir, app)?.let { zip -> ThemePackage.open(zip, "bg.png")!!.use { it.readBytes() }.decodeToString() }

    /** The release in use was on screen. */
    private fun shown() = ThemePackage.shown(ThemePackage.installed(dir, app)!!)

    /** The release in use failed; gives the one that takes over. */
    private fun fails(): String? = ThemePackage.fallBack(ThemePackage.installed(dir, app)!!, app, ThemeFileTest.VOCAB)?.name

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
        val apart = """{"if":{"a":"off","b":"off"},"set":{"visible":false}}"""
        install(packed(1, ""), both)
        refused("at least one") { install(packed(2, apart), both) }
        assertEquals("1", inUse())
        // Restored settings that the release in use does not read with either must not keep its updates out.
        dir.deleteRecursively()
        for (release in 1..2) install(packed(release, apart), both)
        assertEquals("2", inUse())
    }

    @Test fun theReleaseThatWasOnScreenStaysThroughTwoUpdates() {
        install(1)
        shown() // and Home stays open
        install(2)
        install(3)
        assertEquals(setOf("1.zip", "1.ok", "3.zip"), there())
        shown()
        install(4)
        assertEquals(setOf("3.zip", "3.ok", "4.zip"), there())
    }

    @Test fun aFailedReleaseGivesWayUntilTheNextReleaseOrTheNextPlume() {
        install(1)
        shown()
        install(2)
        assertEquals("1.zip", fails())
        assertEquals("1", inUse())
        install(1) // there already
        refused("failed on this Plume") { install(2) }
        assertEquals(setOf("1.zip", "1.ok", "2.zip", "2.bad"), there())
        app = 12
        assertEquals("2", inUse())
        app = 11
        install(3)
        assertEquals("3", inUse())
        assertEquals(setOf("1.zip", "1.ok", "3.zip"), there())
        assertEquals("1.zip", fails())
        refused("failed on this Plume") { install(2) } // its own mark is gone, but 3 is known
        assertEquals("1", inUse())
    }

    @Test fun theOnlyReleaseThatWorksIsNeverMarked() {
        install(1)
        assertNull(fails())
        put(2)
        put(1, "broken".toByteArray())
        assertNull(fails())
        assertEquals("2", inUse())
        assertEquals(setOf("1.zip", "2.zip"), there())
    }

    @Test fun aFailedReleaseIsUsedAgainWhenNothingElseIsLeft() {
        install(1)
        install(2)
        assertEquals("1.zip", fails())
        assertTrue(File(dir, "1.zip").delete())
        assertEquals("2", inUse())
        assertNull(fails())
    }

    @Test fun aDamagedReleaseGivesWayAndIsInstalledAgain() {
        install(1)
        install(2)
        put(2, "broken".toByteArray())
        assertEquals("1.zip", fails())
        install(2)
        assertEquals("2", inUse())
        assertEquals(setOf("1.zip", "2.zip"), there())
        File(dir, "2.bad").writeText("") // cut off while it was written
        assertEquals("2", inUse())
    }

    @Test fun otherFilesAreNoReleases() {
        install(1)
        for (name in listOf("0.zip", "02.zip", "x.zip", "3.zip.tmp", "99999999999.zip", "4294967297.zip")) File(dir, name).writeText("x")
        assertEquals("1", inUse())
        assertNull(ThemePackage.open(ThemePackage.installed(dir, app)!!, "none.png"))
    }

    @Test fun fontsFollowTheReleaseInUseThroughSameLengthUpdatesAndRollback() {
        val first = PackageBuilder.font(1)
        val second = PackageBuilder.font(2)
        val third = PackageBuilder.font(3)
        val fourth = PackageBuilder.font(4)
        assertEquals(first.size, second.size)
        assertTrue(!first.contentEquals(second))
        installFont(1, 1)
        assertArrayEquals(first, fontInUse("body.ttf"))
        assertArrayEquals(PackageBuilder.font(11), fontInUse("title.ttf"))
        assertEquals("1", inUse())
        shown()

        installFont(2, 2)
        assertEquals("2", inUse())
        assertArrayEquals(second, fontInUse("body.ttf"))
        assertArrayEquals(first, File(dir, "1.fonts/body.ttf").readBytes()) // release 1 stays for the open Home and rollback

        assertEquals("1.zip", fails())
        assertEquals("1", inUse())
        assertArrayEquals(first, fontInUse("body.ttf"))
        assertArrayEquals(second, File(dir, "2.fonts/body.ttf").readBytes()) // failed release keeps its files with its ZIP

        installFont(3, 3)
        assertArrayEquals(third, fontInUse("body.ttf"))
        assertTrue(!File(dir, "2.fonts").exists()) // the dropped release goes with its fonts
        assertTrue(File(dir, "1.fonts/body.ttf").isFile)
        assertEquals(setOf("body.ttf", "title.ttf"), File(dir, "3.fonts").list()!!.toSet())

        shown()
        installFont(4, 4)
        assertArrayEquals(fourth, fontInUse("body.ttf"))
        assertFalse(File(dir, "1.zip").exists())
        assertFalse(File(dir, "1.fonts").exists())
        assertTrue(File(dir, "3.zip").isFile)
        assertArrayEquals(third, File(dir, "3.fonts/body.ttf").readBytes())
        assertArrayEquals(PackageBuilder.font(13), File(dir, "3.fonts/title.ttf").readBytes())
        assertArrayEquals(fourth, File(dir, "4.fonts/body.ttf").readBytes())

        assertEquals("3.zip", fails())
        assertEquals("3", inUse())
        assertArrayEquals(third, fontInUse("body.ttf"))
        assertArrayEquals(PackageBuilder.font(13), fontInUse("title.ttf"))
    }

    @Test fun aReleaseWithoutFontsAndInterruptedFontFilesLeaveNoStaleFonts() {
        installFont(1, 1)
        shown()
        File(dir, "99.fonts").mkdirs()
        File(dir, "99.fonts/body.ttf").writeBytes(PackageBuilder.font(9))
        File(dir, "2.fonts.tmp").mkdirs()
        install(2)
        assertFalse(File(dir, "2.fonts").exists())
        assertFalse(File(dir, "99.fonts").exists())
        assertFalse(File(dir, "2.fonts.tmp").exists())
        assertTrue(File(dir, "1.fonts/body.ttf").isFile)

        // The sweep runs before this install refuses, so leftovers go even when it fails.
        File(dir, "98.fonts").mkdirs()
        File(dir, "5.fonts.tmp").mkdirs()
        refused("older than the installed 2") { install(1) }
        assertFalse(File(dir, "98.fonts").exists())
        assertFalse(File(dir, "5.fonts.tmp").exists())

        val brokenFont = PackageBuilder.font(5).copyOf(20)
        val bad = PackageBuilder.sign(PackageBuilder.zip(mapOf(
            "manifest.json" to PackageBuilder.manifest("sample", "3"), "theme.json" to fontSize(),
            "body.ttf" to brokenFont, "title.ttf" to PackageBuilder.font(5),
        )), key.private)
        refused("not a TrueType font") { install(bad.inputStream()) }
        assertFalse(File(dir, "3.fonts").exists())
        assertFalse(File(root, "package.part").exists())
        assertTrue(File(dir, "1.fonts/body.ttf").isFile && File(dir, "2.zip").isFile && !File(dir, "2.fonts").exists())
        assertNull(ThemePackage.fontFile(File(dir, "1.zip"), "../body.ttf"))
    }

    @Test fun aSameReleaseReinstallKeepsItsFontsAndDropsANewerUnreadableZip() {
        installFont(1, 1)
        shown()
        val zip = File(dir, "1.zip").readBytes()
        put(2, "broken".toByteArray())
        installFont(1, 5)
        assertFalse(File(dir, "2.zip").exists())
        assertArrayEquals(zip, File(dir, "1.zip").readBytes())
        assertArrayEquals(PackageBuilder.font(1), fontInUse("body.ttf"))
        assertArrayEquals(PackageBuilder.font(11), fontInUse("title.ttf"))
        assertEquals("1", inUse())
    }

    @Test fun aPackageThatIsNotTheOneAskedForIsRefused() {
        install(1)
        val release2 = packed(2)
        refused("not sample release 3") { install(release2.inputStream(), expected = "sample" to 3) }
        assertEquals("1", inUse())
        assertEquals(setOf("1.zip"), there())
        install(release2.inputStream(), expected = "sample" to 2)
        assertEquals("2", inUse())
    }

    @Test fun aFailedZipMoveLeavesNoFontsForTheRelease() {
        installFont(1, 1)
        shown()
        val blocker = File(dir, "2.zip").apply { mkdirs() }
        File(blocker, "keep").writeText("x")
        assertThrows(IOException::class.java) { installFont(2, 2) }
        assertFalse(File(dir, "2.fonts").exists())
        assertFalse(File(root, "package.part").exists())
        assertTrue(File(dir, "2.zip").isDirectory && File(dir, "1.fonts/body.ttf").isFile)
    }
}
