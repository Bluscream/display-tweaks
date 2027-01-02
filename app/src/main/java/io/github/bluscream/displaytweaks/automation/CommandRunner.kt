package io.github.bluscream.displaytweaks.automation

import android.content.Context
import io.github.bluscream.displaytweaks.color.ColorEngine
import io.github.bluscream.displaytweaks.color.SaturationController
import io.github.bluscream.displaytweaks.light.LightController
import io.github.bluscream.displaytweaks.light.LightKeys
import io.github.bluscream.displaytweaks.light.brightnessSetting
import io.github.bluscream.displaytweaks.night.NightMode
import io.github.bluscream.displaytweaks.overlay.EffectsService
import io.github.bluscream.displaytweaks.overlay.EffectsStore
import io.github.bluscream.displaytweaks.overlay.KeepAwake
import io.github.bluscream.displaytweaks.overlay.MAX_DARK_PERCENT
import io.github.bluscream.displaytweaks.overlay.MAX_WHITE_PERCENT
import io.github.bluscream.displaytweaks.panic.Panic
import io.github.bluscream.displaytweaks.privacy.PrivacyController
import io.github.bluscream.displaytweaks.privilege.Privileges
import io.github.bluscream.displaytweaks.rotation.RotationControl
import io.github.bluscream.displaytweaks.rotation.RotationMode
import io.github.bluscream.displaytweaks.safety.Guard
import io.github.bluscream.displaytweaks.safety.Safeguard
import io.github.bluscream.displaytweaks.settings.SystemSettings
import io.github.bluscream.displaytweaks.vr.Headset

/** With "true", a command that can make the screen unusable asks whether to keep it, and goes back without an answer. */
private const val CONFIRM = "confirm"

/** Carries out a [Command] that was already allowed. Blocks on shell commands. */
class CommandRunner(private val context: Context) {
    private val store = EffectsStore.of(context)
    private val settings = SystemSettings(context)
    private val safeguard = Safeguard.of(context)
    private val light = LightController(settings)

    /** [extra] looks up a value sent along with the command. Returns the errors. */
    fun run(command: Command, liftPrivacy: Boolean, extra: (String) -> String?): List<String> {
        val kind = command.guard?.takeIf { extra(CONFIRM).toBoolean() }
        // Refused rather than made for good: the sender counts on it going back.
        if (kind != null && !mayAsk()) return listOf("$CONFIRM needs the overlay service, and doesn't work on a headset.")
        // Whoever sends commands can't see a question on the screen, so an open one is answered with "no" first.
        if (kind == null) return safeguard.revert() + carryOut(command, liftPrivacy, extra)
        return listOfNotNull(safeguard.tryOut(kind) { carryOut(command, liftPrivacy, extra).joinToString(" ").ifEmpty { null } })
    }

    /** Without the service there is nothing to ask with while another app is open. */
    private fun mayAsk() = EffectsService.status.value.running && Headset.of(context) == null

    private val Command.guard
        get() = when (this) {
            Command.BRIGHTNESS -> Guard.BRIGHTNESS
            Command.EXTRA_DIM -> Guard.EXTRA_DIM
            Command.DARK_OVERLAY, Command.WHITE_OVERLAY -> Guard.TINT
            Command.COLORS -> Guard.COLOR.takeIf { Privileges.hasRoot() }
            else -> null
        }

