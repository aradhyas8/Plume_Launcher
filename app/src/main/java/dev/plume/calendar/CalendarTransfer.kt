package dev.plume.calendar

import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.URLDecoder
import java.security.SecureRandom
import java.util.Base64

/**
 * One-use local HTTP form on the TV (open for 5 minutes or until the user leaves the QR screen)
 * to paste one or more Google Calendar secret iCal (.ics) URLs from a phone or laptop on the same Wi-Fi.
 */
internal class CalendarTransfer(address: InetAddress, private val existing: List<String>, private val receive: (List<String>) -> Unit) {
    private val token = Base64.getUrlEncoder().withoutPadding().encodeToString(ByteArray(16).also(SecureRandom()::nextBytes))
    private val server = ServerSocket(0, 2, address)
    private val host = "${address.hostAddress}:${server.localPort}"
    val url = "http://$host/$token"

    init {
        Thread(::serve, "calendar-url-transfer").start()
    }

    fun stop() = runCatching { server.close() }

    private fun serve() {
        val expires = System.nanoTime() + 300_000_000_000L
        server.use {
            while (!it.isClosed) {
                val remaining = (expires - System.nanoTime()) / 1_000_000
                if (remaining <= 0) return
                val client = try {
                    it.soTimeout = remaining.toInt()
                    it.accept()
                } catch (_: IOException) {
                    return
                }
                try {
                    client.use { s ->
                        s.soTimeout = minOf(5_000, remaining.toInt())
                        handle(s.getInputStream().buffered(), s.getOutputStream(), expires)
                    }
                } catch (_: IOException) {
                }
            }
        }
    }

    private fun handle(input: InputStream, output: OutputStream, expires: Long) {
        val request = readLine(input) ?: return
        val headers = mutableMapOf<String, String>()
        var complete = false
        repeat(24) {
            if (!complete) {
                val line = readLine(input) ?: return
                if (line.isEmpty()) complete = true
                else headers[line.substringBefore(':').lowercase()] = line.substringAfter(':').trim()
            }
        }
        if (!complete || headers["host"] != host) return
        when (request) {
            "GET /$token HTTP/1.1" -> reply(output, "200 OK", "Google Calendar", formHtml())
            "POST /$token HTTP/1.1" -> {
                val len = headers["content-length"]?.toIntOrNull() ?: -1
                val validForm = headers["origin"] == "http://$host" && len in 1..16384 &&
                    headers["content-type"]?.startsWith("application/x-www-form-urlencoded") == true
                val body = if (validForm) {
                    val buf = ByteArray(len)
                    var read = 0
                    while (read < len) {
                        val n = input.read(buf, read, len - read)
                        if (n <= 0) break
                        read += n
                    }
                    buf.decodeToString(0, read)
                } else ""
                val raw = body.split('&').firstOrNull { it.startsWith("urls=") }?.removePrefix("urls=")
                    ?.let { runCatching { URLDecoder.decode(it, "UTF-8") }.getOrNull() }
                val urls = raw?.lines()?.map { it.trim() }?.filter { CalendarStore.isValidIcsUrl(it) }?.distinct().orEmpty()
                if (urls.isEmpty() || server.isClosed || System.nanoTime() >= expires) {
                    return reply(output, "400 Bad Request", "Invalid link",
                        """<p>Paste a valid Google Calendar secret iCal URL starting with <code>https://</code>.</p><a href="/$token">Back to the form</a>""")
                }
                stop()
                receive(urls)
                reply(output, "200 OK", "Calendar connected", "<p>Saved ${urls.size} calendar link${if (urls.size == 1) "" else "s"}. You can close this tab and check your TV.</p>")
            }
            else -> reply(output, "404 Not Found", "Code unavailable", "<p>Scan the code on the TV.</p>")
        }
    }

