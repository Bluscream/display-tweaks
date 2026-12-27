package io.github.bluscream.displaytweaks.color

import io.github.bluscream.displaytweaks.light.ChipColor
import io.github.bluscream.displaytweaks.light.ChipPreset
import io.github.bluscream.displaytweaks.light.ColorCorrection
import io.github.bluscream.displaytweaks.light.LightState
import io.github.bluscream.displaytweaks.light.WARMEST_KELVIN
import io.github.bluscream.displaytweaks.overlay.Effects
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

class SaturationTest {
    private fun light(correction: ColorCorrection = ColorCorrection.OFF, chip: ChipPreset? = null) = LightState(
        brightness = 1f, auto = false, extraDim = false, extraDimLevel = 50, nightLight = false,
        nightLightKelvin = WARMEST_KELVIN, inverted = false, correction = correction, chipColor = chip?.let(::ChipColor),
    )

    @Test
    fun `the cheapest way that is close enough is used`() {
        assertEquals(SaturationMethod.NONE, saturationMethod(1.01f, hasChip = true))
        assertEquals(SaturationMethod.GRAYSCALE, saturationMethod(0f, hasChip = true))
        assertEquals(SaturationMethod.CHIP, saturationMethod(ChipPreset.VIVID.saturation, hasChip = true))
        assertEquals(SaturationMethod.CHIP, saturationMethod(ChipPreset.MUTED.saturation - 0.01f, hasChip = true))
        assertEquals(SaturationMethod.MIRROR, saturationMethod(1.5f, hasChip = true))
    }

    @Test
    fun `other chips use the mirror instead of a preset`() {
        ChipPreset.entries.filter { it != ChipPreset.NORMAL }.forEach {
            assertEquals(SaturationMethod.MIRROR, saturationMethod(it.saturation, hasChip = false))
        }
    }

    @Test
    fun `the saturation in use is found whichever way it was set`() {
        assertEquals(1f, currentSaturation(light(), Effects()))
        assertEquals(1.5f, currentSaturation(light(chip = ChipPreset.NORMAL), Effects(mirrorSaturation = 1.5f)))
        assertEquals(0f, currentSaturation(light(ColorCorrection.GRAYSCALE), Effects()))
        assertEquals(ChipPreset.MUTED.saturation, currentSaturation(light(chip = ChipPreset.MUTED), Effects()))
    }

    @Test
    fun `the colour part keeps columns together`() {
        val matrix = FloatArray(16) { it.toFloat() }
        assertArrayEquals(floatArrayOf(0f, 1f, 2f, 4f, 5f, 6f, 8f, 9f, 10f), matrix.colorPart(), 0f)
    }
}
