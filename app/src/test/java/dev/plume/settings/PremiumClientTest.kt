package dev.plume.settings

import dev.plume.R
import dev.plume.TestServer
import dev.plume.TestServer.Reply
import dev.plume.theme.PackageBuilder
import dev.plume.theme.ThemeFileTest
import dev.plume.theme.ThemePackage
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.Base64
import javax.net.ssl.SSLHandshakeException

class PremiumClientTest {
    @get:Rule val folder = TemporaryFolder()

    private val key = PackageBuilder.keys()
    private val app = 11
    private val secret = newSecret()

    private fun <T> asked(reply: Reply, ask: PremiumClient.() -> T): T = TestServer { reply }.use { PremiumClient(it.base, secret, app).ask() }

    private fun refused(reply: Reply, ask: PremiumClient.() -> Any?): PremiumException =
        assertThrows(PremiumException::class.java) { asked(reply, ask) }

    private fun pack(id: String, release: Int) = PackageBuilder.sign(PackageBuilder.zip(linkedMapOf(
        "manifest.json" to PackageBuilder.manifest(id, "$release"),
        "theme.json" to """{"schema":1,"id":"$id","name":"Sample","layout":{"type":"column","children":[{"component":"apps","width":"fill"}]}}""".toByteArray(),
    )), key.private)

    private fun PremiumClient.install(root: File, vararg themes: Pair<String, Int>, stopped: () -> Boolean = { false }, isFull: (IOException) -> Boolean = { false }): Pair<Int, List<Int>> {
        val steps = ArrayList<Int>()
        val done = install(themes.map { PremiumClient.Theme(it.first, it.second) }, stopped, isFull, { steps += it }) { theme, input ->
            ThemePackage.install(input, root, listOf(key.public), emptySet(), app, ThemeFileTest.VOCAB, { emptyMap() }, { 8 to 8 }, expected = theme.id to theme.release)
        }
        return done to steps
    }

    @Test fun aSilentServerIsNotAMissingInternet() {
        for (e in listOf(ConnectException(), SocketTimeoutException(), UnknownHostException())) {
            assertEquals(R.string.premium_server_problem, premiumError(e, online = true))
            assertEquals(R.string.premium_no_internet, premiumError(e, online = false))
        }
        assertEquals(R.string.premium_no_internet, premiumError(SSLHandshakeException("date"), online = true))
        assertEquals(R.string.premium_no_premium, premiumError(PremiumException(403), online = false))
        assertEquals(R.string.premium_server_problem, premiumError(PremiumException(500), online = false))
    }

    @Test fun pairSendsTheTvAndReadsTheCode() {
        TestServer { Reply(200, """{"status":"waiting","code":"BCDF-GHJK","expiresIn":900}""") }.use { server ->
            val code = PremiumClient(server.base, secret, app).pair("M".repeat(200))!!
            assertEquals("BCDF-GHJK", code.text)
            assertEquals(900, code.seconds)
            val request = server.requests.single()
            assertEquals("POST /v1/pair", "${request.method} ${request.path}")
            assertEquals("Bearer $secret", request.headers["authorization"])
            val body = JSONObject(String(request.body))
            assertEquals(64, body.getString("model").length)
            assertEquals(app, body.getInt("app"))
        }
        assertNull(asked(Reply(200, """{"status":"connected"}""")) { pair("TV") })
        assertEquals(401, refused(Reply(401, "{}")) { pair("TV") }.status)
    }

    @Test fun themesReadsTheList() {
        TestServer { Reply(200, """{"owner":"a***@g***.com","themes":[{"id":"one","release":2,"size":10},{"id":"two","release":3}],"needsUpdate":true}""") }.use { server ->
            val answer = PremiumClient(server.base, secret, app).themes()!!
            assertEquals("a***@g***.com", answer.owner)
            assertEquals(listOf("one" to 2, "two" to 3), answer.list.map { it.id to it.release })
            assertTrue(answer.needsUpdate)
            assertEquals("GET /v1/themes?app=$app", server.requests.single().run { "$method $path" })
        }
        val empty = asked(Reply(200, """{"owner":null,"themes":[],"needsUpdate":false}""")) { themes() }!!
        assertNull(empty.owner)
        assertTrue(empty.list.isEmpty())
        assertNull(asked(Reply(202, """{"status":"waiting"}""")) { themes() })
    }

    @Test fun everyOtherAnswerIsAFailure() {
        assertEquals(12, refused(Reply(429, "{}", "Retry-After" to "12")) { themes() }.retryAfter)
        for (status in listOf(401, 403, 404, 500, 503)) assertEquals(status, refused(Reply(status, "{}")) { themes() }.status)
        for (broken in listOf("{", "[]", "", "{}", """{"owner":null,"themes":[{"id":"../evil","release":1}],"needsUpdate":false}""", " ".repeat(PremiumClient.MAX_ANSWER)))
            refused(Reply(200, broken)) { themes() }
        for (broken in listOf("{", "{}", """{"status":"waiting"}""", """{"status":"waiting","code":"${"A".repeat(200)}","expiresIn":900}""")) refused(Reply(200, broken)) { pair("TV") }
        val gone = TestServer { Reply(200) }.apply { close() }
        assertFalse(assertThrows(IOException::class.java) { PremiumClient(gone.base, secret, app).themes() } is PremiumException)
    }

