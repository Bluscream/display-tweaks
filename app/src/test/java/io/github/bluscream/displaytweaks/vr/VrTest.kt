package io.github.bluscream.displaytweaks.vr

import io.github.bluscream.displaytweaks.display.ScreenSize
import io.github.bluscream.displaytweaks.tweaks.Choice
import io.github.bluscream.displaytweaks.tweaks.Combination
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VrTest {
    @Test
    fun `properties keep empty values and brackets`() = assertEquals(
        mapOf("debug.oculus.gpuLevel" to "", "debug.oculus.capture.fps" to "30", "a" to "[b]"),
        parseProperties("[debug.oculus.gpuLevel]: []\n[debug.oculus.capture.fps]: [30]\n[a]: [[b]]\nrubbish"),
    )

    @Test
    fun `the sensor state comes from the power manager`() {
        assertEquals(true, sensorOverridden("Virtual proximity state: CLOSE\nisAutosleepDisabled: false"))
        assertEquals(false, sensorOverridden("Virtual proximity state: DISABLED"))
        assertNull(sensorOverridden("Can't find service: vrpowermanager"))
    }

    @Test
    fun `only the updater itself counts as blocked updates`() {
        assertTrue(updaterDisabled("package:com.bos.oculess\npackage:com.oculus.updater"))
        assertEquals(false, updaterDisabled("package:com.oculus.updater.extra"))
    }

    @Test
    fun `the render size stays on whole tiles`() {
        assertEquals(ScreenSize(1680, 1760), renderSize(Headset.QUEST_3.eye, 100))
        assertEquals(ScreenSize(2528, 2640), renderSize(Headset.QUEST_3.eye, 150))
    }

    @Test
    fun `the percentage is read back from the properties`() {
        assertEquals(100, VrState(Headset.QUEST_3).renderPercent)
        assertEquals(150, VrState(Headset.QUEST_3, mapOf(TEXTURE_WIDTH to "2528")).renderPercent)
    }

    @Test
    fun `an unknown headset gets no firmware of another model`() {
        assertEquals("https://cocaine.trade/Quest_3_firmware", firmwarePage("eureka"))
        assertEquals("https://cocaine.trade/", firmwarePage("quest_4"))
    }

    @Test
    fun `a recording size writes both sides and is read back`() {
        val size = vrSections(Headset.QUEST_3).flatMap { it.second }.filterIsInstance<Combination>().single()
        val stored = size.writes("1920,1080")
        assertEquals(listOf("1920", "1080"), stored.values.toList())
        assertEquals("1920,1080", size.read(stored))
        assertEquals(listOf("", ""), size.writes(size.default).values.toList())
        assertEquals(size.default, size.read(emptyMap()))
    }

    @Test
    fun `every property belongs to one setting and every default can be chosen`() = Headset.entries.forEach { headset ->
        val tweaks = vrSections(headset).flatMap { it.second } + BOUNDARY
        val keys = tweaks.flatMap { it.keys }
        assertEquals(keys.distinct(), keys)
        val (properties, rows) = keys.partition { it.namespace == PROPERTY }
        assertTrue(properties.all { it.name.startsWith("debug.") })
        assertEquals("rows the page doesn't read would never show their value", VR_SETTING_KEYS, rows)
        tweaks.filterIsInstance<Choice>().forEach { tweak -> assertTrue(tweak.default in tweak.options.map { it.second }) }
    }
}
