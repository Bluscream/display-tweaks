package io.github.bluscream.displaytweaks.automation

import io.github.bluscream.displaytweaks.overlay.MAX_DARK_PERCENT
import io.github.bluscream.displaytweaks.overlay.MAX_WHITE_PERCENT
import io.github.bluscream.displaytweaks.rotation.RotationMode
import java.security.MessageDigest

const val ACTION_PREFIX = "io.github.bluscream.displaytweaks.action."

/** A value sent along with a command. */
sealed interface Param {
    val name: String

    data class Percent(override val name: String, val range: IntRange) : Param

    data class OneOf(override val name: String, val options: List<String>) : Param
}

private val ON = Param.OneOf("on", listOf("true", "false"))

/**
 * What other apps can ask for by broadcast. The ones without [needsAuth] only ever make the screen usable
 * again, so they work even when automation is switched off. They only lift privacy blocks if [mayLiftPrivacy].
 */
enum class Command(val needsAuth: Boolean = true, val params: List<Param> = emptyList()) {
    PANIC(needsAuth = false),
    UNLOCK_TOUCHES(needsAuth = false),
    UNDO_DISPLAY(needsAuth = false),
    LOCK_TOUCHES,
    NIGHT_MODE(params = listOf(ON)),
    BRIGHTNESS(params = listOf(Param.Percent("percent", 0..100))),
    EXTRA_DIM(params = listOf(ON)),
    DARK_OVERLAY(params = listOf(Param.Percent("percent", 0..MAX_DARK_PERCENT))),
    WHITE_OVERLAY(params = listOf(Param.Percent("percent", 0..MAX_WHITE_PERCENT))),
    COLORS(
        params = listOf(
            Param.Percent("saturation", 0..200), Param.Percent("contrast", 50..150), Param.Percent("boost", 100..200),
        ),
    ),
    KEEP_AWAKE(params = listOf(ON)),
    ROTATION(params = listOf(Param.OneOf("mode", RotationMode.entries.map { it.name.lowercase() }))),
    BLOCK(params = listOf(Param.OneOf("what", listOf("sensors", "camera", "microphone", "location")), ON)),
    ;

    /** Whether [values] can be saved. [isVariable] recognises text that is only filled in later. */
    fun accepts(values: Map<String, String>, isVariable: (String) -> Boolean): Boolean {
        val complete = when (this) {
            // Night mode switches over without a value, and colours can be set one by one.
            NIGHT_MODE -> true
            COLORS -> values.isNotEmpty()
            else -> params.all { it.name in values }
        }
        return complete && values.all { (name, text) ->
            when (val param = params.firstOrNull { it.name == name }) {
                null -> false
                is Param.Percent -> isVariable(text) || percentIn(text, param.range) != null
                is Param.OneOf -> isVariable(text) || text in param.options
            }
        }
    }

    companion object {
        fun of(action: String?): Command? =
            entries.firstOrNull { action == ACTION_PREFIX + it.name }
    }
}

data class AutomationSettings(
    val enabled: Boolean = false,
    val requireToken: Boolean = true,
    val token: String = "",
    val panicLiftsPrivacy: Boolean = false,
)

/** Whether a panic may unblock the camera and so on. Otherwise any app could do that by asking for a panic. */
fun mayLiftPrivacy(settings: AutomationSettings, givenToken: String?): Boolean =
    settings.panicLiftsPrivacy || (settings.token.isNotEmpty() && sameToken(settings.token, givenToken.orEmpty()))

/** Why [command] is refused, or null when it may run. */
fun refusal(command: Command, settings: AutomationSettings, givenToken: String?): String? = when {
    !command.needsAuth -> null
    !settings.enabled -> "Automation is switched off in Display Tweaks."
    !settings.requireToken -> null
    settings.token.isEmpty() || !sameToken(settings.token, givenToken.orEmpty()) -> "The token is missing or wrong."
    else -> null
}

/** Takes equally long for every wrong token, so that it can't be guessed character by character. */
fun sameToken(expected: String, given: String) =
    MessageDigest.isEqual(expected.toByteArray(), given.toByteArray())
