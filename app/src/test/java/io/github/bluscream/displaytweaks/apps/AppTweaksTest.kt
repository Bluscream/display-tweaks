package io.github.bluscream.displaytweaks.apps

import io.github.bluscream.displaytweaks.privilege.ExecResult
import io.github.bluscream.displaytweaks.vr.FakePreferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AppTweaksTest {
    private val app = InstalledApp("a.game", "A game", AppKind.USER, frozen = false)
    private val standard = "a.game current mode: standard, available game modes: [standard,custom]"
    private val custom = "a.game current mode: custom, available game modes: [standard,custom]"

    private fun config(scale: String, fps: Int) = "a.game interventions: \n[Name:a.game Modes: " +
        "{4=[Game Mode:4,Scaling:$scale,Use Angle:false,Fps:$fps,Loading Boost Duration:-1]}]"

    @Test
    fun `the default counts while nothing is set for the app`() {
        assertEquals("foreground", opMode("TAKE_AUDIO_FOCUS", "No operations.\nDefault mode: foreground"))
        assertEquals("ignore", opMode("TAKE_AUDIO_FOCUS", "TAKE_AUDIO_FOCUS: ignore; rejectTime=+3s ago"))
        assertNull(opMode("TAKE_AUDIO_FOCUS", "Error: No UID for a.game"))
    }

    @Test
    fun `limits only count in custom mode and only for games`() {
        assertEquals(GameLimits("0.7", 60), gameLimits(custom, config("0.7", 60)))
        assertEquals(GameLimits(), gameLimits(custom, config("-1.0", 0)))
        assertEquals(GameLimits(), gameLimits(standard, config("0.7", 60)))
        assertNull(gameLimits("a.app current mode: unsupported, available game modes: []", ""))
        assertNull(gameLimits("Package a.app is not of game type", ""))
    }

    /** An Android that keeps one mode and one row, and logs the game commands. */
    private class FakeAndroid(var mode: String? = null, val default: String = "foreground") {
        var row = "null"
        var installed = true
        val freezing = FakeAccess()
        val games = mutableListOf<String>()

        fun exec(argv: List<String>): ExecResult {
            val line = argv.joinToString(" ")
            return when {
                line.startsWith("cmd appops get") -> ExecResult(0, mode?.let { "TAKE_AUDIO_FOCUS: $it" } ?: "No operations.\nDefault mode: $default")
                line.startsWith("cmd appops set") -> ExecResult(0, "").also { mode = argv.last() }
                line.startsWith("settings get") -> ExecResult(0, row)
                line.startsWith("settings put") -> ExecResult(0, "").also { row = argv.last() }
                line.startsWith("settings delete") -> ExecResult(0, "").also { row = "null" }
                else -> ExecResult(0, "").also { games += line.removePrefix("cmd game ") }
            }
        }
    }

    private fun tweaks(android: FakeAndroid, journal: FakePreferences = FakePreferences()) =
        AppTweaks(
        journal, isQuest = true, hasGameCommand = true, freezer = Freezer(android.freezing), isInstalled = { android.installed }, exec = android::exec,
    )

    @Test
    fun `the right to pause others comes back as it was`() {
        val android = FakeAndroid()
        val tweaks = tweaks(android)
        assertNull(tweaks.allowPausingOthers(app.packageName, false))
        assertEquals("ignore", android.mode)
        assertNull(tweaks.allowPausingOthers(app.packageName, true))
        assertEquals("foreground", android.mode)
    }

    @Test
    fun `a block from elsewhere can be lifted`() {
        val android = FakeAndroid(mode = "ignore")
        assertNull(tweaks(android).allowPausingOthers(app.packageName, true))
        assertEquals("allow", android.mode)
    }

    @Test
    fun `restoring puts everything back once`() {
        val android = FakeAndroid()
        val journal = FakePreferences()
        val tweaks = tweaks(android, journal)
        tweaks.showNotifications(app.packageName, false)
        assertEquals("false", android.row)
        tweaks.limitGame(app.packageName, GameLimits("0.7", 60))
        assertEquals(listOf("mode standard a.game", "reset a.game", "set --downscale 0.7 --fps 60 a.game"), android.games)
        android.games.clear()
        assertEquals(emptyList<String>(), tweaks.restoreAll())
        assertEquals("null", android.row)
        assertEquals(listOf("mode standard a.game", "reset a.game"), android.games)
        assertEquals(emptyMap<String, Any>(), journal.all)
    }

    @Test
    fun `freezing is undone but thawing for a while isn't recorded`() {
        val android = FakeAndroid()
        val journal = FakePreferences()
        val tweaks = tweaks(android, journal)
        assertNull(tweaks.freeze(app.packageName, true))
        assertNull(tweaks.setFrozen(app.packageName, false))
        assertEquals(false, android.freezing.disabled)
        assertNull(tweaks.setFrozen(app.packageName, true))
        assertEquals(emptyList<String>(), tweaks.restoreAll())
        assertEquals(false, android.freezing.disabled)
        assertEquals(emptyMap<String, Any>(), journal.all)
    }

    @Test
    fun `an app that was frozen before stays usable`() {
        val android = FakeAndroid().apply { freezing.disabled = true }
        val journal = FakePreferences()
        val tweaks = tweaks(android, journal)
        assertNull(tweaks.freeze(app.packageName, false))
        assertEquals(false, android.freezing.disabled)
        assertEquals(emptyList<String>(), tweaks.restoreAll())
        assertEquals(false, android.freezing.disabled)
        assertEquals(emptyMap<String, Any>(), journal.all)
    }

    @Test
    fun `without access the record stays`() {
        val android = FakeAndroid()
        val journal = FakePreferences()
        val tweaks = tweaks(android, journal)
        tweaks.freeze(app.packageName, true)
        android.freezing.hasShell = false
        assertEquals(1, tweaks.restoreAll().size)
        assertEquals(1, journal.all.size)
    }

    @Test
    fun `an uninstalled app is forgotten`() {
        val android = FakeAndroid()
        val journal = FakePreferences()
        val tweaks = tweaks(android, journal)
        tweaks.showNotifications(app.packageName, false)
        android.installed = false
        assertEquals(emptyList<String>(), tweaks.restoreAll())
        assertEquals("false", android.row)
        assertEquals(emptyMap<String, Any>(), journal.all)
    }
}
