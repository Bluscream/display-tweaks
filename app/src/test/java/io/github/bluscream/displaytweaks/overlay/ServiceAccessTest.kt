package io.github.bluscream.displaytweaks.overlay

import org.junit.Assert.assertEquals
import org.junit.Test

class ServiceAccessTest {
    @Test
    fun `other services stay enabled and ours is listed once`() {
        assertEquals("us/S", withService(null, "us/S"))
        assertEquals("us/S", withService("", "us/S"))
        assertEquals("a/A:b/B:us/S", withService("a/A:b/B", "us/S"))
        assertEquals("a/A:us/S", withService("us/S:a/A", "us/S"))
    }
}
