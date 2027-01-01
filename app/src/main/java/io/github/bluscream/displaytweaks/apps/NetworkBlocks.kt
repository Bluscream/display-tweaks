package io.github.bluscream.displaytweaks.apps

import android.annotation.SuppressLint
import android.os.Build
import android.os.IBinder
import android.util.Log
import io.github.bluscream.displaytweaks.privilege.BackendState
import io.github.bluscream.displaytweaks.privilege.ShizukuBackend
import rikka.shizuku.ShizukuBinderWrapper

/**
 * Shows which apps a firewall such as Shizuku-Next's cut off from the network. They all use the same list in Android.
 * Only reads it: Shizuku-Next keeps its own record and restores it after a restart, so blocking is left to it.
 *
 * Asks the hidden connectivity service with Shizuku's rights, because Horizon OS lacks the shell command for it.
 */
@SuppressLint("PrivateApi")
object NetworkBlocks {
    /** FIREWALL_CHAIN_OEM_DENY_3. */
    private const val LIST = 9
    private const val DENY = 2

    /** Tells for a user ID whether it is blocked, or null when Android can't tell, as before version 14. */
    fun reader(): ((Int) -> Boolean)? {
        val isOn = call("getFirewallChainEnabled", LIST) as? Boolean ?: return null
        return { uid -> isOn && call("getUidFirewallRule", LIST, uid) == DENY }
    }

    private fun call(name: String, vararg args: Any): Any? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE || ShizukuBackend.state() != BackendState.READY) return null
        return try {
            val binder = Class.forName("android.os.ServiceManager")
                .getMethod("getService", String::class.java).invoke(null, "connectivity") as IBinder
            val service = Class.forName("android.net.IConnectivityManager\$Stub")
                .getMethod("asInterface", IBinder::class.java).invoke(null, ShizukuBinderWrapper(binder))
            Class.forName("android.net.IConnectivityManager").methods
                .first { it.name == name && it.parameterCount == args.size }.invoke(service, *args)
        } catch (e: ReflectiveOperationException) {
            Log.w("NetworkBlocks", "$name failed", e)
            null
        } catch (e: NoSuchElementException) {
            Log.w("NetworkBlocks", "$name doesn't exist here", e)
            null
        }
    }
}
