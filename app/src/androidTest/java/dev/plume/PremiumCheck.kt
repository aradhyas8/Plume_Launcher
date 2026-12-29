package dev.plume

import android.app.Dialog
import android.app.Instrumentation
import android.content.Context
import android.os.SystemClock
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import dev.plume.settings.SECRET_FOUND
import dev.plume.settings.SECRET_KIND_ENCRYPTED
import dev.plume.settings.SECRET_KIND_PLAIN
import dev.plume.settings.SECRET_MISSING
import dev.plume.settings.TvSecret
import dev.plume.settings.newSecret
import dev.plume.settings.openPremiumPage
import dev.plume.settings.premiumPage
import dev.plume.settings.premiumTestKeys
import dev.plume.settings.premiumTestUrl
import dev.plume.settings.themesPage
import dev.plume.theme.PackageBuilder
import dev.plume.theme.ThemeAssets
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.Closeable
import java.io.File
import java.net.InetAddress
import java.net.ServerSocket
import java.util.Base64
import java.util.Collections

/**
 * The Premium page against a local server on the device: pairing, 202 then 200, two installed themes and one failure,
 * Choose a theme, a 401 that replaces the secret, and the encrypted and plain secret files. Debug builds only.
 * -e class dev.plume.PremiumCheck.
 */
class PremiumCheck(private val runner: Instrumentation) {
    private val context = runner.targetContext
    private val parts = ThemePartsCheck(runner)
    private val key = PackageBuilder.keys()
    private val ids = listOf("pc-one", "pc-two", "pc-bad")
    private val keyText = Base64.getEncoder().encodeToString(key.public.encoded)

    private data class Request(val method: String, val path: String, val headers: Map<String, String>, val body: ByteArray)
    private data class Reply(
        val status: Int, val headers: Map<String, String> = emptyMap(), val body: ByteArray = ByteArray(0),
        val declaredLength: Int? = null,
    )

    private class TestServer(private val handler: (Request) -> Reply) : Closeable {
        val requests: MutableList<Request> = Collections.synchronizedList(ArrayList())
        private val socket = ServerSocket(0, 50, InetAddress.getByName("127.0.0.1"))
        val base = "http://127.0.0.1:${socket.localPort}"
        private val thread = Thread {
            while (!socket.isClosed) {
                val client = try {
                    socket.accept()
                } catch (e: Exception) {
                    break
                }
                client.use { s ->
                    try {
                        val input = BufferedInputStream(s.getInputStream())
                        val line = readHttpLine(input) ?: return@use
                        val first = line.split(' ')
                        val headers = LinkedHashMap<String, String>()
                        while (true) {
                            val header = readHttpLine(input) ?: break
                            if (header.isEmpty()) break
                            val at = header.indexOf(':')
                            if (at > 0) headers[header.substring(0, at).trim().lowercase()] = header.substring(at + 1).trim()
                        }
                        val length = headers["content-length"]?.toIntOrNull() ?: 0
                        val body = ByteArray(length)
                        var got = 0
                        while (got < length) {
                            val n = input.read(body, got, length - got)
                            if (n < 0) break
                            got += n
                        }
                        val request = Request(first[0], first.getOrElse(1) { "" }, headers, body)
                        requests += request
                        val reply = handler(request)
                        val reason = when (reply.status) {
                            200 -> "OK"; 202 -> "Accepted"; 401 -> "Unauthorized"; 403 -> "Forbidden"
                            404 -> "Not Found"; 429 -> "Too Many Requests"; 503 -> "Service Unavailable"; else -> "Status"
                        }
                        val out = s.getOutputStream()
                        out.write("HTTP/1.1 ${reply.status} $reason\r\n".toByteArray())
                        for ((k, v) in reply.headers) out.write("$k: $v\r\n".toByteArray())
                        out.write("Content-Length: ${reply.declaredLength ?: reply.body.size}\r\n".toByteArray())
                        out.write("Connection: close\r\n\r\n".toByteArray())
                        out.write(reply.body)
                        out.flush()
                    } catch (_: Exception) {
                    }
                }
            }
        }.apply { isDaemon = true; start() }

        override fun close() {
            try {
                socket.close()
            } catch (_: Exception) {
            }
        }
    }

    fun run(test: (String, () -> Unit) -> Unit) = parts.session {
        test("pairing installs two themes and one fails, then Choose a theme", ::installFlow)
        test("a 401 gives a new secret", ::rekey)
        test("the secret file is encrypted and the plain fallback reads back", ::secretFiles)
    }

    private fun entries(id: String, release: Int = 1): Map<String, ByteArray> {
        val assets = context.assets
        val files = assets.list("themes/atlas")!!.associateWith { name -> assets.open("themes/atlas/$name").use { it.readBytes() } }
        val theme = files.getValue("theme.json").toString(Charsets.UTF_8)
        val renamed = theme.replaceFirst("\"id\": \"atlas\"", "\"id\": \"$id\"")
        check(renamed != theme) { "atlas has no id to replace" }
        return files + ("theme.json" to renamed.toByteArray()) + ("manifest.json" to PackageBuilder.manifest(id, release.toString()))
    }

