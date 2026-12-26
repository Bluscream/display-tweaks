package io.github.bluscream.displaytweaks.night

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class NightModeTest {
    @Test
    fun `only plain LED files reach the root shell`() {
        val good = "664 /sys/class/leds/red/brightness"
        val output = "$good\n664 /sys/class/leds/red/brightness; reboot\n664 /data/x\nstat: error\n"
        assertEquals(listOf(good), parseModes(output))
    }

    @Test
    fun `the dark theme setting is read`() {
        assertEquals("yes", parseDarkTheme("Night mode: yes"))
        assertEquals("custom_schedule", parseDarkTheme("Night mode: custom_schedule\n"))
        assertNull(parseDarkTheme("error"))
    }
}
