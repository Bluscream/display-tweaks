package io.github.bluscream.devicetweaks.network

import io.github.bluscream.devicetweaks.dialog.RefusedException
import io.github.bluscream.devicetweaks.dialog.WrongKeyException
import io.github.bluscream.devicetweaks.remote.ControlDesk
import io.github.bluscream.devicetweaks.remote.Outcome
import org.json.JSONArray
import org.json.JSONObject

const val API_PATH = "/api/v1/"
const val MCP_PATH = "/mcp"
const val DASHBOARD_PATH = "/"

/** What the dashboard shows comes from here, so that it also works while the API is off. */
private const val DATA_PATH = "/dashboard/data/"
private const val CONTROLS = "controls"
private const val APPS = "apps"
private const val HELP = "https://bluscream.github.io/device-tweaks-app/api/"

/** The page itself, without anything about the device. It is the only part that loads without the token. */
private val FILES = mapOf(
    DASHBOARD_PATH to ("index.html" to "text/html; charset=utf-8"),
    "/dashboard/dashboard.css" to ("dashboard.css" to "text/css; charset=utf-8"),
    "/dashboard/dashboard.js" to ("dashboard.js" to "text/javascript; charset=utf-8"),
    "/dashboard/icon.svg" to ("icon.svg" to "image/svg+xml"),
)

/** Windows on the device. Both throw a [RefusedException], and read the parts of the request through the function. */
class Windows(val show: ((String) -> String?) -> Unit, val close: ((String) -> String?) -> Unit)

/** Decides what every request gets. [file] loads a part of the dashboard. */
class Site(
    private val settings: () -> NetworkSettings,
    private val gate: TokenGate,
    private val desk: ControlDesk<*>,
    private val windows: Windows,
    private val apps: Apps,
    /** Whether AI assistants get the control with this id. */
    isForAssistants: (String) -> Boolean = { true },
    private val file: (String) -> ByteArray,
) {
    private val mcp = McpEndpoint(desk, isForAssistants)

    fun answer(request: HttpRequest): HttpResponse {
        val host = request.header("host")
        if (!isPrivateHost(host)) return error(FORBIDDEN, "Use the address of the device, or a name that only exists in your own network.")
        if (!isSameOrigin(request.header("origin"), host)) return error(FORBIDDEN, "Other websites may not use this.")
        val open = settings()
        val path = request.path
        if (open.dashboard) FILES[path]?.let { (name, type) -> return if (request.method == GET) HttpResponse(OK, type, file(name)) else wrongMethod(GET) }
        val part: () -> HttpResponse = when {
            open.api && "$path/".startsWith(API_PATH) -> ({ api(request, path.removePrefix(API_PATH.dropLast(1)).trim('/'), hasWindows = true) })
            open.dashboard && path.startsWith(DATA_PATH) -> ({ api(request, path.removePrefix(DATA_PATH), hasWindows = false) })
            open.mcp && path == MCP_PATH -> ({ mcp.answer(request) })
            else -> return error(NOT_FOUND, "There is nothing here, or it is switched off.")
        }
        return gate.refusal(request.address, request.header("authorization")) ?: part()
    }

    private fun api(request: HttpRequest, path: String, hasWindows: Boolean): HttpResponse = when {
        path.isEmpty() -> if (request.method == GET) json(overview()) else wrongMethod(GET)
        path == CONTROLS -> if (request.method == GET) json(JSONObject().put(CONTROLS, desk.read())) else wrongMethod(GET)
        path == APPS -> if (request.method == GET) json(JSONObject().put(APPS, apps.list())) else wrongMethod(GET)
        path == "$APPS/icons" -> if (request.method == POST) icons(request) else wrongMethod(POST)
        path.startsWith("$APPS/") -> app(request, path.removePrefix("$APPS/"))
        path.startsWith("$CONTROLS/") -> control(request, path.removePrefix("$CONTROLS/"))
        hasWindows && path == "dialog" -> window(request, windows.show)
        hasWindows && path == "dialog/close" -> window(request, windows.close)
        else -> error(NOT_FOUND, "There is nothing here.")
    }

    private fun overview() = JSONObject().apply {
        val device = desk.device
        put("device", JSONObject().put("name", device.name).put("maker", device.maker).put("model", device.model))
        put("version", device.appVersion)
        put("pages", desk.pages())
        put("links", JSONObject().put(CONTROLS, "$API_PATH$CONTROLS").put(APPS, "$API_PATH$APPS").put("dialog", "${API_PATH}dialog").put("help", HELP))
    }

    private fun control(request: HttpRequest, id: String): HttpResponse = when {
        desk.kindOf(id) == null -> unknownControl()
        request.method == GET -> json(desk.read(setOf(id)).getJSONObject(0))
        request.method == POST -> when (val outcome = desk.set(id, request.json().opt("value").takeIf { it != JSONObject.NULL })) {
            is Outcome.Done -> json(outcome.control ?: JSONObject().put("ok", true))
            is Outcome.Invalid -> error(BAD_REQUEST, outcome.why)
            is Outcome.Failed -> error(FAILED, outcome.why)
            Outcome.Unknown -> unknownControl()
        }
        else -> wrongMethod(GET, POST)
    }

    private fun icons(request: HttpRequest): HttpResponse {
        val names = request.json().optJSONArray("packages") ?: throw HttpException(BAD_REQUEST, "Send a list of packages.")
        if (names.length() > MOST_ICONS) throw HttpException(BAD_REQUEST, "Ask for at most $MOST_ICONS at once.")
        return json(JSONObject().put("icons", apps.icons(List(names.length()) { names.optString(it) })))
    }

    private fun app(request: HttpRequest, path: String): HttpResponse {
        val name = path.removeSuffix("/$TARGETS")
        fun unknown() = error(NOT_FOUND, "There is no app with this name.")
        return when {
            path != name -> if (request.method == GET) apps.targets(name)?.let { json(JSONObject().put(TARGETS, it)) } ?: unknown() else wrongMethod(GET)
            request.method == GET -> apps.details(name)?.let(::json) ?: unknown()
            request.method == POST -> apps.order(name, AppOrder.of(request.json()))?.let { error(FAILED, it) } ?: apps.details(name)?.let(::json) ?: unknown()
            else -> wrongMethod(GET, POST)
        }
    }

    private fun unknownControl() = error(NOT_FOUND, "There is no control with this id.")

    private fun window(request: HttpRequest, action: ((String) -> String?) -> Unit): HttpResponse {
        if (request.method != POST) return wrongMethod(POST)
        val body = request.json()
        return try {
            action { name ->
                when (val value = body.opt(name)) {
                    is String, is Number, is Boolean -> "$value"
                    // The buttons, which a broadcast has to send as text.
                    is JSONArray -> "$value"
                    else -> null
                }
            }
            json(JSONObject().put("ok", true))
        } catch (e: WrongKeyException) {
            error(FORBIDDEN, e.message.orEmpty())
        } catch (e: RefusedException) {
            error(BAD_REQUEST, e.message.orEmpty())
        }
    }

    private companion object {
        const val GET = "GET"
        const val POST = "POST"
        const val TARGETS = "targets"
        const val MOST_ICONS = 60
    }
}
