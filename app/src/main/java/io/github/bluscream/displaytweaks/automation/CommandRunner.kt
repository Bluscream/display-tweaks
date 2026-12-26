package io.github.bluscream.displaytweaks.automation

import android.content.Context
import io.github.bluscream.displaytweaks.color.ColorAdjustment
import io.github.bluscream.displaytweaks.color.ColorEngine
import io.github.bluscream.displaytweaks.display.DisplayController
import io.github.bluscream.displaytweaks.display.UnderscanController
import io.github.bluscream.displaytweaks.light.LightController
import io.github.bluscream.displaytweaks.light.LightKeys
import io.github.bluscream.displaytweaks.light.brightnessSetting
import io.github.bluscream.displaytweaks.night.NightMode
import io.github.bluscream.displaytweaks.overlay.EffectsService
import io.github.bluscream.displaytweaks.overlay.EffectsStore
import io.github.bluscream.displaytweaks.overlay.MAX_DARK_PERCENT
import io.github.bluscream.displaytweaks.overlay.MAX_WHITE_PERCENT
import io.github.bluscream.displaytweaks.overlay.ZoomFrame
import io.github.bluscream.displaytweaks.privacy.PrivacyController
import io.github.bluscream.displaytweaks.privilege.Privileges
import io.github.bluscream.displaytweaks.settings.SystemSettings

private const val PANIC_BRIGHTNESS = 0.5f

/** Carries out a [Command] that was already allowed. Blocks on shell commands. */
class CommandRunner(private val context: Context) {
    private val store = EffectsStore.of(context)
    private val settings = SystemSettings(context)
    private val light = LightController(settings)

    /** [extra] looks up a value sent along with the command. Returns the errors. */
    fun run(command: Command, extra: (String) -> String?): List<String> = when (command) {
        Command.PANIC -> panic()
        Command.UNLOCK_TOUCHES -> none { EffectsService.unlockTouches() }
        Command.UNDO_DISPLAY -> none { DisplayController(context).revert() }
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
        Command.BLOCK -> withSwitch(extra) { block(extra("what"), it) }
    }

    /** The overlays and the lock go first: they need no privileges, so they work even without Shizuku or root. */
    private fun panic(): List<String> {
        store.update {
            it.copy(
                darkPercent = 0, whitePercent = 0, color = ColorAdjustment(),
                zoomPercent = 0, shiftX = 0f, shiftY = 0f,
            )
        }
        EffectsService.unlockTouches()
        if (Privileges.active() == null) return listOf("Only the overlays and the touch lock were ended: no access.")
        DisplayController(context).run {
            revert()
            resetToPanel()
        }
        if (Privileges.hasRoot()) UnderscanController().reset()
        ZoomFrame(settings).restore()
        return NightMode.of(context).set(false) + listOfNotNull(
            light.set(LightKeys.EXTRA_DIM, false),
            light.set(LightKeys.INVERSION, false),
            light.set(LightKeys.BRIGHTNESS, brightnessSetting(PANIC_BRIGHTNESS)),
            if (Privileges.hasRoot()) ColorEngine(context).apply(ColorAdjustment()) else null,
        )
    }

    private fun colors(extra: (String) -> String?): List<String> {
        if (!Privileges.hasRoot()) return listOf("Colours need root.")
        val ranges = mapOf("saturation" to 0..200, "contrast" to 50..150, "boost" to 100..200)
        val given = ranges.filterKeys { extra(it) != null }
        if (given.isEmpty()) return listOf("Send saturation, contrast or boost.")
        val values = given.mapValues { (name, range) ->
            percentIn(extra(name), range)
                ?: return listOf("$name must be a whole number from ${range.first} to ${range.last}.")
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
        val privacy = PrivacyController()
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
