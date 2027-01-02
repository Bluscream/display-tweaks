package io.github.bluscream.devicetweaks.network

import java.net.InetAddress
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MobileAddressesTest {
    private fun isIn(address: String, own: String, prefix: Int) = isInMobile(InetAddress.getByName(address), InetAddress.getByName(own), prefix)

    @Test
    fun `the whole range of a mobile network counts with IPv6`() {
        assertTrue(isIn("2001:db8:1:2::5", "2001:db8:1:2:a::1", 64))
        assertFalse(isIn("2001:db8:1:3::5", "2001:db8:1:2:a::1", 64))
        assertTrue(isIn("2001:db8:1:3::5", "2001:db8:1:2::1", 63))
        assertFalse(isIn("fe80::5", "fe80::1", 64))
    }

    @Test
    fun `with IPv4 only the address itself counts`() {
        assertTrue(isIn("10.0.0.5", "10.0.0.5", 8))
        assertFalse(isIn("10.0.0.6", "10.0.0.5", 8))
        assertFalse(isIn("10.0.0.5", "2001:db8::1", 64))
    }

    @Test
    fun `modems are known by name`() {
        listOf("rmnet_data0", "v4-rmnet_data2", "ccmni1", "seth_lte0", "sipa_eth0").forEach { assertTrue(it, isModem(it)) }
        listOf("wlan0", "ap0", "swlan0", "tun0", "eth0", "lo", "rndis0", "usb0", "bt-pan").forEach { assertFalse(it, isModem(it)) }
    }
}
