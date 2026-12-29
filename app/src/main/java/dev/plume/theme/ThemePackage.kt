package dev.plume.theme

import dev.plume.home.MAX_PICTURE_H
import dev.plume.home.MAX_PICTURE_W
import org.json.JSONException
import org.json.JSONObject
import org.json.JSONTokener
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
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
 * The ZIP is flat: manifest.json, theme.json and pictures. It is read with [ZipFile] only, so what is checked here is
 * what is read later.
 */
internal object ThemePackage {
    const val MAX_PACKAGE = 5 * 1024 * 1024
    const val MAX_EXPANDED = 12 * 1024 * 1024
    const val MAX_ENTRIES = 64
    const val MAX_MANIFEST = 4 * 1024
    private const val MAX_SIGNATURE = 256
    private const val MARKER = "PLTH"
    private const val FORMAT = 1

    /**
     * Copies the ZIP of the package in [input] to [zip] and checks it. A refusal throws [ThemeException]; on every
     * failure [zip] is deleted. The caller closes [input]. [imageSize] gives a picture's width and height, null when it
     * is not a picture.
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
            } catch (e: IllegalArgumentException) {
                // Older Android throws this for a file name that is not UTF-8.
                throw e as? ThemeException ?: ThemeException("Theme package ZIP is broken: ${e.message}")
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
        val entries = file.entries().toList()
        val limits = mapOf("manifest.json" to MAX_MANIFEST, "theme.json" to ThemeFile.MAX_FILE)
        val names = HashSet<String>()
        for (entry in entries) {
            if (entry.name !in limits && !ThemeFile.FILE.matches(entry.name)) fail("Theme package has a file it may not have: ${entry.name}")
            if (!names.add(entry.name)) fail("Theme package has ${entry.name} twice")
        }
        for (name in limits.keys) if (name !in names) fail("Theme package has no $name")

        // The sizes a ZIP states may lie, so the bytes are counted as they come out. Only the two JSON files are kept.
        val kept = HashMap<String, ByteArray>()
        val buffer = ByteArray(16 * 1024)
        var expanded = 0
        for (entry in entries) {
            val limit = limits[entry.name]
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
        ThemeFile.check(kept.getValue("theme.json"), manifest.id, vocab)
        for (entry in entries) {
            if (entry.name in limits) continue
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
