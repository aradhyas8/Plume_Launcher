package dev.plume

import android.app.Activity
import android.app.Application
import android.app.Instrumentation
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Typeface
import android.os.Bundle
import android.util.AttributeSet
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import dev.plume.home.ICONS
import dev.plume.home.ThemePictures
import dev.plume.home.TopRow
import dev.plume.settings.openLauncherSettings
import dev.plume.settings.openThemes
import dev.plume.settings.readSettings
import dev.plume.settings.themesPage
import dev.plume.theme.PackageBuilder
import dev.plume.theme.THEME_CRASH
import dev.plume.theme.THEME_FAILS
import dev.plume.theme.THEME_FAIL_LIMIT
import dev.plume.theme.THEME_PACK
import dev.plume.theme.THEME_RELEASE
import dev.plume.theme.ThemeAssets
import dev.plume.theme.ThemeException
import dev.plume.theme.ThemeFont
import dev.plume.theme.ThemePackage
import dev.plume.theme.Vocab
import dev.plume.theme.themeSettingKey
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.util.concurrent.CountDownLatch
import java.util.zip.ZipFile

/** A device check that cannot run here; the runner logs it without counting a failure. */
internal class AssumptionFailed(message: String) : RuntimeException(message)

/**
 * Theme packages with Android's own ZIP, signature and picture code, which differ from the JVM's; the full table of
 * refusals is ThemePackageTest. Then an install, a start of Home with it, an update, and the Themes page with it. The package is the debug build's sample theme atlas under another id.
 * -e class dev.plume.InstalledThemeCheck.
 */
class InstalledThemeCheck(private val runner: Instrumentation) {
    private val context = runner.targetContext
    private val zip = File(context.cacheDir, "installed-theme.zip")
    private val key = PackageBuilder.keys()

    @Suppress("DEPRECATION") // longVersionCode needs Android 9
    private val app = context.packageManager.getPackageInfo(context.packageName, 0).versionCode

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
            test("aFailedUpdateGoesBackToTheOlderRelease", ::rollback)
            test("restoredSettingsNeverKeepAThemeOut", ::restored)
            test("anInstalledFontIsAppliedFallsBackAndFollowsTheRelease", ::fonts)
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
            ThemePackage.install(input, ThemeAssets.folder(context), listOf(key.public), setOf("atlas"), app, vocab, { emptyMap() }, ::imageSize)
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

    /** The theme.json of [release] with [from] replaced. */
    private fun edited(release: String, from: String, to: String): Map<String, ByteArray> {
        val theme = entries(release).getValue("theme.json").decodeToString()
        check(theme.split(from).size == 2) { "atlas has not one \"$from\"" }
        return mapOf("theme.json" to theme.replace(from, to).toByteArray())
    }

    private fun ThemePartsCheck.start(pack: String = "installed") {
        home = runner.startActivitySync(
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) as MainActivity
        awaitHome()
        if (pack == "classic") check(home.homePack.id == "classic") { "Home shows ${home.homePack.id}" } else builds(pack)
        await("The first frame did not clear the count") { home.prefs.getInt(THEME_FAILS, -1) == 0 }
    }

