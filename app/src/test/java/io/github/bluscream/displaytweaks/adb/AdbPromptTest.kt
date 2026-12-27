package io.github.bluscream.displaytweaks.adb

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AdbPromptTest {
    private val titles = PromptTitles("Allow USB debugging?", "Allow wireless debugging on this network?")
    private val print = "5D:41:40:2A:BC:4B:2A:76:B9:71:9D:91:10:17:C5:92" // of "hello"

    @Test
    fun `both prompts are recognised`() {
        assertEquals(AdbPrompt.Computer(print), parsePrompt(titles.computer, "The fingerprint is:\n$print", titles))
        assertEquals(
            AdbPrompt.Network("ab:cd:ef:12:34:56"),
            parsePrompt(titles.network, "Name\n11:22:33:44:55:66\n\nAddress\nAB:CD:EF:12:34:56", titles),
        )
    }

    @Test
    fun `other prompts are left alone, whatever they say`() {
        assertNull(parsePrompt("Allow Display Tweaks to access $print?", print, titles))
        assertNull(parsePrompt(titles.computer, "Switch to the admin user", titles))
    }

    @Test
    fun `the key is found by its fingerprint`() {
        assertEquals(print, fingerprint("aGVsbG8= blu@pc"))
        assertNull(fingerprint("!? blu@pc"))
        val log = "Received public key: aGVsbG8= blu@pc\nReceived public key: d29ybGQ= other@pc\nEntering thread"
        assertEquals("aGVsbG8= blu@pc", findKey(log, print))
        assertNull(findKey("Received public key: d29ybGQ= other@pc", print))
    }
}
