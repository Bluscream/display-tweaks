package io.github.bluscream.displaytweaks.color

import io.github.bluscream.displaytweaks.light.ChipPreset
import io.github.bluscream.displaytweaks.light.ColorCorrection
import io.github.bluscream.displaytweaks.light.LightController
import io.github.bluscream.displaytweaks.light.LightKeys
import io.github.bluscream.displaytweaks.light.LightState
import io.github.bluscream.displaytweaks.overlay.Effects
import io.github.bluscream.displaytweaks.overlay.EffectsService
import io.github.bluscream.displaytweaks.overlay.EffectsStore
import kotlin.math.abs

/** Ways to change the saturation without root, from the least to the most costly. */
enum class SaturationMethod { NONE, CHIP, GRAYSCALE, MIRROR }

/** How far a value may be from one that costs nothing and still use that instead. */
private const val CLOSE = 0.02f

private fun chipPresetFor(saturation: Float) = ChipPreset.entries.firstOrNull { abs(it.saturation - saturation) <= CLOSE }

/** The least costly way to reach [saturation], where 1 is normal. */
fun saturationMethod(saturation: Float, hasChip: Boolean): SaturationMethod = when {
    abs(saturation - 1) <= CLOSE -> SaturationMethod.NONE
    saturation <= CLOSE -> SaturationMethod.GRAYSCALE
    hasChip && chipPresetFor(saturation) != null -> SaturationMethod.CHIP
    else -> SaturationMethod.MIRROR
}

/** The saturation in use without root, whichever way it was set. */
fun currentSaturation(light: LightState, effects: Effects): Float = when {
    effects.mirrorSaturation != 1f -> effects.mirrorSaturation
    light.correction == ColorCorrection.GRAYSCALE -> 0f
    else -> light.chipColor?.preset?.saturation ?: 1f
}

/** Sets the saturation without root. Blocks on shell commands. */
class SaturationController(private val light: LightController, private val store: EffectsStore) {
    /** Returns an error, or null on success. */
    fun set(saturation: Float): String? {
        val now = light.read() ?: return "The colours can't be read."
        val method = saturationMethod(saturation, now.chipColor != null)
        if (method == SaturationMethod.MIRROR && !EffectsService.status.value.running) {
            return "The overlay service isn't running."
        }
        // Only one way at a time, or their effects would multiply.
        val preset = if (method == SaturationMethod.CHIP) chipPresetFor(saturation) else ChipPreset.NORMAL
        val correction = if (method == SaturationMethod.GRAYSCALE) ColorCorrection.GRAYSCALE else ColorCorrection.OFF
        val steps = listOfNotNull<() -> String?>(
            { light.set(LightKeys.CHIP_COLOR, (preset ?: ChipPreset.NORMAL).value) }
                .takeIf { now.chipColor?.preset != null && now.chipColor.preset != preset },
            // Leaves corrections for colour blindness alone unless they have to make way for grayscale.
            { light.setCorrection(correction) }
                .takeIf { now.correction != correction && ColorCorrection.GRAYSCALE in setOf(now.correction, correction) },
        )
        steps.firstNotNullOfOrNull { it() }?.let { return it }
        store.update { it.copy(mirrorSaturation = if (method == SaturationMethod.MIRROR) saturation else 1f) }
        return null
    }
}
