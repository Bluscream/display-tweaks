package io.github.bluscream.devicetweaks.light

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LampTest {
    private val names = listOf("red", "green", "blue")
    private val orange = Lamp(isOn = true, brightness = 128, color = listOf(255, 128, 0))

    @Test
    fun `a command changes only what it names`() {
        assertEquals(orange.copy(brightness = 10), Lamp.command("""{"state":"ON","brightness":10}""", orange))
        assertEquals(orange.copy(color = listOf(1, 2, 3)), Lamp.command("""{"state":"ON","color":{"r":1,"g":2,"b":3}}""", orange))
        assertEquals(orange.copy(isOn = false), Lamp.command("""{"state":"OFF"}""", orange))
    }

    @Test
    fun `nonsense is refused`() = listOf(
        "", "ON", "{}", """{"state":"on"}""", """{"state":"ON","brightness":256}""", """{"state":"ON","color":{"r":1,"g":2}}""",
        """{"state":"ON","color":{"r":-1,"g":2,"b":3}}""",
    ).forEach { assertNull(it, Lamp.command(it, orange)) }

    @Test
    fun `the brightness dims every colour`() {
        assertEquals(mapOf("red" to 128, "green" to 64, "blue" to 0), orange.levels(names))
        assertEquals(mapOf("white" to 128), Lamp(isOn = true, brightness = 128).levels(listOf("white")))
        assertEquals(setOf(0), orange.copy(isOn = false).levels(names).values.toSet())
    }

    @Test
    fun `what was set comes back from the levels`() = assertEquals(orange, Lamp.of(orange.levels(names)))

    @Test
    fun `levels are read out of the highest one`() =
        assertEquals(mapOf("red" to 255, "white" to 127), parseLevels("red 100 100\nwhite 50 100\ngreen x 255\nblue 1 0\n"))

    @Test
    fun `Home Assistant gets a colour only from a coloured lamp`() {
        assertEquals("rgb", JSONObject(orange.write()).getString("color_mode"))
        assertEquals("brightness", JSONObject(orange.copy(color = null).write()).getString("color_mode"))
        assertEquals("""{"state":"OFF"}""", orange.copy(isOn = false).write())
    }
}
