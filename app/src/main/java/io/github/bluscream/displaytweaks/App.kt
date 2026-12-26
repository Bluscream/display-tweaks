package io.github.bluscream.displaytweaks

import android.app.Application
import org.lsposed.hiddenapibypass.HiddenApiBypass

class App : Application() {
    override fun onCreate() {
        super.onCreate()
        // IWindowManager's size and density calls are hidden APIs.
        HiddenApiBypass.addHiddenApiExemptions("Landroid/view/IWindowManager")
    }
}
