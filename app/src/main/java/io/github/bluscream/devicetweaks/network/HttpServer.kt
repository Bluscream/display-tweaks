package io.github.bluscream.devicetweaks.network

import java.io.IOException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketTimeoutException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.ThreadFactory
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory

/** What a stranger can cost at most. */
data class HttpLimits(
    val headBytes: Int = 8 * 1024,
    val bodyBytes: Int = 64 * 1024,
    val connections: Int = 8,
    /** Fewer than all, so that one device can't keep the others out. Browsers open up to six at once. */
    val perAddress: Int = 6,
    /** New ones from one address within ten seconds, because each costs a signature before anyone is asked for the token. */
    val perWindow: Int = 60,
    /** For the whole request to arrive, and once more for the answer to leave. */
    val millis: Long = 10_000,
)

/**
 * A small HTTP/1.1 server: one request for each connection, bodies only with a length. Written for this app, because the
 * small libraries are unmaintained or don't tell who is asking, and the maintained ones weigh megabytes and still leave
 * most of [HttpLimits] to the app. [answer] runs on a thread of its own.
 */
class HttpServer(
    private val limits: HttpLimits = HttpLimits(),
    /** Encrypts every connection, or null for plain HTTP. */
    private val tls: SSLSocketFactory? = null,
    /** Whether anyone may come in at this address of the device. */
    private val isOpenAt: (InetAddress) -> Boolean = { true },
    private val log: (String, Throwable?) -> Unit,
    private val answer: (HttpRequest) -> HttpResponse,
) {
    val isEncrypted get() = tls != null
    private val threads = ThreadFactory { Thread(it, "http").apply { isDaemon = true } }
    private val workers = Executors.newCachedThreadPool(threads)
    private val timer = Executors.newSingleThreadScheduledExecutor(threads)
    private val server = ServerSocket()

    private val pace = Pace(limits.perWindow)

    /** The open connections with their addresses. */
    private val open = ConcurrentHashMap<Socket, String>()
    val port get() = server.localPort

    /** On every address of the device. Throws an [IOException] when the [port] is taken. */
    fun start(port: Int) {
        try {
            // Connections that have just ended would block the port for a minute.
            server.reuseAddress = true
            server.bind(InetSocketAddress(port))
        } catch (e: IOException) {
            stop()
            throw e
        }
        workers.execute(::accept)
    }

    fun stop() {
        close(server)
        open.keys.forEach(::close)
        workers.shutdown()
        timer.shutdownNow()
    }

    private fun accept() {
        while (!server.isClosed) {
            try {
                admit(server.accept())
            } catch (e: IOException) {
                if (server.isClosed) return
                log("A connection can't be accepted", e)
                // Such as too many open files, which doesn't get better by asking again at once.
                Thread.sleep(ACCEPT_PAUSE_MILLIS)
            } catch (_: RejectedExecutionException) {
                // Stopped while someone was coming in.
                open.keys.forEach(::close)
                return
            }
        }
    }

    /** Only the thread of [accept] adds connections, so the count can't be overtaken. */
    private fun admit(client: Socket) {
        val address = addressOf(client)
        val here = client.localAddress
        // Without an address, nobody knows where it came in.
        if (here.isAnyLocalAddress || !isOpenAt(here) || open.size >= limits.connections || open.values.count { it == address } >= limits.perAddress || !pace.allows(address)) {
            // Without a word: an answer would have to wait for someone who may not read it.
            close(client)
            return
        }
        open[client] = address
        // Stopped meanwhile.
        if (server.isClosed) close(client)
        workers.execute {
            try {
                handle(client, address)
            } catch (e: Exception) {
                // Anything that encryption may throw: a stranger must not be able to end the app with it.
                log("A connection failed", e)
            } finally {
                close(client)
                open.remove(client)
            }
        }
    }

    /** Everything about one connection. Only tests call it from elsewhere. */
    internal fun handle(client: Socket, address: String) {
        try {
            // Closes what is below the encryption, which can't get stuck while it says goodbye.
            withTimeLimit({ close(client) }) { tls?.let { secured(client, it) } ?: client }?.let { serve(it, address) { close(client) } }
        } catch (_: IOException) {
            // The other side went away, or doesn't trust the certificate, or speaks plain HTTP. All of that is its right.
        }
    }

    /** Answers one request. Only tests call it from elsewhere. */
    internal fun serve(client: Socket, address: String, abort: () -> Unit = { close(client) }) {
        val reader = HttpReader(client, limits)
        val response = try {
            answer(reader.request(address) ?: return)
        } catch (e: HttpException) {
            error(e.status, e.message.orEmpty())
        } catch (_: SocketTimeoutException) {
            error(TIMEOUT, "The request took too long.")
        } catch (e: IOException) {
            throw e
        } catch (e: Exception) {
            // Of any kind: on Android more of them are no RuntimeException than in tests, and the app has to survive.
            log("A request failed", e)
            error(FAILED, "Something went wrong in the app.")
        }
        withTimeLimit(abort) {
            client.getOutputStream().write(serialize(response))
            // An encrypted connection says goodbye when it is closed, and has no half-closed state everywhere.
            if (client !is SSLSocket) client.shutdownOutput()
            // Closing with unread data in the line would throw away the answer on its way.
            if (!reader.isDone) reader.drain()
            close(client)
        }
    }

    private fun secured(client: Socket, sockets: SSLSocketFactory): Socket {
        client.soTimeout = limits.millis.toInt()
        return (sockets.createSocket(client, client.inetAddress.hostAddress, client.port, true) as SSLSocket).apply {
            useClientMode = false
            // Android 12 and 13 may still offer older ones.
            enabledProtocols = supportedProtocols.filter { it in PROTOCOLS }.toTypedArray()
            startHandshake()
        }
    }

    /** Java has no limit for writing or for a handshake as a whole, so someone who stops would hold a place for ever. Null once stopped. */
    private fun <T> withTimeLimit(abort: () -> Unit, action: () -> T): T? {
        val end = try {
            timer.schedule(abort, limits.millis, TimeUnit.MILLISECONDS)
        } catch (_: RejectedExecutionException) {
            return null
        }
        return try {
            action()
        } finally {
            end.cancel(false)
        }
    }

    private companion object {
        const val ACCEPT_PAUSE_MILLIS = 200L
        val PROTOCOLS = setOf("TLSv1.2", "TLSv1.3")
    }
}

