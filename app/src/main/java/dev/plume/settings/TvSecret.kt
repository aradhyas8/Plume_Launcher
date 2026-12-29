package dev.plume.settings

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyPermanentlyInvalidatedException
import android.security.keystore.KeyProperties
import android.util.AtomicFile
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import java.security.KeyStore
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

internal const val SECRET_LENGTH = 32
internal const val SECRET_IV_LENGTH = 12
internal const val SECRET_KIND_PLAIN = 0
internal const val SECRET_KIND_ENCRYPTED = 1
private const val SECRET_TAG = 16
private const val SECRET_FILE = "premium-secret"
private const val KEY_ALIAS = "plume_premium_secret"
private const val KEYSTORE = "AndroidKeyStore"

internal class SecretFile(val kind: Int, val iv: ByteArray, val body: ByteArray)

/** One byte for the kind, then the IV (encrypted only) and the ciphertext or plain secret. */
internal fun encodeSecretFile(kind: Int, iv: ByteArray, body: ByteArray): ByteArray {
    if (kind != SECRET_KIND_PLAIN && kind != SECRET_KIND_ENCRYPTED) throw IllegalArgumentException("Unknown secret kind $kind")
    if (kind == SECRET_KIND_PLAIN && iv.isNotEmpty()) throw IllegalArgumentException("Plain secret has no IV")
    if (kind == SECRET_KIND_ENCRYPTED && iv.size != SECRET_IV_LENGTH) throw IllegalArgumentException("Secret IV must be $SECRET_IV_LENGTH bytes")
    return byteArrayOf(kind.toByte()) + iv + body
}

internal fun parseSecretFile(bytes: ByteArray): SecretFile {
    if (bytes.isEmpty()) throw IllegalArgumentException("Empty secret file")
    val kind = bytes[0].toInt() and 0xff
    return when (kind) {
        SECRET_KIND_PLAIN -> {
            if (bytes.size <= 1) throw IllegalArgumentException("Empty plain secret")
            SecretFile(kind, ByteArray(0), bytes.copyOfRange(1, bytes.size))
        }
        SECRET_KIND_ENCRYPTED -> {
            if (bytes.size < 1 + SECRET_IV_LENGTH + SECRET_TAG + 1) throw IllegalArgumentException("Short encrypted secret")
            SecretFile(kind, bytes.copyOfRange(1, 1 + SECRET_IV_LENGTH), bytes.copyOfRange(1 + SECRET_IV_LENGTH, bytes.size))
        }
        else -> throw IllegalArgumentException("Unknown secret kind $kind")
    }
}

internal fun newSecret(): String {
    val bytes = ByteArray(SECRET_LENGTH)
    SecureRandom().nextBytes(bytes)
    return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
}

internal fun validSecret(secret: String): Boolean {
    if (secret.length != 43 || secret.any { !(it.isLetterOrDigit() || it == '-' || it == '_') }) return false
    return try {
        Base64.getUrlDecoder().decode(secret).size == SECRET_LENGTH
    } catch (e: IllegalArgumentException) {
        false
    }
}

internal const val SECRET_FOUND = 0
internal const val SECRET_MISSING = 1
internal const val SECRET_RETRY = 2

internal class SecretRead(val state: Int, val secret: String?)

internal object TvSecret {
    fun file(context: Context) = File(context.noBackupFilesDir, SECRET_FILE)

    /** Reads the stored secret. Only a permanent failure deletes the file and the key. Never on the UI thread. */
    fun read(context: Context): SecretRead {
        val atomic = AtomicFile(file(context))
        val bytes = try {
            atomic.readFully()
        } catch (e: FileNotFoundException) {
            return SecretRead(SECRET_MISSING, null)
        } catch (e: IOException) {
            return SecretRead(SECRET_RETRY, null)
        }
        val parsed = try {
            parseSecretFile(bytes)
        } catch (e: IllegalArgumentException) {
            permanentDelete(context)
            return SecretRead(SECRET_MISSING, null)
        }
        if (parsed.kind == SECRET_KIND_PLAIN) {
            val secret = String(parsed.body, Charsets.UTF_8)
            if (!validSecret(secret)) {
                permanentDelete(context)
                return SecretRead(SECRET_MISSING, null)
            }
            return SecretRead(SECRET_FOUND, secret)
        }
        return decrypt(context, parsed)
    }

    /** Stores [secret] before the first call. Plain fallback keeps activation working when the Keystore is faulty. */
    fun store(context: Context, secret: String, allowKeystore: Boolean = true): Boolean {
        if (!validSecret(secret)) return false
        val bytes = (if (allowKeystore) encrypt(secret) else null)
            ?: encodeSecretFile(SECRET_KIND_PLAIN, ByteArray(0), secret.toByteArray(Charsets.UTF_8))
        val atomic = AtomicFile(file(context))
        return try {
            val out = atomic.startWrite()
            try {
                out.write(bytes)
                atomic.finishWrite(out)
                true
            } catch (e: Exception) {
                atomic.failWrite(out)
                false
            }
        } catch (e: IOException) {
            false
        }
    }

    /** Deletes the secret file and its Keystore key. */
    fun delete(context: Context) = permanentDelete(context)

    private fun decrypt(context: Context, parsed: SecretFile): SecretRead {
        val key = try {
            KeyStore.getInstance(KEYSTORE).apply { load(null) }.getKey(KEY_ALIAS, null) as? SecretKey
        } catch (e: Exception) {
            return SecretRead(SECRET_RETRY, null)
        }
        if (key == null) {
            permanentDelete(context)
            return SecretRead(SECRET_MISSING, null)
        }
        return try {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, parsed.iv))
            val secret = String(cipher.doFinal(parsed.body), Charsets.UTF_8)
            if (!validSecret(secret)) {
                permanentDelete(context)
                SecretRead(SECRET_MISSING, null)
            } else SecretRead(SECRET_FOUND, secret)
        } catch (e: KeyPermanentlyInvalidatedException) {
            permanentDelete(context)
            SecretRead(SECRET_MISSING, null)
        } catch (e: AEADBadTagException) {
            permanentDelete(context)
            SecretRead(SECRET_MISSING, null)
        } catch (e: Exception) {
            SecretRead(SECRET_RETRY, null)
        }
    }

    private fun encrypt(secret: String): ByteArray? = try {
        val key = KeyStore.getInstance(KEYSTORE).apply { load(null) }.getKey(KEY_ALIAS, null) as? SecretKey
            ?: KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE).apply {
                init(KeyGenParameterSpec.Builder(KEY_ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(256)
                    .setUserAuthenticationRequired(false)
                    .build())
            }.generateKey()
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key)
        encodeSecretFile(SECRET_KIND_ENCRYPTED, cipher.iv, cipher.doFinal(secret.toByteArray(Charsets.UTF_8)))
    } catch (e: Exception) {
        null
    }

    private fun permanentDelete(context: Context) {
        try {
            AtomicFile(file(context)).delete()
        } catch (_: Exception) {
        }
        try {
            KeyStore.getInstance(KEYSTORE).apply { load(null) }.deleteEntry(KEY_ALIAS)
        } catch (_: Exception) {
        }
    }
}
