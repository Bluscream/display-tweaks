package io.github.bluscream.devicetweaks.network

import org.json.JSONException
import org.json.JSONObject

/** A request that can't be carried out, with what its sender hears about it. */
class HttpException(val status: Int, message: String) : Exception(message)

/** [address] is the sender. [body] reads from the network, so that nothing is taken in for a request that is refused. */
class HttpRequest(
    val method: String,
    val path: String,
    private val headers: Map<String, String>,
    val address: String,
    val body: () -> ByteArray = { ByteArray(0) },
) {
    fun header(name: String): String? = headers[name.lowercase()]

    /** Only with the type for JSON, which a page of another website can't send without asking first. */
    fun json(): JSONObject {
        val type = header("content-type").orEmpty().substringBefore(';').trim()
        if (!type.equals(JSON_TYPE, ignoreCase = true)) throw HttpException(UNSUPPORTED_TYPE, "Send JSON, with Content-Type: $JSON_TYPE.")
        return parseObject(String(body())) ?: throw HttpException(BAD_REQUEST, "The body isn't a JSON object.")
    }
}

class HttpResponse(val status: Int, val type: String? = null, val body: ByteArray = ByteArray(0), val headers: Map<String, String> = emptyMap())

fun json(content: JSONObject, status: Int = OK, headers: Map<String, String> = emptyMap()) =
    HttpResponse(status, JSON_TYPE, content.toString().toByteArray(), headers)

fun error(status: Int, message: String, headers: Map<String, String> = emptyMap()) = json(JSONObject().put("error", message), status, headers)

/** For a path that exists, but not with this method. */
fun wrongMethod(vararg allowed: String) = error(METHOD_NOT_ALLOWED, "Use ${allowed.joinToString(" or ")}.", mapOf("Allow" to allowed.joinToString()))

/** So many lists and objects that no honest request has them. */
private const val MAX_BRACKETS = 500

/** Null for anything else. Android's parser calls itself for every bracket, and too many of them would end the app. */
fun parseObject(text: String): JSONObject? {
    if (text.count { it == '[' || it == '{' } > MAX_BRACKETS) return null
    return try {
        JSONObject(text)
    } catch (_: JSONException) {
        null
    }
}

const val JSON_TYPE = "application/json"
const val OK = 200
const val ACCEPTED = 202
const val BAD_REQUEST = 400
const val UNAUTHORIZED = 401
const val FORBIDDEN = 403
const val NOT_FOUND = 404
const val METHOD_NOT_ALLOWED = 405
const val TIMEOUT = 408
const val LENGTH_REQUIRED = 411
const val TOO_LARGE = 413
const val UNSUPPORTED_TYPE = 415
const val TOO_MANY_REQUESTS = 429
const val HEADERS_TOO_LARGE = 431
const val FAILED = 500
const val UNAVAILABLE = 503

val REASONS = mapOf(
    OK to "OK", ACCEPTED to "Accepted", BAD_REQUEST to "Bad Request", UNAUTHORIZED to "Unauthorized", FORBIDDEN to "Forbidden",
    NOT_FOUND to "Not Found", METHOD_NOT_ALLOWED to "Method Not Allowed", TIMEOUT to "Request Timeout",
    LENGTH_REQUIRED to "Length Required", TOO_LARGE to "Content Too Large", UNSUPPORTED_TYPE to "Unsupported Media Type",
    TOO_MANY_REQUESTS to "Too Many Requests", HEADERS_TOO_LARGE to "Request Header Fields Too Large",
    FAILED to "Internal Server Error", UNAVAILABLE to "Service Unavailable",
)
