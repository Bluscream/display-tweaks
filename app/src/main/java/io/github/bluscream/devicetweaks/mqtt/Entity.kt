package io.github.bluscream.devicetweaks.mqtt

import io.github.bluscream.devicetweaks.light.Lamp
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.roundToInt

/** Home Assistant's kinds of controls. */
enum class Kind(val platform: String) {
    SWITCH("switch"), SELECT("select"), NUMBER("number"), BUTTON("button"), LIGHT("light"),

    /** Takes and gives a [Lamp] as JSON. */
    LAMP("light"),
}

/** Home Assistant shows "unknown" for this. */
const val UNKNOWN = "None"
private const val ON = "ON"
private const val OFF = "OFF"
private const val PRESS = "PRESS"

/**
 * One control in Home Assistant, for a device whose state is an [S]. [read] is null while the state isn't known, and
 * [write] returns an error, or null on success. [write] only ever gets values that fit the control.
 */
class Entity<S>(
    val id: String,
    val name: String,
    val kind: Kind,
    val options: List<String> = emptyList(),
    val range: IntRange = 0..100,
    val unit: String? = null,
    /** Shown apart from the main controls. */
    val isConfig: Boolean = false,
    /** Added switched off, because few people need it or something else shows it already. */
    val isRare: Boolean = false,
    private val read: (S) -> String? = { null },
    private val write: (String) -> String?,
) {
    fun state(from: S): String = read(from) ?: if (kind == Kind.LAMP) """{"state":null}""" else UNKNOWN

    /** Carries out what Home Assistant sent. */
    fun command(payload: String): String? {
        val value = when (kind) {
            Kind.SWITCH, Kind.LIGHT -> payload.takeIf { it == ON || it == OFF }
            Kind.SELECT -> payload.takeIf { it in options }
            Kind.NUMBER -> payload.toFloatOrNull()?.takeIf { it.isFinite() }?.roundToInt()?.takeIf { it in range }?.toString()
            Kind.BUTTON -> payload.takeIf { it == PRESS }
            Kind.LAMP -> payload.takeIf { Lamp.command(it, Lamp(isOn = false)) != null }
        }
        return if (value == null) "$name can't be set to that." else write(value)
    }

    fun describe(base: String, isKnown: Boolean = false): JSONObject = JSONObject().apply {
        put("platform", kind.platform)
        put("name", name)
        put("unique_id", "${base.substringAfterLast('/')}_$id")
        put("command_topic", "$base/$id/set")
        if (kind != Kind.BUTTON) put("state_topic", "$base/$id/state")
        if (isConfig) put("entity_category", "config")
        if (isRare || isKnown) put("enabled_by_default", false)
        if (kind == Kind.SELECT) put("options", JSONArray(options))
        if (kind == Kind.NUMBER) put("min", range.first).put("max", range.last).put("mode", "slider")
        if (kind == Kind.LAMP) put("schema", "json").put("supported_color_modes", JSONArray(options))
        unit?.let { put("unit_of_measurement", it) }
    }

    companion object {
        fun <S> switch(
            id: String, name: String, isConfig: Boolean = false, isRare: Boolean = false,
            read: (S) -> Boolean?, write: (Boolean) -> String?,
        ) = Entity<S>(
            id, name, Kind.SWITCH, isConfig = isConfig, isRare = isRare,
            read = { state -> read(state)?.let { if (it) ON else OFF } }, write = { write(it == ON) },
        )

        fun <S> light(id: String, name: String, read: (S) -> Boolean?, write: (Boolean) -> String?) = Entity<S>(
            id, name, Kind.LIGHT, read = { state -> read(state)?.let { if (it) ON else OFF } }, write = { write(it == ON) },
        )

        /** With a brightness, and a colour if it [isColored]. */
        fun <S> lamp(id: String, name: String, isColored: Boolean, read: (S) -> Lamp?, write: (String) -> String?) =
            Entity<S>(id, name, Kind.LAMP, options = listOf(if (isColored) "rgb" else "brightness"), read = { read(it)?.write() }, write = write)

        fun <S> button(id: String, name: String, isRare: Boolean = false, press: () -> String?) =
            Entity<S>(id, name, Kind.BUTTON, isRare = isRare) { press() }

        fun <S> number(id: String, name: String, range: IntRange, unit: String? = "%", read: (S) -> Int?, write: (Int) -> String?) =
            Entity<S>(id, name, Kind.NUMBER, range = range, unit = unit, read = { read(it)?.toString() }, write = { write(it.toInt()) })

        /** [options] maps what is shown to what is stored. A stored value without a name counts as unknown. */
        fun <S> select(
            id: String, name: String, options: List<Pair<String, String>>, isConfig: Boolean = false,
            same: (String, String) -> Boolean = { a, b -> a == b }, read: (S) -> String?, write: (String) -> String?,
        ) = Entity<S>(
            id, name, Kind.SELECT, options.map { it.first }, isConfig = isConfig,
            read = { state -> read(state)?.let { stored -> options.firstOrNull { same(it.second, stored) }?.first } },
            write = { shown -> write(options.first { it.first == shown }.second) },
        )
    }
}

data class DeviceDescription(val name: String, val maker: String, val model: String, val appVersion: String)

/** What Home Assistant's own app has sensors for: brightness, display timeout, rotation and media volume. */
val KNOWN_TO_COMPANION = setOf("brightness", "system_screen_off_timeout", "rotation", "media_volume")

/**
 * Home Assistant's "device discovery": one message that describes the device with all its controls. The [known] ones
 * start switched off, because Home Assistant has them from elsewhere. It only heeds that when it first sees them.
 */
fun discovery(device: DeviceDescription, base: String, entities: List<Entity<*>>, known: Set<String> = emptySet()): String = JSONObject().apply {
    put(
        "device",
        JSONObject().put("identifiers", JSONArray(listOf(base.substringAfterLast('/')))).put("name", device.name)
            .put("manufacturer", device.maker).put("model", device.model).put("sw_version", device.appVersion),
    )
    put("origin", JSONObject().put("name", "Device Tweaks").put("sw_version", device.appVersion))
    put("availability_topic", "$base/status")
    put("components", JSONObject().apply { entities.forEach { put(it.id, it.describe(base, it.id in known)) } })
}.toString()
