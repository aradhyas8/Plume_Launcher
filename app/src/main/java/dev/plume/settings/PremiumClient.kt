package dev.plume.settings

import dev.plume.theme.ThemeException
import dev.plume.theme.ThemeFile
import dev.plume.theme.ThemeManifest
import org.json.JSONException
import org.json.JSONObject
import java.io.FilterInputStream
import java.io.IOException
import java.io.InputStream
import java.io.InterruptedIOException
import java.net.HttpURLConnection
import java.net.URL

/** The server refused with [status], or sent an answer Plume cannot read. [retryAfter] is in seconds, 0 when it named none. */
internal class PremiumException(val status: Int, val retryAfter: Int = 0) : IOException("The Premium server answered $status")

/** The calls to the Premium server at [url], as the TV that holds [secret]. A failure is an IOException. Never on the UI thread. */
internal class PremiumClient(private val url: String, private val secret: String, private val app: Int) {
    class Code(val text: String, val seconds: Int)
    class Theme(val id: String, val release: Int)
    class Themes(val owner: String?, val list: List<Theme>, val needsUpdate: Boolean)

    /** A new code to connect this TV with; null when it is connected already. */
    fun pair(model: String): Code? =
        call("pair", JSONObject().put("model", model.take(64)).put("app", app)) { status, input ->
            val answer = json(status, input)
            if (answer.getString("status") == "connected") null
            else Code(answer.getString("code"), answer.getInt("expiresIn")).also { if (it.text.length > 16) throw PremiumException(status) } // it must fit the QR code
        }

    /** The themes this TV may have; null while nobody has connected it. */
    fun themes(): Themes? = call("themes?app=$app") { status, input ->
        if (status == 202) return@call null
        val answer = json(status, input)
        val list = answer.getJSONArray("themes")
        Themes(
            if (answer.isNull("owner")) null else answer.getString("owner"),
            List(list.length()) { i ->
                // The id becomes a path, here and on the server.
                list.getJSONObject(i).run { Theme(getString("id"), getInt("release")) }.also { if (!ThemeFile.ID.matches(it.id)) throw PremiumException(status) }
            },
            answer.getBoolean("needsUpdate"),
        )
    }

    /**
     * Downloads each of [themes] into [install] and gives how many went in. One that fails does not stop the others, but a full
     * storage ([isFull]) does, and so does a server that no longer accepts this TV or wants fewer calls. [stopped] also ends a download halfway.
     */
    fun install(
        themes: List<Theme>, stopped: () -> Boolean, isFull: (IOException) -> Boolean, progress: (Int) -> Unit,
        install: (InputStream) -> ThemeManifest,
    ): Int {
        var done = 0
        for ((i, theme) in themes.withIndex()) {
            if (stopped()) break
            progress(i + 1)
            try {
                val got = call("themes/${theme.id}/${theme.release}") { _, input ->
                    install(object : FilterInputStream(input) {
                        override fun read(b: ByteArray, off: Int, len: Int): Int =
                            super.read(b, off, len).also { if (stopped()) throw InterruptedIOException() }
                    })
                }
                if (got.id == theme.id && got.release == theme.release) done++
            } catch (e: ThemeException) { // Plume refuses the package
            } catch (e: IOException) {
                if (isFull(e) || e is PremiumException && (e.status == 401 || e.status == 403 || e.status == 429)) throw e
            }
        }
        return done
    }

    private fun <T> call(path: String, body: JSONObject? = null, read: (Int, InputStream) -> T): T {
        Thread.sleep(0) // ends here with InterruptedException when the page has closed
        val conn = URL("$url/v1/$path").openConnection() as HttpURLConnection
        try {
            conn.instanceFollowRedirects = false // the secret goes to this server only
            conn.connectTimeout = 10_000
            conn.readTimeout = 10_000
            conn.setRequestProperty("Authorization", "Bearer $secret")
            if (body != null) {
                conn.doOutput = true // makes it a POST
                conn.setRequestProperty("Content-Type", "application/json")
                conn.outputStream.use { it.write(body.toString().toByteArray()) }
            }
            val status = conn.responseCode
            if (status != 200 && status != 202) throw PremiumException(status, conn.getHeaderFieldInt("Retry-After", 0))
            return conn.inputStream.use { read(status, it) }
        } catch (e: JSONException) {
            throw PremiumException(200)
        } finally {
            conn.disconnect()
        }
    }

    private fun json(status: Int, input: InputStream): JSONObject {
        val bytes = ByteArray(MAX_ANSWER)
        var got = 0
        while (true) {
            val n = input.read(bytes, got, bytes.size - got)
            if (n < 0) break
            got += n
            if (got == bytes.size) throw PremiumException(status)
        }
        return JSONObject(String(bytes, 0, got))
    }

    companion object {
        const val MAX_ANSWER = 64 * 1024
    }
}
