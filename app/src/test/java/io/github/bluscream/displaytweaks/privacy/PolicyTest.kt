package io.github.bluscream.displaytweaks.privacy

import org.junit.Assert.assertEquals
import org.junit.Test

class PolicyTest {
    @Test
    fun `no policy can lock the owner out`() =
        assertEquals(emptyList<Policy>(), Policy.entries.filter { it.restriction in FORBIDDEN_RESTRICTIONS })

    @Test
    fun `only these lack a restriction, because they have their own calls`() =
        assertEquals(listOf(Policy.CAMERA, Policy.SCREENSHOTS, Policy.STATUS_BAR), Policy.entries.filter { it.restriction == null })
}
