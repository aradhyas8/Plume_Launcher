package dev.plume.theme

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
import java.security.PublicKey
import java.util.zip.ZipFile
import kotlin.random.Random

class ThemePackageTest {
    @get:Rule val folder = TemporaryFolder()

    private val key = PackageBuilder.keys()
    private val other = PackageBuilder.keys()

    private fun theme(id: String = "sample") =
        """{"schema":1,"id":"$id","name":"Sample","layout":{"type":"column","children":[{"component":"apps","width":"fill"}]}}""".toByteArray()

    /** A picture is "WxH" as text here; anything else cannot be read. */
    private fun size(stream: InputStream): Pair<Int, Int>? =
        Regex("(\\d+)x(\\d+)").matchEntire(stream.readBytes().toString(Charsets.ISO_8859_1))
            ?.let { it.groupValues[1].toInt() to it.groupValues[2].toInt() }

    private fun files(manifest: ByteArray = PackageBuilder.manifest("sample", "3", "10")): Map<String, ByteArray> =
        linkedMapOf("manifest.json" to manifest, "theme.json" to theme(), "preview.webp" to "1920x1080".toByteArray(), "bg.png" to "8x8".toByteArray())

    private fun packed(entries: Map<String, ByteArray> = files()) = PackageBuilder.sign(PackageBuilder.zip(entries), key.private)

    private val zip by lazy { File(folder.root, "theme.zip") }

    private fun check(input: InputStream, keys: List<PublicKey> = listOf(key.public)) =
        ThemePackage.check(input, zip, keys, setOf("classic"), 11, ThemeFileTest.VOCAB, ::size)

    private fun check(bytes: ByteArray, keys: List<PublicKey> = listOf(key.public)) = check(ByteArrayInputStream(bytes), keys)

    private fun flip(bytes: ByteArray, at: Int) = bytes.copyOf().also { it[at] = (it[at].toInt() xor 1).toByte() }

    @Test fun aValidPackageLeavesItsZip() {
        val content = PackageBuilder.zip(files())
        assertEquals(ThemeManifest("sample", 3, 10), check(PackageBuilder.sign(content, key.private)))
        assertArrayEquals(content, zip.readBytes())
        ZipFile(zip).use { assertArrayEquals(theme(), it.getInputStream(it.getEntry("theme.json")).readBytes()) }
    }

    @Test fun aSecondTrustedKeyWorks() {
        assertEquals("sample", check(packed(), listOf(other.public, key.public)).id)
    }

