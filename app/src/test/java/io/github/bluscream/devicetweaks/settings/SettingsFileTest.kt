package io.github.bluscream.devicetweaks.settings

import org.json.JSONException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Test

private const val SECRET = "s3crets3crets3crets3crets3crets3"
private const val MINE = "minemineminemineminemineminemine"

class SettingsFileTest {
    private val file = SettingsFile(
        "Tablet",
        mapOf(
            "automation" to mapOf("enabled" to true, "token" to SECRET),
            "mqtt" to mapOf("port" to 1883, "host" to "broker", "password" to SECRET),
            "effects" to mapOf("shift_x" to 0.5f, "zoom" to 3, "seen_keys" to setOf("b", "a")),
            "settings_journal" to mapOf("system/x" to "1"),
            "adb_guard" to mapOf("last_millis" to 5_000_000_000L),
        ),
    )

    @Test
    fun `comes back with every type, but without keys and passwords`() {
        val text = file.write()
        assertFalse(SECRET in text)
        val expected = file.stores + ("automation" to mapOf("enabled" to true)) + ("mqtt" to mapOf("port" to 1883, "host" to "broker"))
        assertEquals(file.copy(stores = expected), SettingsFile.read(text))
    }

    @Test
    fun `the same kind of device takes everything over, except what could run as a command`() =
        assertEquals(setOf("automation", "mqtt", "adb_guard", "effects", "settings_journal"), file.fitting("Tablet") { true }.keys)

    @Test
    fun `another device only takes the choices`() = assertEquals(setOf("automation", "mqtt", "adb_guard"), file.fitting("Phone") { true }.keys)

    @Test
    fun `records of this app are never replaced`() =
        assertEquals(setOf("automation", "mqtt", "adb_guard", "effects"), file.fitting("Tablet") { it != "app_journal" }.keys)

    @Test
    fun `keys in a file are ignored`() = assertEquals(mapOf("enabled" to true), file.fitting("Tablet") { true }["automation"])

    @Test
    fun `secrets are only written when they are wanted, and never empty ones`() {
        assertEquals(file, SettingsFile.read(file.write(withSecrets = true)))
        assertFalse(SECRET in file.write(withSecrets = false))
        val blank = SettingsFile("Tablet", mapOf("mqtt" to mapOf("password" to "")))
        assertEquals(emptyMap<String, Any>(), SettingsFile.read(blank.write(withSecrets = true)).stores["mqtt"])
    }

    @Test
    fun `secrets in a file are only taken over when they are wanted`() {
        val own = mapOf("token" to MINE, "enabled" to false)
        fun load(withSecrets: Boolean) = merged("automation", own, file.fitting("Phone", withSecrets) { true }.getValue("automation"))
        assertEquals(mapOf("token" to SECRET, "enabled" to true), load(withSecrets = true))
        assertEquals(mapOf("token" to MINE, "enabled" to true), load(withSecrets = false))
    }

    @Test
    fun `a file without secrets leaves those of this app alone`() {
        val plain = SettingsFile.read(file.write())
        val own = mapOf("password" to MINE, "host" to "broker", "port" to 1883, "prefix" to "gone")
        val loaded = plain.fitting("Tablet", withSecrets = true) { true }.getValue("mqtt")
        assertEquals(mapOf("password" to MINE, "host" to "broker", "port" to 1883), merged("mqtt", own, loaded))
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

    private fun readValue(store: String, key: String, value: String) =
        SettingsFile.read("""{"format":"tweaks-settings","version":1,"model":"x","stores":{"$store":{"$key":$value}}}""").stores.getValue(store)

    @Test
    fun `values of another type or for unknown keys are dropped, because they would end the app at every start`() {
        listOf(
            Triple("network", "port", """{"text":"x"}"""), Triple("effects", "gain", """{"float":"NaN"}"""), Triple("effects", "gain", """{"int":1}"""),
            Triple("settings_journal", "system/x", """{"int":1}"""), Triple("color_engine", "last", """{"text":"1 2 x"}"""),
            Triple("leds", "modes", """{"text":"644 /x; reboot"}"""), Triple("automation", "other", """{"boolean":true}"""),
        ).forEach { (store, key, value) -> assertEquals("$store $key $value", emptyMap<String, Any>(), readValue(store, key, value)) }
        assertEquals(mapOf("boot" to 7), readValue("property_journal", "boot", """{"int":7}"""))
        assertEquals(emptyMap<String, Any>(), readValue("property_journal", "boot", """{"text":"7"}"""))
        assertEquals(mapOf("port" to 5), readValue("network", "port", """{"int":5}"""))
        assertThrows(JSONException::class.java) { readValue("network", "port", "{}") }
    }

    @Test
    fun `a guessable key and a network that trusts anyone are left out`() {
        assertEquals(emptyMap<String, Any>(), readValue("automation", "token", """{"text":"1234"}"""))
        assertEquals(mapOf("trusted" to setOf("aa:bb Home")), readValue("adb_guard", "trusted", """{"set":["? Cafe","aa:bb Home"]}"""))
    }

    @Test
    fun `the password isn't given to another broker`() =
        assertEquals(mapOf("host" to "theirs"), merged("mqtt", mapOf("host" to "broker", "password" to MINE), mapOf("host" to "theirs")))

    @Test
    fun `what was set before night mode stays`() =
        assertEquals(mapOf("old_theme" to "no", "parts" to setOf("A")), merged("night_mode", mapOf("old_theme" to "no", "parts" to setOf("B")), mapOf("parts" to setOf("A"))))

    @Test
    fun `it says what would let others in`() {
        val open = SettingsFile("x", mapOf("mqtt" to mapOf("enabled" to true), "network" to mapOf("mcp" to true), "automation" to mapOf("enabled" to false)))
        assertEquals(setOf(Opening.MQTT, Opening.NETWORK), open.openings("x"))
        // Another device doesn't open itself to the network because of a file.
        assertEquals(setOf(Opening.MQTT), open.openings("y"))
        assertEquals(mapOf("port" to 5), merged("network", mapOf("mcp" to true, "port" to 6), mapOf("port" to 5)))
    }

    @Test
    fun `the password doesn't start to travel unencrypted`() {
        val own = mapOf("host" to "broker", "tls" to true, "port" to 8883, "password" to MINE)
        assertEquals(null, merged("mqtt", own, own - "password" + ("tls" to false))["password"])
        assertEquals(MINE, merged("mqtt", own, own - "password")["password"])
    }

    @Test
    fun `who had the button before stays`() =
        assertEquals(mapOf("owner" to "a/b", "links" to "x"), merged("app_button", mapOf("owner" to "a/b"), usable("app_button", mapOf("owner" to "c/d", "links" to "x"))))

    @Test
    fun `a file can't switch encryption off`() {
        assertEquals(emptyMap<String, Any>(), readValue("network", "tls", """{"boolean":false}"""))
        assertEquals(mapOf("tls" to true), readValue("network", "tls", """{"boolean":true}"""))
    }
}
