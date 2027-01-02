package io.github.bluscream.devicetweaks.remote

import io.github.bluscream.devicetweaks.R
import io.github.bluscream.devicetweaks.tweaks.PRIVACY_TWEAKS
import io.github.bluscream.devicetweaks.tweaks.TWEAKS
import org.junit.Assert.assertEquals
import org.junit.Test

class PlaceTest {
    @Test
    fun `every tweak has one place, in the order that Home Assistant knows`() = assertEquals(PRIVACY_TWEAKS + TWEAKS, PLACED_TWEAKS.map { it.first })

    @Test
    fun `every button from afar has a place`() {
        assertEquals(RemotePage.APPS, RemoteAction.REFREEZE.place.page)
        assertEquals(setOf(RemotePage.REMOTE, RemotePage.AUDIO, RemotePage.APPS), RemoteAction.entries.map { it.place.page }.toSet())
    }

    @Test
    fun `tweaks are on the page where the app has them`() {
        val pages = PLACED_TWEAKS.groupBy({ it.second.page }, { it.second.card })
        assertEquals(setOf(RemotePage.PRIVACY, RemotePage.TWEAKS, RemotePage.AUDIO), pages.keys)
        assertEquals(setOf(R.string.tweaks_sound), pages.getValue(RemotePage.AUDIO).toSet())
    }
}
