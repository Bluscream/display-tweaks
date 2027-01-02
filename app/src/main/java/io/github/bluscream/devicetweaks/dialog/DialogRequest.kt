package io.github.bluscream.devicetweaks.dialog

import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.net.URI
import java.net.URISyntaxException

data class DialogButton(val id: String, val label: String)

/** A window that another device or app asked for. */
data class DialogRequest(
    val id: String,
    val title: String,
    val message: String,
    /** What the sender calls itself. Only the key proves anything. */
    val from: String,
    val image: String? = null,
    val buttons: List<DialogButton> = emptyList(),
    val answerUrl: String? = null,
    /** Counted from the arrival, so that the sender knows when it is over, even if the window had to wait. */
    val timeoutSeconds: Int? = null,
    val dismissible: Boolean = true,
    val wake: Boolean = false,
)

/** How a window ended. */
sealed interface DialogResult {
    data class Pressed(val button: DialogButton) : DialogResult
    data object Dismissed : DialogResult
    data object TimedOut : DialogResult
}

/** Why a request is refused, in words for its sender. */
open class RefusedException(message: String) : Exception(message)

class WrongKeyException(message: String) : RefusedException(message)

const val MAX_BUTTONS = 3
private const val MAX_TITLE = 200
private const val MAX_MESSAGE = 10_000
private const val MAX_SHORT = 100
private const val MAX_BUTTONS_JSON = 2000
private const val MAX_TIMEOUT_SECONDS = 24 * 60 * 60

/** Reads the extras of a broadcast through [extra]. Nothing is cut silently: whatever doesn't fit is refused. */
@Throws(RefusedException::class)
fun dialogRequest(allowedHosts: List<String>, newId: () -> String, extra: (String) -> String?): DialogRequest {
    fun text(name: String, longest: Int) = extra(name)?.trim().orEmpty().also {
        if (it.length > longest) throw RefusedException("$name is longer than $longest characters.")
    }
    fun flag(name: String, default: Boolean) = when (val given = extra(name)) {
        null, "" -> default
        else -> given.toBooleanStrictOrNull() ?: throw RefusedException("$name must be true or false.")
    }
    fun url(name: String) = extra(name)?.trim()?.takeIf { it.isNotEmpty() }?.also { refusedUrl(it, allowedHosts)?.let { why -> throw RefusedException("$name $why") } }
    val title = text("title", MAX_TITLE)
    val message = text("message", MAX_MESSAGE)
    if (title.isEmpty() && message.isEmpty()) throw RefusedException("Send a title or a message.")
    return DialogRequest(
        id = text("id", MAX_SHORT).ifEmpty(newId),
        title = title,
        message = message,
        from = text("from", MAX_SHORT),
        image = url("image"),
        buttons = buttons(text("buttons", MAX_BUTTONS_JSON)),
        answerUrl = url("answer_url"),
        timeoutSeconds = extra("timeout")?.trim()?.takeIf { it.isNotEmpty() }?.let {
            it.toIntOrNull()?.takeIf { seconds -> seconds in 1..MAX_TIMEOUT_SECONDS }
                ?: throw RefusedException("timeout must be a whole number of seconds from 1 to $MAX_TIMEOUT_SECONDS.")
        },
        dismissible = flag("dismissible", true),
        wake = flag("wake", false),
    )
}

private fun buttons(json: String): List<DialogButton> {
    if (json.isEmpty()) return emptyList()
    val buttons = try {
        val array = JSONArray(json)
        List(array.length()) { array.getJSONObject(it).run { DialogButton(getString("id").trim(), getString("label").trim()) } }
    } catch (e: JSONException) {
        throw RefusedException("buttons must look like [{\"id\":\"yes\",\"label\":\"Yes\"}]. ${e.message}")
    }
    return buttons.also {
        when {
            it.size > MAX_BUTTONS -> throw RefusedException("There can be at most $MAX_BUTTONS buttons.")
            it.any { button -> button.id.isEmpty() || button.label.isEmpty() } -> throw RefusedException("Every button needs an id and a label.")
            it.any { button -> maxOf(button.id.length, button.label.length) > MAX_SHORT } ->
                throw RefusedException("The id or label of a button is longer than $MAX_SHORT characters.")
            it.distinctBy(DialogButton::id).size < it.size -> throw RefusedException("Two buttons have the same id.")
        }
    }
}

/**
 * Why [url] may not be opened, or null. An entry of [allowedHosts] with a port allows only that port. Names are compared
 * as they are written, so an address doesn't stand for the name that leads to it.
 */
fun refusedUrl(url: String, allowedHosts: List<String>): String? {
    val uri = try {
        URI(url)
    } catch (_: URISyntaxException) {
        return "isn't a valid address."
    }
    val scheme = uri.scheme?.lowercase()
    val host = uri.host?.lowercase()
    if (scheme != "http" && scheme != "https") return "must start with http:// or https://."
    if (host.isNullOrEmpty() || uri.rawUserInfo != null) return "isn't a valid address."
    val port = if (uri.port > 0) uri.port else if (scheme == "https") 443 else 80
    return if (host in allowedHosts || "$host:$port" in allowedHosts) null else "leads to $host, which isn't allowed in Device Tweaks."
}

/** One host for each line or comma; of a whole address only the host is used. For example "192.168.1.5" or "home.example.org:8123". */
fun parseHosts(text: String): List<String> = text.split(',', '\n', ' ').map { it.trim().lowercase().substringAfter("://").substringBefore('/') }.filter { it.isNotEmpty() }.distinct()

fun answerJson(request: DialogRequest, result: DialogResult, device: String): String = JSONObject().apply {
    put("id", request.id)
    put("device", device)
    when (result) {
        is DialogResult.Pressed -> put("result", "pressed").put("button", result.button.id).put("label", result.button.label)
        DialogResult.Dismissed -> put("result", "dismissed")
        DialogResult.TimedOut -> put("result", "timeout")
    }
}.toString()
