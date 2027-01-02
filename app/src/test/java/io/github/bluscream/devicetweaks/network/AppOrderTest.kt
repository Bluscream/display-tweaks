package io.github.bluscream.devicetweaks.network

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class AppOrderTest {
    private fun of(text: String) = AppOrder.of(JSONObject(text))

    @Test
    fun `orders are read with their values`() {
        assertEquals(AppOrder.Mute(true), of("""{"action":"mute","value":true}"""))
        assertEquals(AppOrder.Fps(60), of("""{"action":"fps","value":60}"""))
        assertEquals(AppOrder.Fps(null), of("""{"action":"fps","value":null}"""))
        assertEquals(AppOrder.Scale("0.7"), of("""{"action":"scale","value":"0.7"}"""))
        assertEquals(AppOrder.OnButton("a/a:b", false), of("""{"action":"button","link":"a/a:b","value":false}"""))
        assertEquals(AppOrder.Launch("a"), of("""{"action":"launch","link":"a"}"""))
    }

    @Test
    fun `everything else is refused`() = listOf(
        "{}", """{"action":"uninstall"}""", """{"action":"freeze"}""", """{"action":"freeze","value":"yes"}""", """{"action":"fps","value":61}""",
        """{"action":"scale","value":"0.1 x"}""", """{"action":"launch"}""", """{"action":"launch","link":5}""",
    ).forEach { text -> assertEquals(text, BAD_REQUEST, assertThrows(text, HttpException::class.java) { of(text) }.status) }
}
