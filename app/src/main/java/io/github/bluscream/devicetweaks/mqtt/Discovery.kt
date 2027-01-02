package io.github.bluscream.devicetweaks.mqtt

import io.github.bluscream.devicetweaks.remote.DeviceDescription
import io.github.bluscream.devicetweaks.remote.Entity
import io.github.bluscream.devicetweaks.remote.Kind
import org.json.JSONArray
import org.json.JSONObject

/** One control as Home Assistant wants to hear about it. */
fun Entity<*>.describe(base: String, isKnown: Boolean = false): JSONObject = JSONObject().apply {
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