    @Test fun theSecretDoesNotFollowARedirect() {
        TestServer { Reply(302, "", "Location" to "/elsewhere") }.use { server ->
            assertThrows(PremiumException::class.java) { PremiumClient(server.base, secret, app).themes() }
            assertEquals(1, server.requests.size)
        }
    }

    @Test fun oneBadThemeDoesNotStopTheOthers() {
        val root = folder.newFolder("themes")
        TestServer { request ->
            when (request.path) {
                "/v1/themes/good/1" -> Reply(200, pack("good", 1))
                "/v1/themes/cut/1" -> pack("cut", 1).let { Reply(200, it.copyOf(it.size - 20), declaredLength = it.size) }
                "/v1/themes/fake/1" -> Reply(200, "not a package")
                "/v1/themes/other/2" -> Reply(200, pack("other", 1)) // another release than the list said
                "/v1/themes/swap/1" -> Reply(200, pack("stranger", 1)) // another theme than the list said
                "/v1/themes/last/3" -> Reply(200, pack("last", 3))
                else -> Reply(404, "{}")
            }
        }.use { server ->
            val (done, steps) = PremiumClient(server.base, secret, app).install(root, "good" to 1, "cut" to 1, "gone" to 1, "fake" to 1, "other" to 2, "swap" to 1, "last" to 3)
            assertEquals(2, done)
            assertEquals((1..7).toList(), steps)
            for ((id, there) in mapOf("good" to true, "cut" to false, "fake" to false, "last" to true, "other" to false, "swap" to false, "stranger" to false)) assertEquals(id, there, ThemePackage.installed(File(root, id), app) != null)
        }
    }

    @Test fun aRefusedTvAFullStorageAndAClosedPageStopTheDownloads() {
        val root = folder.newFolder("themes")
        for (status in listOf(401, 403, 429)) TestServer { Reply(status, "{}") }.use { server ->
            assertEquals(status, assertThrows(PremiumException::class.java) { PremiumClient(server.base, secret, app).install(root, "a" to 1, "b" to 1) }.status)
            assertEquals(1, server.requests.size)
        }
        TestServer { Reply(503, "{}") }.use { server ->
            assertThrows(IOException::class.java) { PremiumClient(server.base, secret, app).install(root, "a" to 1, "b" to 1, isFull = { true }) }
            assertEquals(1, server.requests.size)
            assertEquals(0 to emptyList<Int>(), PremiumClient(server.base, secret, app).install(root, "a" to 1, stopped = { true }))
        }
    }

    @Test fun closingThePageDuringADownloadInstallsNothing() {
        val root = folder.newFolder("themes")
        TestServer { Reply(200, pack("a", 1)) }.use { server ->
            val (done, _) = PremiumClient(server.base, secret, app).install(root, "a" to 1, "b" to 1, stopped = { server.requests.isNotEmpty() })
            assertEquals(0, done)
            assertEquals(1, server.requests.size)
            assertNull(ThemePackage.installed(File(root, "a"), app))
        }
    }

    @Test fun aClosedPageAsksNothingMore() {
        TestServer { Reply(200, "{}") }.use { server ->
            Thread.currentThread().interrupt() // as closing the page does
            try {
                assertThrows(InterruptedException::class.java) { PremiumClient(server.base, secret, app).pair("TV") }
            } finally {
                Thread.interrupted()
            }
            assertTrue(server.requests.isEmpty())
        }
    }

    @Test fun onlyANewerReleaseIsDownloaded() {
        val root = folder.newFolder("themes")
        fun skip(id: String, release: Int) = ThemePackage.skip(File(root, id), release, app, ThemeFileTest.VOCAB)
        fun put(id: String, release: Int) = File(root, "$id/$release.zip").apply { parentFile!!.mkdirs() }.writeBytes(PackageBuilder.zip(linkedMapOf(
            "theme.json" to """{"schema":1,"id":"$id","name":"Sample","layout":{"type":"column","children":[{"component":"apps","width":"fill"}]}}""".toByteArray())))
        assertFalse(skip("none", 1))
        put("there", 2)
        assertEquals(listOf(true, true, false), listOf(1, 2, 3).map { skip("there", it) })
        put("failed", 1); put("failed", 3)
        File(root, "failed/3.bad").writeText("$app") // install() takes nothing up to the failed one
        assertEquals(listOf(true, true, true, false), listOf(1, 2, 3, 4).map { skip("failed", it) })
        File(root, "broken").mkdirs()
        File(root, "broken/2.zip").writeText("not a zip")
        assertFalse(skip("broken", 2))
        assertFalse(skip("broken", 1))
    }

    @Test fun aSecretIs32BytesInTheFormTheServerWants() {
        assertTrue(secret, Regex("[A-Za-z0-9_-]{43}").matches(secret))
        assertEquals(32, Base64.getUrlDecoder().decode(secret).size)
        assertFalse(secret == newSecret())
    }

    @Test fun keysAreReadAndABrokenOneIsNotLeftOut() {
        val text = Base64.getEncoder().encodeToString(key.public.encoded)
        assertEquals(listOf(key.public, key.public), parseKeys("$text, $text"))
        assertTrue(parseKeys("").isEmpty())
        assertThrows(Exception::class.java) { parseKeys("$text,bad") }
    }
}
