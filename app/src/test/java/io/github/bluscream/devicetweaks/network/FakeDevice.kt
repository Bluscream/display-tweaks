package io.github.bluscream.devicetweaks.network

import io.github.bluscream.devicetweaks.dialog.RefusedException
import io.github.bluscream.devicetweaks.dialog.WrongKeyException
import io.github.bluscream.devicetweaks.light.Lamp
import io.github.bluscream.devicetweaks.remote.ControlDesk
import io.github.bluscream.devicetweaks.remote.DeviceDescription
import io.github.bluscream.devicetweaks.remote.Entity
import io.github.bluscream.devicetweaks.remote.RemotePage
import io.github.bluscream.devicetweaks.remote.on
import org.json.JSONArray
import org.json.JSONObject

const val TOKEN = "0123456789abcdef"

/** A device that only exists in memory. */
class FakeDevice {
    val state = mutableMapOf<String, Any?>("dim" to 20, "blur" to true, "size" to "1", "led" to Lamp(isOn = true, 100, listOf(1, 2, 3)), "gone" to null)
    val events = mutableListOf<String>()
    var settings = NetworkSettings(api = true, mcp = true, dashboard = true)
    var token = TOKEN
    var now = 0L

    private fun write(name: String, value: Any?): String? {
        events += "$name=$value"
        state[name] = value
        return null
    }

    private val controls = listOf<Entity<Map<String, Any?>>>(
        Entity.number("dim", "Dim", 0..90, default = 0, read = { it["dim"] as Int? }) { write("dim", it) },
        Entity.switch("blur", "Blur", read = { it["blur"] as Boolean? }) { write("blur", it) },
        Entity.select("size", "Size", listOf("Small" to "1", "Big" to "2"), read = { it["size"] as String? }) { write("size", it) },
        Entity.lamp("led", "LED", isColored = true, read = { it["led"] as Lamp? }) { write("led", Lamp.command(it, Lamp(isOn = false))) },
        Entity.switch("gone", "Gone", read = { it["gone"] as Boolean? }) { "This needs root." },
    ).on(RemotePage.DISPLAY, CARD) + listOf<Entity<Map<String, Any?>>>(
        Entity.button("reboot", "Reboot") { write("reboot", "pressed") },
        Entity.button("crash", "Crash") { throw IllegalStateException("secret detail") },
    ).on(RemotePage.REMOTE, CARD)

    val desk = ControlDesk(
        DeviceDescription("Tablet", "Maker", "T1", "1.0"), controls, text = { if (it == CARD) "Card" else "Text $it" }, snapshot = { state.toMap() },
        prepare = { events += "prepare" }, changed = { events += "changed" }, log = { text, _ -> events += "log $text" },
    )

    val site = Site(
        { settings }, TokenGate({ token }, { now }), desk,
        Windows(
            show = { extra -> if (extra("key") != "k") throw WrongKeyException("wrong key") else events += "show ${extra("buttons")} ${extra("timeout")}" },
            close = { extra -> throw RefusedException("There is no window ${extra("id")}.") },
        ),
        apps = object : Apps {
            override fun list() = JSONArray().put(JSONObject().put("name", "Example"))
            override fun icons(names: List<String>) = JSONObject().apply { names.forEach { put(it, "data:") } }
            override fun details(name: String) = if (name == "org.example") JSONObject().put("package", name) else null
            override fun targets(name: String) = if (name == "org.example") JSONArray().put(JSONObject().put("link", name)) else null
            override fun order(name: String, order: AppOrder): String? {
                events += "$name $order"
                return if (order == AppOrder.Firewall) "It failed." else null
            }
        },
        file = { "file $it".toByteArray() },
    )

    fun ask(
        method: String, path: String, body: String = "", token: String? = TOKEN, headers: Map<String, String> = emptyMap(), address: String = "192.168.1.9",
    ): HttpResponse {
        val all = mapOf("host" to "192.168.1.5:10001", "content-type" to "application/json") +
            listOfNotNull(token?.let { "authorization" to "Bearer $it" }) + headers.mapKeys { it.key.lowercase() }
        val request = HttpRequest(method, path, all, address) { body.toByteArray() }
        return try {
            site.answer(request)
        } catch (e: HttpException) {
            // As the server does it.
            error(e.status, e.message.orEmpty())
        }
    }

    private companion object {
        const val CARD = 7
    }
}

val HttpResponse.content get() = JSONObject(String(body))

fun JSONArray.objects(): List<JSONObject> = List(length(), ::getJSONObject)
