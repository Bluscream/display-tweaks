package io.github.bluscream.displaytweaks.settings

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

private const val FORMAT = "tweaks-settings"
private const val VERSION = 1

/** What belongs to the person, and fits every device. */
private val CHOICES = setOf("automation", "dialogs", "mqtt", "adb_guard", "app_button", "rotation_buttons")

/** What belongs to this kind of device. */
private val DEVICE = setOf("effects", "rotation", "night_mode", "vr")

/**
 * What was set before the app changed it. Without these, another app can't restore it. Commands for a root shell are
 * deliberately missing: a file must not be able to bring any.
 */
private val RECORDS = setOf("settings_journal", "app_journal", "property_journal", "policies", "blocks", "color_engine")

/** Whoever reads the file must not be able to control the device or the broker. */
private val SECRETS = setOf("automation" to "token", "dialogs" to "key", "mqtt" to "password")

typealias Stores = Map<String, Map<String, Any>>

data class SettingsFile(val model: String, val stores: Stores) {
    /** The part that an app on a device of this [model] may take over. [isUnused] tells whether it hasn't recorded anything there. */
    fun fitting(model: String, isUnused: (String) -> Boolean): Stores = stores.filterKeys { store ->
        store in CHOICES || model == this.model && (store in DEVICE || store in RECORDS && RECORDS.all(isUnused))
    }.mapValues { (store, values) -> values.filterKeys { store to it !in SECRETS } }

    fun write(): String = JSONObject().put("format", FORMAT).put("version", VERSION).put("model", model).put(
        "stores",
        JSONObject(
            stores.mapValues { (store, values) ->
                JSONObject(values.filterKeys { store to it !in SECRETS }.mapValues { (_, value) -> typed(value) })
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
                    values.keys().asSequence().associateWith { untyped(values.getJSONObject(it)) }
                },
            )
        }

        fun of(context: Context, model: String) =
            SettingsFile(model, (CHOICES + DEVICE + RECORDS).associateWith { context.store(it).all.mapNotNull { (key, value) -> value?.let { key to it } }.toMap() })
    }
}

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

private fun untyped(json: JSONObject): Any = when (val type = json.keys().asSequence().single()) {
    "boolean" -> json.getBoolean(type)
    "int" -> json.getInt(type)
    "long" -> json.getLong(type)
    "float" -> json.getString(type).toFloatOrNull() ?: throw JSONException("Not a number")
    "set" -> json.getJSONArray(type).let { list -> List(list.length(), list::getString).toSet() }
    "text" -> json.getString(type)
    else -> throw JSONException("Unknown type $type")
}

private fun Context.store(name: String): SharedPreferences = getSharedPreferences(name, Context.MODE_PRIVATE)

/** Replaces the settings here with those that fit. The app has to start anew right after, because it holds the old ones. */
fun SettingsFile.load(context: Context, model: String) =
    fitting(model) { context.store(it).all.isEmpty() }.forEach { (store, values) ->
        context.store(store).edit(commit = true) {
            // The keys of this app stay.
            context.store(store).all.keys.filter { store to it !in SECRETS }.forEach(::remove)
            values.forEach { (key, value) -> putAny(key, value) }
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
