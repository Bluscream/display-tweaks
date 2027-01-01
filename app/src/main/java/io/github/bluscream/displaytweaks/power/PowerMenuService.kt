package io.github.bluscream.displaytweaks.power

import android.accessibilityservice.AccessibilityService
import android.app.ActivityOptions
import android.os.SystemClock
import android.view.Display
import android.view.accessibility.AccessibilityEvent
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Whether a window of the system UI is Android's power menu, which it calls "global actions". */
fun isPowerMenu(windowClass: CharSequence?): Boolean = windowClass?.contains("globalactions", ignoreCase = true) == true

/**
 * Closes Android's power menu as soon as it opens and shows [PowerMenuActivity] instead, because Android has no
 * setting for this. When it doesn't run or doesn't recognise the menu, Android's own simply stays.
 */
class PowerMenuService : AccessibilityService() {
    private var replacedUntil = 0L

    override fun onServiceConnected() {
        instance = this
        mutableRunning.value = true
    }

    override fun onDestroy() {
        instance = null
        mutableRunning.value = false
        super.onDestroy()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent) {
        val now = SystemClock.uptimeMillis()
        // Android reports its menu more than once, and the second "back" would close ours.
        if (!isPowerMenu(event.className) || now < originalUntil || now < replacedUntil) return
        replacedUntil = now + REPEAT_MILLIS
        performGlobalAction(GLOBAL_ACTION_BACK)
        // Otherwise it opens on whichever screen was used last, such as a connected monitor.
        val onMainScreen = ActivityOptions.makeBasic().setLaunchDisplayId(Display.DEFAULT_DISPLAY).toBundle()
        startActivity(PowerMenuActivity.intent(this), onMainScreen)
    }

    override fun onInterrupt() = Unit

    companion object {
        private const val ORIGINAL_MILLIS = 3000L
        private const val REPEAT_MILLIS = 1000L
        private var instance: PowerMenuService? = null

        /** Until then, Android's own menu was asked for. */
        private var originalUntil = 0L
        private val mutableRunning = MutableStateFlow(false)
        val running = mutableRunning.asStateFlow()

        fun showOriginal() {
            originalUntil = SystemClock.uptimeMillis() + ORIGINAL_MILLIS
            instance?.performGlobalAction(GLOBAL_ACTION_POWER_DIALOG)
        }

        fun stop() = instance?.disableSelf()
    }
}
