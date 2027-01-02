package io.github.bluscream.devicetweaks.remote

import androidx.annotation.StringRes
import org.json.JSONArray
import org.json.JSONObject

/** How an order ended. */
sealed interface Outcome {
    /** [control] as it is now, or null for a button, which has no state. */
    data class Done(val control: JSONObject?) : Outcome
    data object Unknown : Outcome

    /** The value doesn't fit, so nothing was tried. */
    data class Invalid(val why: String) : Outcome

    /** The device refused or couldn't. */
    data class Failed(val why: String) : Outcome
}

/**
 * The controls of a device as JSON, for the API, MCP and the dashboard. [snapshot] reads everything at once, [prepare] runs
 * before every order and [changed] after it. One at a time, so that no answer shows a half-applied change. Blocks.
 */
class ControlDesk<S>(
    val device: DeviceDescription,
    private val controls: List<Placed<S>>,
    private val text: (Int) -> String,
    private val snapshot: () -> S,
    private val prepare: () -> Unit,
    private val changed: () -> Unit,
    private val log: (String, Throwable?) -> Unit,
) {
    private val byId = controls.associateBy { it.entity.id }

    /** The pages that have something on them, in the order of the app. */
    fun pages(): JSONArray = JSONArray(
        RemotePage.entries.filter { page -> controls.any { it.place.page == page } }
            .map { JSONObject().put("id", it.key).put("title", text(it.title)) },
    )

    fun kindOf(id: String): Kind? = byId[id]?.entity?.kind

    /** What there is, without what it is set to. Needs nothing from the device. Null filters let everything through. */
    fun list(page: String? = null, kind: String? = null, search: String? = null): JSONArray = JSONArray(
        controls.filter {
            (page == null || it.place.page.key == page) && (kind == null || it.entity.kind.key == kind) &&
                (search == null || search.lowercase() in "${it.entity.id} ${it.entity.name} ${text(it.place.card)}".lowercase())
        }.map(::describe),
    )

    /** The controls with these [ids], or all, with what they are set to. */
    fun read(ids: Set<String>? = null): JSONArray = synchronized(this) {
        val state = snapshot()
        JSONArray(
            controls.filter { ids == null || it.entity.id in ids }.map {
                describe(it).put("value", valueOf(it.entity, it.entity.state(state))).put("available", it.entity.isAvailable(state))
            },
        )
    }

    /** [value] is what JSON has for it, or null without any. */
    fun set(id: String, value: Any?): Outcome {
        val entity = byId[id]?.entity ?: return Outcome.Unknown
        val payload = payloadOf(entity, value)?.takeIf(entity::accepts) ?: return Outcome.Invalid("${entity.name} can't be set to that. ${hint(entity)}")
        return synchronized(this) {
            val error = try {
                prepare()
                entity.command(payload)
            } catch (e: RuntimeException) {
                // Whatever a command runs into, a request from the network must not end the app.
                log(id, e)
                "It failed: ${e.javaClass.simpleName}"
            } finally {
                changed()
            }
            when {
                error != null -> Outcome.Failed(error)
                entity.kind == Kind.BUTTON -> Outcome.Done(null)
                else -> Outcome.Done(read(setOf(id)).getJSONObject(0))
            }
        }
    }

    private fun describe(placed: Placed<S>) = JSONObject().apply {
        val entity = placed.entity
        put("id", entity.id).put("name", entity.name).put("kind", entity.kind.key)
        put("page", placed.place.page.key).put("card", text(placed.place.card))
        placed.group?.let { put("group", it) }
        when (entity.kind) {
            Kind.SELECT -> put("options", JSONArray(entity.options))
            Kind.NUMBER -> put("min", entity.range.first).put("max", entity.range.last)
            Kind.LAMP -> put("colored", entity.options == listOf("rgb"))
            else -> Unit
        }
        entity.unit?.takeIf { entity.kind == Kind.NUMBER }?.let { put("unit", it) }
        entity.default?.let { put("default", it) }
    }
}

val RemotePage.key get() = name.lowercase()
val Kind.key get() = name.lowercase()

/** Of a [state] in the words of Home Assistant. Null where it can't be read. */
private fun valueOf(entity: Entity<*>, state: String): Any = when (entity.kind) {
    Kind.SWITCH, Kind.LIGHT -> mapOf(ON to true, OFF to false)[state]
    Kind.NUMBER -> state.toIntOrNull()
    Kind.SELECT -> state.takeIf { it in entity.options }
    Kind.BUTTON -> null
    Kind.LAMP -> JSONObject(state).takeIf { !it.isNull("state") }
} ?: JSONObject.NULL

/** The other way round. Null for a value of the wrong type. */
private fun payloadOf(entity: Entity<*>, value: Any?): String? = when (entity.kind) {
    Kind.SWITCH, Kind.LIGHT -> (value as? Boolean)?.let { if (it) ON else OFF }
    Kind.NUMBER -> (value as? Number)?.toString()
    Kind.SELECT -> value as? String
    Kind.BUTTON -> PRESS.takeIf { value == null || value == "press" }
    Kind.LAMP -> if (value is Boolean) JSONObject().put("state", if (value) ON else OFF).toString() else (value as? JSONObject)?.toString()
}

private fun hint(entity: Entity<*>): String = when (entity.kind) {
    Kind.SWITCH, Kind.LIGHT -> "Send true or false."
    Kind.NUMBER -> "Send a number from ${entity.range.first} to ${entity.range.last}."
    Kind.SELECT -> "Send one of: ${entity.options.joinToString()}."
    Kind.BUTTON -> "It is a button: send \"press\", or no value."
    Kind.LAMP -> "Send true, false or {\"state\":\"ON\",\"brightness\":0 to 255,\"color\":{\"r\":255,\"g\":0,\"b\":0}}."
}
