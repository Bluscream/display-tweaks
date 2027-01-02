package io.github.bluscream.displaytweaks.tasker

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.util.Log
import io.github.bluscream.displaytweaks.automation.AutomationStore
import io.github.bluscream.displaytweaks.automation.Command
import io.github.bluscream.displaytweaks.automation.CommandReceiver
import io.github.bluscream.displaytweaks.automation.CommandRunner
import io.github.bluscream.displaytweaks.automation.mayLiftPrivacy
import io.github.bluscream.displaytweaks.automation.refusal
import io.github.bluscream.displaytweaks.automation.textBundle
import io.github.bluscream.displaytweaks.night.NightMode
import io.github.bluscream.displaytweaks.overlay.EffectsService
import io.github.bluscream.displaytweaks.overlay.EffectsStore
import io.github.bluscream.displaytweaks.overlay.tintLayer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Runs a saved action. Anyone may send to it, so the action carries the token that was valid when the owner
 * saved it, and is checked like any other command.
 */
class FireReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val saved = intent.textBundle(Plugin.EXTRA_BUNDLE) ?: return
        val command = Command.entries.firstOrNull { it.name == saved[Plugin.COMMAND] } ?: return
        val settings = AutomationStore.of(context).settings.value
        val token = saved[Plugin.TOKEN]
        val ordered = isOrderedBroadcast
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            val refused = refusal(command, settings, token)
            val errors = if (refused != null) {
                listOf(refused)
            } else {
                CommandRunner(context.applicationContext).run(command, mayLiftPrivacy(settings, token), saved::get)
            }
            errors.forEach { Log.w("FireReceiver", "$command: $it") }
            CommandReceiver.announce(command)
            if (ordered) {
                val variables = Bundle().apply { putString("%errmsg", errors.joinToString(" ")) }
                pending.setResult(
                    if (errors.isEmpty()) Activity.RESULT_OK else Plugin.RESULT_FAILED,
                    null, Bundle().apply { if (errors.isNotEmpty()) putBundle(Plugin.EXTRA_VARIABLES, variables) },
                )
            }
            pending.finish()
        }
    }
}

/** Answers whether a condition is met. It reveals nothing private, so it needs no token. */
class QueryReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val name = intent.textBundle(Plugin.EXTRA_BUNDLE)?.get(Plugin.CONDITION)
        val condition = Condition.entries.firstOrNull { it.name == name } ?: return
        if (!isOrderedBroadcast) return
        val met = when (condition) {
            Condition.NIGHT_MODE -> NightMode.of(context).state.value.active
            Condition.TOUCHES_LOCKED -> EffectsService.status.value.locked
            Condition.OVERLAY_ACTIVE -> EffectsStore.of(context).effects.value.let(::tintLayer) != null
        }
        setResultCode(if (met) Plugin.RESULT_SATISFIED else Plugin.RESULT_UNSATISFIED)
    }

    companion object {
        /** Tells Tasker and the like to ask again. */
        fun changed(context: Context) = context.sendBroadcast(
            Intent(Plugin.ACTION_REQUEST_QUERY).putExtra(Plugin.EXTRA_ACTIVITY, ConditionActivity::class.java.name),
        )
    }
}
