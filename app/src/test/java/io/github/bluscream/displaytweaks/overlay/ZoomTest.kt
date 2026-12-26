package io.github.bluscream.displaytweaks.overlay

import org.junit.Assert.assertEquals
import org.junit.Test

class ZoomTest {
    @Test
    fun `the shift moves the visible part from edge to edge`() {
        // At 125 % a 1000 px side shows 800 px, so its middle lies between 400 and 600.
        assertEquals(500f, zoomCenter(1000, 1.25f, 0f), 0.01f)
        assertEquals(400f, zoomCenter(1000, 1.25f, -1f), 0.01f)
        assertEquals(600f, zoomCenter(1000, 1.25f, 1f), 0.01f)
    }
}
