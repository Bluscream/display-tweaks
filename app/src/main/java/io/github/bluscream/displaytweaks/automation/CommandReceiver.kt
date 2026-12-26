package io.github.bluscream.displaytweaks.automation

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Runs commands from Tasker, Home Assistant, adb and other apps. Anyone may send to it, so every command
 * goes through [refusal]. Ordered broadcasts, such as `am broadcast`, get "ok" or the error back.
 */
class CommandReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val command = Command.of(intent.action) ?: return
        // Senders use whichever type they like: Tasker sends text, adb numbers and booleans.
        @Suppress("DEPRECATION")
        val extra = { name: String -> intent.extras?.get(name)?.toString() }
        refusal(command, AutomationStore.of(context).settings.value, extra("token"))?.let {
            Log.w(TAG, "$command refused: $it")
            if (isOrderedBroadcast) setResult(RESULT_REFUSED, it, null)
            return
        }
        // Asked first: goAsync takes the answer along.
        val ordered = isOrderedBroadcast
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            val errors = CommandRunner(context.applicationContext).run(command, extra)
            errors.forEach { Log.w(TAG, "$command: $it") }
            if (ordered) {
                pending.setResult(if (errors.isEmpty()) RESULT_OK else RESULT_FAILED, errors.ifOk(), null)
            }
            pending.finish()
        }
    }

    private fun List<String>.ifOk() = if (isEmpty()) "ok" else joinToString(" ")

    private companion object {
        const val TAG = "CommandReceiver"
        const val RESULT_OK = 1
        const val RESULT_FAILED = 2
        const val RESULT_REFUSED = 3
    }
}
