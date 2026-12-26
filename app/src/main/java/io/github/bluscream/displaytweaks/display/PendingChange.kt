package io.github.bluscream.displaytweaks.display

import android.content.Context
import androidx.core.content.edit

/**
 * The overrides to go back to while a new size or density waits for confirmation. Kept in device-protected
 * storage so that it can be read after a reboot, before the device is unlocked.
 */
class PendingChange(context: Context) {
    private val prefs = context.createDeviceProtectedStorageContext()
        .getSharedPreferences("pending_display", Context.MODE_PRIVATE)

    val previous: Overrides?
        get() {
            if (!prefs.getBoolean(PENDING, false)) return null
            val width = prefs.getInt(WIDTH, 0)
            val size = if (width > 0) ScreenSize(width, prefs.getInt(HEIGHT, 0)) else null
            return Overrides(size, prefs.getInt(DENSITY, 0).takeIf { it > 0 })
        }

    /** Written synchronously: the screen changes right after this returns. */
    fun record(previous: Overrides) = prefs.edit(commit = true) {
        putBoolean(PENDING, true)
        putInt(WIDTH, previous.size?.width ?: 0)
        putInt(HEIGHT, previous.size?.height ?: 0)
        putInt(DENSITY, previous.density ?: 0)
    }

    fun clear() = prefs.edit(commit = true) { clear() }

    private companion object {
        const val PENDING = "pending"
        const val WIDTH = "width"
        const val HEIGHT = "height"
        const val DENSITY = "density"
    }
}
