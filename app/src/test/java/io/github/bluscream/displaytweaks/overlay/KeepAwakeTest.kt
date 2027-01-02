package io.github.bluscream.displaytweaks.overlay

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class KeepAwakeTest {
    @Test
    fun `taps in a row make it longer and the last one ends it`() {
        var awake: Awake? = null
        val seen = List(5) { tap -> nextAwake(awake, tap * 1000L).also { awake = it } }
        assertEquals(listOf(5, 10, 30, null), seen.take(4).map { it!!.minutes })
        assertNull(seen[3]!!.endsAt)
        assertNull(seen[4])
        assertEquals(1000L + 10 * 60_000, seen[1]!!.endsAt)
    }

    @Test
    fun `a later tap turns it off`() = assertNull(nextAwake(Awake.of(5, 0), Awake.AGAIN_MILLIS + 1))
}
