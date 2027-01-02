package io.github.bluscream.displaytweaks.rotation

import io.github.bluscream.displaytweaks.display.Rotation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RotationModeTest {
    private fun RotationMode.from(now: Rotation, upright: Boolean = true) = applyTo(now, upright, screenDegrees = 270)

    @Test
    fun `every fixed and sensor mode is recognised again`() {
        listOf(true, false).forEach { upright ->
            (RotationMode.entries - RotationMode.GUARD - RotationMode.LOCK).forEach { mode ->
                assertEquals(mode, RotationMode.of(mode.from(Rotation(), upright), upright))
            }
        }
        // A tablet that was built in lying down is upright after a turn.
        assertEquals(270, RotationMode.PORTRAIT.from(Rotation(), upright = false).degrees)
        assertEquals(0, RotationMode.LANDSCAPE.from(Rotation(), upright = false).degrees)
    }

    @Test
    fun `the guard stays when the direction changes`() {
        val guarded = Rotation(90, forced = true, ignoringApps = true)
        assertEquals(Rotation(0, forced = true, ignoringApps = true), RotationMode.PORTRAIT.from(guarded))
        assertEquals(Rotation(ignoringApps = true, sensor = SensorMode.FULL), RotationMode.AUTO.from(guarded))
        assertEquals(guarded, RotationMode.LANDSCAPE.from(RotationMode.AUTO.from(guarded)))
        assertEquals(Rotation(270, forced = true, ignoringApps = true), RotationMode.LOCK.from(guarded))
    }

    @Test
    fun `the guard switches over in every mode`() {
        listOf(Rotation(), Rotation(90)).forEach { start ->
            val on = RotationMode.GUARD.from(start)
            assertTrue(on.isGuarded)
            assertEquals(start, RotationMode.GUARD.from(on))
        }
        assertFalse(RotationMode.GUARD.from(Rotation(sensor = SensorMode.PORTRAIT)).isGuarded)
    }

    @Test
    fun `forcing and the window never come together`() = RotationMode.entries.forEach { mode ->
        listOf(Rotation(), Rotation(90, forced = true), Rotation(sensor = SensorMode.LANDSCAPE)).forEach { now ->
            assertFalse("$mode", mode.from(now).run { forced && sensor != null })
        }
    }
}
