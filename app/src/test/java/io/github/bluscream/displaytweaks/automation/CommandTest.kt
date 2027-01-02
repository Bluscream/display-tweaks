package io.github.bluscream.displaytweaks.automation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.File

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
    fun `a panic without the token leaves privacy blocks alone`() {
        val settings = AutomationSettings(enabled = true, token = "secret")
        assertEquals(false, mayLiftPrivacy(settings, null))
        assertEquals(false, mayLiftPrivacy(settings, "wrong"))
        assertEquals(false, mayLiftPrivacy(settings.copy(token = ""), ""))
        assertEquals(true, mayLiftPrivacy(settings, "secret"))
        assertEquals(true, mayLiftPrivacy(settings.copy(panicLiftsPrivacy = true), null))
    }

    @Test
    fun `only complete and valid values can be saved`() {
        val variable = { text: String -> text.startsWith("%") }
        assertEquals(true, Command.BRIGHTNESS.accepts(mapOf("percent" to "50"), variable))
        assertEquals(true, Command.BRIGHTNESS.accepts(mapOf("percent" to "%level"), variable))
        assertEquals(false, Command.BRIGHTNESS.accepts(mapOf("percent" to "101"), variable))
        assertEquals(false, Command.BRIGHTNESS.accepts(emptyMap(), variable))
        assertEquals(false, Command.BLOCK.accepts(mapOf("what" to "camera"), variable))
        assertEquals(true, Command.NIGHT_MODE.accepts(emptyMap(), variable))
        assertEquals(false, Command.COLORS.accepts(emptyMap(), variable))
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

    @Test
    fun `Android lets every command through`() {
        val manifest = File("src/main/AndroidManifest.xml").readText()
        Command.entries.forEach { assertTrue("$it", "\"$ACTION_PREFIX${it.name}\"" in manifest) }
    }
}
