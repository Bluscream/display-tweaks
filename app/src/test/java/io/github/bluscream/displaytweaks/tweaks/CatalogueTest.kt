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
                is Several -> {
                    val entries = tweak.options.map { it.second }
                    listOf(tweak.default).filter { entries.containsAll(tweak.entries(it)) }
                }
            }
            assertTrue("${tweak.keys}", tweak.default in values)
        }
    }

    @Test
    fun `switching an icon keeps the others`() {
        val icons = TWEAKS.filterIsInstance<Several>().single()
        assertEquals("rotate,own_icon,nfc", icons.switched("rotate, own_icon", "nfc"))
        assertEquals("own_icon", icons.switched("rotate,own_icon", "rotate"))
        assertEquals("", icons.switched("rotate", "rotate"))
        assertEquals("rotate", icons.switched("", "rotate"))
    }

    @Test
    fun `the older key gets the opposite value`() {
        val tweak = TWEAKS.filterIsInstance<Toggle>().single { it.inverse != null }
        assertEquals(listOf("0", "1"), tweak.writes(tweak.off).values.toList())
        assertEquals(listOf("1", "0"), tweak.writes(tweak.on).values.toList())
    }
}
