package io.github.bluscream.devicetweaks.settings

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

private const val FORMAT = "tweaks-settings"
private const val VERSION = 1

/** What belongs to the person, and fits every device. */
private val CHOICES = setOf("automation", "dialogs", "mqtt", "network", "adb_guard", "app_button", "rotation_buttons")

/** What belongs to this kind of device. */
private val DEVICE = setOf("effects", "night_mode")

/**
 * What was set before the app changed it. Without these, another app can't restore it. Commands for a root shell are
 * deliberately missing: a file must not be able to bring any.
 */
private val RECORDS = setOf("settings_journal", "app_journal", "property_journal", "policies", "blocks", "color_engine", "rotation", "vr")

/** Whoever reads the file must not be able to control the device or the broker, unless the user wants them in it. */
private val SECRETS = setOf("automation" to "token", "dialogs" to "key", "mqtt" to "password")

/** Names this one device at the broker. Two with the same would throw each other out, so only a successor takes it over. */
private val IDENTITY = "mqtt" to "id"

/** What lets the network in is decided on each device anew. Without them in the file, they are off after loading it. */
private val ENTRANCES = setOf("network" to "api", "network" to "mcp", "network" to "dashboard")

/** What a file switches on that lets others in. Shown before it is loaded. */
enum class Opening { MQTT, NETWORK, AUTOMATION, WINDOWS, ADB }

typealias Stores = Map<String, Map<String, Any>>

data class SettingsFile(val model: String, val stores: Stores) {
    /**
     * The part that an app on a device of this [model] may take over. [isUnused] tells whether it hasn't recorded
     * anything there.
     */
    fun fitting(model: String, withSecrets: Boolean = false, isUnused: (String) -> Boolean): Stores = stores.filterKeys { store ->
        store in CHOICES || model == this.model && (store in DEVICE || store in RECORDS && RECORDS.all(isUnused))
    }.mapValues { (store, values) ->
        values.filter { (key, value) -> maySwap(store, key, value, withSecrets) && (model == this.model || store to key != IDENTITY && store to key !in ENTRANCES) }
    }

    /** [Opening]s that loading this on a device of this [model] would bring. */
    fun openings(model: String): Set<Opening> {
        val fits = fitting(model) { true }
        fun isOn(store: String, key: String) = fits[store]?.get(key) == true
        return setOfNotNull(
            Opening.MQTT.takeIf { isOn("mqtt", "enabled") },
            Opening.NETWORK.takeIf { listOf("api", "mcp", "dashboard").any { isOn("network", it) } },
            Opening.AUTOMATION.takeIf { isOn("automation", "enabled") },
            Opening.WINDOWS.takeIf { isOn("dialogs", "enabled") },
            Opening.ADB.takeIf { isOn("adb_guard", "enabled") },
        )
    }

    val hasSecrets get() = SECRETS.any { (store, key) -> stores[store]?.containsKey(key) == true }
    val broker get() = stores["mqtt"]?.get("host") as? String

    fun write(withSecrets: Boolean = false): String = JSONObject().put("format", FORMAT).put("version", VERSION).put("model", model).put(
        "stores",
        JSONObject(
            stores.mapValues { (store, values) ->
                JSONObject(values.filter { (key, value) -> maySwap(store, key, value, withSecrets) }.mapValues { (_, value) -> typed(value) })
            },
        ),
    ).toString(2)

    companion object {
        /** Throws a [JSONException] for anything that isn't such a file. */
        fun read(text: String): SettingsFile {
            val json = JSONObject(text)
            if (json.getString("format") != FORMAT || json.getInt("version") != VERSION) throw JSONException("Not a settings file")
            val stores = json.getJSONObject("stores")
            return SettingsFile(
                json.getString("model"),
                stores.keys().asSequence().associateWith { store ->
                    val values = stores.getJSONObject(store)
                    values.keys().asSequence().associateWith { untyped(values.getJSONObject(it)) }.let { usable(store, it) }
                },
            )
        }

        fun of(context: Context, model: String) =
            SettingsFile(model, (CHOICES + DEVICE + RECORDS).associateWith { context.store(it).values() })
    }
}

/** An empty secret is none, and must not replace one. */
private fun maySwap(store: String, key: String, value: Any, withSecrets: Boolean) =
    store to key !in SECRETS || withSecrets && value is String && value.isNotEmpty()

/** What [store] holds after loading [loaded] over its [own] values. Keys of this app stay where the file brings none. */
fun merged(store: String, own: Map<String, Any>, loaded: Map<String, Any>): Map<String, Any> =
    own.filterKeys { key ->
        when {
            // A password belongs to its broker. Another one must not get it, and it must not start to travel unencrypted.
            store == "mqtt" && key == "password" -> listOf("host", "port", "tls").all { (loaded[it] ?: own[it]) == own[it] }
            else -> store to key in SECRETS || store to key == IDENTITY || !isKnown(store, key)
        }
    } + loaded

/** With its type, because a number that comes back as another kind of number makes Android's storage throw. */
private fun typed(value: Any) = JSONObject().apply {
    when (value) {
        is Boolean -> put("boolean", value)
        is Int -> put("int", value)
        is Long -> put("long", value)
        is Float -> put("float", value.toString())
        is Set<*> -> put("set", JSONArray(value.map { "$it" }.sorted()))
        else -> put("text", "$value")
    }
}

private fun untyped(json: JSONObject): Any = when (val type = json.keys().asSequence().singleOrNull() ?: throw JSONException("Not a value")) {
    "boolean" -> json.getBoolean(type)
    "int" -> json.getInt(type)
    "long" -> json.getLong(type)
    "float" -> json.getString(type).toFloatOrNull() ?: throw JSONException("Not a number")
    "set" -> json.getJSONArray(type).let { list -> List(list.length(), list::getString).toSet() }
    "text" -> json.getString(type)
    else -> throw JSONException("Unknown type $type")
}

private fun Context.store(name: String): SharedPreferences = getSharedPreferences(name, Context.MODE_PRIVATE)

private fun SharedPreferences.values(): Map<String, Any> = all.mapNotNull { (key, value) -> value?.let { key to it } }.toMap()

/** Replaces the settings here with those that fit. The app has to start anew right after, because it holds the old ones. */
fun SettingsFile.load(context: Context, model: String, withSecrets: Boolean) =
    fitting(model, withSecrets) { context.store(it).all.isEmpty() }.forEach { (store, values) ->
        val next = merged(store, context.store(store).values(), values)
        context.store(store).edit(commit = true) {
            clear()
            next.forEach { (key, value) -> putAny(key, value) }
        }
    }

private fun SharedPreferences.Editor.putAny(key: String, value: Any) {
    when (value) {
        is Boolean -> putBoolean(key, value)
        is Int -> putInt(key, value)
        is Long -> putLong(key, value)
        is Float -> putFloat(key, value)
        is Set<*> -> putStringSet(key, value.map { "$it" }.toSet())
        else -> putString(key, "$value")
    }
}
