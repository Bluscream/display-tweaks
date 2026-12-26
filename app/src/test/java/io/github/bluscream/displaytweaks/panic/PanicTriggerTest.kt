package io.github.bluscream.displaytweaks.panic

import android.view.KeyEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PanicTriggerTest {
    private val up = KeyEvent.KEYCODE_VOLUME_UP
    private val down = KeyEvent.KEYCODE_VOLUME_DOWN
    private val camera = KeyEvent.KEYCODE_CAMERA

    @Test
    fun `only restarts from the last five minutes count`() {
        val minute = 60_000L
        assertEquals(listOf(9 * minute, 10 * minute), recentBoots(listOf(4 * minute, 9 * minute), 10 * minute))
        assertEquals("a clock set back", listOf(10L), recentBoots(listOf(20L), 10L))
    }

    @Test
    fun `both volume keys together are enough on a device without others`() {
        val chord = KeyChord(emptySet())
        assertFalse(chord.onKey(up, true))
        assertTrue(chord.onKey(down, true))
        assertFalse(chord.onKey(up, false))
    }

    @Test
    fun `a key that was seen once has to be held too`() {
        val chord = KeyChord(setOf(camera))
        chord.onKey(up, true)
        assertFalse(chord.onKey(down, true))
        assertTrue(chord.onKey(camera, true))
    }

    @Test
    fun `navigation buttons are ignored`() {
        val chord = KeyChord(emptySet())
        chord.onKey(KeyEvent.KEYCODE_BACK, true)
        assertEquals(setOf(up, down), chord.keys)
    }
}
