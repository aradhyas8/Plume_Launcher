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
}
