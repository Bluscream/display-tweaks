package io.github.bluscream.devicetweaks.display

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import io.github.bluscream.devicetweaks.apps.RefreezeService
import io.github.bluscream.devicetweaks.mqtt.MqttService
import io.github.bluscream.devicetweaks.network.NetworkService
import io.github.bluscream.devicetweaks.panic.BootGuard
import io.github.bluscream.devicetweaks.panic.Panic
import io.github.bluscream.devicetweaks.rotation.RotationNotification
import io.github.bluscream.devicetweaks.safety.Safeguard

/** Undoes what nobody confirmed: Android keeps most of it across a restart, the revert timer doesn't. */
class RevertOnBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        // An update stops the app.
        if (intent.action == Intent.ACTION_MY_PACKAGE_REPLACED) return startServices(context)
        val guard = BootGuard(context)
        if (intent.action == Intent.ACTION_BOOT_COMPLETED) {
            guard.finishPanic()
            // The process may have started before the device was unlocked, when most of it couldn't be undone.
            Safeguard.of(context).restoreAtStart()
            Safeguard.inBackground(context) { recover() }
            startServices(context)
        }
        if (intent.action != Intent.ACTION_LOCKED_BOOT_COMPLETED) return
        Safeguard.of(context).restoreAtBoot()
        if (!guard.countBoot(System.currentTimeMillis())) return
        Log.w(TAG, "Restarted too often, turning everything off")
        Panic.resetWithoutShell(context)
        // What was confirmed before may be the reason.
        Safeguard.of(context).forgetAll()
        try {
            WindowOverrides.apply(Overrides(null, null))
        } catch (e: ReflectiveOperationException) {
            Log.e(TAG, "Can't reset the screen size", e)
        }
    }

    private fun startServices(context: Context) {
        MqttService.update(context)
        NetworkService.update(context)
        RefreezeService.resume(context)
        RotationNotification.update(context)
    }

    private companion object {
        const val TAG = "RevertOnBoot"
    }
}
