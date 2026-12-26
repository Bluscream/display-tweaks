package io.github.bluscream.displaytweaks.color

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ColorEngineTest {
    @Test
    fun `the dump is read row by row, as the phone prints it`() {
        // Printed for a 1.25 gain with an offset of 0.03 in element 12.
        val dump = "   colorTransformMatrix=[[1.250,0.000,0.000,0.030][0.000,1.250,0.000,0.000]" +
            "[0.000,0.000,1.250,0.000][0.000,0.000,0.000,1.000]] "
        val expected = FloatArray(16).apply {
            this[0] = 1.25f
            this[5] = 1.25f
            this[10] = 1.25f
            this[12] = 0.03f
            this[15] = 1f
        }
        assertArrayEquals(expected, parseMatrix(dump), 1e-6f)
        assertNull(parseMatrix("colorTransformMatrix=[[1.0,0.0]]"))
        assertNull(parseMatrix(""))
    }

    @Test
    fun `after applies the other matrix first`() {
        val half = ColorAdjustment(gain = 0.5f).toMatrix()
        val contrast = ColorAdjustment(contrast = 1.5f).toMatrix()
        // Offset of the contrast step is halved when dimming comes last, and kept when it comes first.
        assertEquals(-0.125f, half.after(contrast)[12], 1e-6f)
        assertEquals(-0.25f, contrast.after(half)[12], 1e-6f)
        assertArrayEquals(half, half.after(IDENTITY), 1e-6f)
    }

    @Test
    fun `matrices are compared at the precision of the dump`() {
        assertTrue(IDENTITY.isCloseTo(IDENTITY.copyOf().also { it[3] = 0.0009f }))
        assertFalse(IDENTITY.isCloseTo(ColorAdjustment(red = 0.99f).toMatrix()))
    }
}
