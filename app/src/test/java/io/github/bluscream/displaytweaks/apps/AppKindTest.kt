package io.github.bluscream.displaytweaks.apps

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppKindTest {
    @Test
    fun `the folder tells who added a system app`() {
        assertEquals(AppKind.VENDOR, AppKind.of(isSystem = true, "/product/app/Maker/Maker.apk"))
        assertEquals(AppKind.VENDOR, AppKind.of(isSystem = true, "/vendor/app/Chip/Chip.apk"))
        assertEquals(AppKind.SYSTEM, AppKind.of(isSystem = true, "/system/priv-app/Phone/Phone.apk"))
        assertEquals(AppKind.SYSTEM, AppKind.of(isSystem = true, "/data/app/updated/base.apk"))
        assertEquals(AppKind.USER, AppKind.of(isSystem = false, "/data/app/own/base.apk"))
    }

    @Test
    fun `the search finds names and packages`() {
        val app = InstalledApp("org.example.player", "Music", AppKind.USER, frozen = false)
        assertTrue(app.matches(""))
        assertTrue(app.matches(" music "))
        assertTrue(app.matches("Example"))
        assertFalse(app.matches("video"))
    }
}
