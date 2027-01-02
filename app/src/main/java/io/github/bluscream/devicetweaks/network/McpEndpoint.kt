package io.github.bluscream.devicetweaks.network

import io.github.bluscream.devicetweaks.remote.ControlDesk
import io.github.bluscream.devicetweaks.remote.Kind
import io.github.bluscream.devicetweaks.remote.Outcome
import io.github.bluscream.devicetweaks.remote.RemotePage
import io.github.bluscream.devicetweaks.remote.key
import org.json.JSONArray
import org.json.JSONObject
import java.util.Base64

/** The current revision of the protocol: every request stands for itself. */
const val MCP_VERSION = "2026-07-28"

/** Earlier ones, which begin with "initialize". Most programs still speak these. Newest first. */
val MCP_LEGACY_VERSIONS = listOf("2025-11-25", "2025-06-18", "2025-03-26")

private const val META = "io.modelcontextprotocol/"
private const val META_VERSION = "${META}protocolVersion"
private const val VERSION_HEADER = "MCP-Protocol-Version"
private const val TOOLS_CALL = "tools/call"
private const val TOOLS_MILLIS = 5 * 60_000
private const val INSTRUCTIONS = "Controls of an Android device: screen, sound, privacy blocks, tweaks and buttons. " +
    "Find a control with list_controls, then use read_controls, set_control or press_button with its id. Changes apply at once."

private const val PARSE_ERROR = -32700
private const val INVALID_REQUEST = -32600
private const val METHOD_NOT_FOUND = -32601
private const val INVALID_PARAMS = -32602
private const val HEADER_MISMATCH = -32020
private const val UNSUPPORTED_VERSION = -32022

private class RpcError(val code: Int, message: String, val status: Int = BAD_REQUEST, val data: JSONObject? = null) : Exception(message)

/**
 * Model Context Protocol over Streamable HTTP, without sessions and streams. Written by hand, because the official Kotlin SDK
 * brings a whole web framework along for these few messages.
 */
class McpEndpoint(private val desk: ControlDesk<*>, isOffered: (String) -> Boolean = { true }) {
    private val tools = McpTools(desk, isOffered)

    fun answer(request: HttpRequest): HttpResponse {
        // No streams from here, and no sessions to end.
        if (request.method != "POST") return wrongMethod("POST")
        val message = try {
            request.json()
        } catch (e: HttpException) {
            return if (e.status == BAD_REQUEST) failure(null, RpcError(PARSE_ERROR, e.message.orEmpty())) else throw e
        }
        val id = message.opt("id")
        return try {
            val method = message.opt("method") as? String
            if (method == null || message.opt("jsonrpc") != "2.0") throw RpcError(INVALID_REQUEST, "This isn't a JSON-RPC request.")
            // Notifications want no answer, and none of them changes anything here.
            if (!message.has("id")) return HttpResponse(ACCEPTED)
            if (id !is String && id !is Int && id !is Long) throw RpcError(INVALID_REQUEST, "The id has to be a text or a whole number.")
            val params = message.optJSONObject("params") ?: JSONObject()
            val isModern = isModern(request, method, params)
            val result = if (isModern) modern(method, params) else legacy(method, params)
            json(reply(id).put("result", result))
        } catch (e: RpcError) {
            failure(id.takeIf { it is String || it is Int || it is Long }, e)
        }
    }

    private fun reply(id: Any?) = JSONObject().put("jsonrpc", "2.0").apply { id?.let { put("id", it) } }

    private fun failure(id: Any?, error: RpcError) = json(
        reply(id).put("error", JSONObject().put("code", error.code).put("message", error.message).apply { error.data?.let { put("data", it) } }),
        error.status,
    )

