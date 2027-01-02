package io.github.bluscream.devicetweaks.settings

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
    fun `secrets are only written when they are wanted, and never empty ones`() {
        assertEquals(file, SettingsFile.read(file.write(withSecrets = true)))
        assertFalse("s3cret" in file.write(withSecrets = false))
        val blank = SettingsFile("Tablet", mapOf("mqtt" to mapOf("password" to "")))
        assertEquals(emptyMap<String, Any>(), SettingsFile.read(blank.write(withSecrets = true)).stores["mqtt"])
    }

    @Test
    fun `secrets in a file are only taken over when they are wanted`() {
        val own = mapOf("token" to "mine", "enabled" to false)
        fun load(withSecrets: Boolean) = merged("automation", own, file.fitting("Phone", withSecrets) { true }.getValue("automation"))
        assertEquals(mapOf("token" to "s3cret", "enabled" to true), load(withSecrets = true))
        assertEquals(mapOf("token" to "mine", "enabled" to true), load(withSecrets = false))
    }

    @Test
    fun `a file without secrets leaves those of this app alone`() {
        val plain = SettingsFile.read(file.write())
        val own = mapOf("password" to "mine", "host" to "old", "prefix" to "gone")
        val loaded = plain.fitting("Tablet", withSecrets = true) { true }.getValue("mqtt")
        assertEquals(mapOf("password" to "mine", "host" to "broker", "port" to 1883), merged("mqtt", own, loaded))
    }

    @Test
    fun `only the same model takes over the name at the broker`() {
        val named = SettingsFile("Tablet", mapOf("mqtt" to mapOf("id" to "first", "host" to "broker")))
        fun idOn(model: String) = merged("mqtt", mapOf("id" to "second"), named.fitting(model, withSecrets = true) { true }.getValue("mqtt"))["id"]
        assertEquals("first", idOn("Tablet"))
        assertEquals("second", idOn("Phone"))
    }

    @Test
    fun `anything else is refused`() {
        listOf("", "[]", "{}", """{"format":"tweaks-settings","version":2,"model":"x","stores":{}}""", "hello").forEach {
            assertThrows(it, JSONException::class.java) { SettingsFile.read(it) }
        }
    }
}
