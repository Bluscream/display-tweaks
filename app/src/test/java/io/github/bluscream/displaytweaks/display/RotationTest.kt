package io.github.bluscream.displaytweaks.display

import org.junit.Assert.assertEquals
import org.junit.Test

class RotationTest {
    private fun values(turns: String, sensor: String) = Rotation.KEYS.zip(listOf(turns, sensor)).toMap()

    @Test
    fun `quarter turns become degrees`() =
        assertEquals(Rotation.ANGLES, (0..3).map { Rotation.of(values("$it", "0"), forced = false).degrees })

    @Test
    fun `the angle doesn't count while the sensor decides`() =
        assertEquals(Rotation(null), Rotation.of(values("1", "1"), forced = false))

    @Test
    fun `missing settings mean upright`() =
        assertEquals(Rotation(0), Rotation.of(emptyMap(), forced = false))
}
