package io.github.bluscream.displaytweaks.safety

import io.github.bluscream.displaytweaks.vr.FakePreferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private const val LONG = 60_000L

class SafeguardTest {
    private class Setting(override val id: String, var value: String = "good") : Guarded {
        var works = true
        var atBoot = true
        var readable = true
        override fun read() = value.takeIf { readable }
        override fun restore(saved: String) = if (works) null.also { value = saved } else "no shell"
        override fun command(saved: String) = "set $id $saved"
        override fun restoreAtStart(saved: String) {
            value = saved
        }
        override fun restoreAtBoot(saved: String) = atBoot.also { if (it) value = saved }
    }

    /** Keeps what the shell would run. */
    private class FakeBackup : Backup {
        var commands: List<String>? = null
        var starts = true
        var hasRun = false
        var count = 0
        override fun start(commands: List<String>): String? {
            if (!starts) return "no timer"
            count++
            this.commands = commands
            return null
        }

        override fun stop() = !hasRun.also { commands = null }
    }

    private val screen = Setting("screen")
    private val tint = Setting("tint")
    private val backup = FakeBackup()
    private val prefs = FakePreferences()

    /** Called again, it is the app after its process has died: only the file and the settings are still there. */
    private fun start(secondMillis: Long = LONG) = Safeguard(prefs, backup, listOf(screen, tint), secondMillis)

    private fun Setting.change(to: String): () -> String? = {
        value = to
        null
    }

    private fun waitFor(condition: () -> Boolean) {
        val deadline = System.nanoTime() + 10_000_000_000
        while (!condition() && System.nanoTime() < deadline) Thread.sleep(5)
        assertTrue(condition())
    }

    @Test
    fun `without an answer the change is undone`() {
        val safeguard = start(secondMillis = 2)
        assertNull(safeguard.tryOut("screen", screen.change("bad")))
        assertEquals("bad", screen.value)
        waitFor { screen.value == "good" && !safeguard.isPending }
        waitFor { safeguard.secondsLeft.value == null }
        assertNull(backup.commands)
    }

    @Test
    fun `a kept change stays`() {
        val safeguard = start()
        safeguard.tryOut("screen", screen.change("new"))
        waitFor { safeguard.secondsLeft.value == CONFIRM_SECONDS }
        assertTrue(safeguard.keep())
        assertEquals("new", screen.value)
        assertNull(safeguard.secondsLeft.value)
        assertEquals(emptyList<String>(), start().recover())
        assertEquals("new", screen.value)
    }

    @Test
    fun `changing it again goes back to what was confirmed last`() {
        val safeguard = start()
        safeguard.tryOut("screen", screen.change("bad"))
        safeguard.tryOut("screen", screen.change("worse"))
        assertEquals(listOf("set screen good"), backup.commands)
        safeguard.revert()
        assertEquals("good", screen.value)
    }

    @Test
    fun `a safer value during a trial isn't confirmed by itself`() {
        val safeguard = start()
        safeguard.tryOut("tint", tint.change("black"))
        safeguard.direct("tint", change = tint.change("dark"))
        assertTrue(safeguard.isPending)
        waitFor { safeguard.secondsLeft.value == CONFIRM_SECONDS }
        safeguard.revert()
        assertEquals("good", tint.value)
    }

    @Test
    fun `a service that starts during a trial doesn't undo it`() {
        val safeguard = start()
        safeguard.tryOut("tint", tint.change("dark"))
        safeguard.restoreAtStart()
        assertEquals("dark", tint.value)
    }

    @Test
    fun `what can't be read isn't changed`() {
        screen.readable = false
        assertNotNull(start().tryOut("screen", screen.change("bad")))
        assertEquals("good", screen.value)
        assertFalse(start().isPending)
    }

    @Test
    fun `both clocks start after the change`() {
        val safeguard = start()
        var startsBefore = 0
        safeguard.tryOut("screen") {
            startsBefore = backup.count
            screen.value = "new"
            null
        }
        assertEquals(1, startsBefore)
        assertEquals(2, backup.count)
    }

    @Test
    fun `several changes end together`() {
        val safeguard = start()
        safeguard.tryOut("screen", screen.change("bad"))
        safeguard.tryOut("tint", tint.change("dark"))
        assertEquals(listOf("set screen good", "set tint good"), backup.commands)
        safeguard.revert()
        assertEquals("good" to "good", screen.value to tint.value)
    }

    @Test
    fun `a killed app undoes it when it starts again`() {
        start().tryOut("tint", tint.change("dark"))
        val restarted = start()
        restarted.restoreAtStart()
        assertEquals("good", tint.value)
        assertEquals(emptyList<String>(), restarted.recover())
        assertFalse(restarted.isPending)
    }

    @Test
    fun `while the app is dead the shell has everything it needs`() {
        start().tryOut("screen", screen.change("bad"))
        assertEquals(listOf("set screen good"), backup.commands)
        // It ran, and then wakes the app.
        backup.hasRun = true
        val restarted = start()
        assertEquals(emptyList<String>(), restarted.revert())
        assertEquals("good", screen.value)
    }

    @Test
    fun `after a restart of the device it is undone before the unlock`() {
        start().tryOut("screen", screen.change("bad"))
        start().restoreAtBoot()
        assertEquals("good", screen.value)
        assertFalse(start().isPending)
    }

    @Test
    fun `what can't be undone yet is tried again`() {
        start().tryOut("screen", screen.change("bad"))
        screen.atBoot = false
        screen.works = false
        val restarted = start()
        restarted.restoreAtBoot()
        assertEquals(listOf("no shell"), restarted.recover())
        assertTrue(restarted.isPending)
        screen.works = true
        assertEquals(emptyList<String>(), restarted.recover())
        assertEquals("good", screen.value)
    }

    @Test
    fun `recovering leaves a running trial alone`() {
        val safeguard = start()
        safeguard.tryOut("screen", screen.change("new"))
        safeguard.recover()
        assertEquals("new", screen.value)
        assertTrue(safeguard.keep())
    }

    @Test
    fun `keeping too late says so and leaves the confirmed value`() {
        val safeguard = start()
        safeguard.tryOut("screen", screen.change("bad"))
        backup.hasRun = true
        assertFalse(safeguard.keep())
        assertEquals("good", screen.value)
        assertFalse(safeguard.keep())
    }

    @Test
    fun `nothing changes without a timer and a failed change is undone`() {
        val safeguard = start()
        backup.starts = false
        assertNotNull(safeguard.tryOut("screen", screen.change("bad")))
        assertEquals("good", screen.value)
        assertFalse(safeguard.isPending)

        backup.starts = true
        assertEquals("refused", safeguard.tryOut("screen") { "refused".also { screen.value = "half" } })
        assertEquals("good", screen.value)
        assertNull(safeguard.secondsLeft.value)
    }

    @Test
    fun `a safe change and going back by hand end the trial`() {
        val safeguard = start()
        safeguard.tryOut("tint", tint.change("dark"))
        assertNull(safeguard.direct("tint", isNeutral = true, tint.change("light")))
        assertFalse(safeguard.isPending)
        assertNull(backup.commands)

        safeguard.tryOut("tint", tint.change("dark"))
        safeguard.tryOut("tint", tint.change("light"))
        assertFalse(safeguard.isPending)
        assertEquals("light", tint.value)
    }
}
