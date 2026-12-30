package dev.plume.theme

import java.io.ByteArrayOutputStream
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.PrivateKey
import java.security.Signature
import java.security.spec.ECGenParameterSpec
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** Builds theme packages for the JVM and device tests of [ThemePackage]. */
internal object PackageBuilder {
    fun keys(): KeyPair = KeyPairGenerator.getInstance("EC").apply { initialize(ECGenParameterSpec("secp256r1")) }.generateKeyPair()

    fun manifest(id: String, release: String = "1", minApp: String = "1") = """{"id":"$id","release":$release,"minApp":$minApp}""".toByteArray()

    fun zip(entries: Map<String, ByteArray>): ByteArray = ByteArrayOutputStream().also { bytes ->
        ZipOutputStream(bytes).use { zip ->
            for ((name, content) in entries) {
                zip.putNextEntry(ZipEntry(name))
                zip.write(content)
                zip.closeEntry()
            }
        }
    }.toByteArray()

    /** Puts [to] where [from] stands, in the local and the central headers: ZipOutputStream will not write a name twice. */
    fun rename(zip: ByteArray, from: String, to: String): ByteArray {
        require(from.length == to.length)
        return String(zip, Charsets.ISO_8859_1).replace(from, to).toByteArray(Charsets.ISO_8859_1)
    }

    fun sign(zip: ByteArray, key: PrivateKey): ByteArray {
        val start = "PLTH".toByteArray() + 1.toByte()
        val signature = Signature.getInstance("SHA256withECDSA").run { initSign(key); update(start); update(zip); sign() }
        return start + byteArrayOf((signature.size shr 8).toByte(), signature.size.toByte()) + signature + zip
    }

    /**
     * A small structurally valid TrueType fixture. [mark] changes bytes without changing its length, so tests can
     * give two releases same-size fonts. [extra] appends trailing padding.
     */
    fun font(mark: Int = 0, extra: Int = 0): ByteArray {
        fun u16(out: ByteArrayOutputStream, value: Int) {
            out.write(value shr 8 and 0xff)
            out.write(value and 0xff)
        }
        fun u32(out: ByteArrayOutputStream, value: Int) {
            u16(out, value shr 16 and 0xffff)
            u16(out, value and 0xffff)
        }
        val tables = linkedMapOf(
            "cmap" to byteArrayOf(0, 0, 0, 1, 0, 3, 0, 1, 0, 0, 0, 12),
            "glyf" to ByteArray(8).also { it[0] = mark.toByte() },
            "head" to ByteArray(54).also { table ->
                table[1] = 1 // version 1.0
                table[12] = 0x5F; table[13] = 0x0F.toByte(); table[14] = 0x3C; table[15] = 0xF5.toByte()
                table[18] = 0x03; table[19] = 0xE8.toByte() // unitsPerEm 1000
                table[50] = 0 // short loca offsets
            },
            "hhea" to ByteArray(36).also { table ->
                table[1] = 1
                table[34] = 0; table[35] = 1 // one horizontal metric
            },
            "hmtx" to byteArrayOf(0x01, 0xF4.toByte(), 0, 0),
            "loca" to ByteArray(4),
            "maxp" to byteArrayOf(0, 1, 0, 0, 0, 1),
            "name" to byteArrayOf(0, 0, 0, 0, 0, 6),
            "post" to ByteArray(32).also { it[1] = 3 },
        )
        val names = tables.keys.toList()
        val entrySelector = 31 - Integer.numberOfLeadingZeros(names.size)
        val searchRange = 16 shl entrySelector
        val directoryEnd = 12 + 16 * names.size
        val out = ByteArrayOutputStream()
        u32(out, 0x00010000)
        u16(out, names.size)
        u16(out, searchRange)
        u16(out, entrySelector)
        u16(out, names.size * 16 - searchRange)
        var offset = directoryEnd
        val offsets = ArrayList<Int>()
        for (name in names) {
            offsets += offset
            offset += (tables.getValue(name).size + 3) and -4
        }
        for ((i, name) in names.withIndex()) {
            out.write(name.toByteArray(Charsets.ISO_8859_1))
            u32(out, 0)
            u32(out, offsets[i])
            u32(out, tables.getValue(name).size)
        }
        for (name in names) {
            val data = tables.getValue(name)
            out.write(data)
            repeat((4 - data.size % 4) % 4) { out.write(0) }
        }
        repeat(extra) { out.write(0) }
        return out.toByteArray()
    }
}
