package dev.plume

import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.Closeable
import java.net.InetAddress
import java.net.ServerSocket
import java.util.Collections

/** A small HTTP server on this machine, for the tests of what Plume asks a server. One request at a time. */
internal class TestServer(private val handler: (Request) -> Reply) : Closeable {
    class Request(val method: String, val path: String, val headers: Map<String, String>, val body: ByteArray)

    /** [declaredLength] other than the size of [body] makes a download that is cut off. */
    class Reply(val status: Int, val body: ByteArray = ByteArray(0), val headers: Map<String, String> = emptyMap(), val declaredLength: Int = body.size) {
        constructor(status: Int, body: String, vararg headers: Pair<String, String>) : this(status, body.toByteArray(), headers.toMap())
    }

    val requests: MutableList<Request> = Collections.synchronizedList(ArrayList())
    private val socket = ServerSocket(0, 50, InetAddress.getByName("127.0.0.1"))
    val base = "http://127.0.0.1:${socket.localPort}"

    init {
        Thread {
            while (!socket.isClosed) try {
                socket.accept().use { client ->
                    val input = BufferedInputStream(client.getInputStream())
                    val (method, path) = line(input).split(' ')
                    val headers = generateSequence { line(input).ifEmpty { null } }.associate { it.substringBefore(':').lowercase() to it.substringAfter(':').trim() }
                    val body = ByteArray(headers["content-length"]?.toInt() ?: 0) { input.read().toByte() }
                    val request = Request(method, path, headers, body).also { requests += it }
                    val reply = handler(request)
                    client.getOutputStream().run {
                        val head = reply.headers + ("Content-Length" to "${reply.declaredLength}") + ("Connection" to "close")
                        write("HTTP/1.1 ${reply.status} Status\r\n${head.entries.joinToString("") { "${it.key}: ${it.value}\r\n" }}\r\n".toByteArray())
                        write(reply.body)
                        flush()
                    }
                }
            } catch (e: Exception) { // closed, or the other side went away
            }
        }.apply { isDaemon = true }.start()
    }

    override fun close() = socket.close()

    private fun line(input: BufferedInputStream): String {
        val out = ByteArrayOutputStream()
        while (true) {
            val c = input.read()
            if (c < 0 || c == '\n'.code) return out.toString("ISO-8859-1").trimEnd('\r')
            out.write(c)
        }
    }
}
