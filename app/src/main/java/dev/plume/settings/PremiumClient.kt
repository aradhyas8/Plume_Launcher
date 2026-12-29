package dev.plume.settings

import dev.plume.theme.ThemeFile
import dev.plume.theme.ThemePackage
import dev.plume.theme.Vocab
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.KeyFactory
import java.security.PublicKey
import java.security.interfaces.ECPublicKey
import java.security.spec.X509EncodedKeySpec
import java.util.Base64

internal const val PREMIUM_JSON_CAP = 64 * 1024
private const val TIMEOUT_MS = 10_000

internal const val FAIL_NONE = 0
internal const val FAIL_NETWORK = 1
internal const val FAIL_SERVER = 2
internal const val FAIL_ANSWER = 3
internal const val FAIL_UNAUTHORIZED = 4
internal const val FAIL_NO_PREMIUM = 5
internal const val FAIL_NOT_FOUND = 6
internal const val FAIL_STORAGE = 7
internal const val FAIL_PACKAGE = 8

internal class PremiumTheme(val id: String, val release: Int)

internal class PairAnswer(val waiting: Boolean, val code: String?, val expiresIn: Int, val fail: Int, val retryAfter: Int)
internal class ThemesAnswer(
    val waiting: Boolean, val owner: String?, val themes: List<PremiumTheme>?, val needsUpdate: Boolean,
    val fail: Int, val retryAfter: Int,
)
internal class DownloadAnswer<T>(val value: T?, val fail: Int, val retryAfter: Int)
internal class InstallSummary(
    val pending: Int, val installed: Int, val failed: Int,
    val cancelled: Boolean = false, val storageFull: Boolean = false,
    val unauthorized: Boolean = false, val noPremium: Boolean = false,
)

internal fun parsePremiumKeys(raw: String): List<PublicKey> = raw.split(',').mapNotNull { part ->
    val text = part.trim()
    if (text.isEmpty()) null else try {
        val bytes = Base64.getDecoder().decode(text)
        val key = KeyFactory.getInstance("EC").generatePublic(X509EncodedKeySpec(bytes))
        if (key is ECPublicKey && key.params.curve.field.fieldSize == 256) key else null
    } catch (e: Exception) {
        null
    }
}

internal fun pair(base: String, secret: String, model: String, app: Int): PairAnswer {
    val body = try {
        JSONObject().put("model", model.take(64)).put("app", app).toString().toByteArray(Charsets.UTF_8)
    } catch (e: Exception) {
        return pairFail(FAIL_ANSWER)
    }
    if (body.size > 1024) return pairFail(FAIL_ANSWER)
    val conn = try {
        connect("${base.trimEnd('/')}/v1/pair", secret, "POST", body)
    } catch (e: IOException) {
        return pairFail(FAIL_NETWORK)
    }
    return try {
        when (val code = conn.responseCode) {
            200 -> parsePair(readJson(conn))
            401 -> pairFail(FAIL_UNAUTHORIZED)
            429, 503 -> pairFail(FAIL_SERVER, retryAfter(conn))
            else -> pairFail(FAIL_SERVER)
        }
    } catch (e: IOException) {
        pairFail(FAIL_NETWORK)
    } finally {
        conn.disconnect()
    }
}

internal fun themes(base: String, secret: String, app: Int): ThemesAnswer {
    val conn = try {
        connect("${base.trimEnd('/')}/v1/themes?app=$app", secret, "GET")
    } catch (e: IOException) {
        return themesFail(FAIL_NETWORK)
    }
    return try {
        when (val code = conn.responseCode) {
            200 -> parseThemes(readJson(conn))
            202 -> ThemesAnswer(true, null, null, false, FAIL_NONE, 0)
            401 -> themesFail(FAIL_UNAUTHORIZED)
            403 -> themesFail(FAIL_NO_PREMIUM)
            429, 503 -> themesFail(FAIL_SERVER, retryAfter(conn))
            else -> themesFail(FAIL_SERVER)
        }
    } catch (e: IOException) {
        themesFail(FAIL_NETWORK)
    } finally {
        conn.disconnect()
    }
}

internal fun <T> downloadTheme(
    base: String, secret: String, id: String, release: Int, block: (InputStream) -> T,
): DownloadAnswer<T> {
    if (!ThemeFile.ID.matches(id) || release !in 1..Int.MAX_VALUE) return DownloadAnswer(null, FAIL_ANSWER, 0)
    val conn = try {
        connect("${base.trimEnd('/')}/v1/themes/$id/$release", secret, "GET")
    } catch (e: IOException) {
        return DownloadAnswer(null, FAIL_NETWORK, 0)
    }
    return try {
        when (conn.responseCode) {
            200 -> try {
                DownloadAnswer(conn.inputStream.use(block), FAIL_NONE, 0)
            } catch (e: IOException) {
                DownloadAnswer(null, if (isStorageFull(e)) FAIL_STORAGE else FAIL_NETWORK, 0)
            } catch (e: Exception) {
                DownloadAnswer(null, FAIL_PACKAGE, 0)
            }
            401 -> DownloadAnswer(null, FAIL_UNAUTHORIZED, 0)
            403 -> DownloadAnswer(null, FAIL_NO_PREMIUM, 0)
            404 -> DownloadAnswer(null, FAIL_NOT_FOUND, 0)
            429, 503 -> DownloadAnswer(null, FAIL_SERVER, retryAfter(conn))
            else -> DownloadAnswer(null, FAIL_SERVER, 0)
        }
    } catch (e: IOException) {
        DownloadAnswer(null, FAIL_NETWORK, 0)
    } finally {
        conn.disconnect()
    }
}

