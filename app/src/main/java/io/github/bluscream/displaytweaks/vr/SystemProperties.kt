package io.github.bluscream.displaytweaks.vr

import android.content.Context
import android.provider.Settings
import androidx.core.content.edit
import io.github.bluscream.displaytweaks.privilege.Privileges

private val PROPERTY_LINE = Regex("""\[(.+?)]: \[(.*)]""")

/** Reads the output of `getprop`. Unset properties are missing or empty. */
fun parseProperties(output: String): Map<String, String> =
    output.lineSequence().mapNotNull { PROPERTY_LINE.matchEntire(it.trim())?.destructured }.associate { (name, value) -> name to value }

/**
 * Writes `debug.` properties, which a restart clears. The value from before the first change is journaled, so
 * that it can be put back; after a restart the journal is worth nothing and starts again.
 */
class SystemProperties(private val context: Context) {
    private val journal = context.getSharedPreferences("property_journal", Context.MODE_PRIVATE)

    fun read(): Map<String, String> = Privileges.exec("getprop").let { if (it.ok) parseProperties(it.output) else emptyMap() }

    /** Returns an error, or null on success. An empty value means "not set". */
    fun write(values: Map<String, String>): String? {
        val before = read()
        if (before.isEmpty()) return "The headset's properties can't be read."
        val boot = Settings.Global.getInt(context.contentResolver, Settings.Global.BOOT_COUNT, 0)
        journal.edit(commit = true) {
            val stale = journal.getInt(BOOT, -1) != boot
            if (stale) clear().putInt(BOOT, boot)
            values.keys.filter { stale || !journal.contains(it) }.forEach { putString(it, before[it].orEmpty()) }
        }
        return put(values)
    }

    /** Puts back every value this app changed since the last restart. Returns the error, or null. */
    fun restoreAll(): String? {
        val boot = Settings.Global.getInt(context.contentResolver, Settings.Global.BOOT_COUNT, 0)
        val originals = journal.all.mapNotNull { (name, value) -> (value as? String)?.let { name to it } }.toMap()
        val error = if (originals.isEmpty() || journal.getInt(BOOT, -1) != boot) null else put(originals)
        if (error == null) journal.edit(commit = true) { clear() }
        return error
    }

    private fun put(values: Map<String, String>): String? {
        values.forEach { (name, value) -> Privileges.exec("setprop", name, value) }
        val now = read()
        val refused = values.filter { (name, value) -> now[name].orEmpty() != value }.keys
        return if (refused.isEmpty()) null else "The headset didn't accept ${refused.joinToString()}."
    }

    private companion object {
        const val BOOT = "boot"
    }
}
