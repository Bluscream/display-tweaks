package io.github.bluscream.displaytweaks.mqtt

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MqttSettingsTest {
    private fun accepts(host: String) = MqttSettings(host = host).isComplete

    @Test
    fun `only a bare name or address is a host`() {
        listOf("192.168.1.5", "broker.local", " broker ", "[fd00::1]").forEach { assertTrue(it, accepts(it)) }
        listOf("", " ", "mqtt://broker", "broker.local/", "my broker", "user@broker").forEach { assertFalse(it, accepts(it)) }
    }
}
