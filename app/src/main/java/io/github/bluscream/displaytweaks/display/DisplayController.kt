package io.github.bluscream.displaytweaks.display

import io.github.bluscream.displaytweaks.privilege.Privileges

data class DisplayState(val size: Overridable<ScreenSize>, val density: Overridable<Int>) {
    val overrides get() = Overrides(size.override, density.override)
}

/** Reads and changes size and density. Every call blocks on a shell command. Errors are user-facing text. */
class DisplayController {
    fun read(): DisplayState? {
        val size = WmOutput.size(Privileges.exec("wm", "size").output) ?: return null
        val density = WmOutput.density(Privileges.exec("wm", "density").output) ?: return null
        return DisplayState(size, density)
    }

    /** Like [write], but refuses what nobody could use. */
    fun set(wanted: Overrides): String? {
        val current = read() ?: return UNREADABLE
        return rejectionReason(current.size.physical, current.density.physical, wanted) ?: write(wanted)
    }

    /** Returns an error, or null on success. */
    fun write(wanted: Overrides): String? {
        Privileges.exec(*sizeCommand(wanted.size).toTypedArray())
        Privileges.exec(*densityCommand(wanted.density).toTypedArray())
        val now = read() ?: return UNREADABLE
        return if (now.overrides.matches(wanted, now)) null else "Android didn't accept the change."
    }

    /** Removes both overrides. Does nothing when there are none, because it makes every app redraw. */
    fun resetToPanel() {
        if (read()?.overrides != Overrides(null, null)) write(Overrides(null, null))
    }

    /** Android drops an override that equals the panel's own value. */
    private fun Overrides.matches(wanted: Overrides, state: DisplayState) =
        (size ?: state.size.physical) == (wanted.size ?: state.size.physical) &&
            (density ?: state.density.physical) == (wanted.density ?: state.density.physical)

    private companion object {
        const val UNREADABLE = "The current display settings can't be read."
    }
}
