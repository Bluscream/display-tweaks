package io.github.bluscream.displaytweaks.audio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AudioRangeTest {
    @Test
    fun `Android's answer is read as a number`() {
        assertEquals(1f, parseVolume("Result: Parcel(00000000 3f800000   '.......?')"))
        assertEquals(0.1f, parseVolume("Result: Parcel(00000000 3dcccccd   '.......=')"))
        assertNull(parseVolume("Result: Parcel(ffffffff 00000000   '........')"))
        assertNull(parseVolume("service: Service media.audio_flinger does not exist"))
    }

    @Test
    fun `decibels survive the way through the mixer`() {
        (QUIETEST_GAIN..0).forEach { assertEquals(it, gainOf(gainFactor(it))) }
        assertEquals(QUIETEST_GAIN, gainOf(0f))
        assertEquals(0, gainOf(1f))
    }
}
