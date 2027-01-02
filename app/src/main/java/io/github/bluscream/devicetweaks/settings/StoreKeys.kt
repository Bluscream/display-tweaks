package io.github.bluscream.devicetweaks.settings

private const val SECRET_LENGTH = 32

/** Wi-Fi networks are stored as "access point name". This stands for one that trusts whichever asks first. */
private const val ANY_ACCESS_POINT = "? "

private typealias Check = (Any) -> Boolean

private val BOOL: Check = { it is Boolean }
/** For what a file may switch on but not off: encryption, without which others could read the token. */
private val ON: Check = { it == true }
private val INT: Check = { it is Int }
private val LONG: Check = { it is Long }
private val FLOAT: Check = { it is Float && it.isFinite() }
private val TEXT: Check = { it is String }
private val SET: Check = { it is Set<*> }

/** As long as the app makes them: a short one could be guessed. */
private val SECRET: Check = { it is String && it.length >= SECRET_LENGTH }
private val MATRIX: Check = { it is String && it.split(' ').run { size == 16 && all { number -> number.toFloatOrNull()?.isFinite() == true } } }

/**
 * Everything that a file may bring for each store, with its type. Android's storage throws when a value has another type
 * than the app asks for, which would end the app at every start.
 */
private val KEYS: Map<String, Map<String, Check>> = mapOf(
    "automation" to mapOf("enabled" to BOOL, "require_token" to BOOL, "panic_lifts_privacy" to BOOL, "token" to SECRET),
    "dialogs" to mapOf("enabled" to BOOL, "hosts" to TEXT, "key" to SECRET),
    "mqtt" to mapOf(
        "enabled" to BOOL, "host" to TEXT, "port" to INT, "tls" to BOOL, "user" to TEXT, "password" to TEXT, "prefix" to TEXT, "id" to TEXT,
    ),
    "network" to mapOf("api" to BOOL, "mcp" to BOOL, "dashboard" to BOOL, "port" to INT, "tls" to ON),
    "adb_guard" to mapOf("enabled" to BOOL, "trusted" to SET, "root" to BOOL, "last" to TEXT, "last_millis" to LONG),
    // Its other key is who had the button before, which only this device knows.
    "app_button" to mapOf("links" to TEXT),
    "rotation_buttons" to mapOf("sensor" to TEXT, "forced" to BOOL, "notification" to BOOL, "buttons" to TEXT),
    "effects" to listOf("dark", "white", "filter", "filter_hue", "zoom", "unlock_key", "proven_key").associateWith { INT } +
        listOf("gain", "contrast", "saturation", "red", "green", "blue", "mirror_saturation", "shift_x", "shift_y").associateWith { FLOAT } +
        mapOf("seen_keys" to SET, "button" to BOOL, "at_timeout" to TEXT),
    // Its other keys are what was set before night mode, which stays with the app that switched it on.
    "night_mode" to mapOf("parts" to SET),
    "rotation" to mapOf("ignoring_apps_before" to BOOL),
    "vr" to mapOf("sensor_off_boot" to INT, "governor" to TEXT, "governor_boot" to INT, "updates_blocked" to BOOL),
    // The restart that its records belong to. The records themselves are in NAMED.
    "property_journal" to mapOf("boot" to INT),
    "color_engine" to listOf("system", "last", "before_last").associateWith { MATRIX },
)

/** Stores whose keys are the names of what was changed. */
private val NAMED: Map<String, Check> =
    mapOf("settings_journal" to TEXT, "app_journal" to TEXT, "property_journal" to TEXT, "policies" to BOOL, "blocks" to BOOL)

fun isKnown(store: String, key: String): Boolean = store in NAMED || KEYS[store]?.containsKey(key) == true

/** The [values] for a [store] without everything that the app wouldn't have written itself. */
fun usable(store: String, values: Map<String, Any>): Map<String, Any> = values.filter { (key, value) ->
    val check = KEYS[store]?.get(key) ?: NAMED[store]
    check != null && check(value)
}.mapValues { (key, value) ->
    if (store == "adb_guard" && key == "trusted" && value is Set<*>) value.filterNot { "$it".startsWith(ANY_ACCESS_POINT) }.toSet() else value
}
