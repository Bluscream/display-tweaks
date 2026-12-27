package io.github.bluscream.displaytweaks.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class CardGridTest {
    @Test
    fun `cards fill the shortest column and keep their order at the top`() {
        assertEquals(listOf(0, 1, 2, 1, 1), assignColumns(listOf(500, 100, 300, 100, 50), columns = 3, gap = 10))
    }

    @Test
    fun `one column holds everything`() {
        assertEquals(listOf(0, 0, 0), assignColumns(listOf(5, 1, 3), columns = 1, gap = 10))
    }
}
