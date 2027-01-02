package io.github.bluscream.displaytweaks.apps

import org.junit.Assert.assertEquals
import org.junit.Test

class AppLinkTest {
    @Test
    fun `links survive being written down`() {
        listOf(AppTarget.Main, AppTarget.Shortcut("new message/1"), AppTarget.Page("a.b.C\$D")).forEach {
            assertEquals(AppLink("a.b", it), AppLink.of("${AppLink("a.b", it)}"))
        }
        // The form of older shortcuts.
        assertEquals("a.b", "${AppLink("a.b")}")
    }
}
