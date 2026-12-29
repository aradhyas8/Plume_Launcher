package dev.plume

import android.app.Instrumentation
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import dev.plume.home.ICONS
import dev.plume.home.ThemePictures
import dev.plume.home.TopRow
import dev.plume.settings.openLauncherSettings
import dev.plume.settings.openThemes
import dev.plume.settings.readSettings
import dev.plume.settings.themesPage
import dev.plume.theme.PackageBuilder
import dev.plume.theme.ThemeAssets
import dev.plume.theme.ThemeException
import dev.plume.theme.ThemePackage
import dev.plume.theme.Vocab
import dev.plume.theme.themeSettingKey
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.util.concurrent.CountDownLatch
import java.util.zip.ZipFile

/**
 * Theme packages with Android's own ZIP, signature and picture code, which differ from the JVM's; the full table of
 * refusals is ThemePackageTest. Then an install, a start of Home with it, an update, and the Themes page with it. The package is the debug build's sample theme atlas under another id.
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
            test("anInstalledThemeStartsHomeAndUpdates", ::home)
            test("theThemesPageUsesAnInstalledTheme", ::gallery)
        } finally {
            zip.delete()
        }
    }

    private fun entries(release: String = "1"): Map<String, ByteArray> {
        val assets = context.assets
        val files = assets.list("themes/atlas")!!.associateWith { name -> assets.open("themes/atlas/$name").use { it.readBytes() } }
        val theme = files.getValue("theme.json").toString(Charsets.UTF_8)
        val renamed = theme.replaceFirst("\"id\": \"atlas\"", "\"id\": \"installed\"")
        check(renamed != theme) { "atlas has no id to replace" }
        return files + ("theme.json" to renamed.toByteArray()) + ("manifest.json" to PackageBuilder.manifest("installed", release))
    }

    private fun read(bytes: ByteArray) = bytes.inputStream().use { input ->
        ThemePackage.check(input, zip, listOf(key.public), setOf("atlas"), 1, vocab, ::imageSize)
    }

    private fun imageSize(stream: InputStream): Pair<Int, Int>? {
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeStream(stream, null, o)
        return if (o.outWidth > 0) o.outWidth to o.outHeight else null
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

    /** front.webp is another picture in each release: [picture] of the sample. */
    private fun install(release: String, picture: String, more: Map<String, ByteArray> = emptyMap()) {
        val content = entries(release).let { it + ("front.webp" to it.getValue(picture)) + more }
        PackageBuilder.sign(PackageBuilder.zip(content), key.private).inputStream().use { input ->
            ThemePackage.install(input, ThemeAssets.folder(context), listOf(key.public), setOf("atlas"), 1, vocab, { emptyMap() }, ::imageSize)
        }
    }

    /**
     * An installed theme is listed, chosen, set, left and chosen again on one screen. Pictures that wait while the user goes
     * away and an update arrives are not shown, an update shows when the theme is chosen again, and a theme that no longer reads changes nothing.
     */
    private fun gallery() {
        val dir = File(ThemeAssets.folder(context), "installed")
        val parts = ThemePartsCheck(runner)
        val prefs = context.getSharedPreferences("home", Context.MODE_PRIVATE)
        val large = ByteArrayOutputStream().also {
            Bitmap.createBitmap(1920, 1080, Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.PNG, 100, it)
        }.toByteArray()
        fun cells(): List<ImageView> = ArrayList<ImageView>().also { found ->
            fun walk(v: View) { if (v is ImageView) found += v else if (v is ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i)) }
            themesPage?.window?.decorView?.let(::walk)
        }
        fun id(v: View) = (v.parent as View).tag
        fun openPage() {
            parts.main { parts.home.openLauncherSettings(R.string.theme_pack) }
            parts.await("Settings did not open") { parts.home.currentFocus?.parent === parts.home.settingsList }
            parts.main { parts.home.openThemes() }
            val inUse = parts.main { parts.home.homePack.id }
            parts.await("The Themes page did not open on $inUse") { themesPage?.currentFocus?.let(::id) == inUse }
        }
        fun pick(theme: String) = parts.main { cells().single { id(it) == theme }.performClick() }
        fun choose(theme: String) {
            openPage()
            pick(theme)
            parts.await("$theme is not on screen") { parts.home.homePack.id == theme && themesPage == null && parts.home.currentFocus != null }
        }
        fun front() = parts.main { parts.home.pictures.snapshot().filterKeys { it.startsWith("installed front.webp ") }.values.toList() }
        fun shows(bytes: ByteArray) {
            parts.await("front.webp is not read") { parts.home.pictures.snapshot().keys.any { it.startsWith("installed front.webp ") } }
            val wanted = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
            check(front().all { it.sameAs(wanted) }) { "front.webp is of another release" }
        }
        val first = entries().getValue("front.webp")
        val second = entries().getValue("bg.webp")
        dir.deleteRecursively()
        try {
            parts.session {
                install("1", "front.webp", mapOf("preview.webp" to large))
                parts.open("classic", "dark")
                val same = parts.home
                openPage()
                parts.await("The preview is not shown") { cells().single { id(it) == "installed" }.drawable != null }
                parts.main {
                    val cell = cells().single { id(it) == "installed" }
                    check(cell.drawable.intrinsicWidth in cell.width until 2 * cell.width) { "The preview is ${cell.drawable.intrinsicWidth} px for ${cell.width}" }
                }
                pick("installed")
                parts.await("The installed theme is not on screen") { parts.home.homePack.id == "installed" }
                shows(first)
                parts.inPlace { parts.home.parts!!.setState("feel", "quick") }
                choose("classic")

                // Release 1 is read but not shown yet when the user goes away, an update arrives and the user comes back.
                val reads = List(2) { CountDownLatch(1) }
                try {
                    same.io.execute { reads[0].await() }
                    choose("installed") // also while io is busy
                    parts.main {
                        reads[0].countDown()
                        same.io.submit {}.get() // what was read waits for this thread
                        same.io.execute { reads[1].await() }
                        install("2", "bg.webp")
                        same.showPack(same.readSettings("classic", emptyMap()).getOrThrow())
                        same.themeAssets.lookAgain(inUse = "classic")
                        same.showPack(same.readSettings("installed", mapOf("feel" to "quick")).getOrThrow())
                    }
                    check(front().isEmpty()) { "A late picture of the old release was kept" }
                } finally {
                    reads.forEach { it.countDown() }
                }
                same.io.submit {}.get()
                shows(second)
                check(parts.home.homePack.values["feel"] == "quick") { "The setting is lost" }
                check(prefs.getString("theme_pack", null) == "installed") { "The choice is not stored" }

                // An update of the theme on screen waits for the next Home.
                install("3", "front.webp")
                openPage()
                pick("installed")
                check(parts.home.themeAssets.open("installed", "front.webp")!!.use { it.readBytes() }.contentEquals(second)) { "The open Home took the update" }
                parts.await("The Themes page did not close") { themesPage == null }

                choose("classic")
                choose("installed")
                shows(first) // release 3 has the picture of release 1 again
                choose("classic")
                openPage()
                check(dir.deleteRecursively())
                pick("installed")
                parts.await("The Themes page did not close") { themesPage == null && parts.home.hasWindowFocus() }
                check(parts.main { parts.home.homePack.id } == "classic" && prefs.getString("theme_pack", null) == "classic") { "A theme that does not read was chosen" }
                check(parts.home === same && !same.isDestroyed) { "A new screen was started" }
            }
        } finally {
            dir.deleteRecursively()
        }
    }

    /** Home starts with release 1, keeps it through an update, and shows release 2, with the user's setting, when it starts again. */
    private fun home() {
        val root = ThemeAssets.folder(context)
        val parts = ThemePartsCheck(runner)
        val prefs = context.getSharedPreferences("home", Context.MODE_PRIVATE)
        fun front() = parts.home.themeAssets.open("installed", "front.webp")!!.use { it.readBytes() }
        fun start() {
            parts.home = runner.startActivitySync(
                Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) as MainActivity
            parts.awaitHome()
            parts.builds("installed")
        }
        val first = entries().getValue("front.webp")
        val second = entries().getValue("bg.webp")
        check(!first.contentEquals(second)) { "The two pictures are the same" }
        File(root, "installed").deleteRecursively()
        try {
            parts.session {
                install("1", "front.webp")
                parts.open("installed", "dark")
                parts.builds("installed")
                install("2", "bg.webp")
                check(front().contentEquals(first)) { "The open Home took a picture of the update" }
                // A theme in the APK never takes a file from an installed one with its id.
                File(root, "atlas").mkdirs()
                File(root, "atlas/1.zip").writeBytes(PackageBuilder.zip(mapOf("other.webp" to first)))
                check(parts.home.themeAssets.open("atlas", "other.webp") == null) { "atlas took a file from storage" }
                val picture = ThemePictures(context, parts.home.themeAssets, parts.home.pictures, parts.home.io, parts.home.posterIo, parts.home.ui)
                for (theme in listOf("installed", "atlas")) {
                    val size = checkNotNull(picture.themeSize(theme, "front.webp"))
                    val whole = checkNotNull(picture.themeFile(theme, "front.webp", 0, 0)) { "$theme: front.webp is not decoded" }
                    check(whole.width to whole.height == size) { "$theme: front.webp is ${whole.width}x${whole.height}, not $size" }
                }
                parts.finish()
                prefs.edit().putString(themeSettingKey("installed", "feel"), "quick").commit()
                start()
                check(front().contentEquals(second)) { "Home did not start with the update" }
                check(parts.home.homePack.values["feel"] == "quick") { "The setting is lost" }
            }
        } finally {
            for (id in listOf("installed", "atlas")) File(root, id).deleteRecursively()
        }
    }
}
