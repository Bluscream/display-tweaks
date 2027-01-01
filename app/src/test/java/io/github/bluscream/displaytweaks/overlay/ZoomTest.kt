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

    @Test
    fun `the hidden edges leave exactly the visible part`() {
        val shifted = hiddenEdges(Effects(zoomPercent = 25, shiftX = 1f, shiftY = 0f), pinned = false)
        assertEquals(0.2f, shifted.left, 0.001f)
        assertEquals(0f, shifted.right, 0.001f)
        assertEquals(0.1f, shifted.top, 0.001f)
        assertEquals(0.1f, shifted.bottom, 0.001f)

        val pinned = hiddenEdges(Effects(zoomPercent = 25, shiftX = 1f), pinned = true)
        assertEquals(0f, pinned.left, 0.001f)
        assertEquals(0.2f, pinned.right, 0.001f)
    }

    @Test
    fun `a window only loses what lies under the hidden edges`() {
        assertEquals(100f to 100f, coveredEnds(1000, 0.1f, 0.1f, 0, 1000))
        // The right half of a split screen.
        assertEquals(0f to 100f, coveredEnds(1000, 0.1f, 0.1f, 500, 500))
    }
}
