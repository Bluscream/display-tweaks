package io.github.bluscream.displaytweaks

import android.app.Application
import org.lsposed.hiddenapibypass.HiddenApiBypass

class App : Application() {
    override fun onCreate() {
        super.onCreate()
        // Resolution, density and sensor privacy only have hidden APIs.
        HiddenApiBypass.addHiddenApiExemptions("Landroid/view/IWindowManager", "Landroid/hardware/ISensorPrivacyManager")
    }
}
