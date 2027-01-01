package io.github.bluscream.displaytweaks.power

import io.github.bluscream.displaytweaks.privilege.ExecResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PowerControlTest {
    private val commands = mutableListOf<String>()
    private var pid = 100
    private var works = true

    /** Whether a crashed app hangs behind Android's message about it. */
    private var hangs = false
    private var homeRole = ""

    private fun exec(argv: List<String>): ExecResult {
        val line = argv.joinToString(" ")
        if (!works) return ExecResult(-1, "no shell")
        if (line.startsWith("pidof")) return ExecResult(0, "$pid")
        if (line.startsWith("cmd role get")) return ExecResult(0, homeRole)
        commands += line
        if ((line.startsWith("am crash") && !hangs) || line.startsWith("kill") || line.startsWith("am broadcast")) pid++
        return ExecResult(0, "")
    }

    private fun control(root: Boolean = false, launcher: String? = "a.launcher", ownerReboot: Boolean = false) =
        PowerControl({ root }, ::exec, ::exec, { launcher }, { ownerReboot })

    @Test
    fun `each restart goes where it says`() {
        listOf(PowerAction.REBOOT, PowerAction.RECOVERY, PowerAction.BOOTLOADER).forEach { assertNull(control().run(it)) }
        assertEquals(listOf("svc power reboot", "svc power reboot recovery", "svc power reboot bootloader"), commands)
    }

    @Test
    fun `apps are restarted without being force-stopped`() {
        assertNull(control().run(PowerAction.LAUNCHER))
        assertNull(control(root = true).run(PowerAction.SYSTEM_UI))
        assertEquals(listOf("am crash 100", "kill 101"), commands)
        assertNotNull(control(launcher = null).run(PowerAction.LAUNCHER))
    }

    @Test
    fun `the launcher that is set as the home screen is restarted`() {
        homeRole = "app.lawnchair\n"
        assertNull(control(launcher = "android").run(PowerAction.LAUNCHER))
        // Without the second one, Android asks which home screen to open.
        assertEquals(listOf("am crash 100", "cmd role add-role-holder android.app.role.HOME app.lawnchair"), commands)
        homeRole = "Unknown command"
        assertNotNull(control(launcher = "android").run(PowerAction.LAUNCHER))
    }

    @Test
    fun `the message about the crash is closed, because the app hangs behind it`() {
        hangs = true
        assertNull(control().run(PowerAction.SYSTEM_UI))
        assertEquals(
            listOf("am crash 100", "am broadcast -a android.intent.action.CLOSE_SYSTEM_DIALOGS"), commands,
        )
    }

    @Test
    fun `without a shell the device owner can still restart the device`() {
        works = false
        assertNull(control(ownerReboot = true).run(PowerAction.REBOOT))
        assertNotNull(control().run(PowerAction.REBOOT))
        assertNotNull(control(ownerReboot = true).run(PowerAction.RECOVERY))
    }

    @Test
    fun `only the power menu is replaced`() {
        assertTrue(isPowerMenu("com.android.systemui.globalactions.GlobalActionsDialogLite\$ActionsDialogLite"))
        assertFalse(isPowerMenu("com.android.systemui.volume.VolumeDialogImpl\$CustomDialog"))
        assertFalse(isPowerMenu(null))
    }
}
