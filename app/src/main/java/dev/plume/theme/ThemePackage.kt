package dev.plume.theme

import dev.plume.home.MAX_PICTURE_H
import dev.plume.home.MAX_PICTURE_W
import org.json.JSONException
import org.json.JSONObject
import org.json.JSONTokener
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import java.nio.file.StandardCopyOption.REPLACE_EXISTING
import java.security.PublicKey
import java.security.Signature
import java.security.SignatureException
import java.util.zip.ZipException
import java.util.zip.ZipFile

/** What a theme package says of itself. [release] counts the theme's own versions; [minApp] is the oldest app version code that can show it. */
internal data class ThemeManifest(val id: String, val release: Int, val minApp: Int)

/**
 * A signed theme package: "PLTH", the format (1 byte), the signature's length (2 bytes, big-endian), an ECDSA P-256
 * signature (DER, SHA-256), then a ZIP to the end. The signature covers the marker, the format and the ZIP.
 * The ZIP is flat: manifest.json, theme.json, pictures and TrueType fonts. It is read with [ZipFile] only, so what is
 * checked here is what is read later.
 *
 * Installed, the ZIP stays as `<id>/<release>.zip`, with the release's fonts extracted beside it as
 * `<id>/<release>.fonts/` during install. The highest release of a theme is the one in use, so the rename
 * that puts a release there also makes it active. Two marks can stand beside it: `<release>.ok` once it was on screen, and
 * `<release>.bad` with the version code of the Plume it failed on. That Plume uses it only when no other release is left.
 */
internal object ThemePackage {
    const val MAX_PACKAGE = 5 * 1024 * 1024
    const val MAX_EXPANDED = 12 * 1024 * 1024
    const val MAX_ENTRIES = 64
    const val MAX_MANIFEST = 4 * 1024
    const val MAX_FONT = 256 * 1024
    const val MAX_FONTS = 3
    private const val FONT_DIR = ".fonts"
    private const val MAX_SIGNATURE = 256
    private const val MARKER = "PLTH"
    private const val FORMAT = 1
    private val RELEASE = Regex("([1-9][0-9]{0,9})\\.zip")

