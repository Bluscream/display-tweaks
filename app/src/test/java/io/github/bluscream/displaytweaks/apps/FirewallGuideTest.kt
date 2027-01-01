package io.github.bluscream.displaytweaks.apps

import org.junit.Assert.assertEquals
import org.junit.Test

class FirewallGuideTest {
    @Test
    fun `the way leads through Labs to the search`() {
        assertEquals(GuideStep.WAIT, nextStep(emptyList(), hasSearch = false, canScroll = false))
        assertEquals(GuideStep.OPEN_LABS, nextStep(listOf("Shizuku", "Labs"), hasSearch = false, canScroll = true))
        assertEquals(GuideStep.SCROLL, nextStep(listOf("Labs", "Accessibility", "Labs"), hasSearch = false, canScroll = true))
        assertEquals(GuideStep.OPEN_FIREWALL, nextStep(listOf("Labs", "Firewall", "Labs"), hasSearch = false, canScroll = true))
        assertEquals(GuideStep.SEARCH, nextStep(listOf("Firewall", "3 blocked"), hasSearch = true, canScroll = true))
    }

    @Test
    fun `another page with a search isn't mistaken for the firewall`() =
        assertEquals(GuideStep.OPEN_LABS, nextStep(listOf("Apps", "Labs"), hasSearch = true, canScroll = true))
}
