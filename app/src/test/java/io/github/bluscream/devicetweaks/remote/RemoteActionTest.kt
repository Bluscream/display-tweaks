package io.github.bluscream.devicetweaks.remote

import io.github.bluscream.devicetweaks.mqtt.describe
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RemoteActionTest {
    @Test
    fun `only these are more than commands`() = assertEquals(
        listOf(RemoteAction.LOCK, RemoteAction.VOLUME_UP, RemoteAction.VOLUME_DOWN, RemoteAction.REFREEZE),
        RemoteAction.entries.filter { it.commands.isEmpty() },
    )

    @Test
    fun `a headset gets no buttons for things it doesn't have`() {
        val quest = RemoteAction.offered(isQuest = true)
        assertTrue(RemoteAction.WAKE in quest)
        // It has its own sleep button.
        listOf(RemoteAction.SLEEP, RemoteAction.LOCK, RemoteAction.HOME).forEach { assertFalse(it in quest) }
        assertEquals(RemoteAction.entries, RemoteAction.offered(isQuest = false))
    }

    @Test
    fun `rare buttons start switched off in Home Assistant`() {
        val rare = Entity.button<Unit>("off", "Off", isRare = true) { null }
        assertFalse(rare.describe("devicetweaks/id1").getBoolean("enabled_by_default"))
        assertFalse(Entity.button<Unit>("on", "On") { null }.describe("devicetweaks/id1").has("enabled_by_default"))
    }
}