    /** Also checks what the revision of the request demands of its headers. */
    private fun isModern(request: HttpRequest, method: String, params: JSONObject): Boolean {
        val header = request.header(VERSION_HEADER)
        val meta = params.optJSONObject("_meta")
        val version = meta?.opt(META_VERSION) as? String
        if (version == null && (method == "initialize" || header == null || header in MCP_LEGACY_VERSIONS)) return false
        if (version == null) {
            if (header != MCP_VERSION) throw unsupported(header.orEmpty())
            throw RpcError(INVALID_PARAMS, "_meta has no $META_VERSION.")
        }
        if (header != version) throw RpcError(HEADER_MISMATCH, "Header mismatch: $VERSION_HEADER is missing or differs from _meta.")
        if (version in MCP_LEGACY_VERSIONS) return false
        if (version != MCP_VERSION) throw unsupported(version)
        if (meta.optJSONObject("${META}clientCapabilities") == null) throw RpcError(INVALID_PARAMS, "_meta has no ${META}clientCapabilities.")
        if (request.header("Mcp-Method") != method) throw RpcError(HEADER_MISMATCH, "Header mismatch: Mcp-Method is missing or differs from the body.")
        if (method == TOOLS_CALL && decoded(request.header("Mcp-Name")) != params.opt("name")) {
            throw RpcError(HEADER_MISMATCH, "Header mismatch: Mcp-Name is missing or differs from the body.")
        }
        return true
    }

    private fun unsupported(version: String) = RpcError(
        UNSUPPORTED_VERSION, "Unsupported protocol version",
        data = JSONObject().put("supported", JSONArray(listOf(MCP_VERSION) + MCP_LEGACY_VERSIONS)).put("requested", version),
    )

    private fun modern(method: String, params: JSONObject): JSONObject {
        val result = when (method) {
            "server/discover" -> JSONObject().put("supportedVersions", JSONArray(listOf(MCP_VERSION) + MCP_LEGACY_VERSIONS))
                .put("capabilities", capabilities()).put("instructions", INSTRUCTIONS).cacheable()
            "tools/list" -> JSONObject().put("tools", tools.list()).cacheable()
            TOOLS_CALL -> call(params)
            else -> throw RpcError(METHOD_NOT_FOUND, "Method not found", NOT_FOUND)
        }
        return result.put("resultType", "complete").put("_meta", JSONObject().put("${META}serverInfo", server()))
    }

    private fun JSONObject.cacheable() = put("ttlMs", TOOLS_MILLIS).put("cacheScope", "private")

    private fun legacy(method: String, params: JSONObject): JSONObject = when (method) {
        "initialize" -> JSONObject().put("protocolVersion", params.opt("protocolVersion").takeIf { it in MCP_LEGACY_VERSIONS } ?: MCP_LEGACY_VERSIONS.first())
            .put("capabilities", capabilities()).put("serverInfo", server()).put("instructions", INSTRUCTIONS)
        "ping" -> JSONObject()
        "tools/list" -> JSONObject().put("tools", tools.list())
        TOOLS_CALL -> call(params)
        else -> throw RpcError(METHOD_NOT_FOUND, "Method not found", OK)
    }

    private fun call(params: JSONObject): JSONObject {
        val name = params.opt("name") as? String
        return tools.call(name, params.optJSONObject("arguments") ?: JSONObject()) ?: throw RpcError(INVALID_PARAMS, "Unknown tool: $name", OK)
    }

    private fun capabilities() = JSONObject().put("tools", JSONObject())

    private fun server() = JSONObject().put("name", "device-tweaks").put("title", "Device Tweaks: ${desk.device.name}").put("version", desk.device.appVersion)
}

private const val ENCODED_START = "=?base64?"
private const val ENCODED_END = "?="

/** A name that doesn't fit into a header comes encoded. */
private fun decoded(header: String?): String? {
    if (header == null || !header.startsWith(ENCODED_START) || !header.endsWith(ENCODED_END) || header.length < ENCODED_START.length + ENCODED_END.length) return header
    return try {
        String(Base64.getDecoder().decode(header.removePrefix(ENCODED_START).removeSuffix(ENCODED_END)))
    } catch (_: IllegalArgumentException) {
        null
    }
}

/** Four tools for all controls, because one for each would fill a model's memory. */
private class McpTools(private val desk: ControlDesk<*>, private val isOffered: (String) -> Boolean) {
    private fun kindOf(id: String) = desk.kindOf(id).takeIf { isOffered(id) }

