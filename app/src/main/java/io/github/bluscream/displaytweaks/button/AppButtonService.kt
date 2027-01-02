package io.github.bluscream.displaytweaks.button

import android.accessibilityservice.AccessibilityButtonController
import android.accessibilityservice.AccessibilityService
import android.app.ActivityOptions
import android.content.Intent
import android.view.Display
import android.view.accessibility.AccessibilityEvent
import io.github.bluscream.displaytweaks.apps.OpenAppActivity
import io.github.bluscream.displaytweaks.ui.MainActivity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Hears Android's accessibility button. Apart from the other services, because Android switches a service off together
 * with its button.
 */
class AppButtonService : AccessibilityService() {
    private val callback = object : AccessibilityButtonController.AccessibilityButtonCallback() {
        override fun onClicked(controller: AccessibilityButtonController) = open()
    }

    override fun onServiceConnected() {
        instance = this
        mutableRunning.value = true
        accessibilityButtonController.registerAccessibilityButtonCallback(callback)
    }

    override fun onDestroy() {
        instance = null
        mutableRunning.value = false
        super.onDestroy()
    }

    private fun open() {
        val apps = ButtonApps.of(this).links.value
        val intent = when (apps.size) {
            0 -> Intent(this, MainActivity::class.java)
            1 -> OpenAppActivity.intent(this, apps.single())
            else -> Intent(this, ChooseAppActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TASK)
        }
        // Otherwise it opens on whichever screen was used last, such as a connected monitor.
        val onMainScreen = ActivityOptions.makeBasic().setLaunchDisplayId(Display.DEFAULT_DISPLAY).toBundle()
        startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), onMainScreen)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent) = Unit

    override fun onInterrupt() = Unit

    companion object {
        private var instance: AppButtonService? = null
        private val mutableRunning = MutableStateFlow(false)
        val running = mutableRunning.asStateFlow()

        fun stop() = instance?.disableSelf()
    }
}
