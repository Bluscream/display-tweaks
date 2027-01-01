package io.github.bluscream.displaytweaks.display

import io.github.bluscream.displaytweaks.safety.revertScript
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

private const val TIMER_SECONDS = 4

class OverridesTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val phone = ScreenSize(1080, 2340)

    @Test
    fun `usable values are accepted and unusable ones refused`() {
        assertNull(rejectionReason(phone, 420, Overrides(null, null)))
        assertNull(rejectionReason(phone, 420, Overrides(ScreenSize(720, 1560), 280)))
        assertNotNull("too large to use", rejectionReason(phone, 420, Overrides(ScreenSize(540, 1170), null)))
        assertNotNull("tiny size", rejectionReason(phone, 420, Overrides(ScreenSize(100, 200), 80)))
        assertNotNull("density", rejectionReason(phone, 420, Overrides(null, 10)))
    }

    @Test
    fun `no override resets`() {
        assertEquals(listOf("wm", "size", "reset"), sizeCommand(null))
        assertEquals(listOf("wm", "density", "360"), densityCommand(360))
    }

    /** Runs the real script with a stand-in `wm` that logs its arguments. */
    private fun runScript(whileWaiting: (File) -> Unit): String {
        val log = folder.newFile("log")
        val marker = File(folder.root, "marker")
        folder.newFile("wm").apply {
            writeText("#!/bin/sh\necho \"\$@\" >> ${log.path}\n")
            setExecutable(true)
        }
        val script = revertScript(restoreCommand(Overrides(phone, null)), marker.path, "abc", TIMER_SECONDS)
        val process = ProcessBuilder("sh", "-c", script)
            .apply { environment()["PATH"] = folder.root.path + ":" + System.getenv("PATH") }
            .start()
        // Like the app: if the timer held this pipe open, the change would only be applied after its own revert.
        assertEquals("", process.inputStream.bufferedReader().use { it.readText() })
        // On a busy machine the timer could be over before the test has done anything.
        assertEquals("abc\n", marker.readText())
        whileWaiting(marker)
        Thread.sleep((TIMER_SECONDS + 2) * 1000L)
        return log.readText()
    }

    @Test
    fun `an unconfirmed change is reverted`() {
        val log = runScript { marker ->
            // The script removes the marker last; a busy machine can take far longer than the timer.
            val deadline = System.nanoTime() + 20_000_000_000
            while (marker.exists() && System.nanoTime() < deadline) Thread.sleep(50)
        }
        assertEquals("size 1080x2340\ndensity reset\n", log)
        assertFalse(File(folder.root, "marker").exists())
    }

    @Test
    fun `a confirmed change stays`() = assertEquals("", runScript { it.delete() })

    @Test
    fun `an old timer leaves a newer change alone`() = assertEquals("", runScript { it.writeText("newer\n") })
}