    fun list(): JSONArray = JSONArray()
        .put(
            tool(
                LIST, "List controls", "Lists what can be read and changed on the device: id, name, kind, page, and the range or options. Without the current values.",
                mapOf(
                    "page" to JSONObject().put("type", "string").put("enum", JSONArray(RemotePage.entries.map { it.key })),
                    "kind" to JSONObject().put("type", "string").put("enum", JSONArray(Kind.entries.map { it.key })),
                    "search" to text("Only controls with this text in their id, name or card."),
                ),
                readOnly = true,
            ),
        )
        .put(
            tool(
                READ, "Read controls", "Reads what controls are set to now. It can only be changed while available is true; otherwise access such as Shizuku or root is missing.",
                mapOf("ids" to JSONObject().put("type", "array").put("items", JSONObject().put("type", "string")).put("description", "Which ones. All without it.")),
                readOnly = true,
            ),
        )
        .put(
            tool(
                SET, "Set a control", "Changes a control at once and returns what it is set to then. Takes true or false for switch and light, a number for " +
                    "number, one of the options for select, and {\"state\":\"ON\",\"brightness\":255,\"color\":{\"r\":255,\"g\":0,\"b\":0}} for lamp.",
                mapOf(
                    "id" to text("The id from $LIST."),
                    "value" to JSONObject().put("type", JSONArray(listOf("boolean", "number", "string", "object"))),
                ),
                required = listOf("id", "value"),
            ),
        )
        .put(
            tool(
                PRESS, "Press a button", "Presses a control of the kind button. One restarts the device.",
                mapOf("id" to text("The id from $LIST.")), required = listOf("id"),
            ),
        )

    private fun text(description: String) = JSONObject().put("type", "string").put("description", description)

    private fun tool(name: String, title: String, description: String, properties: Map<String, JSONObject>, required: List<String> = emptyList(), readOnly: Boolean = false) =
        JSONObject().put("name", name).put("title", title).put("description", description)
            .put("inputSchema", JSONObject().put("type", "object").put("properties", JSONObject(properties)).put("additionalProperties", false).apply {
                if (required.isNotEmpty()) put("required", JSONArray(required))
            })
            .put(
                "annotations",
                JSONObject().put("readOnlyHint", readOnly).put("destructiveHint", name == PRESS).put("idempotentHint", name != PRESS).put("openWorldHint", false),
            )

    /** Null for a tool that doesn't exist. What the model can put right is an answer, not an error of the protocol. */
    fun call(name: String?, arguments: JSONObject): JSONObject? = when (name) {
        LIST -> controls(desk.list(arguments.text("page"), arguments.text("kind"), arguments.text("search")))
        READ -> read(arguments)
        SET, PRESS -> change(name, arguments)
        else -> null
    }

    private fun JSONObject.text(name: String) = opt(name) as? String

    private fun read(arguments: JSONObject): JSONObject {
        val ids = arguments.optJSONArray("ids")?.let { list -> List(list.length()) { "${list.opt(it)}" }.toSet() }
        if (ids == null && arguments.has("ids")) return failed("ids has to be a list of texts.")
        val unknown = ids.orEmpty().filter { kindOf(it) == null }
        return if (unknown.isEmpty()) controls(desk.read(ids)) else failed("There is no control with the id ${unknown.joinToString()}. Use $LIST.")
    }

    private fun change(tool: String, arguments: JSONObject): JSONObject {
        val id = arguments.text("id") ?: return failed("id is missing.")
        val kind = kindOf(id) ?: return failed("There is no control with the id $id. Use $LIST.")
        val isButton = kind == Kind.BUTTON
        if (isButton && tool == SET) return failed("$id is a button. Use $PRESS.")
        if (!isButton && tool == PRESS) return failed("$id isn't a button. Use $SET.")
        val value = arguments.opt("value").takeIf { tool == SET && it != JSONObject.NULL }
        return when (val outcome = desk.set(id, value)) {
            is Outcome.Done -> outcome.control?.let { controls(JSONArray().put(it)) } ?: result("Pressed.", isError = false)
            is Outcome.Invalid -> failed(outcome.why)
            is Outcome.Failed -> failed(outcome.why)
            Outcome.Unknown -> failed("There is no control with the id $id. Use $LIST.")
        }
    }

    /** As data, and as text for programs that only know that. */
    private fun controls(list: JSONArray): JSONObject {
        val offered = List(list.length(), list::getJSONObject).filter { isOffered(it.getString("id")) }
        val content = JSONObject().put("controls", JSONArray(offered))
        return result(content.toString(), isError = false).put("structuredContent", content)
    }

    private fun failed(why: String) = result(why, isError = true)

    private fun result(text: String, isError: Boolean) =
        JSONObject().put("content", JSONArray().put(JSONObject().put("type", "text").put("text", text))).put("isError", isError)

    private companion object {
        const val LIST = "list_controls"
        const val READ = "read_controls"
        const val SET = "set_control"
        const val PRESS = "press_button"
    }
}
