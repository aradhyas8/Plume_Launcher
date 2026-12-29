package dev.plume.settings

import dev.plume.theme.PackageBuilder
import dev.plume.theme.ThemeFileTest
import dev.plume.theme.ThemePackage
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.Closeable
import java.io.File
import java.io.InputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.security.PrivateKey
import java.util.Base64
import java.util.Collections

class PremiumClientTest {
    @get:Rule val folder = TemporaryFolder()

    private val key = PackageBuilder.keys()
    private val app = 11
    private val vocab = ThemeFileTest.VOCAB

    private data class Request(val method: String, val path: String, val headers: Map<String, String>, val body: ByteArray)
    private data class Reply(
        val status: Int, val headers: Map<String, String> = emptyMap(), val body: ByteArray = ByteArray(0),
        val declaredLength: Int? = null,
    )

    private class Server(private val handler: (Request) -> Reply) : Closeable {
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
                        val parts = line.split(' ')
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
                        val request = Request(parts[0], parts.getOrElse(1) { "" }, headers, body)
                        requests += request
                        val reply = handler(request)
                        val out = s.getOutputStream()
                        val reason = when (reply.status) {
                            200 -> "OK"; 202 -> "Accepted"; 302 -> "Found"; 401 -> "Unauthorized"; 403 -> "Forbidden"
                            404 -> "Not Found"; 429 -> "Too Many Requests"; 503 -> "Service Unavailable"; else -> "Status"
                        }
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

    private fun <T> withServer(handler: (Request) -> Reply, body: (Server) -> T): T {
        Server(handler).use { server -> return body(server) }
    }

    private fun json(status: Int, text: String, headers: Map<String, String> = emptyMap()) =
        Reply(status, headers + ("Content-Type" to "application/json"), text.toByteArray())

    private fun themeJson(id: String) =
        """{"schema":1,"id":"$id","name":"Sample","layout":{"type":"column","children":[{"component":"apps","width":"fill"}]}}""".toByteArray()

    private fun pack(id: String, release: Int, signing: PrivateKey = key.private): ByteArray =
        PackageBuilder.sign(PackageBuilder.zip(linkedMapOf(
            "manifest.json" to PackageBuilder.manifest(id, release.toString()),
            "theme.json" to themeJson(id),
            "bg.png" to "8x8".toByteArray(),
        )), signing)

    private fun size(stream: InputStream): Pair<Int, Int>? =
        Regex("(\\d+)x(\\d+)").matchEntire(stream.readBytes().toString(Charsets.ISO_8859_1))
            ?.let { it.groupValues[1].toInt() to it.groupValues[2].toInt() }

    @Test fun pairReadsEveryAnswer() {
        val secret = "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQ"
        withServer({ request ->
            val body = JSONObject(String(request.body, Charsets.UTF_8))
            assertEquals("POST", request.method)
            assertEquals("/v1/pair", request.path)
            assertEquals("Bearer $secret", request.headers["authorization"])
            assertEquals("TV", body.getString("model"))
            assertEquals(app, body.getInt("app"))
            json(200, """{"status":"waiting","code":"BCDF-GHJK","expiresIn":900}""")
        }) { server ->
            val waiting = pair(server.base, secret, "TV", app)
            assertTrue(waiting.waiting)
            assertEquals("BCDF-GHJK", waiting.code)
            assertEquals(900, waiting.expiresIn)
            assertEquals(FAIL_NONE, waiting.fail)
            assertEquals(1, server.requests.size)
        }
        withServer({ json(200, """{"status":"connected"}""") }) { server ->
            val answer = pair(server.base, secret, "TV", app)
            assertEquals(FAIL_NONE, answer.fail)
            assertFalse(answer.waiting)
        }
        withServer({ json(401, """{"error":"removed"}""") }) { server ->
            assertEquals(FAIL_UNAUTHORIZED, pair(server.base, secret, "TV", app).fail)
        }
        withServer({ json(429, """{"error":"slow"}""", mapOf("Retry-After" to "7")) }) { server ->
            val answer = pair(server.base, secret, "TV", app)
            assertEquals(FAIL_SERVER, answer.fail)
            assertEquals(7, answer.retryAfter)
        }
        withServer({ json(503, """{"error":"later"}""") }) { server ->
            assertEquals(FAIL_SERVER, pair(server.base, secret, "TV", app).fail)
        }
        withServer({ json(200, "{broken") }) { server ->
            assertEquals(FAIL_ANSWER, pair(server.base, secret, "TV", app).fail)
        }
    }