internal fun missingThemes(themes: List<PremiumTheme>, root: File, app: Int, vocab: Vocab): List<PremiumTheme> =
    themes.filterNot { theme ->
        ThemeFile.ID.matches(theme.id) && theme.release in 1..Int.MAX_VALUE &&
            ThemePackage.skip(File(root, theme.id), theme.release, app, vocab)
    }

internal fun installThemes(
    base: String, secret: String, themes: List<PremiumTheme>, root: File,
    keys: List<PublicKey>, bundled: Set<String>, app: Int, vocab: Vocab,
    settings: (String) -> Map<String, String>, imageSize: (InputStream) -> Pair<Int, Int>?,
    cancelled: () -> Boolean = { false },
    progress: (Int, Int) -> Unit = { _, _ -> },
): InstallSummary {
    var installed = 0
    var failed = 0
    for ((index, theme) in themes.withIndex()) {
        if (cancelled()) return InstallSummary(themes.size, installed, failed, cancelled = true)
        progress(index + 1, themes.size)
        val result = downloadTheme(base, secret, theme.id, theme.release) { input ->
            ThemePackage.install(input, root, keys, bundled, app, vocab, settings, imageSize)
        }
        if (result.fail == FAIL_NONE) {
            val manifest = result.value!!
            if (manifest.id == theme.id && manifest.release == theme.release) installed++ else failed++
        } else when (result.fail) {
            FAIL_UNAUTHORIZED -> return InstallSummary(themes.size, installed, failed, unauthorized = true)
            FAIL_NO_PREMIUM -> return InstallSummary(themes.size, installed, failed, noPremium = true)
            FAIL_STORAGE -> return InstallSummary(themes.size, installed, failed, storageFull = true)
            else -> failed++
        }
    }
    return InstallSummary(themes.size, installed, failed)
}

private fun pairFail(fail: Int, retry: Int = 0) = PairAnswer(false, null, 0, fail, retry)
private fun themesFail(fail: Int, retry: Int = 0) = ThemesAnswer(false, null, null, false, fail, retry)

private fun connect(url: String, secret: String, method: String, body: ByteArray? = null): HttpURLConnection {
    val conn = URL(url).openConnection() as HttpURLConnection
    conn.requestMethod = method
    conn.instanceFollowRedirects = false
    conn.useCaches = false
    conn.connectTimeout = TIMEOUT_MS
    conn.readTimeout = TIMEOUT_MS
    conn.setRequestProperty("Authorization", "Bearer $secret")
    conn.setRequestProperty("Accept", "application/json")
    if (body != null) {
        conn.doOutput = true
        conn.setRequestProperty("Content-Type", "application/json")
        conn.setFixedLengthStreamingMode(body.size)
        conn.outputStream.use { it.write(body) }
    }
    return conn
}

private fun retryAfter(conn: HttpURLConnection): Int =
    conn.getHeaderField("Retry-After")?.trim()?.toIntOrNull()?.takeIf { it >= 0 } ?: 0

private fun readJson(conn: HttpURLConnection): String? {
    conn.inputStream.use { input ->
        val bytes = ByteArray(PREMIUM_JSON_CAP + 1)
        var got = 0
        while (got < bytes.size) {
            val n = input.read(bytes, got, bytes.size - got)
            if (n < 0) break
            got += n
        }
        return if (got > PREMIUM_JSON_CAP) null else String(bytes, 0, got, Charsets.UTF_8)
    }
}

private fun parseObject(text: String?): JSONObject? = if (text == null) null else try {
    JSONObject(text)
} catch (e: Exception) {
    null
} catch (e: StackOverflowError) {
    null
}

private fun intValue(value: Any?): Int? = when (value) {
    is Int -> value.takeIf { it >= 1 }
    is Long -> if (value in 1L..Int.MAX_VALUE.toLong()) value.toInt() else null
    else -> null
}

private fun parsePair(text: String?): PairAnswer {
    val json = parseObject(text) ?: return pairFail(FAIL_ANSWER)
    return when (json.opt("status")) {
        "waiting" -> {
            val code = json.opt("code") as? String
            val expires = intValue(json.opt("expiresIn"))
            if (code.isNullOrEmpty() || expires == null) pairFail(FAIL_ANSWER)
            else PairAnswer(true, code, expires, FAIL_NONE, 0)
        }
        "connected" -> PairAnswer(false, null, 0, FAIL_NONE, 0)
        else -> pairFail(FAIL_ANSWER)
    }
}

private fun parseThemes(text: String?): ThemesAnswer {
    val json = parseObject(text) ?: return themesFail(FAIL_ANSWER)
    if (!json.has("owner")) return themesFail(FAIL_ANSWER)
    val ownerValue = json.opt("owner")
    val owner = if (ownerValue == null || ownerValue === JSONObject.NULL) null
        else ownerValue as? String ?: return themesFail(FAIL_ANSWER)
    val needs = json.opt("needsUpdate")
    if (needs !is Boolean) return themesFail(FAIL_ANSWER)
    val array = json.opt("themes") as? JSONArray ?: return themesFail(FAIL_ANSWER)
    val list = ArrayList<PremiumTheme>(array.length())
    for (i in 0 until array.length()) {
        val item = array.opt(i) as? JSONObject ?: return themesFail(FAIL_ANSWER)
        val id = item.opt("id") as? String ?: return themesFail(FAIL_ANSWER)
        val release = intValue(item.opt("release")) ?: return themesFail(FAIL_ANSWER)
        if (!ThemeFile.ID.matches(id)) return themesFail(FAIL_ANSWER)
        list += PremiumTheme(id, release)
    }
    return ThemesAnswer(false, owner, list, needs, FAIL_NONE, 0)
}

private fun isStorageFull(e: IOException): Boolean {
    val message = e.message ?: return false
    return message.contains("ENOSPC", ignoreCase = true) || message.contains("No space left", ignoreCase = true)
}