    /**
     * Installs the package in [input] below [root] and returns what it says of itself. A refusal ([ThemeException]) or a
     * failed read or write (IOException) leaves the installed releases as they are. An update must keep every setting,
     * value and start value, because a start value the user chose is not stored; [settings] gives the stored ones of a theme.
     * It must read with those too, unless the release in use does not either: then the user has the start values already.
     * One older release stays, for a Home that still shows it and as the one to go back to: the newest that was on screen.
     * A release that failed on this [app] is refused while an older one works.
     * Slow: never on the UI thread. For the rest see [check].
     */
    @Synchronized
    fun install(
        input: InputStream, root: File, keys: List<PublicKey>, bundled: Set<String>, app: Int, vocab: Vocab,
        settings: (String) -> Map<String, String>, imageSize: (InputStream) -> Pair<Int, Int>?,
    ): ThemeManifest {
        if (!root.isDirectory && !root.mkdirs()) throw IOException("Cannot create $root")
        val part = File(root, "package.part") // always this name: what a power cut left is written over
        try {
            val manifest = check(input, part, keys, bundled, app, vocab, imageSize)
            val dir = File(root, manifest.id)
            sweepFonts(dir)
            val there = releases(dir, app)
            // One that does not read counts as not there: it must not keep a good one out.
            val good = there.mapNotNull { release -> pack(file(dir, release), manifest.id, vocab)?.let { release to it } }
            good.firstOrNull()?.let { (release, old) ->
                if (manifest.release == release) {
                    if (release == there.first()) return manifest // in use already: nothing changes
                    // Same readable release with a newer unreadable file above it: keep this release and its fonts.
                    val older = good.map { it.first }.filter { it < manifest.release }
                    val before = older.firstOrNull { ok(dir, it).exists() && !isBad(dir, it, app) } ?: older.firstOrNull()
                    for (r in there) if (r != manifest.release && r != before) {
                        file(dir, r).delete()
                        ok(dir, r).delete()
                        bad(dir, r).delete()
                        fontDir(dir, r).deleteRecursively()
                    }
                    return manifest
                }
                val failed = good.map { it.first }.filter { isBad(dir, it, app) }.maxOrNull()
                if (failed != null && !isBad(dir, release, app) && manifest.release <= failed) fail("Theme release $failed failed on this Plume, ${manifest.release} is not newer")
                if (manifest.release < release) fail("Theme release ${manifest.release} is older than the installed $release")
                val saved = settings(manifest.id).takeIf { pack(file(dir, release), manifest.id, vocab, it) != null }.orEmpty()
                keepsSettings(old, ThemeFile.parse(json(part), manifest.id, vocab, saved))
            }
            if (!dir.isDirectory && !dir.mkdirs()) throw IOException("Cannot create $dir")
            bad(dir, manifest.release).delete() // it stood for a file that no longer reads
            installFonts(part, dir, manifest.release)
            try {
                Files.move(part.toPath(), file(dir, manifest.release).toPath(), ATOMIC_MOVE, REPLACE_EXISTING)
            } catch (e: IOException) {
                fontDir(dir, manifest.release).deleteRecursively()
                throw e
            }
            val older = good.map { it.first }.filter { it < manifest.release }
            val before = older.firstOrNull { ok(dir, it).exists() && !isBad(dir, it, app) } ?: older.firstOrNull()
            for (release in there) if (release != manifest.release && release != before) {
                file(dir, release).delete() // before its marks: without them it would be in use again
                ok(dir, release).delete()
                bad(dir, release).delete()
                fontDir(dir, release).deleteRecursively()
            }
            return manifest
        } finally {
            part.delete()
        }
    }

    /** The release that Plume [app] uses in the folder [dir] of a theme; null when it is not installed. */
    fun installed(dir: File, app: Int): File? = releases(dir, app).firstOrNull()?.let { file(dir, it) }

    /** True when [release] is not newer than what the folder [dir] of its theme has, so [install] would refuse it or change nothing. */
    fun skip(dir: File, release: Int, app: Int, vocab: Vocab): Boolean =
        releases(dir, app).any { it >= release && pack(file(dir, it), dir.name, vocab) != null }

    /**
     * Marks the release [zip], which failed on Plume [app], and gives the older one to use from now on. Null, and no mark, when
     * no older one works: the only release of a theme must stay usable.
     */
    fun fallBack(zip: File, app: Int, vocab: Vocab): File? {
        val dir = zip.parentFile!!
        val failed = zip.nameWithoutExtension.toInt()
        if (isBad(dir, failed, app)) return null
        val older = releases(dir, app).firstOrNull { it < failed && !isBad(dir, it, app) && pack(file(dir, it), dir.name, vocab) != null } ?: return null
        return try {
            bad(dir, failed).outputStream().use { it.write("$app".toByteArray()); it.fd.sync() }
            file(dir, older)
        } catch (e: IOException) { // without the mark the next start would try it again
            null
        }
    }

    /** The release [zip] was on screen: an update keeps it. */
    fun shown(zip: File) {
        try {
            ok(zip.parentFile!!, zip.nameWithoutExtension.toInt()).createNewFile()
        } catch (e: IOException) { // the next start does it
        }
    }

    /** The file [name] of the installed [zip], null when it has none. It is in memory: no ZIP stays open, and the stream can be reset. */
    fun open(zip: File, name: String): InputStream? = ZipFile(zip).use { file ->
        file.getEntry(name)?.let { entry -> file.getInputStream(entry).use { it.readBytes() }.inputStream() }
    }

    private fun file(dir: File, release: Int) = File(dir, "$release.zip")