    @Test fun pairTruncatesTheModelAndCapsTheBody() {
        val longModel = "M".repeat(200)
        withServer({ request ->
            val body = JSONObject(String(request.body, Charsets.UTF_8))
            assertEquals(64, body.getString("model").length)
            assertTrue(request.body.size <= 1024)
            json(200, """{"status":"connected"}""")
        }) { server ->
            val answer = pair(server.base, "secret", longModel, app)
            assertEquals(FAIL_NONE, answer.fail)
            assertFalse(answer.waiting)
        }
    }

    @Test fun themesReadsEveryAnswer() {
        val secret = "secret"
        withServer({ request ->
            assertEquals("GET", request.method)
            assertEquals("/v1/themes?app=$app", request.path)
            assertEquals("Bearer $secret", request.headers["authorization"])
            json(202, "")
        }) { server ->
            val answer = themes(server.base, secret, app)
            assertTrue(answer.waiting)
            assertEquals(FAIL_NONE, answer.fail)
        }
        withServer({
            json(200, """{"owner":"a***@g***.com","themes":[{"id":"one","release":2,"size":10},{"id":"two","release":3}],"needsUpdate":false}""")
        }) { server ->
            val answer = themes(server.base, secret, app)
            assertEquals(FAIL_NONE, answer.fail)
            assertFalse(answer.waiting)
            assertEquals("a***@g***.com", answer.owner)
            assertEquals(listOf("one" to 2, "two" to 3), answer.themes!!.map { it.id to it.release })
            assertFalse(answer.needsUpdate)
        }
        withServer({
            json(200, """{"owner":null,"themes":[],"needsUpdate":true}""")
        }) { server ->
            val answer = themes(server.base, secret, app)
            assertEquals(FAIL_NONE, answer.fail)
            assertNull(answer.owner)
            assertTrue(answer.needsUpdate)
            assertTrue(answer.themes!!.isEmpty())
        }
        withServer({ json(401, "{}") }) { server ->
            assertEquals(FAIL_UNAUTHORIZED, themes(server.base, secret, app).fail)
        }
        withServer({ json(403, "{}") }) { server ->
            assertEquals(FAIL_NO_PREMIUM, themes(server.base, secret, app).fail)
        }
        withServer({ json(429, "{}", mapOf("Retry-After" to "12")) }) { server ->
            val answer = themes(server.base, secret, app)
            assertEquals(FAIL_SERVER, answer.fail)
            assertEquals(12, answer.retryAfter)
        }
        withServer({ json(503, "{}") }) { server ->
            assertEquals(FAIL_SERVER, themes(server.base, secret, app).fail)
        }
        withServer({ json(200, "{") }) { server ->
            assertEquals(FAIL_ANSWER, themes(server.base, secret, app).fail)
        }
        withServer({ json(200, " ".repeat(PREMIUM_JSON_CAP + 1)) }) { server ->
            assertEquals(FAIL_ANSWER, themes(server.base, secret, app).fail)
        }
    }

    @Test fun themesRefusesBadIdsAndReleasesAndDoesNotFollowRedirects() {
        withServer({ json(200, """{"owner":null,"themes":[{"id":"../evil","release":1}],"needsUpdate":false}""") }) { server ->
            assertEquals(FAIL_ANSWER, themes(server.base, "secret", app).fail)
            assertEquals(1, server.requests.size)
        }
        withServer({ json(200, """{"owner":null,"themes":[{"id":"good","release":0}],"needsUpdate":false}""") }) { server ->
            assertEquals(FAIL_ANSWER, themes(server.base, "secret", app).fail)
        }
        withServer({ json(200, """{"owner":null,"themes":[{"id":"good","release":4294967297}],"needsUpdate":false}""") }) { server ->
            assertEquals(FAIL_ANSWER, themes(server.base, "secret", app).fail)
        }
        withServer({ request ->
            if (request.path == "/v1/themes?app=$app") Reply(302, mapOf("Location" to "/somewhere"))
            else json(200, "{}")
        }) { server ->
            assertEquals(FAIL_SERVER, themes(server.base, "secret", app).fail)
            assertEquals(1, server.requests.size)
            assertEquals("/v1/themes?app=$app", server.requests[0].path)
        }
        withServer({ request ->
            if (request.path.startsWith("/v1/themes/bad")) Reply(302, mapOf("Location" to "/v1/themes/good/1"))
            else json(200, "{}")
        }) { server ->
            assertEquals(FAIL_ANSWER, downloadTheme(server.base, "secret", "../evil", 1) { }.fail)
            assertTrue(server.requests.isEmpty())
            assertEquals(FAIL_ANSWER, downloadTheme(server.base, "secret", "good", 0) { }.fail)
            assertTrue(server.requests.isEmpty())
            assertEquals(FAIL_SERVER, downloadTheme(server.base, "secret", "bad", 1) { }.fail)
            assertEquals(1, server.requests.size)
        }
    }

