package io.github.bluscream.displaytweaks

import android.app.Application
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.UserManager
import io.github.bluscream.displaytweaks.panic.BootGuard
import io.github.bluscream.displaytweaks.safety.Safeguard
import org.lsposed.hiddenapibypass.HiddenApiBypass
import rikka.shizuku.Shizuku

class App : Application() {
    override fun onCreate() {
        super.onCreate()
        // Resolution, density, sensor privacy, network blocks and Dhizuku need hidden APIs.
        HiddenApiBypass.addHiddenApiExemptions(
            "Landroid/view/IWindowManager",
            "Landroid/hardware/ISensorPrivacyManager",
            "Landroid/app/admin/",
            "Landroid/net/IConnectivityManager",
        )
        // Nothing may show an unconfirmed change again, so this comes before any service.
        if (isUnlocked()) undoLeftovers() else registerReceiver(unlocked, IntentFilter(Intent.ACTION_USER_UNLOCKED))
        registerReceiver(
            object : BroadcastReceiver() {
                // Dark, nobody can confirm anything. What can only be undone on a lit screen is tried again with it.
                override fun onReceive(context: Context, intent: Intent) {
                    // Most of it is stored where nothing can read it before.
                    if (!isUnlocked()) return
                    Safeguard.inBackground(context) { if (intent.action == Intent.ACTION_SCREEN_OFF) revert() else recover() }
                }
            },
            IntentFilter(Intent.ACTION_SCREEN_OFF).apply { addAction(Intent.ACTION_SCREEN_ON) },
        )
        // After a restart, a shell may only become available long after the device was unlocked.
        Shizuku.addBinderReceivedListenerSticky {
            if (isUnlocked()) Safeguard.inBackground(this) { recover() }
            BootGuard(this).finishPanic()
        }
    }

    private val unlocked = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) = undoLeftovers()
    }

    private fun undoLeftovers() {
        Safeguard.of(this).restoreAtStart()
        Safeguard.inBackground(this) { recover() }
    }

    private fun isUnlocked() = getSystemService(UserManager::class.java).isUserUnlocked
}
