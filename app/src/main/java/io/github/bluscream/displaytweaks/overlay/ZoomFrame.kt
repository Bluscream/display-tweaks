package io.github.bluscream.displaytweaks.overlay

import io.github.bluscream.displaytweaks.privilege.Privileges
import io.github.bluscream.displaytweaks.settings.SettingKey
import io.github.bluscream.displaytweaks.settings.SystemSettings

/** Hides what Android draws around a zoomed screen: a settings button and, with root, an orange frame. */
class ZoomFrame(private val settings: SystemSettings) {
    /** Returns an error, or null on success. */
    fun hide(): String? {
        if (Privileges.hasRoot()) {
            // 0x1c is Android's type number for a colour; this one is fully transparent.
            shell(
                "cmd overlay fabricate --target com.android.systemui --name displaytweaks.frame " +
                    "com.android.systemui:color/magnification_border_color 0x1c 0x00000000 " +
                    "&& cmd overlay enable $OVERLAY",
            )
        }
        // The button switches between full-screen and window zoom, so it goes when only one is allowed.
        return settings.write(CAPABILITY, FULL_SCREEN_ONLY)
    }

    /** Returns an error, or null on success. */
    fun restore(): String? {
        if (Privileges.hasRoot()) shell("cmd overlay disable $OVERLAY")
        return settings.restore(CAPABILITY)
    }

    private fun shell(script: String) = Privileges.execAsRoot(listOf("sh", "-c", script))

    private companion object {
        val CAPABILITY = SettingKey("secure", "accessibility_magnification_capability")
        const val FULL_SCREEN_ONLY = "1"
        const val OVERLAY = "com.android.shell:displaytweaks.frame"
    }
}