    @Test fun everyRefusalGivesItsReasonAndLeavesNoFile() {
        val good = packed()
        val signatureLength = good[6].toInt() and 0xff
        val zipStart = 7 + signatureLength
        fun with(name: String, bytes: ByteArray) = packed(files() + (name to bytes))
        fun manifest(text: String) = packed(files(text.toByteArray()))
        fun manifest(release: String = "1", minApp: String = "1", id: String = "sample") = packed(files(PackageBuilder.manifest(id, release, minApp)))
        val twice = PackageBuilder.rename(PackageBuilder.zip(files() + ("cg.png" to "8x8".toByteArray())), "cg.png", "bg.png")
        val cases = listOf(
            Triple("wrong key", PackageBuilder.sign(PackageBuilder.zip(files()), other.private), "not signed"),
            Triple("a changed ZIP byte", flip(good, zipStart + 40), "not signed"),
            Triple("a changed format byte", flip(good, 4), "format 0"),
            Triple("a wrong marker", flip(good, 0), "Not a theme package"),
            Triple("cut off in the header", good.copyOf(6), "cut off"),
            Triple("cut off in the signature", good.copyOf(7 + signatureLength / 2), "cut off"),
            Triple("cut off in the ZIP", good.copyOf(good.size - 10), "not signed"),
            Triple("a signature length of 0", good.copyOf().also { it[6] = 0 }, "length 0"),
            Triple("a signature length past the limit", good.copyOf().also { it[5] = 2 }, "signature length"),
            Triple("a signature that is not DER", good.copyOf().also { it.fill(7, 7, zipStart) }, "not signed"),
            Triple("a wrongly signed body that is no ZIP", PackageBuilder.sign(ByteArray(100) { 7 }, other.private), "not signed"),
            Triple("a signed body that is no ZIP", PackageBuilder.sign(ByteArray(100) { 7 }, key.private), "ZIP is broken"),
            Triple("over 5 MiB", with("big.png", Random(1).nextBytes(ThemePackage.MAX_PACKAGE)), "larger than 5 MB"),
            Triple("unpacks past 12 MiB", with("big.png", ByteArray(ThemePackage.MAX_EXPANDED)), "unpacks to more than 12 MB"),
            Triple("65 files", packed(files() + (1..61).associate { "p$it.png" to "8x8".toByteArray() }), "more than 64 files"),
            Triple("a name twice", PackageBuilder.sign(twice, key.private), "bg.png twice"),
            Triple("a parent path", with("../x.webp", "8x8".toByteArray()), "may not have: ../x.webp"),
            Triple("a folder", with("a/b.webp", "8x8".toByteArray()), "may not have: a/b.webp"),
            Triple("an unknown file", with("x.txt", "8x8".toByteArray()), "may not have: x.txt"),
            Triple("no manifest", packed(files() - "manifest.json"), "no manifest.json"),
            Triple("no theme", packed(files() - "theme.json"), "no theme.json"),
            Triple("a huge manifest", manifest(" ".repeat(ThemePackage.MAX_MANIFEST + 1)), "manifest.json is larger"),
            Triple("a huge theme", with("theme.json", ByteArray(ThemeFile.MAX_FILE + 1)), "theme.json is larger"),
            Triple("a manifest that is not JSON", manifest("{"), "not one JSON object"),
            Triple("text after the manifest", manifest("""{"id":"sample","release":1,"minApp":1} x"""), "not one JSON object"),
            Triple("a bad id", manifest(id = "Bad id"), "id must match"),
            Triple("a bundled id", manifest(id = "classic"), "inside Plume"),
            Triple("release 0", manifest(release = "0"), "release must be"),
            Triple("release as text", manifest(release = "\"5\""), "release must be"),
            Triple("a fraction release", manifest(release = "1.5"), "release must be"),
            Triple("a release past Int", manifest(release = "4294967297"), "release must be"),
            Triple("minApp as text", manifest(minApp = "\"5\""), "minApp must be"),
            Triple("a newer minApp", manifest(minApp = "12"), "needs a newer Plume"),
            Triple("an extra manifest key", manifest("""{"id":"sample","release":1,"minApp":1,"x":1}"""), "exactly"),
            Triple("a broken theme", with("theme.json", "{".toByteArray()), "not valid JSON"),
            Triple("another id in theme.json", with("theme.json", theme("elsewhere")), "does not match its folder"),
            Triple("a picture too large", with("bg.png", "1921x1080".toByteArray()), "bg.png is 1921x1080"),
            Triple("a picture too high", with("preview.webp", "1x1081".toByteArray()), "preview.webp is 1x1081"),
            Triple("a picture that cannot be read", with("bg.png", "?".toByteArray()), "not a picture"),
        )
        for ((name, bytes, reason) in cases) {
            val message = assertThrows(name, ThemeException::class.java) { check(bytes) }.message!!
            assertTrue("$name: \"$reason\" in \"$message\"", message.contains(reason))
            assertFalse("$name left the file", zip.exists())
        }
    }

    @Test fun noKeysRefuseEverything() {
        assertThrows(ThemeException::class.java) { check(packed(), emptyList()) }
        assertFalse(zip.exists())
    }

    @Test fun aFailingInputPropagatesAndLeavesNoFile() {
        val broken = object : InputStream() {
            override fun read(): Int = throw IOException("gone")
        }
        val good = packed()
        val input = SequenceInputStream(ByteArrayInputStream(good, 0, good.size - 50), broken)
        assertEquals("gone", assertThrows(IOException::class.java) { check(input) }.message)
        assertFalse(zip.exists())
    }
}
