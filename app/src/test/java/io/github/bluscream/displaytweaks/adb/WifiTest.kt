package io.github.bluscream.displaytweaks.adb

import io.github.bluscream.displaytweaks.ui.WifiSearch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WifiTest {
    private fun status(ssid: String, type: Int = 2) =
        "Wifi is connected to \"x\"\nWifiInfo: SSID: $ssid, BSSID: 60:B5:8d:00:00:01, MAC: 7c:d6:61:00:00:02, " +
            "IP: /192.168.2.3, Security type: $type, Supplicant state: COMPLETED, Wi-Fi standard: 11ac"

    private val home = AccessPoint("Home", "60:b5:8d:00:00:01", true)

    @Test
    fun `the connected network is read`() {
        assertEquals(home, parseStatus(status("\"Home\"")))
        assertEquals(false, parseStatus(status("\"Home\"", type = 0))?.secure)
        assertNull(parseStatus("Wifi is enabled\nWifi is not connected"))
    }

    @Test
    fun `a name that contains a BSSID doesn't replace the real one`() {
        val fake = "\"x\", BSSID: aa:bb:cc:dd:ee:ff"
        assertEquals("60:b5:8d:00:00:01", parseStatus(status(fake))?.bssid)
    }

    @Test
    fun `scan results are read`() {
        val scan = """
            |    BSSID              Frequency      RSSI           Age(sec)     SSID                                 Flags
            |  8c:77:3b:00:00:01       2437    -51(0:-58)          >1000.0    LHG                               [WPA2-PSK-CCMP-128][RSN-PSK+SAE-CCMP-128][ESS][MFPC]
            |  24:99:00:00:00:02       2437    -83(0:-90/1:-85)        3.210    Vodafone Homespot                 [ESS]
            |  04:b4:fe:00:00:04       2437        -65             15,258    FRITZ!Box 7510 YT                 [WPA2-PSK-CCMP-128][ESS]
            |  24:99:00:00:00:03       5220    -83(0:-90)              3.210                                      [RSN-PSK-CCMP-128][ESS]
        """.trimMargin()
        assertEquals(
            listOf(
                AccessPoint("LHG", "8c:77:3b:00:00:01", true),
                AccessPoint("Vodafone Homespot", "24:99:00:00:00:02", false),
                AccessPoint("FRITZ!Box 7510 YT", "04:b4:fe:00:00:04", true),
            ),
            parseScan(scan),
        )
    }

    @Test
    fun `only known access points of protected networks are trusted`() {
        val other = home.copy(bssid = "60:b5:8d:00:00:09")
        val guard = AdbGuardSettings().trust("Home", listOf(home, home.copy(bssid = "aa:aa:aa:aa:aa:aa", secure = false)))
        assertTrue(guard.trusts(home))
        assertFalse(guard.trusts(null))
        assertFalse(guard.trusts(other))
        assertFalse(guard.trusts(home.copy(secure = false)))
        assertFalse(guard.trusts(home.copy(ssid = "Cafe")))
        assertTrue(guard.trust("Home", listOf(other)).run { trusts(home) && trusts(other) })
    }

    @Test
    fun `a network that was out of range learns one access point`() {
        val waiting = AdbGuardSettings().trust("Home", emptyList())
        assertTrue(waiting.trusts(home))
        assertFalse(waiting.trusts(home.copy(secure = false)))
        assertFalse(waiting.trust("Home", listOf(home)).trusts(home.copy(bssid = "60:b5:8d:00:00:09")))
    }

    @Test
    fun `saved networks are read, without open ones`() {
        val saved = """
            |Network Id      SSID                         Security type
            |0            Blu's Handy                      wpa2-psk
            |0            Blu's Handy                      wpa3-sae^
            |1            Pakawi Park | Gasttoegang        open
            |1            Pakawi Park | Gasttoegang        owe^
            |12           FRITZ!Box 6660 Cable DI          wpa3-sae
        """.trimMargin()
        assertEquals(setOf("Blu's Handy", "FRITZ!Box 6660 Cable DI"), parseSaved(saved))
        assertEquals(emptySet<String>(), parseSaved("No networks"))
    }

    @Test
    fun `the connected network comes first, then the ones in range, then the saved rest`() {
        val search = WifiSearch(
            connected = home,
            found = listOf("Neighbour", "Work", "Home").map { home.copy(ssid = it) } + AccessPoint("Cafe", "aa", false),
            saved = setOf("Work", "Holiday", "Home"),
        )
        assertEquals(listOf("Home", "Work", "Neighbour", "Holiday"), search.names)
        assertEquals(1, search.accessPoints("Home").size)
    }
}
