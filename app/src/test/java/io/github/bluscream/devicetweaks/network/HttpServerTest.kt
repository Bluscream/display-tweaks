package io.github.bluscream.devicetweaks.network

import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.PipedInputStream
import java.io.PipedOutputStream
import java.net.InetAddress
import java.net.Socket
import java.net.SocketTimeoutException
import java.security.KeyStore
import javax.net.ssl.KeyManagerFactory
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory
import javax.net.ssl.TrustManagerFactory
import kotlin.concurrent.thread
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class HttpServerTest {
    private val device = FakeDevice()
    private val logged = mutableListOf<String>()
    private val limits = HttpLimits(connections = 3, perAddress = 2, millis = 600)
    private val server = HttpServer(limits, log = { text, _ -> logged += text }) { if (it.path == "/crash") throw IllegalStateException() else device.site.answer(it) }

    @Before
    fun start() = server.start(0)

    @After
    fun stop() = server.stop()

    private fun connect() = Socket(InetAddress.getLoopbackAddress(), server.port).apply { soTimeout = 5000 }

    /** A connection without a network, because filters such as AdGuard rewrite even what stays on the same computer. */
    private class FakeSocket(private val input: InputStream) : Socket() {
        val sent = ByteArrayOutputStream()
        override fun getInputStream() = input
        override fun getOutputStream() = sent
        override fun shutdownOutput() = Unit
        override fun setSoTimeout(timeout: Int) = Unit
    }

    private fun serve(input: InputStream): String = FakeSocket(input).let {
        server.serve(it, "10.0.0.1")
        String(it.sent.toByteArray())
    }

    /** Sends [text] as it is, and returns everything that comes back. */
    private fun send(text: String): String = serve(text.byteInputStream())

    /** The same over a real connection. */
    private fun sendOut(text: String): String = connect().use {
        it.getOutputStream().write(text.toByteArray())
        String(it.getInputStream().readBytes())
    }

    private fun status(text: String) = send(text).substringAfter(' ').substringBefore(' ').toInt()

    private fun post(body: String, headers: String = "") =
        "POST /api/v1/controls/dim HTTP/1.1\r\nHost: localhost\r\nAuthorization: Bearer $TOKEN\r\nContent-Type: application/json\r\n$headers" +
            "Content-Length: ${body.length}\r\n\r\n$body"

    @Test
    fun `a request goes all the way through`() {
        val answer = sendOut(post("""{"value":30}"""))
        assertTrue(answer, answer.startsWith("HTTP/1.1 200 OK\r\n"))
        assertEquals(30, org.json.JSONObject(answer.substringAfter("\r\n\r\n")).getInt("value"))
        assertEquals(30, device.state["dim"])
    }

    @Test
    fun `every answer has the safety headers, and none lets other websites in`() {
        listOf("GET / HTTP/1.1\r\nHost: localhost\r\n\r\n", "GET /nothing HTTP/1.1\r\nHost: localhost\r\n\r\n", "nonsense\r\n\r\n").forEach { request ->
            val head = send(request).substringBefore("\r\n\r\n").lowercase()
            listOf("content-security-policy: default-src 'none'", "x-content-type-options: nosniff", "referrer-policy: no-referrer", "cache-control: no-store", "connection: close")
                .forEach { assertTrue("$request: $it is missing in $head", it in head) }
            assertFalse("access-control" in head)
        }
    }

    @Test
    fun `curl may ask before it sends the body`() {
        connect().use {
            val (head, body) = post("""{"value":31}""", "Expect: 100-continue\r\n").split("\r\n\r\n")
            it.getOutputStream().write("$head\r\n\r\n".toByteArray())
            val first = ByteArray(25).also(it.getInputStream()::read)
            assertEquals("HTTP/1.1 100 Continue", String(first).trim())
            it.getOutputStream().write(body.toByteArray())
            assertTrue(String(it.getInputStream().readBytes()).startsWith("HTTP/1.1 200"))
        }
    }

    @Test
    fun `malformed requests are refused`() {
        listOf(
            "GET\r\n\r\n", "GET / HTTP/2\r\n\r\n", "get / HTTP/1.1\r\n\r\n", "GET http://x/ HTTP/1.1\r\n\r\n", "GET / HTTP/1.1\r\nHost localhost\r\n\r\n",
            "GET / HTTP/1.1\r\nHost: localhost\r\n folded\r\n\r\n", "GET / HTTP/1.1\r\nHost: a\r\nHost: b\r\n\r\n", "GET / HTTP/1.1\r\nHost : localhost\r\n\r\n",
            "GET / HTTP/1.1\r\nHost: local\nhost\r\n\r\n", "GET / HTTP/1.1\r\nHost: a\u0000b\r\n\r\n", "POST / HTTP/1.1\r\nHost: localhost\r\nContent-Length: -1\r\n\r\n",
            "POST / HTTP/1.1\r\nHost: localhost\r\nContent-Length: +5\r\n\r\n", "POST / HTTP/1.1\r\nContent-Length: 1\r\nContent-Length: 2\r\n\r\n",
        ).forEach { request -> send(request).let { assertTrue("$request: $it", it.startsWith("HTTP/1.1 $BAD_REQUEST")) } }
        assertEquals("no Host at all", FORBIDDEN, status("GET / HTTP/1.1\r\n\r\n"))
    }

    @Test(timeout = 5000)
    fun `a line made to be slow is refused at once`() =
        assertEquals(BAD_REQUEST, status("GET / HTTP/1.1\r\na:${" ".repeat(limits.headBytes - 100)}\nx\r\n\r\n"))

    @Test
    fun `what is too large is refused`() {
        assertEquals(HEADERS_TOO_LARGE, status("GET / HTTP/1.1\r\nX: ${"a".repeat(limits.headBytes)}\r\n\r\n"))
        assertEquals(TOO_LARGE, status(post("a".repeat(limits.bodyBytes + 1))))
        assertEquals(TOO_LARGE, status("POST / HTTP/1.1\r\nHost: localhost\r\nContent-Length: 99999999999\r\n\r\n"))
        assertEquals(LENGTH_REQUIRED, status("POST / HTTP/1.1\r\nHost: localhost\r\nTransfer-Encoding: chunked\r\n\r\n0\r\n\r\n"))
        assertEquals("as much as allowed", BAD_REQUEST, status(post("a".repeat(limits.bodyBytes))))
    }

    @Test
    fun `a body isn't taken in from someone without the token`() {
        val answer = status("POST /mcp HTTP/1.1\r\nHost: localhost\r\nContent-Length: 60000\r\n\r\n")
        assertEquals("answered before the body arrived", UNAUTHORIZED, answer)
    }

    @Test
    fun `slow requests end, also when they never stop sending`() {
        val start = System.nanoTime()
        val answer = serve(object : InputStream() {
            override fun read() = throw UnsupportedOperationException()

            override fun read(target: ByteArray, offset: Int, length: Int): Int {
                Thread.sleep(50)
                val first = System.nanoTime() - start < 75_000_000
                return (if (first) "GET / HTTP/1.1\r\n" else "X: y\r\n").toByteArray().also { it.copyInto(target, offset) }.size
            }
        })
        assertTrue(answer, answer.startsWith("HTTP/1.1 408"))
        assertTrue((System.nanoTime() - start) / 1_000_000 in 500..3000)
    }

    @Test
    fun `a connection that stays silent is closed without a word`() {
        assertEquals("", serve(object : InputStream() {
            override fun read() = throw SocketTimeoutException()
            override fun read(target: ByteArray, offset: Int, length: Int) = throw SocketTimeoutException()
        }))
        assertEquals("", send(""))
    }

    @Test
    fun `one address can't take all connections, and ended ones make room`() {
        val held = List(2) { connect() }
        Thread.sleep(100)
        connect().use { assertEquals("turned away", -1, endOf(it)) }
        held.forEach(Socket::close)
        Thread.sleep(200)
        assertTrue(sendOut("GET / HTTP/1.1\r\nHost: localhost\r\n\r\n").startsWith("HTTP/1.1 200"))
    }

    /** -1 also for a connection that is cut off without a word. */
    private fun endOf(client: Socket) = try {
        client.getInputStream().read()
    } catch (_: IOException) {
        -1
    }

    @Test
    fun `a failure in the app doesn't end the server`() {
        assertEquals(FAILED, status("GET /crash HTTP/1.1\r\n\r\n"))
        assertEquals(listOf("A request failed"), logged)
        assertEquals(OK, status("GET / HTTP/1.1\r\nHost: localhost\r\n\r\n"))
    }

    @Test
    fun `a port that is taken is an error, and one that was closed is free again`() {
        fun other() = HttpServer(limits, log = { _, _ -> }) { error(OK, "") }
        val port = server.port
        assertThrows(IOException::class.java) { other().start(port) }
        sendOut("GET / HTTP/1.1\r\nHost: localhost\r\n\r\n")
        server.stop()
        other().apply { start(port) }.stop()
    }

    /** Trusts exactly the certificate in the resources, whatever the address. */
    private fun secure(isClient: Boolean): SSLSocketFactory {
        val store = KeyStore.getInstance("PKCS12").apply { load(HttpServerTest::class.java.getResourceAsStream("/server.p12"), "testing".toCharArray()) }
        val keys = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm()).apply { init(store, "testing".toCharArray()) }
        val trusted = KeyStore.getInstance("PKCS12").apply { load(null, null); setCertificateEntry("server", store.getCertificate("server")) }
        val trust = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm()).apply { init(trusted) }
        return SSLContext.getInstance("TLS").apply { init(if (isClient) null else keys.keyManagers, if (isClient) trust.trustManagers else null, null) }.socketFactory
    }

    /** One end of a connection that stays in memory. */
    private class End(private val input: PipedInputStream, private val output: PipedOutputStream) : Socket() {
        override fun getInputStream() = input
        override fun getOutputStream() = output
        override fun isConnected() = true
        override fun getInetAddress(): InetAddress = InetAddress.getLoopbackAddress()
        override fun getPort() = 1
        override fun setSoTimeout(timeout: Int) = Unit
        override fun close() {
            output.close()
            input.close()
        }
    }

    /** What an encrypting server says to [client], which gets its end of the connection. */
    private fun encrypted(client: (Socket) -> String): String {
        // The usual limits, because a busy computer needs longer for a handshake than the other tests allow.
        val other = HttpServer(HttpLimits(), secure(isClient = false), log = { text, _ -> logged += text }, answer = device.site::answer)
        val (toServer, toClient) = List(2) { PipedOutputStream() }
        val near = End(PipedInputStream(toClient, PIPE_BYTES), toServer)
        val far = End(PipedInputStream(toServer, PIPE_BYTES), toClient)
        val worker = thread {
            other.handle(far, "10.0.0.1")
            far.close()
        }
        return try {
            client(near)
        } finally {
            worker.join(5000)
            other.stop()
        }
    }

    @Test(timeout = 20_000)
    fun `an encrypted request goes all the way through`() {
        val answer = encrypted { connection ->
            (secure(isClient = true).createSocket(connection, "localhost", 1, true) as SSLSocket).run {
                outputStream.write(post("""{"value":32}""").toByteArray())
                String(inputStream.readBytes())
            }
        }
        assertTrue(answer, answer.startsWith("HTTP/1.1 200"))
        assertEquals(32, device.state["dim"])
    }

    @Test(timeout = 20_000)
    fun `plain HTTP gets nothing from an encrypted server`() {
        val answer = encrypted { connection ->
            connection.getOutputStream().write(post("""{"value":33}""").toByteArray())
            String(connection.getInputStream().readBytes(), Charsets.ISO_8859_1)
        }
        assertFalse(answer, "HTTP/1.1" in answer)
        assertEquals(emptyList<String>(), logged)
    }

    private companion object {
        const val PIPE_BYTES = 64 * 1024
    }

    @Test
    fun `nobody comes in at an address that is closed`() {
        val closed = HttpServer(limits, isOpenAt = { false }, log = { _, _ -> }) { error(OK, "") }
        closed.start(0)
        try {
            Socket(InetAddress.getLoopbackAddress(), closed.port).use {
                it.soTimeout = 5000
                assertEquals(-1, it.getInputStream().read())
            }
        } finally {
            closed.stop()
        }
    }
}
