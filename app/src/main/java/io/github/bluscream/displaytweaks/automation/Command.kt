package io.github.bluscream.displaytweaks.automation

import java.security.MessageDigest

const val ACTION_PREFIX = "io.github.bluscream.displaytweaks.action."

/**
 * What other apps can ask for by broadcast. The ones without [needsAuth] only ever make the screen usable
 * again, so they work even when automation is switched off. None of them may unblock a sensor or change privacy.
 */
enum class Command(val needsAuth: Boolean = true) {
    PANIC(needsAuth = false),
    UNLOCK_TOUCHES(needsAuth = false),
    UNDO_DISPLAY(needsAuth = false),
    LOCK_TOUCHES,
    NIGHT_MODE,
    BRIGHTNESS,
    EXTRA_DIM,
    DARK_OVERLAY,
    WHITE_OVERLAY,
    COLORS,
    BLOCK,
    ;

    companion object {
        fun of(action: String?): Command? =
            entries.firstOrNull { action == ACTION_PREFIX + it.name }
    }
}

data class AutomationSettings(val enabled: Boolean = false, val requireToken: Boolean = true, val token: String = "")

/** Why [command] is refused, or null when it may run. */
fun refusal(command: Command, settings: AutomationSettings, givenToken: String?): String? = when {
    !command.needsAuth -> null
    !settings.enabled -> "Automation is switched off in Display Tweaks."
    !settings.requireToken -> null
    settings.token.isEmpty() || !sameToken(settings.token, givenToken.orEmpty()) -> "The token is missing or wrong."
    else -> null
}

/** Takes equally long for every wrong token, so that it can't be guessed character by character. */
private fun sameToken(expected: String, given: String) =
    MessageDigest.isEqual(expected.toByteArray(), given.toByteArray())
