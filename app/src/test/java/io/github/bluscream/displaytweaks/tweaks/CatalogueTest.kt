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
                is Combination -> tweak.options.map { it.second }
            }
            assertTrue("${tweak.keys}", tweak.default in values)
        }
    }

    @Test
    fun `the older key gets the opposite value`() {
        val tweak = TWEAKS.filterIsInstance<Toggle>().single { it.inverse != null }
        assertEquals(listOf("0", "1"), tweak.writes(tweak.off).values.toList())
        assertEquals(listOf("1", "0"), tweak.writes(tweak.on).values.toList())
    }
}
