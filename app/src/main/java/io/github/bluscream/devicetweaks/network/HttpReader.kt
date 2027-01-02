package io.github.bluscream.devicetweaks.network

import java.net.Socket
import java.net.SocketTimeoutException

private val REQUEST_LINE = Regex("([A-Z]{1,20}) (/[!-~]*) HTTP/1\\.[01]")
private const val NAME_SIGNS = "!#$%&'*+-.^_`|~"

/** By hand, because a pattern with several open ends can take minutes for a line that someone made for it. */
private fun headerOf(line: String): Pair<String, String>? {
    val name = line.substringBefore(':', "")
    val value = line.substringAfter(':').trim(' ', '\t')
    val isValid = name.isNotEmpty() && name.all { it in 'a'..'z' || it in 'A'..'Z' || it in '0'..'9' || it in NAME_SIGNS } &&
        value.none { it < ' ' && it != '\t' }
    return if (isValid) name to value else null
}

/** Two of these could make this server and a proxy before it see different requests. */
private val SINGLE = setOf("host", "origin", "authorization", "content-length", "content-type", "transfer-encoding")
private const val DRAIN_MILLIS = 1000L

/** Reads one request from [client]. Time and size are limited for the request as a whole, not for each part of it. */
class HttpReader(private val client: Socket, private val limits: HttpLimits) {
    private val input = client.getInputStream()
    private val buffer = ByteArray(BUFFER_BYTES)
    private var position = 0
    private var end = 0
    private var endsAt = System.nanoTime() + limits.millis * NANOS

    /** Whether nothing of the request is left in the line. */
    var isDone = false
        private set

    /** Null when the other side said nothing at all, as browsers do that open a connection in advance. */
    fun request(address: String): HttpRequest? {
        val head = head() ?: return null
        val lines = head.split("\r\n")
        val (method, target) = REQUEST_LINE.matchEntire(lines.first())?.destructured ?: throw HttpException(BAD_REQUEST, "This isn't a valid HTTP request.")
        val headers = mutableMapOf<String, String>()
        lines.drop(1).forEach { line ->
            val (name, value) = headerOf(line) ?: throw HttpException(BAD_REQUEST, "A header isn't valid.")
            val key = name.lowercase()
            if (key in headers && key in SINGLE) throw HttpException(BAD_REQUEST, "$name was sent twice.")
            headers[key] = headers[key]?.let { "$it, $value" } ?: value
        }
        val length = length(headers)
        isDone = length == 0
        // Nothing here takes anything from a query, and a token doesn't belong into an address.
        return HttpRequest(method, target.substringBefore('?'), headers, address) { body(length, headers["expect"]) }
    }

    private fun length(headers: Map<String, String>): Int {
        if ("transfer-encoding" in headers) throw HttpException(LENGTH_REQUIRED, "Send the body in one piece, with Content-Length.")
        val text = headers["content-length"] ?: return 0
        if (text.isEmpty() || !text.all { it in '0'..'9' }) throw HttpException(BAD_REQUEST, "Content-Length isn't a number.")
        return text.toIntOrNull()?.takeIf { it <= limits.bodyBytes } ?: throw HttpException(TOO_LARGE, "The body is larger than ${limits.bodyBytes / 1024} KB.")
    }

    private fun body(length: Int, expect: String?): ByteArray {
        // curl waits for this before it sends more than a little.
        if (length > 0 && position == end && expect.equals("100-continue", ignoreCase = true)) {
            client.getOutputStream().write("HTTP/1.1 100 Continue\r\n\r\n".toByteArray())
        }
        val body = ByteArray(length)
        repeat(length) { body[it] = (next() ?: throw HttpException(BAD_REQUEST, "The body ended too early.")).toByte() }
        isDone = true
        return body
    }

    /** Everything before the empty line. */
    private fun head(): String? {
        val head = StringBuilder()
        try {
            while (!head.endsWith("\r\n\r\n")) {
                val next = next() ?: if (head.isEmpty()) return null else throw HttpException(BAD_REQUEST, "The request ended too early.")
                head.append(next.toChar())
                if (head.length > limits.headBytes) throw HttpException(HEADERS_TOO_LARGE, "The headers are larger than ${limits.headBytes / 1024} KB.")
            }
        } catch (e: SocketTimeoutException) {
            if (head.isEmpty()) return null else throw e
        }
        return head.dropLast(END_CHARS).toString()
    }

    private fun next(): Int? {
        if (position == end) {
            fill()
            if (end < 0) {
                end = 0
                return null
            }
        }
        return buffer[position++].toInt() and 0xff
    }

    private fun fill() {
        val left = (endsAt - System.nanoTime()) / NANOS
        if (left <= 0) throw SocketTimeoutException()
        client.soTimeout = left.toInt()
        position = 0
        end = 0
        end = input.read(buffer)
    }

    /** Throws away what still arrives, for a moment and up to a limit. */
    fun drain() {
        endsAt = System.nanoTime() + DRAIN_MILLIS * NANOS
        var left = 2 * limits.bodyBytes
        try {
            do {
                fill()
                left -= end
            } while (end > 0 && left > 0)
        } catch (_: SocketTimeoutException) {
            // Long enough.
        }
    }

    private companion object {
        const val BUFFER_BYTES = 8 * 1024
        const val NANOS = 1_000_000L
        const val END_CHARS = 4
    }
}
