package io.github.bluscream.displaytweaks.privilege

import android.annotation.SuppressLint
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.os.IBinder
import android.util.Log
import com.rosan.dhizuku.api.Dhizuku

/** Policy calls with the rights of the device owner that Dhizuku shares. They work without Shizuku or root. */
class DeviceOwner(private val context: Context) {
    val isReady get() = DhizukuAccess.state(context) == BackendState.READY

    /** Runs [action] with a policy manager whose calls go through Dhizuku. Null when that isn't possible. */
    fun <T> call(action: (DevicePolicyManager, ComponentName) -> T): T? {
        if (!isReady) return null
        return try {
            action(manager(), Dhizuku.getOwnerComponent())
        } catch (e: ReflectiveOperationException) {
            failed(e)
        } catch (e: RuntimeException) {
            // Android refuses with a SecurityException, a dead server surfaces as another RuntimeException.
            failed(e)
        }
    }

    private fun failed(e: Exception): Nothing? {
        Log.w("DeviceOwner", "A policy call failed", e)
        return null
    }

    // Dhizuku's documented way: the manager believes it belongs to the owner app and talks through its binder.
    @SuppressLint("PrivateApi", "SoonBlockedPrivateApi", "DiscouragedPrivateApi")
    private fun manager(): DevicePolicyManager {
        val owner = context.createPackageContext(Dhizuku.getOwnerPackageName(), Context.CONTEXT_IGNORE_SECURITY)
        val manager = owner.getSystemService(DevicePolicyManager::class.java)
        val field = DevicePolicyManager::class.java.getDeclaredField("mService").apply { isAccessible = true }
        val service = field.get(manager) as android.os.IInterface
        val wrapped = Dhizuku.binderWrapper(service.asBinder())
        val stub = Class.forName("android.app.admin.IDevicePolicyManager\$Stub")
        field.set(manager, stub.getMethod("asInterface", IBinder::class.java).invoke(null, wrapped))
        return manager
    }
}