    private fun ok(dir: File, release: Int) = File(dir, "$release.ok")
    private fun bad(dir: File, release: Int) = File(dir, "$release.bad")
    private fun fontDir(dir: File, release: Int) = File(dir, "$release$FONT_DIR")

    /** The extracted font [name] of an installed release [zip], or null when the release has none. */
    fun fontFile(zip: File, name: String): File? {
        if (!ThemeFile.FONT.matches(name)) return null
        return File(fontDir(zip.parentFile!!, zip.nameWithoutExtension.toIntOrNull() ?: return null), name).takeIf { it.isFile }
    }

    /** Extracts the checked fonts of [source] into `<release>.fonts/` before the ZIP becomes active. On any failure this release has no font folder. */
    private fun installFonts(source: File, dir: File, release: Int) {
        val target = fontDir(dir, release)
        val temp = File(dir, "$release$FONT_DIR.tmp")
        temp.deleteRecursively()
        target.deleteRecursively()
        try {
            ZipFile(source).use { zip ->
                val names = zip.entries().toList().map { it.name }.filter { ThemeFile.FONT.matches(it) }
                if (names.isEmpty()) return
                if (!temp.mkdirs()) throw IOException("Cannot create $temp")
                for (name in names) {
                    val entry = zip.getEntry(name) ?: throw IOException("$source has no $name")
                    FileOutputStream(File(temp, name)).use { file ->
                        zip.getInputStream(entry).use { input -> input.copyTo(file) }
                        file.fd.sync()
                    }
                }
            }
            try {
                Files.move(temp.toPath(), target.toPath(), ATOMIC_MOVE, REPLACE_EXISTING)
            } catch (e: AtomicMoveNotSupportedException) {
                Files.move(temp.toPath(), target.toPath(), REPLACE_EXISTING)
            }
        } catch (e: Exception) {
            target.deleteRecursively()
            throw e
        } finally {
            if (temp.exists()) temp.deleteRecursively()
        }
    }

    /** Removes a release's font files when its ZIP is gone. A cut-off install can leave either behind. */
    private fun sweepFonts(dir: File) {
        for (f in dir.listFiles().orEmpty()) {
            val name = f.name
            if (!f.isDirectory) continue
            if (name.endsWith("$FONT_DIR.tmp")) {
                f.deleteRecursively()
                continue
            }
            if (!name.endsWith(FONT_DIR)) continue
            val release = name.removeSuffix(FONT_DIR).toIntOrNull()
            if (release == null || !file(dir, release).isFile) f.deleteRecursively()
        }
    }

    /** Another Plume may have fixed what made it fail. */
    private fun isBad(dir: File, release: Int, app: Int) = try {
        bad(dir, release).readText() == "$app"
    } catch (e: IOException) {
        false
    }

    /** Newest first, as numbers (10 comes before 9), but those that failed on [app] last. */
    private fun releases(dir: File, app: Int): List<Int> =
        dir.list().orEmpty().mapNotNull { RELEASE.matchEntire(it)?.groupValues?.get(1)?.toIntOrNull() }.sortedDescending()
            .partition { !isBad(dir, it, app) }.let { (good, bad) -> good + bad }

    private fun json(zip: File): ByteArray = open(zip, "theme.json")?.use { it.readBytes() } ?: throw IOException("$zip has no theme.json")

    private fun pack(zip: File, id: String, vocab: Vocab, settings: Map<String, String> = emptyMap()): Pack? = try {
        ThemeFile.parse(json(zip), id, vocab, settings)
    } catch (e: IOException) {
        null
    } catch (e: IllegalArgumentException) { // a ThemeException, or a broken name in the ZIP on older Android
        null
    }

    private fun keepsSettings(old: Pack, new: Pack) {
        for (was in old.states) {
            if (was.title == null) continue
            val now = new.states.find { it.name == was.name && it.title != null } ?: fail("Theme update drops the setting ${was.name}")
            (was.values - now.values.toSet()).firstOrNull()?.let { fail("Theme update drops the value $it of the setting ${was.name}") }
            if (now.values[0] != was.values[0]) fail("Theme update changes the start value of the setting ${was.name}")
        }
    }