    /**
     * An update that throws while Home is built, and one that crashed twice, give way to the release that was on screen. Settings and
     * choice stay, crashes count for their own release, and the only release of a theme can always be chosen again.
     */
    private fun rollback() {
        val dir = File(ThemeAssets.folder(context), "installed")
        val parts = ThemePartsCheck(runner)
        val prefs = context.getSharedPreferences("home", Context.MODE_PRIVATE)
        val setting = themeSettingKey("installed", "feel")
        fun uses(release: Int) {
            check(parts.home.themeAssets.release("installed")!!.name == "$release.zip") { "Home uses ${parts.home.themeAssets.release("installed")}, not $release" }
            check(File(dir, "$release.ok").exists()) { "Release $release has no mark" }
            check(prefs.getString(THEME_RELEASE, null) == "installed/$release.zip") { "The count is about ${prefs.getString(THEME_RELEASE, null)}" }
            check(prefs.getString(THEME_PACK, null) == "installed" && prefs.getString(setting, null) == "quick") { "The choice or the setting is lost" }
            check(parts.home.homePack.values["feel"] == "quick") { "The setting is not used" }
        }
        /** What the crash handler leaves after the second crash of the release in use. */
        fun crashedTwice() { check(prefs.edit().putInt(THEME_FAILS, THEME_FAIL_LIMIT).remove(THEME_CRASH).commit()) }
        // The sample has no top bar: only the release that adds one fails, while HomeBuilder inflates it.
        val bar = object : Application.ActivityLifecycleCallbacks {
            var thrown = 0
            override fun onActivityCreated(a: Activity, state: Bundle?) {
                if (a is MainActivity) a.layoutInflater.factory2 = object : LayoutInflater.Factory2 {
                    override fun onCreateView(name: String, c: Context, attrs: AttributeSet): View? = null
                    override fun onCreateView(parent: View?, name: String, c: Context, attrs: AttributeSet): View? {
                        if (Throwable().stackTrace.none { it.className == "dev.plume.home.HomeBuilder" }) return null
                        thrown++
                        error("test build failure")
                    }
                }
            }
            override fun onActivityStarted(a: Activity) {}
            override fun onActivityResumed(a: Activity) {}
            override fun onActivityPaused(a: Activity) {}
            override fun onActivityStopped(a: Activity) {}
            override fun onActivitySaveInstanceState(a: Activity, out: Bundle) {}
            override fun onActivityDestroyed(a: Activity) {}
        }
        val application = context.applicationContext as Application
        dir.deleteRecursively()
        try {
            parts.session {
                install("1", "front.webp")
                parts.open("installed", "dark")
                parts.await("The release on screen has no mark") { File(dir, "1.ok").exists() }
                parts.finish()
                check(prefs.edit().putString(setting, "quick").commit())

                val apps = "{ \"component\": \"apps\","
                val withBar = edited("2", apps, "{ \"component\": \"topBar\" }, $apps")
                install("2", "bg.webp", withBar)
                application.registerActivityLifecycleCallbacks(bar)
                try {
                    parts.start()
                    check(bar.thrown == 1) { "Release 2 did not fail once: ${bar.thrown}" }
                    uses(1)
                    check(File(dir, "2.bad").readText() == "$app") { "Release 2 is not marked" }
                    val again = runCatching { install("2", "bg.webp", withBar) }.exceptionOrNull()
                    check(again is ThemeException && "failed on this Plume" in again.message!!) { "The failed release was installed again: $again" }
                    parts.finish()
                    parts.start()
                    check(bar.thrown == 1) { "The failed release was tried again" }
                    uses(1)
                    parts.finish()

                    // The only release, and one stored setting makes it throw: its start values, not Classic, and the setting stays.
                    dir.deleteRecursively()
                    install("1", "front.webp", edited("1", apps,
                        "{ \"component\": \"topBar\", \"when\": [ { \"if\": { \"feel\": \"soft\" }, \"set\": { \"visible\": false } } ] }, $apps"))
                    parts.start()
                    check(bar.thrown == 2 && parts.home.homePack.values["feel"] == "soft") { "Not built with its start values" }
                    check(prefs.getString(THEME_PACK, null) == "installed" && prefs.getString(setting, null) == "quick") { "The choice or the setting is lost" }
                    parts.finish()
                    dir.deleteRecursively()
                    install("1", "front.webp")
                    parts.start()
                    uses(1)
                    parts.finish()
                } finally {
                    application.unregisterActivityLifecycleCallbacks(bar)
                }

                install("3", "front.webp")
                parts.start()
                uses(3)
                parts.finish()
                crashedTwice()
                parts.start()
                uses(1)
                check(File(dir, "3.bad").exists()) { "Release 3 is not marked" }
                parts.finish()

                // Two crashes of release 1, then an update before the next start: they are not about release 4.
                crashedTwice()
                install("4", "bg.webp")
                parts.start()
                uses(4)
                check(!File(dir, "4.bad").exists())
                parts.finish()

                // The only release there: Classic, as for any theme, and it can be chosen again.
                for (name in listOf("1.zip", "1.ok")) File(dir, name).delete()
                crashedTwice()
                parts.start("classic")
                check(prefs.getString(THEME_PACK, null) == "classic" && prefs.getString(setting, null) == "quick")
                check(!File(dir, "4.bad").exists()) { "The only release is marked" }
                parts.finish()
                check(prefs.edit().putString(THEME_PACK, "installed").commit())
                parts.start()
                uses(4)
                parts.finish()

                // An update that is damaged in storage.
                install("5", "front.webp")
                File(dir, "5.zip").writeText("damaged")
                parts.start()
                uses(4)
            }
        } finally {
            dir.deleteRecursively()
        }
    }