    @Test fun downloadReadsEveryAnswer() {
        withServer({ json(200, "package bytes") }) { server ->
            var seen = ""
            val answer = downloadTheme(server.base, "secret", "good", 2) { seen = it.readBytes().decodeToString(); seen }
            assertEquals(FAIL_NONE, answer.fail)
            assertEquals("package bytes", answer.value)
            assertEquals("package bytes", seen)
            assertEquals("/v1/themes/good/2", server.requests[0].path)
        }
        for ((status, fail) in listOf(401 to FAIL_UNAUTHORIZED, 403 to FAIL_NO_PREMIUM, 404 to FAIL_NOT_FOUND, 503 to FAIL_SERVER)) {
            withServer({ Reply(status, body = "{}".toByteArray()) }) { server ->
                assertEquals(fail, downloadTheme(server.base, "secret", "good", 1) { }.fail)
            }
        }
        withServer({ Reply(429, mapOf("Retry-After" to "3"), "{}".toByteArray()) }) { server ->
            val answer = downloadTheme(server.base, "secret", "good", 1) { }
            assertEquals(FAIL_SERVER, answer.fail)
            assertEquals(3, answer.retryAfter)
        }
    }

    @Test fun aDownloadCutOffFails() {
        val bytes = pack("good", 1)
        withServer({ Reply(200, body = bytes.copyOf(24), declaredLength = bytes.size) }) { server ->
            val answer = downloadTheme(server.base, "secret", "good", 1) { input ->
                ThemePackage.install(input, folder.newFolder(), listOf(key.public), emptySet(), app, vocab, { emptyMap() }, ::size)
            }
            assertTrue(answer.fail != FAIL_NONE)
        }
    }

    @Test fun oneBadThemeDoesNotStopTheGoodOnes() {
        val root = folder.newFolder("themes")
        val good1 = pack("good1", 1)
        val good2 = pack("good2", 1)
        val cut = pack("cut", 1)
        withServer({ request ->
            when (request.path) {
                "/v1/themes/good1/1" -> Reply(200, body = good1)
                "/v1/themes/bad/1" -> json(404, "{}")
                "/v1/themes/good2/1" -> Reply(200, body = good2)
                "/v1/themes/cut/1" -> Reply(200, body = cut.copyOf(20), declaredLength = cut.size)
                else -> json(404, "{}")
            }
        }) { server ->
            val themes = listOf(PremiumTheme("good1", 1), PremiumTheme("bad", 1), PremiumTheme("good2", 1), PremiumTheme("cut", 1))
            val progress = ArrayList<Pair<Int, Int>>()
            val summary = installThemes(
                server.base, "secret", themes, root, listOf(key.public), emptySet(), app, vocab,
                { emptyMap() }, ::size, progress = { i, total -> progress += i to total },
            )
            assertEquals(4, summary.pending)
            assertEquals(2, summary.installed)
            assertEquals(2, summary.failed)
            assertEquals(listOf(1 to 4, 2 to 4, 3 to 4, 4 to 4), progress)
            assertNotNull(ThemePackage.installed(File(root, "good1"), app))
            assertNotNull(ThemePackage.installed(File(root, "good2"), app))
            assertFalse(File(root, "bad/1.zip").exists())
            assertFalse(File(root, "cut/1.zip").exists())
        }
    }

