package io.github.bluscream.displaytweaks.safety

import io.github.bluscream.displaytweaks.color.ColorAdjustment
import io.github.bluscream.displaytweaks.display.Rotation
import io.github.bluscream.displaytweaks.light.LightState
import io.github.bluscream.displaytweaks.overlay.Effects

/** Where automatic brightness decides, or nothing is known, an ordinary room is assumed. */
private const val ORDINARY_BRIGHTNESS = 0.5f

/** How much of the light a backlight at its lowest still gives, and how much Extra Dim can take, as seen by the eye. */
private const val LOWEST_LIGHT = 0.2f
private const val EXTRA_DIM_SHARE = 0.9f
private const val TOO_DARK = 0.12f
private const val MUCH_WHITE = 40
private const val MUCH_COLOR = 50

/** Roughly how bright the picture looks, from 0 to 1, with everything that darkens it together. */
fun visibleLight(light: LightState?, effects: Effects): Float {
    val backlight = light?.takeIf { !it.auto }?.brightness ?: ORDINARY_BRIGHTNESS
    val dim = light?.takeIf { it.extraDim }?.extraDimLevel ?: 0
    return (LOWEST_LIGHT + (1 - LOWEST_LIGHT) * backlight) * (1 - EXTRA_DIM_SHARE * dim / 100) * (1 - effects.darkPercent / 100f) *
        (1 - effects.filterPercent / 100f)
}

/** Whether a change makes the picture darker and leaves it hard to see. */
fun isTooDark(before: Float, after: Float) = after < before && after < TOO_DARK

/** A layer that hides what is below it, in white or another colour. */
fun isTooCovered(effects: Effects) = effects.whitePercent > MUCH_WHITE || effects.filterPercent > MUCH_COLOR

/** Colours that can swallow text. The saturation alone never does. */
fun isRisky(color: ColorAdjustment) = color.gain > 1.5f || color.contrast !in 0.7f..1.3f ||
    listOf(color.red, color.green, color.blue).any { it !in 0.5f..1.3f }

/** Following the sensor and the apps is how every device starts. */
fun isRisky(before: Rotation, after: Rotation) = after.degrees != null || after.ignoringApps && !before.ignoringApps
