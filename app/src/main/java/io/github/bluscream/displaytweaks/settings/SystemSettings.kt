package io.github.bluscream.displaytweaks.settings

import android.content.Context
import androidx.core.content.edit
import io.github.bluscream.displaytweaks.privilege.Privileges

/** A row of Android's settings tables. */
data class SettingKey(val namespace: String, val name: String) {
    override fun toString() = "$namespace/$name"
}

/** Finds [keys] in lines like `global/zen_mode=0`. Unset keys are missing. */
fun parseTables(output: String, keys: List<SettingKey>): Map<SettingKey, String> {
    val values = output.lineSequence().filter { '=' in it }.associate { it.substringBefore('=') to it.substringAfter('=') }
    return keys.mapNotNull { key -> values[key.toString()]?.let { key to it } }.filter { it.second != "null" }.toMap()
}

/**
 * Reads and writes system settings through a shell, because Android hides many of them from normal apps.
 * The value from before the first change is journaled, so that everything can be put back.
 */
class SystemSettings(context: Context) {
    /** Changed all day long, by the user and by Android, so an old value is worth nothing. */
    private val notJournaled = setOf("system/screen_brightness", "system/screen_brightness_mode")

    private val journal = context.getSharedPreferences("settings_journal", Context.MODE_PRIVATE)

    val changedKeys: Set<String> get() = journal.all.keys

    /** The current values, in one command; unset keys are missing. */
    fun read(keys: List<SettingKey>): Map<SettingKey, String> = readOrNull(keys).orEmpty()

    /** Like [read], but null when nothing can be read. */
    fun readOrNull(keys: List<SettingKey>): Map<SettingKey, String>? {
        // Whole tables, because every call of `settings` starts a process and there are dozens of keys.
        val script = keys.map { it.namespace }.distinct().joinToString("; ") { "settings list $it | sed 's|^|$it/|'" }
        val result = Privileges.exec("sh", "-c", script)
        return if (result.ok) parseTables(result.output, keys) else null
    }

    /** Writes [value], or removes the key when it is null. Returns an error, or null on success. */
    fun write(key: SettingKey, value: String?): String? {
        val before = Privileges.exec("settings", "get", key.namespace, key.name)
        if (!before.ok) return "${key.name} can't be read: ${before.output}"
        if (key.toString() !in notJournaled && !journal.contains(key.toString())) journal.edit(commit = true) { putString(key.toString(), before.output) }
        return put(key, value)
    }

    /** Puts back every value this app changed, apart from [kept]. Returns the errors. */
    fun restoreAll(kept: Set<SettingKey> = emptySet()): List<String> = journal.all.filterKeys { id ->
        id !in notJournaled && kept.none { it.toString() == id }
    }.mapNotNull { (id, original) ->
        val key = SettingKey(id.substringBefore('/'), id.substringAfter('/'))
        val error = put(key, (original as String).takeIf { it != UNSET })
        if (error == null) journal.edit(commit = true) { remove(id) }
        error
    }

    /** Puts back one value, if this app changed it. */
    fun restore(key: SettingKey): String? {
        val original = journal.getString(key.toString(), null) ?: return null
        val error = put(key, original.takeIf { it != UNSET })
        if (error == null) journal.edit(commit = true) { remove(key.toString()) }
        return error
    }

    /** Like [write], but without a record of what was there. For rows that others share, where an old value would harm them. */
    fun put(key: SettingKey, value: String?): String? {
        if (value == null) {
            Privileges.exec("settings", "delete", key.namespace, key.name)
        } else {
            Privileges.exec("settings", "put", key.namespace, key.name, value)
        }
        val now = Privileges.exec("settings", "get", key.namespace, key.name).output
        return if (now == (value ?: UNSET)) null else "Android didn't accept ${key.name}."
    }

    private companion object {
        /** What `settings get` prints for a missing key. */
        const val UNSET = "null"
    }
}
