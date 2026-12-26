package io.github.bluscream.displaytweaks.display

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class UnderscanTest {
    private val panel = ScreenSize(1080, 2340)

    @Test
    fun `borders are read back from the specification`() = listOf(
        Borders(60, 100, 30, 40), Borders(left = 5), Borders(top = 5), Borders(right = 5), Borders(bottom = 5), Borders(),
    ).forEach { assertEquals(it, parseBorders(cutoutSpec(it, panel))) }

    @Test
    fun `the phone's own notch is not a border`() =
        assertEquals(Borders(), parseBorders("M -80,0 L -80,80 L 80,80 L 80,0 Z"))

    @Test
    fun `the specification is safe inside a quoted shell command`() =
        assertTrue(Regex("[A-Za-z0-9,@_-]+").matches(cutoutSpec(Borders(1, 2, 3, 4), panel)))
}
