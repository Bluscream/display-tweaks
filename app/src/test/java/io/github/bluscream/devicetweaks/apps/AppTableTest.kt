package io.github.bluscream.devicetweaks.apps

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppTableTest {
    private val app = InstalledApp("org.example", "Example", AppKind.USER, frozen = true)

    @Test
    fun `every app is a row with readable times`() {
        val row = appTable(listOf(app)) { AppInfo("1.2", 12, 86_400_000_000, 1000, 36, 31, 10_123, 5_000_000_000, null, true) }.getJSONObject(0)
        assertEquals(listOf("Example", "org.example", "user", "1.2", "1972-09-27T00:00:00Z"), listOf("name", "package", "kind", "version", "installed").map(row::get))
        assertTrue(row.getBoolean("frozen"))
        assertEquals("a time that Android made up", JSONObject.NULL, row.get("updated"))
        assertEquals(JSONObject.NULL, row.get("installer"))
        assertEquals(5_000_000_000, row.getLong("bytes"))
    }

    @Test
    fun `an app that is gone meanwhile keeps its row`() = assertFalse(appTable(listOf(app)) { null }.getJSONObject(0).has("version"))
}
