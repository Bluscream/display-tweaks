package io.github.bluscream.displaytweaks.vr

import io.github.bluscream.displaytweaks.privilege.ExecResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private const val UPDATER = "com.oculus.updater"
private const val BOUNDARY_KEY = "debug.oculus.guardian_pause"

class VrControllerTest {
    /** Answers the commands like a Quest. */
    private class Quest {
        var boot = 1
        var shell = true
        var updaterOff = false
        var updaterProtected = false
        var sensor = "DISABLED"
        var governor = "schedutil"
        val properties = mutableMapOf("ro.product.device" to "eureka", "debug.oculus.gpuLevel" to "2")

        fun restart() {
            boot++
            sensor = "DISABLED"
            governor = "schedutil"
            properties.keys.removeAll { it.startsWith("debug.") }
        }

        fun exec(argv: List<String>): ExecResult = if (!shell) ExecResult(-1, "dead") else when (argv.first()) {
            "getprop" -> ExecResult(0, properties.entries.joinToString("\n") { "[${it.key}]: [${it.value}]" })
            "setprop" -> ExecResult(0, "").also { properties[argv[1]] = argv[2] }
            "dumpsys" -> ExecResult(0, "Virtual proximity state: $sensor")
            "cat" -> ExecResult(
                0, argv.drop(1).joinToString("\n") { if (it.endsWith("scaling_governor")) governor else "performance schedutil" },
            )
            "am" -> ExecResult(0, "").also { sensor = if (argv.last().endsWith("prox_close")) "CLOSE" else "DISABLED" }
            "sh" -> ExecResult(0, "").also { governor = argv.last().substringAfter("echo ").substringBefore(' ') }
            "pm" -> pm(argv)
            else -> error("unexpected: $argv")
        }

        private fun pm(argv: List<String>): ExecResult {
            if (argv[1] == "list") return ExecResult(0, if (updaterOff) "package:$UPDATER" else "")
            if (argv[1] == "disable-user" && updaterProtected) {
                return ExecResult(255, "java.lang.SecurityException: Cannot disable a protected package: $UPDATER")
            }
            updaterOff = argv[1] == "disable-user"
            return ExecResult(0, "")
        }
    }

    private val quest = Quest()
    private val vr = VrController(Headset.QUEST_3, FakePreferences(), FakePreferences(), { quest.boot }, quest::exec, quest::exec)

    private fun set(name: String, value: String) = vr.write(mapOf(property(name) to value))

    @Test
    fun `restoring brings back the values from before the first change`() {
        assertNull(set("debug.oculus.gpuLevel", "4"))
        assertNull(set("debug.oculus.gpuLevel", "5"))
        assertNull(set(BOUNDARY_KEY, "1"))
        assertEquals(emptyList<String>(), vr.restore())
        assertEquals("2", quest.properties["debug.oculus.gpuLevel"])
        assertEquals("", quest.properties[BOUNDARY_KEY])
    }

    @Test
    fun `a restart makes the old values worthless`() {
        set("debug.oculus.gpuLevel", "4")
        quest.restart()
        quest.properties["debug.oculus.gpuLevel"] = "3"
        assertEquals(emptyList<String>(), vr.restore())
        assertEquals("3", quest.properties["debug.oculus.gpuLevel"])
    }

    @Test
    fun `a failed restore is reported and can be repeated`() {
        set(BOUNDARY_KEY, "1")
        quest.shell = false
        assertEquals(1, vr.restore().size)
        quest.shell = true
        assertEquals("1", quest.properties[BOUNDARY_KEY])
        assertEquals(emptyList<String>(), vr.restore())
        assertEquals("", quest.properties[BOUNDARY_KEY])
    }

    @Test
    fun `the sensor is only restored if this app switched it off since the restart`() {
        vr.setSensor(off = true)
        vr.restore()
        assertEquals("DISABLED", quest.sensor)
        vr.setSensor(off = true)
        quest.restart()
        // Another app does it now.
        quest.sensor = "CLOSE"
        vr.restore()
        assertEquals("CLOSE", quest.sensor)
    }

    @Test
    fun `the governor goes back to the first one`() {
        vr.setGovernor("performance")
        vr.setGovernor("powersave")
        assertEquals(emptyList<String>(), vr.restore())
        assertEquals("schedutil", quest.governor)
    }

    @Test
    fun `a panic keeps updates blocked and only a full restore allows them`() {
        assertNull(vr.blockUpdates(true))
        vr.restore()
        assertTrue(quest.updaterOff)
        assertNull(vr.restoreUpdates())
        assertFalse(quest.updaterOff)
    }

    @Test
    fun `a block that something else made is left alone`() {
        quest.updaterOff = true
        assertNull(vr.blockUpdates(true))
        assertNull(vr.restoreUpdates())
        assertTrue(quest.updaterOff)
    }

    @Test
    fun `a protected updater stays blocked and can't be blocked`() {
        quest.updaterProtected = true
        assertNotNull(vr.blockUpdates(true))
        assertFalse(quest.updaterOff)
        quest.updaterOff = true
        assertNotNull(vr.blockUpdates(false))
        assertTrue(quest.updaterOff)
    }

    @Test
    fun `without a shell nothing counts as done`() {
        quest.shell = false
        assertNotNull(vr.blockUpdates(true))
        assertNotNull(vr.blockUpdates(false))
        assertNotNull(set(BOUNDARY_KEY, "1"))
        assertEquals(VrState(Headset.QUEST_3), vr.read())
    }

    @Test
    fun `other devices are never touched`() {
        val phone = VrController(null, FakePreferences(), FakePreferences(), { 1 }, { error("ran $it") }, { error("ran $it") })
        assertNull(phone.read())
        assertEquals(emptyList<String>(), phone.restore())
        assertNull(phone.restoreUpdates())
    }
}
