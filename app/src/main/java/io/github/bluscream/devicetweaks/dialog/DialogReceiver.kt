package io.github.bluscream.devicetweaks.dialog

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import io.github.bluscream.devicetweaks.automation.ACTION_PREFIX
import io.github.bluscream.devicetweaks.automation.textExtra

/**
 * Shows and closes windows for Home Assistant, adb and others. Any app may send to it, so nothing happens without the
 * key. Ordered broadcasts, such as `am broadcast`, get "ok" or the reason back.
 */
class DialogReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val answer = try {
            handle(context, intent)
            null
        } catch (e: RefusedException) {
            e.message
        }
        if (answer != null) Log.w(TAG, "Refused: $answer")
        if (isOrderedBroadcast) setResult(if (answer == null) RESULT_OK else RESULT_REFUSED, answer ?: "ok", null)
    }

    private fun handle(context: Context, intent: Intent) {
        val extra = intent::textExtra
        when (intent.action) {
            SHOW -> showWindow(context, extra)
            CLOSE -> closeWindow(context, extra)
            else -> throw RefusedException("Unknown action.")
        }
    }

    companion object {
        const val SHOW = ACTION_PREFIX + "SHOW_DIALOG"
        const val CLOSE = ACTION_PREFIX + "CLOSE_DIALOG"
        private const val TAG = "DialogReceiver"
        private const val RESULT_OK = 1
        private const val RESULT_REFUSED = 3
    }
}