    @Test fun installedAndBadReleasesAreSkippedAndUnreadableFilesAreNot() {
        val root = folder.newFolder("themes")
        val there = File(root, "there").apply { mkdirs() }
        ThemePackage.install(pack("there", 1).inputStream(), root, listOf(key.public), emptySet(), app, vocab, { emptyMap() }, ::size)
        assertTrue(ThemePackage.skip(there, 1, app, vocab))
        val bad = File(root, "bad").apply { mkdirs() }
        File(bad, "1.zip").writeBytes(pack("bad", 1))
        File(bad, "1.bad").writeText("$app")
        assertTrue(ThemePackage.skip(bad, 1, app, vocab))
        val broken = File(root, "broken").apply { mkdirs() }
        File(broken, "1.zip").writeText("not a zip")
        assertFalse(ThemePackage.skip(broken, 1, app, vocab))
        val themes = listOf(PremiumTheme("there", 1), PremiumTheme("bad", 1), PremiumTheme("bad", 2), PremiumTheme("broken", 1))
        assertEquals(listOf("bad" to 2, "broken" to 1), missingThemes(themes, root, app, vocab).map { it.id to it.release })
        assertTrue(missingThemes(listOf(PremiumTheme("there", 1)), root, app, vocab).isEmpty())
    }

    @Test fun aPackageWithAnotherIdOrReleaseIsAnError() {
        val root = folder.newFolder("themes")
        withServer({ request ->
            when (request.path) {
                "/v1/themes/first/2" -> Reply(200, body = pack("other", 2))
                "/v1/themes/second/2" -> Reply(200, body = pack("second", 1))
                else -> json(404, "{}")
            }
        }) { server ->
            val summary = installThemes(
                server.base, "secret", listOf(PremiumTheme("first", 2), PremiumTheme("second", 2)), root,
                listOf(key.public), emptySet(), app, vocab, { emptyMap() }, ::size,
            )
            assertEquals(0, summary.installed)
            assertEquals(2, summary.failed)
        }
    }

    @Test fun secretFileFormatRoundTripsAndRefusesUnknownForms() {
        val secret = newSecret()
        assertEquals(43, secret.length)
        assertTrue(validSecret(secret))
        assertFalse(validSecret("short"))
        assertFalse(validSecret("!".repeat(43)))
        val plain = encodeSecretFile(SECRET_KIND_PLAIN, ByteArray(0), secret.toByteArray(Charsets.UTF_8))
        assertEquals(plain[0].toInt(), SECRET_KIND_PLAIN)
        val parsedPlain = parseSecretFile(plain)
        assertEquals(secret, String(parsedPlain.body, Charsets.UTF_8))
        assertEquals(0, parsedPlain.iv.size)
        val iv = ByteArray(SECRET_IV_LENGTH) { it.toByte() }
        val body = ByteArray(48) { (it * 7).toByte() }
        val encrypted = encodeSecretFile(SECRET_KIND_ENCRYPTED, iv, body)
        val parsedEncrypted = parseSecretFile(encrypted)
        assertEquals(SECRET_KIND_ENCRYPTED, parsedEncrypted.kind)
        assertEquals(iv.toList(), parsedEncrypted.iv.toList())
        assertEquals(body.toList(), parsedEncrypted.body.toList())
        assertThrows(IllegalArgumentException::class.java) { encodeSecretFile(9, ByteArray(0), ByteArray(0)) }
        assertThrows(IllegalArgumentException::class.java) { encodeSecretFile(SECRET_KIND_PLAIN, iv, body) }
        assertThrows(IllegalArgumentException::class.java) { parseSecretFile(ByteArray(0)) }
        assertThrows(IllegalArgumentException::class.java) { parseSecretFile(byteArrayOf(7, 1, 2)) }
        assertThrows(IllegalArgumentException::class.java) { parseSecretFile(byteArrayOf(SECRET_KIND_PLAIN.toByte())) }
        assertThrows(IllegalArgumentException::class.java) { parseSecretFile(byteArrayOf(SECRET_KIND_ENCRYPTED.toByte(), 1, 2)) }
    }

    @Test fun encodedKeysDecodeOnlyP256() {
        val encoded = Base64.getEncoder().encodeToString(key.public.encoded)
        assertEquals(1, parsePremiumKeys(encoded).size)
        assertEquals(0, parsePremiumKeys("not base64").size)
        assertEquals(1, parsePremiumKeys("$encoded, bad").size)
        assertEquals(2, parsePremiumKeys("$encoded,$encoded").size)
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
