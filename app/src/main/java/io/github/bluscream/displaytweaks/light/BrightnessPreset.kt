package io.github.bluscream.displaytweaks.light

import io.github.bluscream.displaytweaks.overlay.Effects
import kotlin.math.roundToInt

/** Quick brightness steps. Below 0 adds Extra Dim, above 100 a boost. */
val BRIGHTNESS_PRESETS = listOf(-25, 0, 25, 50, 75, 100, 125)

/** The preset step in use, or null while brightness is automatic or something else changes it as well. */
fun currentPreset(light: LightState, effects: Effects): Int? {
    if (light.auto || effects.darkPercent > 0) return null
    val slider = (light.brightness * 100).roundToInt()
    val dim = if (light.extraDim) light.extraDimLevel else 0
    val gain = ((effects.color.gain - 1) * 100).roundToInt()
    return BRIGHTNESS_PRESETS.firstOrNull { preset ->
        val boost = (preset - 100).coerceAtLeast(0)
        slider == preset.coerceIn(0, 100) && dim == (-preset).coerceAtLeast(0) &&
            (gain to effects.whitePercent).let { it == (boost to 0) || it == (0 to boost) }
    }
}

/** Boosts by colours with root, because the white overlay washes the picture out. */
fun Effects.withPreset(preset: Int, hasRoot: Boolean): Effects {
    val boost = (preset - 100).coerceAtLeast(0)
    return copy(
        darkPercent = 0,
        whitePercent = if (hasRoot) 0 else boost,
        color = color.copy(gain = if (hasRoot) 1 + boost / 100f else 1f),
    )
}

/** Sets the part of [preset] that Android itself can do, skipping what is right already. */
fun LightController.setPreset(preset: Int, now: LightState): String? {
    val dim = (-preset).coerceAtLeast(0)
    val steps = listOfNotNull<() -> String?>(
        { set(LightKeys.AUTO_BRIGHTNESS, false) }.takeIf { now.auto },
        { set(LightKeys.BRIGHTNESS, brightnessSetting(preset.coerceIn(0, 100) / 100f)) },
        { set(LightKeys.EXTRA_DIM_LEVEL, dim) }.takeIf { dim > 0 && now.extraDimLevel != dim },
        { set(LightKeys.EXTRA_DIM, dim > 0) }.takeIf { now.extraDim != dim > 0 },
    )
    return steps.firstNotNullOfOrNull { it() }
}
