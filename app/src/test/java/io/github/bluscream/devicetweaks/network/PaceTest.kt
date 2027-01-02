package io.github.bluscream.devicetweaks.network

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PaceTest {
    @Test
    fun `too many at once have to wait, others don't`() {
        var now = 0L
        val pace = Pace(3) { now }
        assertEquals(listOf(true, true, true, false), List(4) { pace.allows("a") })
        assertTrue(pace.allows("b"))
        now = 10_000
        assertTrue(pace.allows("a"))
    }
}
