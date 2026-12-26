package io.github.bluscream.displaytweaks.automation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class CommandTest {
    private val rescue = setOf(Command.PANIC, Command.UNLOCK_TOUCHES, Command.UNDO_DISPLAY)

    @Test
    fun `only the rescue commands skip authorisation`() =
        assertEquals(rescue, Command.entries.filterNot { it.needsAuth }.toSet())

    @Test
    fun `rescue commands work while automation is off`() =
        rescue.forEach { assertNull(refusal(it, AutomationSettings(), null)) }

    @Test
    fun `everything else needs automation and the right token`() = (Command.entries - rescue).forEach {
        val on = AutomationSettings(enabled = true, token = "secret")
        assertNotNull(refusal(it, on.copy(enabled = false), "secret"))
        assertNotNull(refusal(it, on, null))
        assertNotNull(refusal(it, on, "wrong"))
        assertNotNull("an empty token never matches", refusal(it, on.copy(token = ""), ""))
        assertNull(refusal(it, on, "secret"))
        assertNull(refusal(it, on.copy(requireToken = false), null))
        assertNotNull(refusal(it, on.copy(enabled = false, requireToken = false), null))
    }

    @Test
    fun `actions are recognised by their full name only`() {
        assertEquals(Command.PANIC, Command.of("io.github.bluscream.displaytweaks.action.PANIC"))
        assertNull(Command.of("PANIC"))
        assertNull(Command.of(null))
    }

    @Test
    fun `percentages outside the range are refused`() {
        assertEquals(90, percentIn("90", 0..90))
        listOf("91", "-1", "abc", "", null).forEach { assertNull(percentIn(it, 0..90)) }
    }
}