    /**
     * Copies the ZIP of the package in [input] to [zip], flushed to storage, and checks it. A refusal throws [ThemeException], a failed
     * read or write an IOException; on every failure [zip] is deleted. The caller closes [input]. [imageSize] gives a
     * picture's width and height, null when it is not a picture.
     */
    fun check(
        input: InputStream, zip: File, keys: List<PublicKey>, bundled: Set<String>, app: Int, vocab: Vocab,
        imageSize: (InputStream) -> Pair<Int, Int>?,
    ): ThemeManifest {
        var passed = false
        try {
            // Nothing opens the ZIP before this returns: only a trusted key's bytes reach the ZIP and JSON readers.
            receive(input, zip, keys)
            val manifest = try {
                ZipFile(zip).use { read(it, bundled, app, vocab, imageSize) }
            } catch (e: ZipException) {
                fail("Theme package ZIP is broken: ${e.message}")
            }
            passed = true
            return manifest
        } finally {
            if (!passed) zip.delete()
        }
    }

    private fun receive(input: InputStream, zip: File, keys: List<PublicKey>) {
        fun exactly(length: Int): ByteArray {
            val bytes = ByteArray(length)
            var got = 0
            while (got < length) {
                val n = input.read(bytes, got, length - got)
                if (n < 0) fail("Theme package is cut off")
                got += n
            }
            return bytes
        }
        val start = exactly(MARKER.length + 1)
        if (String(start, 0, MARKER.length, Charsets.US_ASCII) != MARKER) fail("Not a theme package")
        if (start[MARKER.length].toInt() != FORMAT) fail("Theme package format ${start[MARKER.length].toInt() and 0xff} is not known")
        val (high, low) = exactly(2).map { it.toInt() and 0xff }
        val length = high * 256 + low
        if (length !in 1..MAX_SIGNATURE) fail("Theme package signature length $length is not 1-$MAX_SIGNATURE")
        val signature = exactly(length)

        val verifiers = keys.map { key -> Signature.getInstance("SHA256withECDSA").apply { initVerify(key); update(start) } }
        var total = start.size + 2 + length
        val buffer = ByteArray(16 * 1024)
        zip.outputStream().use { out ->
            while (true) {
                val n = input.read(buffer)
                if (n < 0) break
                total += n
                if (total > MAX_PACKAGE) fail("Theme package is larger than ${MAX_PACKAGE shr 20} MB")
                verifiers.forEach { it.update(buffer, 0, n) }
                out.write(buffer, 0, n)
            }
            out.fd.sync() // before any rename, or a power cut could leave a named file without its bytes
        }
        val trusted = verifiers.any {
            try {
                it.verify(signature)
            } catch (e: SignatureException) {
                false
            }
        }
        if (!trusted) fail("Theme package is not signed by a trusted key")
    }

