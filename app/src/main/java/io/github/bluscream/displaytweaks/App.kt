package io.github.bluscream.displaytweaks

import android.app.Application
import io.github.bluscream.displaytweaks.panic.BootGuard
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
        // After a restart, a shell may only become available long after the device was unlocked.
        Shizuku.addBinderReceivedListenerSticky { BootGuard(this).finishPanic() }
    }
}
