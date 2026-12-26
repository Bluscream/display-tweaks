package io.github.bluscream.displaytweaks.tasker

import android.os.Bundle
import io.github.bluscream.displaytweaks.automation.Command

/**
 * The parts of the Locale plugin protocol used here, which Tasker, MacroDroid and Automate share, and Tasker's
 * additions for variables and error messages.
 */
object Plugin {
    const val EXTRA_BUNDLE = "com.twofortyfouram.locale.intent.extra.BUNDLE"
    const val EXTRA_BLURB = "com.twofortyfouram.locale.intent.extra.BLURB"
    const val EXTRA_ACTIVITY = "com.twofortyfouram.locale.intent.extra.ACTIVITY"
    const val ACTION_REQUEST_QUERY = "com.twofortyfouram.locale.intent.action.REQUEST_QUERY"
    const val RESULT_SATISFIED = 16
    const val RESULT_UNSATISFIED = 17

    private const val TASKER = "net.dinglisch.android.tasker.extras."
    const val EXTRA_TIMEOUT = TASKER + "REQUESTED_TIMEOUT"
    const val EXTRA_VARIABLES = TASKER + "VARIABLES"
    private const val VARIABLE_KEYS = TASKER + "VARIABLE_REPLACE_KEYS"
    const val RESULT_FAILED = 2

    const val COMMAND = "command"
    const val CONDITION = "condition"
    const val TOKEN = "token"

    /** The saved form of an action. Everything is text, so that Tasker can fill in variables. */
    fun action(command: Command, values: Map<String, String>, token: String) = Bundle().apply {
        putString(COMMAND, command.name)
        putString(TOKEN, token)
        values.forEach { (name, value) -> putString(name, value) }
        if (values.isNotEmpty()) putString(VARIABLE_KEYS, values.keys.joinToString(" "))
    }
}

/** What Tasker can wait for or check. */
enum class Condition { NIGHT_MODE, TOUCHES_LOCKED, OVERLAY_ACTIVE }

/** True for text that Tasker replaces when the action runs. */
fun isVariable(text: String) = text.startsWith("%") && text.length > 1
