package io.github.bluscream.displaytweaks.display

import android.content.Context
import io.github.bluscream.displaytweaks.privilege.Privileges
import java.util.UUID

const val CONFIRM_SECONDS = 15

data class DisplayState(val size: Overridable<ScreenSize>, val density: Overridable<Int>) {
    val overrides get() = Overrides(size.override, density.override)
}

/** Reads and changes size and density. Every call blocks on a shell command. Errors are user-facing text. */
class DisplayController(private val context: Context) {
    private val pending = PendingChange(context)

    val hasPendingChange: Boolean get() = pending.previous != null

    fun read(): DisplayState? {
        val size = WmOutput.size(Privileges.exec("wm", "size").output) ?: return null
        val density = WmOutput.density(Privileges.exec("wm", "density").output) ?: return null
        return DisplayState(size, density)
    }

    /** Applies [wanted] and starts the revert timer first. Returns an error, or null on success. */
    fun tryOut(wanted: Overrides): String? {
        if (hasPendingChange) return "Keep or undo the last change first."
        val current = read() ?: return "The current display settings can't be read."
        rejectionReason(current.size.physical, current.density.physical, wanted)?.let { return it }
        if (!Privileges.canWriteSecureSettings(context)) {
            // Without it an unconfirmed change couldn't be undone after a reboot.
            val granted = Privileges.grantSecureSettings(context)
            if (!granted.ok) return "The safety permission can't be granted: ${granted.output}"
        }
        pending.record(current.overrides)
        val timer = Privileges.exec("sh", "-c", revertScript(current.overrides, MARKER, token(), CONFIRM_SECONDS))
        if (!timer.ok) {
            pending.clear()
            return "The revert timer can't be started: ${timer.output}"
        }
        write(wanted)
        if (read()?.overrides?.matches(wanted, current) == true) return null
        revert()
        return "Android didn't accept the change."
    }

    /** Keeps the change. Returns false when the timer has already undone it. */
    fun confirm(): Boolean {
        // rm without -f fails when the timer has taken the marker.
        val kept = Privileges.exec("rm", MARKER).ok
        pending.clear()
        return kept
    }

    fun revert() {
        pending.previous?.let(::write)
        Privileges.exec("rm", "-f", MARKER)
        pending.clear()
    }

    /** Removes both overrides. Does nothing when there are none, because it makes every app redraw. */
    fun resetToPanel() {
        if (read()?.overrides != Overrides(null, null)) write(Overrides(null, null))
    }

    private fun write(overrides: Overrides) {
        Privileges.exec(*sizeCommand(overrides.size).toTypedArray())
        Privileges.exec(*densityCommand(overrides.density).toTypedArray())
    }

    /** Android drops an override that equals the panel's own value. */
    private fun Overrides.matches(wanted: Overrides, state: DisplayState) =
        (size ?: state.size.physical) == (wanted.size ?: state.size.physical) &&
            (density ?: state.density.physical) == (wanted.density ?: state.density.physical)

    private fun token() = UUID.randomUUID().toString()

    private companion object {
        const val MARKER = "/data/local/tmp/displaytweaks.pending"
    }
}
