package io.github.bluscream.displaytweaks.power

import android.content.Context
import android.content.Intent
import androidx.annotation.StringRes
import io.github.bluscream.displaytweaks.R
import io.github.bluscream.displaytweaks.privilege.DeviceOwner
import io.github.bluscream.displaytweaks.privilege.ExecResult
import io.github.bluscream.displaytweaks.privilege.Privileges
import io.github.bluscream.displaytweaks.vr.Headset

/** What the power menu offers. Only the ones that Android's own menu has too are shown on the lock screen. */
enum class PowerAction(@param:StringRes val label: Int, val whileLocked: Boolean = false, val onQuest: Boolean = true) {
    POWER_OFF(R.string.power_off, whileLocked = true),
    REBOOT(R.string.power_reboot, whileLocked = true),
    RECOVERY(R.string.power_recovery),
    BOOTLOADER(R.string.power_bootloader),

    // On a Quest these two belong to Horizon OS itself.
    SYSTEM_UI(R.string.power_system_ui, onQuest = false),
    LAUNCHER(R.string.power_launcher, onQuest = false),
    ;

    companion object {
        fun offered(context: Context, locked: Boolean): List<PowerAction> {
            val isQuest = Headset.of(context) != null
            return entries.filter { (it.whileLocked || !locked) && (it.onQuest || !isQuest) }
        }
    }
}

/** The app that is set as the home screen, from the answer of `role get-role-holders`. */
fun homeApp(answer: String): String? = answer.lines().map(String::trim).firstOrNull(::isApp)

private val APP = Regex("""\w+(\.\w+)+""")

/** Android itself is called "android", without a dot. */
private fun isApp(name: String) = APP.matches(name)

/** Carries out a [PowerAction]. [exec] runs a command as shell or root, [execAsRoot] only as root. */
class PowerControl(
    private val hasRoot: () -> Boolean,
    private val exec: (List<String>) -> ExecResult,
    private val execAsRoot: (List<String>) -> ExecResult,
    /** Only for when Android doesn't tell who has the role: without a default, this finds Android's own chooser. */
    private val launcher: () -> String?,
    /** Restarts the device without a shell. False where that isn't possible. */
    private val ownerReboot: () -> Boolean,
) {
    /** Returns an error, or null. Blocks. */
    fun run(action: PowerAction): String? = when (action) {
        PowerAction.POWER_OFF -> shell("svc", "power", "shutdown")
        PowerAction.REBOOT -> shell("svc", "power", "reboot")?.let { error -> if (ownerReboot()) null else error }
        PowerAction.RECOVERY -> shell("svc", "power", "reboot", "recovery")
        PowerAction.BOOTLOADER -> shell("svc", "power", "reboot", "bootloader")
        PowerAction.SYSTEM_UI -> restart(SYSTEM_UI)
        PowerAction.LAUNCHER -> restartLauncher()
    }

    private fun restartLauncher(): String? {
        val home = homeApp(exec(listOf("cmd", "role", "get-role-holders", HOME_ROLE)).output)
        val app = home ?: launcher()?.takeIf(::isApp) ?: return "The home screen can't be found."
        restart(app)?.let { return it }
        if (home == null) return null
        // Android no longer opens a home screen that crashed by default, so it is chosen again.
        val chosen = exec(listOf("cmd", "role", "add-role-holder", HOME_ROLE, home))
        return if (chosen.ok) null else "$home has to be chosen as the home screen again: ${chosen.output}"
    }

    /**
     * Android starts both again by itself. Not "force-stop": that also switches off the accessibility service that
     * many launchers have, and leaves the app stopped.
     */
    private fun restart(app: String): String? {
        val before = pid(app) ?: return "$app isn't running."
        // By number, because an app can have more processes, and by name Android may pick one of those.
        val result = if (hasRoot()) execAsRoot(listOf("kill", before)) else exec(listOf("am", "crash", before))
        if (!result.ok) return "Android didn't restart $app: ${result.output}"
        repeat(TRIES) { attempt ->
            if (pid(app) != before) return null
            // Android may say that the app crashed, and the app hangs until someone closes that message.
            val isTime = attempt % CLOSE_EVERY == CLOSE_EVERY - 1
            if (isTime && !exec(listOf("am", "broadcast", "-a", CLOSE_DIALOGS)).ok) return "$app hangs behind Android's message about it."
            Thread.sleep(TRY_MILLIS)
        }
        return "Android didn't restart $app."
    }

    private fun pid(app: String) = exec(listOf("pidof", app)).takeIf { it.ok }?.output?.trim()?.substringBefore(' ')?.ifEmpty { null }

    private fun shell(vararg argv: String) = exec(argv.toList()).let { if (it.ok) null else it.output }

    companion object {
        private const val HOME_ROLE = "android.app.role.HOME"
        private const val SYSTEM_UI = "com.android.systemui"
        private const val TRIES = 40
        private const val CLOSE_EVERY = 5

        /** Apps may no longer send it, but the shell may. */
        private const val CLOSE_DIALOGS = "android.intent.action.CLOSE_SYSTEM_DIALOGS"
        private const val TRY_MILLIS = 100L

        fun of(context: Context) = PowerControl(
            Privileges::hasRoot,
            { Privileges.exec(*it.toTypedArray()) },
            Privileges::execAsRoot,
            {
                val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
                context.packageManager.resolveActivity(home, 0)?.activityInfo?.packageName
            },
            { DeviceOwner(context).call { manager, admin -> manager.reboot(admin) } != null },
        )
    }
}
