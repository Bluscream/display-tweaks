package io.github.bluscream.displaytweaks.automation

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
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
        val settings = AutomationStore.of(context).settings.value
        refusal(command, settings, extra("token"))?.let {
            Log.w(TAG, "$command refused: $it")
            if (isOrderedBroadcast) setResult(RESULT_REFUSED, it, null)
            return
        }
        // Asked first: goAsync takes the answer along.
        val ordered = isOrderedBroadcast
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            val errors = CommandRunner(context.applicationContext).run(command, mayLiftPrivacy(settings, extra("token")), extra)
            errors.forEach { Log.w(TAG, "$command: $it") }
            announce(command)
            if (ordered) {
                pending.setResult(if (errors.isEmpty()) RESULT_OK else RESULT_FAILED, errors.ifOk(), null)
            }
            pending.finish()
        }
    }

    private fun List<String>.ifOk() = if (isEmpty()) "ok" else joinToString(" ")

    companion object {
        const val PANIC_ACTION = ACTION_PREFIX + "PANIC"
        private const val TAG = "CommandReceiver"
        private const val RESULT_OK = 1
        private const val RESULT_FAILED = 2
        private const val RESULT_REFUSED = 3
        private val mutableFinished = MutableSharedFlow<Command>(extraBufferCapacity = 8)

        /** Commands that have just run, so that an open app can show their effect. */
        val finished = mutableFinished.asSharedFlow()

        fun announce(command: Command) = mutableFinished.tryEmit(command)
    }
}
