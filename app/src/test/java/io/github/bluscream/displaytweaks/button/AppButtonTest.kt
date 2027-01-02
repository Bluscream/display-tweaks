package io.github.bluscream.displaytweaks.button

import io.github.bluscream.displaytweaks.overlay.withService
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AppButtonTest {
    @Test
    fun `others keep the button when this app leaves it`() {
        val both = withService("a/.A", "b/.B")
        assertEquals("a/.A:b/.B", both)
        assertEquals("a/.A", withoutService(both, "b/.B"))
        assertEquals(both, withoutService(both, "c/.C"))
        assertNull(withoutService("b/.B", "b/.B"))
        assertNull(withoutService(null, "b/.B"))
    }
}
