package io.github.bluscream.displaytweaks.vr

import android.content.SharedPreferences
import androidx.core.content.edit
import io.github.bluscream.displaytweaks.privilege.ExecResult

private val PROPERTY_LINE = Regex("""\[(.+?)]: \[(.*)]""")

/** Reads the output of `getprop`. Unset properties are missing or empty. */
fun parseProperties(output: String): Map<String, String> =
    output.lineSequence().mapNotNull { PROPERTY_LINE.matchEntire(it.trim())?.destructured }.associate { (name, value) -> name to value }

/**
 * Writes `debug.` properties, which a restart clears. The value from before the first change is journaled, so
 * that it can be put back; after a restart, when [boot] is another number, the journal is worth nothing.
 */
class SystemProperties(
    private val journal: SharedPreferences,
    private val boot: () -> Int,
    private val exec: (List<String>) -> ExecResult,
) {
    /** Empty when they can't be read. */
    fun read(): Map<String, String> = exec(listOf("getprop")).let { if (it.ok) parseProperties(it.output) else emptyMap() }

    /** Returns an error, or null on success. An empty value means "not set". */
    fun write(values: Map<String, String>): String? {
        val before = read()
        if (before.isEmpty()) return UNREADABLE
        journal.edit(commit = true) {
            val stale = isStale()
            if (stale) clear().putInt(BOOT, boot())
            values.keys.filter { stale || !journal.contains(it) }.forEach { putString(it, before[it].orEmpty()) }
        }
        return put(values)
    }

    /** Puts back every value this app changed since the last restart. Returns the error, or null. */
    fun restoreAll(): String? {
        val originals = journal.all.mapNotNull { (name, value) -> (value as? String)?.let { name to it } }.toMap()
        val error = if (originals.isEmpty() || isStale()) null else put(originals)
        if (error == null) journal.edit(commit = true) { clear() }
        return error
    }

    private fun isStale() = journal.getInt(BOOT, -1) != boot()

    private fun put(values: Map<String, String>): String? {
        val complaints = values.map { (name, value) -> exec(listOf("setprop", name, value)).output }.filter { it.isNotBlank() }
        val now = read()
        // Without this, a dead shell would look as if every property had been cleared.
        if (now.isEmpty()) return UNREADABLE
        val refused = values.filter { (name, value) -> now[name].orEmpty() != value }.keys
        return if (refused.isEmpty()) null else "The headset didn't accept ${refused.joinToString()}. ${complaints.joinToString(" ")}".trim()
    }

    private companion object {
        const val BOOT = "boot"
        const val UNREADABLE = "The headset's properties can't be read."
    }
}