    private fun formHtml(): String {
        val prefill = existing.joinToString("\n").replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
        return """
            <p>In Google Calendar on the web: <strong>Settings → your calendar → Integrate calendar → Secret address in iCal format</strong>.</p>
            <form method="post">
              <label for="urls">Secret iCal (.ics) URL(s), one per line</label>
              <textarea id="urls" name="urls" rows="4" required placeholder="https://calendar.google.com/calendar/ical/.../basic.ics" autocomplete="off" autocapitalize="none" spellcheck="false">$prefill</textarea>
              <button>Send to TV</button>
            </form>
            <p class="connection">Use trusted Wi-Fi. The link goes straight to your TV and nowhere else.</p>
        """
    }

    private fun readLine(input: InputStream): String? {
        val line = StringBuilder()
        repeat(1024) {
            when (val c = input.read()) {
                -1 -> return null
                '\n'.code -> return line.toString().trimEnd('\r')
                else -> line.append(c.toChar())
            }
        }
        return null
    }

    private fun reply(out: OutputStream, status: String, title: String, body: String) {
        val bytes = """
            <!doctype html>
            <html lang="en">
            <meta charset="utf-8">
            <meta name="viewport" content="width=device-width, initial-scale=1">
            <title>$title · Plume</title>
            <style>$STYLE</style>
            <main>
              <p class="brand">Plume</p>
              <h1>$title</h1>
              $body
            </main>
            </html>
        """.encodeToByteArray()
        out.write(("HTTP/1.1 $status\r\nContent-Type: text/html; charset=utf-8\r\nCache-Control: no-store\r\n" +
            "Referrer-Policy: same-origin\r\nContent-Security-Policy: default-src 'none'; style-src 'unsafe-inline'; form-action 'self'; frame-ancestors 'none'\r\n" +
            "Content-Length: ${bytes.size}\r\nConnection: close\r\n\r\n").encodeToByteArray())
        out.write(bytes)
        out.flush()
    }

    private companion object {
        const val STYLE = """
            :root {
              color-scheme: light dark;
              font: 16px/1.5 system-ui, sans-serif;
              --ground: #e5effb; --halo: #bcd7f3; --ink: #0d2540; --muted: #37516a;
              --glass: rgba(250, 253, 255, .85); --line: #afc1d5; --field: #f6faff;
              --button: #0d2540; --button-ink: #fff;
            }
            @media (prefers-color-scheme: dark) {
              :root {
                --ground: #0f1c33; --halo: #304d6c; --ink: #f4f8ff; --muted: #c0cede;
                --glass: rgba(24, 40, 62, .9); --line: #637b96; --field: #192b43;
                --button: #f4f8ff; --button-ink: #0d2540;
              }
            }
            * { box-sizing: border-box; }
            body {
              margin: 0; min-height: 100svh; padding: 24px 16px; display: grid; place-items: center;
              background: radial-gradient(ellipse at 28% 12%, var(--halo), transparent 72%), var(--ground); color: var(--ink);
            }
            main {
              width: min(100%, 440px); padding: 28px; border: 1px solid var(--line); border-radius: 26px;
              background: var(--glass); box-shadow: 0 22px 50px -20px rgba(8, 22, 40, .4); backdrop-filter: blur(20px);
            }
            h1 { margin: 8px 0 12px; font-size: 1.7rem; line-height: 1.15; letter-spacing: -.03em; }
            p { margin: 0 0 18px; color: var(--muted); }
            .brand, label { color: var(--ink); font-size: .875rem; font-weight: 650; display: block; margin-bottom: 6px; }
            .brand { margin-bottom: 16px; }
            textarea, button { width: 100%; padding: 12px 14px; font: inherit; }
            textarea { border: 1px solid var(--line); border-radius: 12px; background: var(--field); color: var(--ink); resize: vertical; }
            button {
              margin-top: 12px; min-height: 48px; border: 0; border-radius: 999px;
              background: var(--button); color: var(--button-ink); font-weight: 650; cursor: pointer;
            }
            .connection { margin: 16px 0 0; font-size: .8125rem; }
        """
    }
}
