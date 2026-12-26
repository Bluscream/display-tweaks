package io.github.bluscream.displaytweaks

import android.app.Application
import org.lsposed.hiddenapibypass.HiddenApiBypass

class App : Application() {
    override fun onCreate() {
        super.onCreate()
        // Resolution, density, sensor privacy and Dhizuku need hidden APIs.
        HiddenApiBypass.addHiddenApiExemptions(
            "Landroid/view/IWindowManager",
            "Landroid/hardware/ISensorPrivacyManager",
            "Landroid/app/admin/",
        )
    }
}
