package dev.plume.settings

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.AtomicFile
import android.util.Log
import java.io.File
import java.io.FileNotFoundException
import java.security.KeyStore
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.spec.GCMParameterSpec

/** 32 random bytes, as the server wants them. */
internal fun newSecret(): String = Base64.getUrlEncoder().withoutPadding().encodeToString(ByteArray(32).also(SecureRandom()::nextBytes))

/**
 * The secret that is this TV's identity on the Premium server. The file is one byte for its kind, then the secret: as it is, or
 * as the IV and AES-256-GCM bytes under a key that never leaves the Android Keystore. Some TVs have a broken Keystore; there
 * the app's private folder protects it. Not in a backup: a restored TV is another TV. Never on the UI thread.
 */
internal object TvSecret {
    private const val KEYSTORE = "AndroidKeyStore"
    private const val KEY = "premium"
    private const val CIPHER = "AES/GCM/NoPadding"
    private const val IV = 12
    private val SHAPE = Regex("[A-Za-z0-9_-]{43}")
    const val PLAIN: Byte = 0
    const val ENCRYPTED: Byte = 1

    fun file(context: Context) = File(context.noBackupFilesDir, "premium-secret")

    /**
     * Null when there is none, or when it cannot be read any more: the TV is then connected again. The Keystore can fail for a
     * moment, so it gets a second try before that.
     */
    fun read(context: Context): String? {
        repeat(2) {
            try {
                val bytes = AtomicFile(file(context)).readFully()
                return String(if (bytes[0] == ENCRYPTED) decrypt(bytes) else bytes.copyOfRange(1, bytes.size)).takeIf(SHAPE::matches)
            } catch (e: FileNotFoundException) {
                return null
            } catch (e: Exception) {
                Log.w("PlumePremium", "The TV secret does not read", e)
                Thread.sleep(500)
            }
        }
        return null
    }

    /** Takes the place of the one before, and so does its key. */
    fun store(context: Context, secret: String, keystore: Boolean = true) {
        val bytes = try {
            if (keystore) encrypt(secret) else null
        } catch (e: Exception) {
            Log.w("PlumePremium", "No Keystore on this TV", e)
            null
        } ?: (byteArrayOf(PLAIN) + secret.toByteArray())
        val file = AtomicFile(file(context))
        val out = file.startWrite()
        try {
            out.write(bytes)
            file.finishWrite(out)
        } catch (e: Exception) {
            file.failWrite(out)
            throw e
        }
    }

    private fun encrypt(secret: String): ByteArray {
        val key = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE).run {
            init(KeyGenParameterSpec.Builder(KEY, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256).build())
            generateKey()
        }
        val cipher = Cipher.getInstance(CIPHER)
        cipher.init(Cipher.ENCRYPT_MODE, key)
        return byteArrayOf(ENCRYPTED) + cipher.iv + cipher.doFinal(secret.toByteArray())
    }

    private fun decrypt(bytes: ByteArray): ByteArray {
        val cipher = Cipher.getInstance(CIPHER)
        cipher.init(Cipher.DECRYPT_MODE, KeyStore.getInstance(KEYSTORE).apply { load(null) }.getKey(KEY, null), GCMParameterSpec(128, bytes, 1, IV))
        return cipher.doFinal(bytes, 1 + IV, bytes.size - 1 - IV)
    }
}
