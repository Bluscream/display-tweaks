package io.github.bluscream.displaytweaks.light

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ChipColorTest {
    @Test
    fun `every preset is recognised on a Unisoc chip`() {
        for (name in listOf("Spreadtrum", "Unisoc", "UNISOC")) for (preset in ChipPreset.entries) {
            assertEquals(ChipColor(preset), chipColor(name, preset.value.toString()))
        }
    }

    @Test
    fun `an unknown value keeps the presets available but marks none`() {
        assertEquals(ChipColor(null), chipColor("Spreadtrum", "0"))
        assertEquals(ChipColor(null), chipColor("Spreadtrum", "x"))
    }

    @Test
    fun `other chips and devices without the setting have no presets`() {
        assertNull(chipColor("QTI", "1"))
        assertNull(chipColor("unknown", "1"))
        assertNull(chipColor("Spreadtrum", null))
    }
}
