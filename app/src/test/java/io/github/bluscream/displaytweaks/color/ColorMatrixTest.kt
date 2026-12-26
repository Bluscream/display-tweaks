package io.github.bluscream.displaytweaks.color

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

class ColorMatrixTest {
    private fun FloatArray.apply(r: Float, g: Float, b: Float) =
        FloatArray(3) { this[it] * r + this[4 + it] * g + this[8 + it] * b + this[12 + it] }

    @Test
    fun `neutral settings give the identity matrix`() {
        val identity = FloatArray(16) { if (it % 5 == 0) 1f else 0f }
        assertArrayEquals(identity, ColorAdjustment().toMatrix(), 1e-6f)
    }

    @Test
    fun `zero saturation gives equal channels and keeps white`() {
        val matrix = ColorAdjustment(saturation = 0f).toMatrix()
        assertArrayEquals(floatArrayOf(0.2126f, 0.2126f, 0.2126f), matrix.apply(1f, 0f, 0f), 1e-6f)
        assertArrayEquals(floatArrayOf(1f, 1f, 1f), matrix.apply(1f, 1f, 1f), 1e-6f)
    }

    @Test
    fun `contrast pivots on mid-grey`() {
        val matrix = ColorAdjustment(contrast = 1.5f).toMatrix()
        assertArrayEquals(floatArrayOf(0.5f, 0.5f, 0.5f), matrix.apply(0.5f, 0.5f, 0.5f), 1e-6f)
        assertEquals(1.25f, matrix.apply(1f, 1f, 1f)[0], 1e-6f)
    }

    @Test
    fun `gain scales the contrast offset too`() {
        val matrix = ColorAdjustment(gain = 2f, contrast = 0.5f, blue = 0.5f).toMatrix()
        assertArrayEquals(floatArrayOf(1f, 1f, 0.5f), matrix.apply(0.5f, 0.5f, 0.5f), 1e-6f)
    }
}
