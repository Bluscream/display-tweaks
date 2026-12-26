package io.github.bluscream.displaytweaks.privacy

import android.annotation.SuppressLint
import android.app.admin.DevicePolicyManager
import android.content.Context
import android.os.IBinder
import android.util.Log
import androidx.core.content.edit
import com.rosan.dhizuku.api.Dhizuku
import io.github.bluscream.displaytweaks.privilege.BackendState
import io.github.bluscream.displaytweaks.privilege.DhizukuAccess

/** Sets device owner policies with the rights that Dhizuku shares. */
class PolicyController(private val context: Context) {
    /** Only policies set here are lifted by [liftOwn]: other apps may use Dhizuku too. */
    private val prefs = context.getSharedPreferences("policies", Context.MODE_PRIVATE)

    /** The policies in force, or null without Dhizuku. */
    fun read(): Set<Policy>? = withManager { manager ->
        val restrictions = manager.getUserRestrictions(Dhizuku.getOwnerComponent())
        Policy.supported.filter {
            when (it) {
                Policy.CAMERA -> manager.getCameraDisabled(null)
                Policy.SCREENSHOTS -> manager.getScreenCaptureDisabled(null)
                else -> restrictions.getBoolean(it.restriction)
            }
        }.toSet()
    }

    /** Returns an error, or null on success. */
    fun set(policy: Policy, forbidden: Boolean): String? {
        val radio = Radio.of(policy)
        val wasOn = forbidden && radio?.isOn(context) == true
        withManager { manager ->
            val admin = Dhizuku.getOwnerComponent()
            when {
                policy == Policy.CAMERA -> manager.setCameraDisabled(admin, forbidden)
                policy == Policy.SCREENSHOTS -> manager.setScreenCaptureDisabled(admin, forbidden)
                forbidden -> manager.addUserRestriction(admin, policy.restriction)
                else -> manager.clearUserRestriction(admin, policy.restriction)
            }
        }
        if (read()?.contains(policy) != forbidden) return "Android or Dhizuku didn't accept it."
        val switchOn = !forbidden && prefs.getBoolean(policy.name + WAS_ON, false)
        prefs.edit(commit = true) {
            if (forbidden) putBoolean(policy.name, true) else remove(policy.name)
            if (wasOn) putBoolean(policy.name + WAS_ON, true) else if (!forbidden) remove(policy.name + WAS_ON)
        }
        return if (switchOn) radio?.switchOn(context) else null
    }

    fun liftOwn(): List<String> =
        Policy.entries.filter { prefs.contains(it.name) }.mapNotNull { set(it, forbidden = false) }

    /** Runs [action] with a policy manager whose calls go through Dhizuku. Null when that isn't possible. */
    private fun <T> withManager(action: (DevicePolicyManager) -> T): T? {
        if (DhizukuAccess.state(context) != BackendState.READY) return null
        return try {
            action(manager())
        } catch (e: ReflectiveOperationException) {
            failed(e)
        } catch (e: RuntimeException) {
            // Android refuses with a SecurityException, a dead server surfaces as another RuntimeException.
            failed(e)
        }
    }

    private fun failed(e: Exception): Nothing? {
        Log.w("PolicyController", "A policy call failed", e)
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

    private companion object {
        /** Added to a policy's name: what it switched off was on before. */
        const val WAS_ON = ".was_on"
    }
}