    private fun pack(id: String, release: Int = 1): ByteArray =
        PackageBuilder.sign(PackageBuilder.zip(entries(id, release)), key.private)

    private fun json(status: Int, text: String, headers: Map<String, String> = emptyMap()) =
        Reply(status, headers + ("Content-Type" to "application/json"), text.toByteArray())

    private fun themesJson(owner: String, ids: List<String>) = buildString {
        append("{\"owner\":\"").append(owner).append("\",\"themes\":[")
        ids.forEachIndexed { index, id ->
            if (index > 0) append(',')
            append("{\"id\":\"").append(id).append("\",\"release\":1,\"size\":100}")
        }
        append("],\"needsUpdate\":false}")
    }

    private fun await(what: String, timeoutMs: Long = 25_000, condition: () -> Boolean) {
        val until = SystemClock.uptimeMillis() + timeoutMs
        while (true) {
            val ok = try {
                parts.main(condition)
            } catch (_: Exception) {
                false
            }
            if (ok) return
            check(SystemClock.uptimeMillis() < until) { "$what: ${parts.main { dialogTexts(premiumPage) }}" }
            SystemClock.sleep(100)
        }
    }

    private fun texts(dialog: Dialog?): List<String> {
        val out = ArrayList<String>()
        fun walk(v: View) {
            if (v is TextView) v.text?.toString()?.let(out::add)
            if (v is ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))
        }
        dialog?.window?.decorView?.let(::walk)
        return out
    }

    private fun dialogTexts(dialog: Dialog?): List<String> = texts(dialog)

    private fun button(dialog: Dialog?, text: String): View? {
        var found: View? = null
        fun walk(v: View) {
            if (found == null && v is TextView && v.text?.toString() == text && v.isFocusable) found = v
            if (v is ViewGroup) for (i in 0 until v.childCount) if (found == null) walk(v.getChildAt(i))
        }
        dialog?.window?.decorView?.let(::walk)
        return found
    }

    private fun hasText(dialog: Dialog?, text: String) = texts(dialog).any { it == text || it.contains(text) }

    private fun cleanFiles() {
        TvSecret.delete(context)
        ids.forEach { File(ThemeAssets.folder(context), it).deleteRecursively() }
    }

    private fun withHome(body: () -> Unit) {
        cleanFiles()
        parts.open("classic", "dark")
        try {
            body()
        } finally {
            parts.main {
                premiumPage?.dismiss()
                themesPage?.dismiss()
            }
            premiumTestUrl = null
            premiumTestKeys = null
            cleanFiles()
            parts.finish()
        }
    }

    private fun installFlow() {
        val good1 = pack(ids[0])
        val good2 = pack(ids[1])
        val bad = pack(ids[2])
        var pairCount = 0
        var themesCount = 0
        var badDownloads = 0
        val secrets = ArrayList<String>()
        TestServer { request ->
            val auth = request.headers["authorization"].orEmpty().removePrefix("Bearer ")
            when {
                request.method == "POST" && request.path == "/v1/pair" -> {
                    secrets += auth
                    pairCount++
                    json(200, """{"status":"waiting","code":"PREVIEW$pairCount","expiresIn":900}""")
                }
                request.path.startsWith("/v1/themes?app=") -> {
                    themesCount++
                    when (themesCount) {
                        1 -> json(202, "")
                        else -> json(200, themesJson("a***@g***.com", ids))
                    }
                }
                request.path == "/v1/themes/${ids[0]}/1" -> Reply(200, body = good1)
                request.path == "/v1/themes/${ids[1]}/1" -> Reply(200, body = good2)
                request.path == "/v1/themes/${ids[2]}/1" -> {
                    badDownloads++
                    if (badDownloads == 1) json(404, "{}") else Reply(200, body = bad)
                }
                else -> json(404, "{}")
            }
        }.use { server ->
            withHome {
                premiumTestUrl = server.base
                premiumTestKeys = keyText
                parts.main { parts.home.openPremiumPage() }
                val code = "PREVIEW1"
                await("The pairing screen did not show the code") {
                    premiumPage != null && hasText(premiumPage, code)
                }
                await("The page did not show the partial result") {
                    hasText(premiumPage, context.getString(R.string.premium_installed, 2, 3) + " " +
                        context.getString(R.string.setup_try_again) + ".")
                }
                check(File(ThemeAssets.folder(context), ids[0]).isDirectory) { "First theme is not installed" }
                check(File(ThemeAssets.folder(context), ids[1]).isDirectory) { "Second theme is not installed" }
                check(!File(ThemeAssets.folder(context), ids[2]).exists()) { "The failed theme was installed" }
                check(secrets.isNotEmpty()) { "The server never saw the TV secret" }
                val firstSecret = secrets.first()
                val stored = TvSecret.read(context)
                check(stored.state == SECRET_FOUND && stored.secret == firstSecret) { "The secret is not stored encrypted" }
                val bytes = TvSecret.file(context).readBytes()
                check((bytes[0].toInt() and 0xff) == SECRET_KIND_ENCRYPTED) { "The secret file is not encrypted: kind ${bytes[0]}" }
                check(!String(bytes, Charsets.ISO_8859_1).contains(firstSecret)) { "The encrypted file holds the plain secret" }

                parts.main {
                    val retry = checkNotNull(button(premiumPage, context.getString(R.string.setup_try_again))) { "No Try again button" }
                    retry.performClick()
                }
                await("The retry did not install all themes") {
                    hasText(premiumPage, context.getString(R.string.premium_installed, 3, 3))
                }
                await("No Choose a theme button") {
                    button(premiumPage, context.getString(R.string.premium_choose_theme)) != null
                }
                check(button(premiumPage, context.getString(R.string.premium_check_themes)) != null) { "No Check for new themes button" }
                parts.main {
                    checkNotNull(button(premiumPage, context.getString(R.string.premium_choose_theme))).performClick()
                }
                await("The Themes page did not reopen") { themesPage != null && premiumPage == null }
                await("The Themes page does not list the installed themes") {
                    val found = HashSet<String>()
                    fun walk(v: View) {
                        if (v is ImageView && v.isFocusable && v.contentDescription != null) {
                            (v.parent as? View)?.tag?.toString()?.let(found::add)
                        }
                        if (v is ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))
                    }
                    themesPage?.window?.decorView?.let(::walk)
                    found.containsAll(ids)
                }
            }
        }
    }

    private fun rekey() {
        val secrets = Collections.synchronizedList(ArrayList<String>())
        var themesCalls = 0
        var pairs = 0
        TestServer { request ->
            val auth = request.headers["authorization"].orEmpty().removePrefix("Bearer ")
            when {
                request.method == "POST" && request.path == "/v1/pair" -> {
                    secrets += auth
                    pairs++
                    json(200, """{"status":"waiting","code":"REKEY$pairs","expiresIn":900}""")
                }
                request.path.startsWith("/v1/themes?app=") -> {
                    themesCalls++
                    if (themesCalls == 1) json(401, "{}") else json(202, "")
                }
                else -> json(404, "{}")
            }
        }.use { server ->
            withHome {
                premiumTestUrl = server.base
                premiumTestKeys = keyText
                parts.main { parts.home.openPremiumPage() }
                await("A 401 did not make a new secret and pair again", timeoutMs = 10_000) { secrets.size >= 2 }
                check(secrets[0] != secrets[1]) { "The secret did not change after 401" }
                check(TvSecret.read(context).let { it.state == SECRET_FOUND && it.secret == secrets[1] }) { "The new secret is not stored" }
                await("The new pairing code is not on the page") { hasText(premiumPage, "REKEY2") }
            }
        }
    }

    private fun secretFiles() {
        TvSecret.delete(context)
        val encrypted = newSecret()
        check(TvSecret.store(context, encrypted)) { "Storing the encrypted secret failed" }
        val file = TvSecret.file(context)
        check(file.isFile) { "The secret file is missing" }
        val bytes = file.readBytes()
        check((bytes[0].toInt() and 0xff) == SECRET_KIND_ENCRYPTED) { "Not encrypted: ${bytes[0]}" }
        check(!String(bytes, Charsets.ISO_8859_1).contains(encrypted)) { "The plain secret is in the encrypted file" }
        check(TvSecret.read(context).let { it.state == SECRET_FOUND && it.secret == encrypted }) { "The encrypted secret did not read back" }
        check(String(bytes, Charsets.ISO_8859_1) == String(file.readBytes(), Charsets.ISO_8859_1)) { "The file changed on read" }
        val plain = newSecret()
        check(TvSecret.store(context, plain, allowKeystore = false)) { "Storing the plain secret failed" }
        val plainBytes = file.readBytes()
        check((plainBytes[0].toInt() and 0xff) == SECRET_KIND_PLAIN) { "The fallback is not plain: ${plainBytes[0]}" }
        check(TvSecret.read(context).let { it.state == SECRET_FOUND && it.secret == plain }) { "The plain secret did not read back" }
        file.writeBytes(byteArrayOf(42, 1, 2))
        check(TvSecret.read(context).state == SECRET_MISSING) { "An unknown file was kept" }
        check(!file.exists()) { "An unknown file was not deleted" }
        TvSecret.delete(context)
    }

}

private fun readHttpLine(input: BufferedInputStream): String? {
    val out = ByteArrayOutputStream()
    while (true) {
        val c = input.read()
        if (c < 0) return if (out.size() == 0) null else out.toString(Charsets.ISO_8859_1.name())
        if (c == '\n'.code) return out.toString(Charsets.ISO_8859_1.name()).trimEnd('\r')
        out.write(c)
    }
}
