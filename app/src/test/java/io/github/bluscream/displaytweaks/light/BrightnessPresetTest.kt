package io.github.bluscream.displaytweaks.light

import io.github.bluscream.displaytweaks.color.ColorAdjustment
import io.github.bluscream.displaytweaks.overlay.Effects
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BrightnessPresetTest {
    private fun light(preset: Int) = LightState(
        brightness = brightnessSlider(brightnessSetting(preset.coerceIn(0, 100) / 100f)),
        auto = false, extraDim = preset < 0, extraDimLevel = if (preset < 0) -preset else 50,
        nightLight = false, nightLightKelvin = WARMEST_KELVIN, inverted = false, correction = ColorCorrection.OFF,
    )

    @Test
    fun `every preset is recognised after it was set`() {
        for (preset in BRIGHTNESS_PRESETS) for (hasRoot in listOf(true, false)) {
            assertEquals(preset, currentPreset(light(preset), Effects().withPreset(preset, hasRoot)))
        }
    }

    @Test
    fun `a normal preset removes overlays and boost but keeps other colours`() {
        val before = Effects(darkPercent = 40, whitePercent = 10, color = ColorAdjustment(gain = 1.5f, saturation = 1.2f))
        assertEquals(Effects(color = ColorAdjustment(saturation = 1.2f)), before.withPreset(50, hasRoot = true))
    }

    @Test
    fun `no preset is marked while something else changes the brightness`() {
        assertNull(currentPreset(light(50).copy(auto = true), Effects()))
        assertNull(currentPreset(light(50), Effects(darkPercent = 20)))
        assertNull(currentPreset(light(50).copy(extraDim = true), Effects()))
        assertNull(currentPreset(light(50).copy(brightness = 0.6f), Effects()))
    }
}
