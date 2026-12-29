package dev.plume

import android.app.Instrumentation
import android.graphics.BitmapFactory
import dev.plume.home.ICONS
import dev.plume.home.TopRow
import dev.plume.theme.PackageBuilder
import dev.plume.theme.ThemeException
import dev.plume.theme.ThemePackage
import dev.plume.theme.Vocab
import java.io.File
import java.util.zip.ZipFile

/**
 * Theme packages with Android's own ZIP, signature and picture code, which differ from the JVM's; the full table of
 * refusals is ThemePackageTest. The package is the debug build's sample theme atlas under another id.
 * -e class dev.plume.InstalledThemeCheck.
 */
class InstalledThemeCheck(private val runner: Instrumentation) {
    private val context = runner.targetContext
    private val zip = File(context.cacheDir, "installed-theme.zip")
    private val key = PackageBuilder.keys()

    /** The value sets of MainActivity.themeVocab, without starting Home. */
    private val vocab = Vocab(
        topBarKeys = TopRow.TOP_KEYS.values.toSet(), rowSizes = MainActivity.ROW_SIZES.keys, rowAligns = MainActivity.ROW_ALIGN.keys,
        clockSizes = MainActivity.CLOCK_SIZES.keys, clockFaces = MainActivity.CLOCK_STYLES.keys, cardsRows = MainActivity.CARDS_ROWS.keys,
        names = setOf("focus", "always", "never"), icons = ICONS.keys)

    fun run(test: (String, () -> Unit) -> Unit) {
        try {
            test("aSignedPackageIsAccepted", ::valid)
            test("aChangedByteIsRefused", ::changed)
            test("aSignatureThatIsNotDerIsRefused", ::garbled)
            test("aNameTwiceIsRefused", ::twice)
            test("aNameThatIsNotUtf8IsRefused", ::badName)
        } finally {
            zip.delete()
        }
    }

    private fun entries(): Map<String, ByteArray> {
        val assets = context.assets
        val files = assets.list("themes/atlas")!!.associateWith { name -> assets.open("themes/atlas/$name").use { it.readBytes() } }
        val theme = files.getValue("theme.json").toString(Charsets.UTF_8)
        val renamed = theme.replaceFirst("\"id\": \"atlas\"", "\"id\": \"installed\"")
        check(renamed != theme) { "atlas has no id to replace" }
        return files + ("theme.json" to renamed.toByteArray()) + ("manifest.json" to PackageBuilder.manifest("installed"))
    }

    private fun read(bytes: ByteArray) = bytes.inputStream().use { input ->
        ThemePackage.check(input, zip, listOf(key.public), setOf("atlas"), 1, vocab) { stream ->
            val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeStream(stream, null, o)
            if (o.outWidth > 0) o.outWidth to o.outHeight else null
        }
    }

    private fun refused(bytes: ByteArray, vararg reasons: String) {
        val failure = runCatching { read(bytes) }.exceptionOrNull()
        check(failure is ThemeException && reasons.any { it in failure.message!! }) { "Not refused for ${reasons.toList()}: $failure" }
        check(!zip.exists()) { "The refused package left its file" }
    }

    private fun valid() {
        val content = entries()
        check(read(PackageBuilder.sign(PackageBuilder.zip(content), key.private)).id == "installed")
        ZipFile(zip).use { file ->
            check(file.size() == content.size)
            check(file.getInputStream(file.getEntry("theme.json")).readBytes().contentEquals(content.getValue("theme.json")))
        }
        check(zip.delete())
    }

    private fun changed() {
        val bytes = PackageBuilder.sign(PackageBuilder.zip(entries()), key.private)
        bytes[bytes.size - 30] = (bytes[bytes.size - 30].toInt() xor 1).toByte()
        refused(bytes, "not signed")
    }

    private fun garbled() {
        val bytes = PackageBuilder.sign(PackageBuilder.zip(entries()), key.private)
        bytes.fill(7, 7, 7 + bytes[6])
        refused(bytes, "not signed")
    }

    private fun twice() {
        val content = entries()
        val zipped = PackageBuilder.zip(content + ("bh.webp" to content.getValue("bg.webp")))
        // Some Android versions refuse the ZIP itself before Plume sees the name.
        refused(PackageBuilder.sign(PackageBuilder.rename(zipped, "bh.webp", "bg.webp"), key.private), "twice", "ZIP is broken")
    }

    private fun badName() {
        val content = entries()
        val zipped = PackageBuilder.zip(content + ("bh.webp" to content.getValue("bg.webp")))
        refused(PackageBuilder.sign(PackageBuilder.rename(zipped, "bh.webp", "b\u00ff.webp"), key.private), "may not have", "ZIP is broken")
    }
}