/** IPv6 gives every device a whole network, so only that part says who it is. */
private fun addressOf(client: Socket): String = client.inetAddress.let { address ->
    val bytes = address.address
    if (bytes.size > IPV4_BYTES) bytes.take(IPV6_NETWORK_BYTES).joinToString(":") { "%02x".format(it) } else address.hostAddress.orEmpty()
}

private const val IPV4_BYTES = 4
private const val IPV6_NETWORK_BYTES = 8

private fun close(what: java.io.Closeable) = try {
    what.close()
} catch (_: IOException) {
    // It is gone either way.
}

/** On every answer. Pictures may be written into the page, for the icons of apps. Nothing may be stored, framed, guessed at or loaded from elsewhere. */
private val SAFETY_HEADERS = mapOf(
    "Content-Security-Policy" to "default-src 'none'; script-src 'self'; style-src 'self'; img-src 'self' data:; connect-src 'self'; " +
        "base-uri 'none'; form-action 'none'; frame-ancestors 'none'",
    "X-Content-Type-Options" to "nosniff",
    "X-Frame-Options" to "DENY",
    "Referrer-Policy" to "no-referrer",
    "Cross-Origin-Resource-Policy" to "same-origin",
    "Cache-Control" to "no-store",
    "Connection" to "close",
)

private fun serialize(response: HttpResponse): ByteArray {
    val headers = SAFETY_HEADERS + response.headers + listOfNotNull(response.type?.let { "Content-Type" to it }) + ("Content-Length" to "${response.body.size}")
    val head = "HTTP/1.1 ${response.status} ${REASONS[response.status].orEmpty()}\r\n" + headers.entries.joinToString("") { (name, value) -> "$name: $value\r\n" } + "\r\n"
    return head.toByteArray(Charsets.ISO_8859_1) + response.body
}
