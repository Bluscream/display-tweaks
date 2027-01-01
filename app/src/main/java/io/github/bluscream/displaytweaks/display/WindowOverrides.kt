package io.github.bluscream.displaytweaks.display

import android.annotation.SuppressLint
import android.os.IBinder
import android.view.Display

/** `wm size` and `wm density` through the app's own WRITE_SECURE_SETTINGS, for when no backend is running. */
object WindowOverrides {
    private const val USER_SYSTEM = 0

    // Hidden, but the only way without a shell; exempted in App.
    @SuppressLint("PrivateApi", "BlockedPrivateApi")
    fun apply(overrides: Overrides) {
        val binder = Class.forName("android.os.ServiceManager")
            .getMethod("getService", String::class.java).invoke(null, "window") as IBinder
        val manager = Class.forName("android.view.IWindowManager\$Stub")
            .getMethod("asInterface", IBinder::class.java).invoke(null, binder)
        val api = Class.forName("android.view.IWindowManager")
        val int = Int::class.javaPrimitiveType
        val display = Display.DEFAULT_DISPLAY
        if (overrides.size == null) {
            api.getMethod("clearForcedDisplaySize", int).invoke(manager, display)
        } else {
            api.getMethod("setForcedDisplaySize", int, int, int)
                .invoke(manager, display, overrides.size.width, overrides.size.height)
        }
        if (overrides.density == null) {
            api.getMethod("clearForcedDisplayDensityForUser", int, int).invoke(manager, display, USER_SYSTEM)
        } else {
            api.getMethod("setForcedDisplayDensityForUser", int, int, int)
                .invoke(manager, display, overrides.density, USER_SYSTEM)
        }
    }
}
