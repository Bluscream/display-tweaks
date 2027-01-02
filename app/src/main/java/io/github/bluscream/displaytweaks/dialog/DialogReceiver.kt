package io.github.bluscream.displaytweaks.dialog

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import io.github.bluscream.displaytweaks.automation.ACTION_PREFIX
import io.github.bluscream.displaytweaks.automation.textExtra
import io.github.bluscream.displaytweaks.overlay.EffectsService
import io.github.bluscream.displaytweaks.vr.Headset
import java.util.UUID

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
        val settings = DialogStore.of(context).settings.value
        // First, so that nobody learns more without the key.
        settings.refusal(extra("key"))?.let { throw RefusedException(it) }
        when (intent.action) {
            SHOW -> {
                if (Headset.of(context) != null) throw RefusedException("Headsets can't show these windows.")
                if (!EffectsService.status.value.running) throw RefusedException("The overlay service isn't running.")
                val request = dialogRequest(settings.hosts, { UUID.randomUUID().toString() }, extra)
                DialogQueue.shared.add(request)?.let { throw RefusedException(it) }
            }
            CLOSE -> if (!DialogQueue.shared.remove(extra("id").orEmpty())) throw RefusedException("There is no window with this id.")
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
