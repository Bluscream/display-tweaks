package io.github.bluscream.devicetweaks.mqtt

import io.github.bluscream.devicetweaks.light.Lamp
import io.github.bluscream.devicetweaks.remote.DeviceDescription
import io.github.bluscream.devicetweaks.remote.Entity
import io.github.bluscream.devicetweaks.remote.UNKNOWN
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EntityTest {
    private var written: Any? = null

    private fun <T> write(value: T): String? {
        written = value
        return null
    }

    private val switch = Entity.switch<Boolean?>("block", "Block", read = { it }, write = ::write)
    private val number = Entity.number<Int?>("dim", "Dim", 0..90, read = { it }, write = ::write)
    private val select = Entity.select<String?>("size", "Size", listOf("Small" to "1", "Big" to "2"), read = { it }, write = ::write)

    @Test
    fun `states use the words of Home Assistant`() {
        assertEquals(listOf("ON", "OFF", UNKNOWN), listOf(true, false, null).map(switch::state))
        assertEquals("Big", select.state("2"))
        assertEquals("a value from elsewhere has no name", UNKNOWN, select.state("7"))
        assertEquals("40", number.state(40))
    }

    @Test
    fun `commands become stored values`() {
        assertNull(switch.command("ON"))
        assertEquals(true, written)
        assertNull(number.command("40.0"))
        assertEquals(40, written)
        assertNull(select.command("Small"))
        assertEquals("1", written)
    }

    @Test
    fun `nonsense never reaches the device`() {
        listOf("on", "", "true").forEach { assertNotNull(switch.command(it)) }
        listOf("91", "-1", "NaN", "x", "1e99").forEach { assertNotNull(number.command(it)) }
        assertNotNull(select.command("1"))
        assertNotNull(Entity.button<Unit>("panic", "Panic") { write("pressed") }.command("no"))
        assertNull(written)
    }

    @Test
    fun `lights are lights, and only a coloured one offers colours`() {
        val torch = Entity.light<Boolean?>("torch", "Torch", read = { it }, write = ::write)
        assertEquals("light", torch.describe("devicetweaks/id1").getString("platform"))
        assertEquals("ON", torch.state(true))
        val led = Entity.lamp<Lamp?>("led", "LED", isColored = true, read = { it }, write = ::write)
        assertEquals("rgb", led.describe("devicetweaks/id1").getJSONArray("supported_color_modes").getString(0))
        assertEquals("""{"state":null}""", led.state(null))
        assertNotNull(led.command("ON"))
        assertNull(led.command("""{"state":"ON"}"""))
    }

    @Test
    fun `the device describes all its controls in one message`() {
        val device = DeviceDescription("Tablet", "Maker", "T1", "1.0")
        val json = JSONObject(discovery(device, "devicetweaks/id1", listOf(switch, number, select)))
        assertEquals("devicetweaks/id1/status", json.getString("availability_topic"))
        assertEquals("id1", json.getJSONObject("device").getJSONArray("identifiers").getString(0))
        val parts = json.getJSONObject("components")
        assertEquals(setOf("block", "dim", "size"), parts.keys().asSequence().toSet())
        val dim = parts.getJSONObject("dim")
        assertEquals(listOf("number", "id1_dim", "devicetweaks/id1/dim/set"), listOf("platform", "unique_id", "command_topic").map(dim::getString))
        assertEquals(90, dim.getInt("max"))
        assertEquals(2, parts.getJSONObject("size").getJSONArray("options").length())
        assertTrue(parts.getJSONObject("block").has("state_topic"))
        assertFalse(parts.getJSONObject("block").has("options"))
    }

    @Test
    fun `an address is only complete with a host and a port`() {
        assertFalse(MqttSettings().isComplete)
        assertFalse(MqttSettings(host = "broker", port = 0).isComplete)
        assertEquals("ssl://broker:8883", MqttSettings(host = " broker", port = 8883, tls = true).address)
    }

    @Test
    fun `what another app shows already starts switched off`() {
        val device = DeviceDescription("Tablet", "Maker", "T1", "1.0")
        val parts = JSONObject(discovery(device, "devicetweaks/id1", listOf(switch, number), known = setOf("dim"))).getJSONObject("components")
        assertFalse(parts.getJSONObject("dim").getBoolean("enabled_by_default"))
        assertFalse(parts.getJSONObject("block").has("enabled_by_default"))
    }
}
