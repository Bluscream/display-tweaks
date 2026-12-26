package io.github.bluscream.displaytweaks.display

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WmOutputTest {
    @Test
    fun `size without an override`() =
        assertEquals(Overridable(ScreenSize(1080, 2340), null), WmOutput.size("Physical size: 1080x2340\n"))

    @Test
    fun `size with an override`() {
        val size = WmOutput.size("Physical size: 1200x2000\nOverride size: 900x1500\n")
        assertEquals(ScreenSize(900, 1500), size?.effective)
        assertEquals(ScreenSize(1200, 2000), size?.physical)
    }

    @Test
    fun `density with an override`() =
        assertEquals(Overridable(420, 360), WmOutput.density("Physical density: 420\nOverride density: 360\n"))

    @Test
    fun `an error message is not a value`() {
        assertNull(WmOutput.size("java.lang.SecurityException: denied"))
        assertNull(WmOutput.density(""))
    }

    @Test
    fun `smallest width ignores orientation`() {
        assertEquals(411, smallestWidthDp(ScreenSize(1080, 2340), 420))
        assertEquals(800, smallestWidthDp(ScreenSize(2000, 1200), 240))
    }
}
