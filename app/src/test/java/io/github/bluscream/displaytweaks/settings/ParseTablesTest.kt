package io.github.bluscream.displaytweaks.settings

import org.junit.Assert.assertEquals
import org.junit.Test

class ParseTablesTest {
    private val zen = SettingKey("global", "zen_mode")

    @Test
    fun `values may contain an equals sign and tables are kept apart`() {
        val output = "global/zen_mode=a=b\nsecure/zen_mode=2"
        assertEquals(mapOf(zen to "a=b"), parseTables(output, listOf(zen)))
    }

    @Test
    fun `unset keys and stray lines are left out`() =
        assertEquals(emptyMap<SettingKey, String>(), parseTables("global/zen_mode=null\nsecond line", listOf(zen)))
}