    /**
     * A real static system font is copied into a release: Home draws its text with the installed face, a release whose face
     * the platform refuses falls back to the system face and Home still draws, and an update and rollback follow the face
     * of the release in use.
     */
    private fun fonts() {
        val real = File("/system/fonts").listFiles().orEmpty().sortedBy { it.name }.firstNotNullOfOrNull { file ->
            if (!file.isFile || file.length() > ThemePackage.MAX_FONT) return@firstNotNullOfOrNull null
            runCatching { file.readBytes() }.getOrNull()?.takeIf { ThemeFont.isTrueType(it) }
        } ?: throw AssumptionFailed("No static TrueType font of at most ${ThemePackage.MAX_FONT} bytes in /system/fonts")
        val dir = File(ThemeAssets.folder(context), "installed")
        val parts = ThemePartsCheck(runner)
        val prefs = context.getSharedPreferences("home", Context.MODE_PRIVATE)
        val title = "Face test"
        val theme = (
            """{"schema":1,"id":"installed","name":"Installed","style":{"font":{"regular":"body.ttf"}},"layout":{"type":"column",""" +
                """"padding":[48,48,48,48],"gap":12,"children":[""" +
                """{"type":"text","text":"$title","size":28,"face":"normal","color":"#FFFFFF"},""" +
                """{"type":"text","text":"Open","size":20,"face":"normal","color":"#FFFFFF","action":"openPlumeSettings","label":"Open"}]}}"""
            ).toByteArray()
        fun install(release: String, font: ByteArray) {
            val entries = mapOf(
                "manifest.json" to PackageBuilder.manifest("installed", release), "theme.json" to theme, "body.ttf" to font,
            )
            PackageBuilder.sign(PackageBuilder.zip(entries), key.private).inputStream().use { input ->
                ThemePackage.install(input, ThemeAssets.folder(context), listOf(key.public), setOf("atlas"), app, vocab, { emptyMap() }, ::imageSize)
            }
        }
        fun face(): Typeface = parts.main {
            val text = checkNotNull(parts.findText(parts.home.window.decorView, title) as? TextView) { "The theme's text is not on Home" }
            check(text.isShown) { "The theme's text is not shown" }
            text.typeface
        }
        val system = Typeface.create("sans-serif", Typeface.NORMAL)
        dir.deleteRecursively()
        try {
            parts.session {
                install("1", PackageBuilder.font())
                parts.open("installed", "dark")
                parts.await("Home with a refused font did not draw") { File(dir, "1.ok").exists() }
                check(parts.main { parts.home.themeAssets.typeface("installed", "body.ttf") } == null) { "The platform accepted the fake font" }
                check(face() == system) { "A refused font did not fall back to the system face" }
                parts.finish()

                install("2", real)
                parts.start()
                parts.await("Release 2 was not marked") { File(dir, "2.ok").exists() }
                val loaded = parts.main { parts.home.themeAssets.typeface("installed", "body.ttf") }
                check(loaded != null) { "The installed font did not load" }
                check(face() === loaded && loaded !== system) { "Release 2's face is not applied to its text" }
                parts.finish()

                install("3", PackageBuilder.font())
                parts.start()
                parts.await("Release 3 was not marked") { File(dir, "3.ok").exists() }
                check(face() == system) { "Release 3's refused font did not fall back to the system face" }
                parts.finish()

                check(prefs.edit().putInt(THEME_FAILS, THEME_FAIL_LIMIT).remove(THEME_CRASH).commit())
                parts.start()
                check(parts.home.themeAssets.release("installed")?.name == "2.zip") { "Home did not roll back to release 2" }
                val rolledBack = parts.main { parts.home.themeAssets.typeface("installed", "body.ttf") }
                check(rolledBack != null && face() === rolledBack && rolledBack !== system) { "The rollback did not use release 2's face" }
                parts.finish()
            }
        } finally {
            dir.deleteRecursively()
        }
    }

