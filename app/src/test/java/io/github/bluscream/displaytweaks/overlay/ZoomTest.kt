package io.github.bluscream.displaytweaks.overlay

import io.github.bluscream.displaytweaks.vr.FakePreferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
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

    @Test
    fun `a zoom that nobody confirms is undone and never saved`() {
        val saved = FakePreferences()
        val store = EffectsStore(saved)
        store.tryZoom { it.copy(zoomPercent = 25, shiftX = 1f) }
        store.tryZoom { it.copy(shiftY = 1f) }
        store.update { it.copy(darkPercent = 30) }
        assertEquals(25, store.effects.value.zoomPercent)
        // What a restarted app would find.
        assertEquals(Effects(darkPercent = 30), EffectsStore(saved).effects.value)

        assertTrue(store.endZoomTrial(keep = false))
        assertEquals(Effects(darkPercent = 30), store.effects.value)
        assertFalse(store.endZoomTrial(keep = true))
    }

    @Test
    fun `a confirmed zoom is saved, and zooming out needs no confirmation`() {
        val saved = FakePreferences()
        val store = EffectsStore(saved)
        store.tryZoom { it.copy(zoomPercent = 10) }
        assertTrue(store.endZoomTrial(keep = true))
        assertEquals(10, EffectsStore(saved).effects.value.zoomPercent)

        store.tryZoom { it.copy(zoomPercent = 25) }
        store.update { it.copy(zoomPercent = 0) }
        assertFalse(store.endZoomTrial(keep = false))
        assertEquals(0, EffectsStore(saved).effects.value.zoomPercent)
    }
}