    private fun carryOut(command: Command, liftPrivacy: Boolean, extra: (String) -> String?): List<String> = when (command) {
        Command.PANIC -> Panic(context).run(liftPrivacy)
        Command.UNLOCK_TOUCHES -> none { EffectsService.unlockTouches() }
        // Done already, before any command.
        Command.UNDO_DISPLAY -> emptyList()
        Command.LOCK_TOUCHES ->
            if (EffectsService.lockTouches()) emptyList() else listOf("The overlay service isn't running.")
        Command.NIGHT_MODE -> {
            val night = NightMode.of(context)
            // Without a value it switches over, which suits a single button.
            if (extra("on") == null) night.set(!night.state.value.active) else withSwitch(extra) { night.set(it) }
        }
        Command.BRIGHTNESS -> withPercent(extra("percent"), 0..100) {
            listOfNotNull(light.set(LightKeys.BRIGHTNESS, brightnessSetting(it / 100f)))
        }
        Command.EXTRA_DIM -> withSwitch(extra) { listOfNotNull(light.set(LightKeys.EXTRA_DIM, it)) }
        Command.DARK_OVERLAY -> withPercent(extra("percent"), 0..MAX_DARK_PERCENT) { percent ->
            none { store.update { it.copy(darkPercent = percent, whitePercent = 0) } }
        }
        Command.WHITE_OVERLAY -> withPercent(extra("percent"), 0..MAX_WHITE_PERCENT) { percent ->
            none { store.update { it.copy(whitePercent = percent, darkPercent = 0) } }
        }
        Command.COLORS -> colors(extra)
        Command.ROTATION -> {
            val mode = RotationMode.entries.firstOrNull { it.name.equals(extra("mode"), ignoreCase = true) }
            if (mode == null) listOf("mode must be ${RotationMode.entries.joinToString { it.name.lowercase() }}.") else listOfNotNull(RotationControl(context).choose(mode))
        }
        Command.KEEP_AWAKE -> withSwitch(extra) { on ->
            if (EffectsService.status.value.running) none { KeepAwake.set(on) } else listOf("The overlay service isn't running.")
        }
        Command.BLOCK -> withSwitch(extra) { block(extra("what"), it) }
    }

    private fun colors(extra: (String) -> String?): List<String> {
        val ranges = mapOf("saturation" to 0..200, "contrast" to 50..150, "boost" to 100..200)
        val given = ranges.filterKeys { extra(it) != null }
        if (given.isEmpty()) return listOf("Send saturation, contrast or boost.")
        val values = given.mapValues { (name, range) ->
            percentIn(extra(name), range)
                ?: return listOf("$name must be a whole number from ${range.first} to ${range.last}.")
        }
        if (!Privileges.hasRoot()) {
            val saturation = values["saturation"]?.takeIf { values.size == 1 } ?: return listOf("Contrast and boost need root.")
            return listOfNotNull(SaturationController(light, store).set(saturation / 100f))
        }
        store.update { effects ->
            effects.copy(
                color = effects.color.copy(
                    saturation = values["saturation"]?.div(100f) ?: effects.color.saturation,
                    contrast = values["contrast"]?.div(100f) ?: effects.color.contrast,
                    gain = values["boost"]?.div(100f) ?: effects.color.gain,
                ),
            )
        }
        return listOfNotNull(ColorEngine(context).apply(store.effects.value.color))
    }

    private fun block(what: String?, blocked: Boolean): List<String> {
        val privacy = PrivacyController(context)
        val error = when (what) {
            "sensors" -> privacy.setSensors(blocked)
            "camera" -> privacy.setCamera(blocked)
            "microphone" -> privacy.setMicrophone(blocked)
            "location" -> privacy.setLocation(blocked)
            else -> "what must be sensors, camera, microphone or location."
        }
        return listOfNotNull(error)
    }

    private fun none(action: () -> Unit): List<String> {
        action()
        return emptyList()
    }

    private fun withSwitch(extra: (String) -> String?, action: (Boolean) -> List<String>) =
        extra("on")?.toBooleanStrictOrNull()?.let(action) ?: listOf("on must be true or false.")

    private fun withPercent(text: String?, range: IntRange, action: (Int) -> List<String>) =
        percentIn(text, range)?.let(action)
            ?: listOf("percent must be a whole number from ${range.first} to ${range.last}.")
}

fun percentIn(text: String?, range: IntRange): Int? = text?.toIntOrNull()?.takeIf { it in range }
