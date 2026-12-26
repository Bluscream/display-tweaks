package io.github.bluscream.displaytweaks.light

import org.junit.Assert.assertEquals
import org.junit.Test

class BrightnessTest {
    @Test
    fun `the slider covers the whole range and reads back what it wrote`() {
        assertEquals(1, brightnessSetting(0f))
        assertEquals(255, brightnessSetting(1f))
        (1..255).forEach { assertEquals(it, brightnessSetting(brightnessSlider(it))) }
    }
}
