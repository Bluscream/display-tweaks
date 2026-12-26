package io.github.bluscream.displaytweaks.night

import android.content.Context
import androidx.core.content.edit
import io.github.bluscream.displaytweaks.privilege.Privileges

private val FILE_MODE = Regex("""[0-7]{3,4} /sys/class/leds/\w+/\w+""")

/** Keeps only lines like `664 /sys/class/leds/red/brightness`, because they become part of a root command. */
fun parseModes(output: String): List<String> = output.lines().map { it.trim() }.filter { FILE_MODE.matches(it) }

/**
 * Turns the notification and charging LEDs off and takes away the light service's write access, so that it
 * can't turn them on again. Needs root. A reboot undoes it by itself, because these files live in the kernel.
 */
class LedBlocker(context: Context) {
    private val prefs = context.getSharedPreferences("leds", Context.MODE_PRIVATE)

    /** Returns an error, or null on success. */
    fun block(): String? {
        val modes = parseModes(root("for f in $FILES; do [ -f \$f ] && stat -c '%a %n' \$f; done; true").output)
        val writable = modes.filterNot { it.startsWith("$BLOCKED ") }
        if (modes.isEmpty()) return "No notification LED was found."
        if (writable.isEmpty()) return null
        prefs.edit(commit = true) { putString(MODES, writable.joinToString("\n")) }
        val files = writable.joinToString(" ") { it.substringAfter(' ') }
        val result = root("for f in $files; do echo 0 > \$f; chmod $BLOCKED \$f || exit 1; done")
        return if (result.ok) null else "The LEDs can't be turned off: ${result.output}"
    }

    fun unblock(): String? {
        val modes = parseModes(prefs.getString(MODES, null).orEmpty())
        if (modes.isEmpty()) return null
        val result = root(modes.joinToString(" && ") { "chmod $it" })
        if (!result.ok) return "The LEDs can't be given back: ${result.output}"
        prefs.edit(commit = true) { clear() }
        return null
    }

    private fun root(script: String) = Privileges.execAsRoot(listOf("sh", "-c", script))

    private companion object {
        const val MODES = "modes"
        const val BLOCKED = "444"

        // Only the indicator colours: the camera flash and the backlight are LEDs to the kernel too.
        const val FILES = "/sys/class/leds/red/brightness /sys/class/leds/green/brightness " +
            "/sys/class/leds/blue/brightness /sys/class/leds/white/brightness"
    }
}
