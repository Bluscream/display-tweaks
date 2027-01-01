package io.github.bluscream.displaytweaks.display

import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.IBinder
import android.util.Log
import android.view.Display
import io.github.bluscream.displaytweaks.apps.RefreezeService
import io.github.bluscream.displaytweaks.mqtt.MqttService
import io.github.bluscream.displaytweaks.panic.BootGuard
import io.github.bluscream.displaytweaks.panic.Panic

/** Undoes a size or density nobody confirmed: Android keeps both across a reboot, the revert timer doesn't. */
class RevertOnBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        // An update stops the app.
        if (intent.action == Intent.ACTION_MY_PACKAGE_REPLACED) return startServices(context)
        val guard = BootGuard(context)
        if (intent.action == Intent.ACTION_BOOT_COMPLETED) {
            guard.finishPanic()
            startServices(context)
        }
        if (intent.action != Intent.ACTION_LOCKED_BOOT_COMPLETED) return
        if (guard.countBoot(System.currentTimeMillis())) {
            Log.w(TAG, "Restarted too often, turning everything off")
            Panic.resetWithoutShell(context)
            undo(context, Overrides(null, null))
            return
        }
        PendingChange(context).previous?.let { undo(context, it) }
    }

    private fun startServices(context: Context) {
        MqttService.update(context)
        RefreezeService.resume(context)
    }

    private fun undo(context: Context, previous: Overrides) {
        val pending = PendingChange(context)
        try {
            WindowOverrides.apply(previous)
            pending.clear()
            Log.i(TAG, "Undid an unconfirmed display change")
        } catch (e: ReflectiveOperationException) {
            // The record stays, so the app offers the revert again when it is opened.
            Log.e(TAG, "Can't undo the unconfirmed display change", e)
        }
    }

    private companion object {
        const val TAG = "RevertOnBoot"
    }
}

/** `wm size` and `wm density` through the app's own WRITE_SECURE_SETTINGS, for when no backend is running. */
private object WindowOverrides {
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
