package io.github.bluscream.displaytweaks.settings

import org.json.JSONException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Test

class SettingsFileTest {
    private val file = SettingsFile(
        "Tablet",
        mapOf(
            "automation" to mapOf("enabled" to true, "token" to "s3cret"),
            "mqtt" to mapOf("port" to 1883, "host" to "broker", "password" to "s3cret"),
            "effects" to mapOf("shift" to 0.5f, "since" to 5_000_000_000L, "parts" to setOf("b", "a")),
            "settings_journal" to mapOf("system/x" to "1"),
            "leds" to mapOf("modes" to "644 /x; reboot"),
        ),
    )

    @Test
    fun `comes back with every type, but without keys and passwords`() {
        val text = file.write()
        assertFalse("s3cret" in text)
        val expected = file.stores + ("automation" to mapOf("enabled" to true)) + ("mqtt" to mapOf("port" to 1883, "host" to "broker"))
        assertEquals(file.copy(stores = expected), SettingsFile.read(text))
    }

    @Test
    fun `the same kind of device takes everything over, except what could run as a command`() =
        assertEquals(setOf("automation", "mqtt", "effects", "settings_journal"), file.fitting("Tablet") { true }.keys)

    @Test
    fun `another device only takes the choices`() = assertEquals(setOf("automation", "mqtt"), file.fitting("Phone") { true }.keys)

    @Test
    fun `records of this app are never replaced`() =
        assertEquals(setOf("automation", "mqtt", "effects"), file.fitting("Tablet") { it != "app_journal" }.keys)

    @Test
    fun `keys in a file are ignored`() = assertEquals(mapOf("enabled" to true), file.fitting("Tablet") { true }["automation"])

    @Test
    fun `anything else is refused`() {
        listOf("", "[]", "{}", """{"format":"tweaks-settings","version":2,"model":"x","stores":{}}""", "hello").forEach {
            assertThrows(it, JSONException::class.java) { SettingsFile.read(it) }
        }
    }
}