    private fun read(file: ZipFile, bundled: Set<String>, app: Int, vocab: Vocab, imageSize: (InputStream) -> Pair<Int, Int>?): ThemeManifest {
        if (file.size() > MAX_ENTRIES) fail("Theme package has more than $MAX_ENTRIES files")
        val entries = try {
            file.entries().toList()
        } catch (e: IllegalArgumentException) { // older Android, for a name that is not UTF-8
            fail("Theme package ZIP is broken: ${e.message}")
        }
        val limits = mapOf("manifest.json" to MAX_MANIFEST, "theme.json" to ThemeFile.MAX_FILE)
        val names = HashSet<String>()
        for (entry in entries) {
            if (entry.name !in limits && !ThemeFile.FILE.matches(entry.name) && !ThemeFile.FONT.matches(entry.name)) {
                fail("Theme package has a file it may not have: ${entry.name}")
            }
            if (!names.add(entry.name)) fail("Theme package has ${entry.name} twice")
        }
        for (name in limits.keys) if (name !in names) fail("Theme package has no $name")
        val fontFiles = entries.map { it.name }.filter { ThemeFile.FONT.matches(it) }
        if (fontFiles.size > MAX_FONTS) fail("Theme package has more than $MAX_FONTS fonts")

        // The sizes a ZIP states may lie, so the bytes are counted as they come out. Only JSON and fonts are kept.
        val kept = HashMap<String, ByteArray>()
        val buffer = ByteArray(16 * 1024)
        var expanded = 0
        for (entry in entries) {
            val limit = limits[entry.name] ?: MAX_FONT.takeIf { ThemeFile.FONT.matches(entry.name) }
            val out = ByteArrayOutputStream()
            var size = 0
            file.getInputStream(entry).use { stream ->
                while (true) {
                    val n = stream.read(buffer)
                    if (n < 0) break
                    size += n
                    expanded += n
                    if (expanded > MAX_EXPANDED) fail("Theme package unpacks to more than ${MAX_EXPANDED shr 20} MB")
                    if (limit == null) continue
                    if (size > limit) fail("${entry.name} is larger than ${limit / 1024} KB")
                    out.write(buffer, 0, n)
                }
            }
            if (limit != null) kept[entry.name] = out.toByteArray()
        }

        val manifest = manifest(kept.getValue("manifest.json"), bundled, app)
        val pack = ThemeFile.check(kept.getValue("theme.json"), manifest.id, vocab)
        val namedFonts = pack.style.fonts.values.toSet()
        for (name in namedFonts) if (name !in names) fail("Theme package has no font $name")
        for (name in fontFiles) {
            if (name !in namedFonts) fail("Font $name is not named in style.font")
            if (!ThemeFont.isTrueType(kept.getValue(name))) fail("$name is not a TrueType font")
        }
        for (entry in entries) {
            if (entry.name in limits || ThemeFile.FONT.matches(entry.name)) continue
            val size = file.getInputStream(entry).use(imageSize) ?: fail("${entry.name} is not a picture Plume can read")
            val (w, h) = size
            if (w !in 1..MAX_PICTURE_W || h !in 1..MAX_PICTURE_H) fail("${entry.name} is ${w}x$h px, the most is ${MAX_PICTURE_W}x$MAX_PICTURE_H")
        }
        return manifest
    }

    /** Types are checked here: Android's org.json would turn "5" or 1.5 into a number. */
    private fun manifest(bytes: ByteArray, bundled: Set<String>, app: Int): ThemeManifest {
        val json = try {
            val tokener = JSONTokener(bytes.toString(Charsets.UTF_8))
            (tokener.nextValue() as? JSONObject)?.takeIf { tokener.nextClean() == '\u0000' }
        } catch (e: JSONException) {
            null
        } catch (e: StackOverflowError) {
            null
        } ?: fail("manifest.json is not one JSON object")
        if (json.keys().asSequence().toSet() != setOf("id", "release", "minApp")) fail("manifest.json must have exactly id, release and minApp")
        fun number(key: String): Int {
            val value = json.opt(key)
            if ((value !is Int && value !is Long) || (value as Number).toLong() !in 1..Int.MAX_VALUE) fail("manifest.json $key must be a whole number from 1")
            return value.toInt()
        }
        val id = json.opt("id") as? String
        if (id == null || !ThemeFile.ID.matches(id)) fail("manifest.json id must match ${ThemeFile.ID.pattern}")
        if (id in bundled) fail("Theme id \"$id\" belongs to a theme inside Plume")
        val manifest = ThemeManifest(id, number("release"), number("minApp"))
        if (manifest.minApp > app) fail("Theme needs a newer Plume (version code ${manifest.minApp})")
        return manifest
    }

    private fun fail(message: String): Nothing = throw ThemeException(message)
}
