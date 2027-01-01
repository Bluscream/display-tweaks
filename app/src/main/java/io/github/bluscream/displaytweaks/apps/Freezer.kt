package io.github.bluscream.displaytweaks.apps

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Process
import android.util.Log
import io.github.bluscream.displaytweaks.privilege.DeviceOwner
import io.github.bluscream.displaytweaks.privilege.ExecResult
import io.github.bluscream.displaytweaks.privilege.Privileges

/** What Android offers for freezing. A frozen app is disabled, hidden or both, and each is only undone its own way. */
interface FreezeAccess {
    val hasShell: Boolean
    val hasOwner: Boolean
    fun isDisabled(app: String): Boolean
    fun isHidden(app: String): Boolean
    fun disable(app: String, on: Boolean): ExecResult
    fun hide(app: String, on: Boolean)
}

/** Freezes apps through a shell, or else through the device owner, which also works while Shizuku isn't running. */
class Freezer(
    private val access: FreezeAccess,
    private val mayFreeze: (app: String) -> Boolean = { true },
    private val onChange: (app: String) -> Unit = {},
) {
    val isReady get() = access.hasShell || access.hasOwner

    fun isFrozen(app: String) = access.isDisabled(app) || access.isHidden(app)

    /** Returns an error, or null on success. */
    fun set(app: String, frozen: Boolean): String? = when {
        !isReady -> "Allow Shizuku, root or Dhizuku in Settings first."
        frozen -> freeze(app)
        else -> thaw(app)
    }.also { if (it == null) onChange(app) }

    private fun freeze(app: String): String? {
        if (isFrozen(app)) return null
        if (!mayFreeze(app)) return "The device needs this app, so it stays as it is."
        val output = if (access.hasShell) access.disable(app, true).output else "".also { access.hide(app, true) }
        return if (isFrozen(app)) null else "Android didn't accept it. $output".trim()
    }

    private fun thaw(app: String): String? {
        if (access.isHidden(app)) {
            access.hide(app, false)
            if (access.isHidden(app)) return "This app was hidden by the device owner. Allow Dhizuku in Settings first."
        }
        if (!access.isDisabled(app)) return null
        if (!access.hasShell) return "This app was frozen through Shizuku or root, so unfreezing it needs that too."
        val output = access.disable(app, false).output
        return if (access.isDisabled(app)) "Android didn't accept it. $output".trim() else null
    }

    companion object {
        fun of(context: Context) = Freezer(SystemAccess(context), InstalledApps(context)::mayFreeze) { AppShortcut.update(context, it) }
    }
}

private class SystemAccess(context: Context) : FreezeAccess {
    private val packages = context.packageManager
    private val owner = DeviceOwner(context)

    /** Android counts its users from 0; a work profile is another one. */
    private val user = Process.myUid() / UIDS_PER_USER

    override val hasShell get() = Privileges.active() != null
    override val hasOwner get() = owner.isReady

    override fun isDisabled(app: String) = find(app, PackageManager.MATCH_UNINSTALLED_PACKAGES)?.enabled == false

    /** Android reports a hidden app as missing, unless it is asked for missing ones too. */
    override fun isHidden(app: String) = find(app, PackageManager.MATCH_UNINSTALLED_PACKAGES)?.isOnDevice == true && find(app, 0) == null

    // Shell may not use plain "disable" on system apps, only "disable-user".
    override fun disable(app: String, on: Boolean) =
        Privileges.exec("pm", if (on) "disable-user" else "enable", "--user", "$user", app)

    override fun hide(app: String, on: Boolean) {
        owner.call { manager, admin -> manager.setApplicationHidden(admin, app, on) }
    }

    private fun find(app: String, flags: Int): ApplicationInfo? = try {
        packages.getApplicationInfo(app, flags)
    } catch (e: PackageManager.NameNotFoundException) {
        Log.d("Freezer", "$app isn't there", e)
        null
    }

    private companion object {
        const val UIDS_PER_USER = 100_000
    }
}

/** Also true for a hidden app, but not for one whose data was kept when it was uninstalled. */
val ApplicationInfo.isOnDevice get() = flags and ApplicationInfo.FLAG_INSTALLED != 0
