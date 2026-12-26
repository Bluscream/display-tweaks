package io.github.bluscream.displaytweaks.tweaks

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CatalogueTest {
    private val all = PRIVACY_TWEAKS + TWEAKS

    @Test
    fun `nothing touches a setting that could cut off adb`() =
        assertEquals(emptyList<String>(), all.flatMap { it.keys }.map { it.name }.filter { it in FORBIDDEN_KEYS })

    @Test
    fun `every key belongs to one tweak and every default can be chosen`() {
        val keys = all.flatMap { it.keys }
        assertEquals(keys.distinct(), keys)
        all.forEach { tweak ->
            val values = when (tweak) {
                is Toggle -> listOf(tweak.on, tweak.off)
                is Choice -> tweak.options.map { it.second }
            }
            assertTrue("${tweak.keys}", tweak.default in values)
        }
    }
}