    /**
     * A backup brings the choice and the settings of a theme to a TV without its files. Home says so and keeps both. The settings
     * read alone and not together: the first install shows the theme with its start values and still keeps them.
     */
    private fun restored() {
        val dir = File(ThemeAssets.folder(context), "installed")
        val parts = ThemePartsCheck(runner)
        val prefs = context.getSharedPreferences("home", Context.MODE_PRIVATE)
        val both = mapOf(themeSettingKey("installed", "feel") to "quick", themeSettingKey("installed", "back") to "show")
        fun kept() = check(prefs.getString(THEME_PACK, null) == "installed" && both.all { (key, value) -> prefs.getString(key, null) == value }) {
            "The choice or the settings are lost: ${prefs.all.filterKeys { it.startsWith("theme") }}"
        }
        fun shows(feel: String, back: String) = parts.home.homePack.values.let { check(it["feel"] == feel && it["back"] == back) { "Home shows $it" } }
        // With both values nothing is left that takes focus, which the file reader refuses.
        val hide = "{ \"if\": { \"feel\": \"quick\", \"back\": \"show\" }, \"set\": { \"visible\": false } }"
        val first = edited("1", "{ \"component\": \"apps\",", "{ \"component\": \"apps\", \"when\": [ $hide ],").getValue("theme.json").decodeToString()
        val quick = "{ \"if\": { \"feel\": \"quick\" }, \"set\": { \"motion\": \"quick\" } },"
        check(first.split(quick).size == 2)
        val apart = mapOf("theme.json" to first.replace(quick, "$quick $hide,").toByteArray())
        dir.deleteRecursively()
        try {
            parts.session {
                parts.open("classic", "dark")
                parts.finish()
                check(prefs.edit().putString(THEME_PACK, "installed").apply { both.forEach { (key, value) -> putString(key, value) } }.commit())
                repeat(2) {
                    parts.start("classic")
                    kept()
                    check(prefs.getString(THEME_RELEASE, null) == "installed/") { "The message would come again" }
                    parts.finish()
                }
                install("1", "front.webp", apart)
                repeat(2) {
                    parts.start()
                    shows("soft", "wallpaper")
                    kept()
                    parts.finish()
                }
                install("2", "bg.webp")
                parts.start()
                shows("quick", "show")
                kept()
                parts.finish()

                // A change starts from what is on screen, so the kept values do not block it.
                dir.deleteRecursively()
                install("1", "front.webp", apart)
                parts.start()
                parts.inPlace { parts.home.parts!!.setState("back", "show") }
                shows("soft", "show")
                parts.finish()
                parts.start()
                shows("soft", "show")
            }
        } finally {
            dir.deleteRecursively()
        }
    }
}
