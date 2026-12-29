package io.github.bluscream.displaytweaks.vr

import android.content.SharedPreferences
import androidx.core.content.edit
import io.github.bluscream.displaytweaks.privilege.ExecResult

private const val UPDATER = "com.oculus.updater"

/** Whether `pm list packages -d` names Meta's updater, which is a disabled app then. */
fun updaterDisabled(disabledPackages: String): Boolean = "package:$UPDATER" in disabledPackages.lines().map { it.trim() }

/**
 * Meta's updater app, which can be switched off. It stays off across restarts. Newer versions of Horizon OS protect
 * it: there, updates that are blocked stay blocked, because blocking them again would be impossible.
 */
class Updater(private val prefs: SharedPreferences, private val exec: (List<String>) -> ExecResult) {
    /** Null when the headset doesn't say. */
    fun isBlocked(): Boolean? =
        exec(listOf("pm", "list", "packages", "-d")).let { if (it.ok) updaterDisabled(it.output) else null }

    /** Returns an error, or null on success. */
    fun setBlocked(block: Boolean): String? {
        // Nothing to do, and a block that something else made must not count as this app's.
        val before = isBlocked() ?: return UNKNOWN
        if (before == block) return null
        // Blocking what is blocked already changes nothing, but shows whether it could be done again.
        if (!block && !accepted(disable())) return ONE_WAY
        val result = if (block) disable() else exec(listOf("pm", "enable", "--user", "0", UPDATER))
        val now = isBlocked() ?: return UNKNOWN
        if (now != block) return if ("protected" in result.output) PROTECTED else "The headset refused: ${result.output}"
        prefs.edit(commit = true) { putBoolean(OURS, block) }
        return null
    }

    /** Allows updates again, but only if this app blocked them: the owner may have done it another way, and means it. */
    fun restore(): String? = if (prefs.getBoolean(OURS, false)) setBlocked(false) else null

    /** Shell may not use plain "disable" on system apps, only "disable-user". */
    private fun disable() = exec(listOf("pm", "disable-user", "--user", "0", UPDATER))

    /** Not only the exit code, because a wrong "yes" here can't be put right. */
    private fun accepted(result: ExecResult) =
        result.ok && "Exception" !in result.output && "protected" !in result.output

    private companion object {
        const val OURS = "updates_blocked"
        const val UNKNOWN = "The headset doesn't say whether its updater is on."
        const val PROTECTED = "This version of Horizon OS protects its updater, so updates can't be blocked."
        const val ONE_WAY =
            "Updates stay blocked: this version of Horizon OS protects its updater, so you couldn't block them again."
    }
}
