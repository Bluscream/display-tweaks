package io.github.bluscream.displaytweaks.privacy

import android.content.Context
import android.os.Build
import android.os.SystemClock
import androidx.core.content.edit
import io.github.bluscream.displaytweaks.privilege.DeviceOwner

/** Sets device owner policies with the rights that Dhizuku shares. */
class PolicyController(private val context: Context) {
    /** Only policies set here are lifted by [liftOwn]: other apps may use Dhizuku too. */
    private val prefs = context.getSharedPreferences("policies", Context.MODE_PRIVATE)

    private val owner = DeviceOwner(context)

    /** The policies in force, or null without Dhizuku. */
    fun read(): Set<Policy>? = owner.call { manager, admin ->
        val restrictions = manager.getUserRestrictions(admin)
        Policy.supported.filter {
            when (it) {
                Policy.CAMERA -> manager.getCameraDisabled(null)
                Policy.SCREENSHOTS -> manager.getScreenCaptureDisabled(null)
                Policy.STATUS_BAR -> Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE && manager.isStatusBarDisabled
                else -> restrictions.getBoolean(it.restriction)
            }
        }.toSet()
    }

    /** Returns an error, or null on success. */
    fun set(policy: Policy, forbidden: Boolean): String? {
        val radio = Radio.of(policy)
        val wasOn = forbidden && radio?.isOn(context) == true
        owner.call { manager, admin ->
            when {
                policy == Policy.CAMERA -> manager.setCameraDisabled(admin, forbidden)
                policy == Policy.SCREENSHOTS -> manager.setScreenCaptureDisabled(admin, forbidden)
                policy == Policy.STATUS_BAR -> manager.setStatusBarDisabled(admin, forbidden)
                forbidden -> manager.addUserRestriction(admin, policy.restriction)
                else -> manager.clearUserRestriction(admin, policy.restriction)
            }
        }
        // Android takes a moment to report some of them, such as the one for screenshots.
        val accepted = (1..TRIES).any {
            if (it > 1) SystemClock.sleep(TRY_MILLIS)
            read()?.contains(policy) == forbidden
        }
        if (!accepted) return "Android or Dhizuku didn't accept it."
        val switchOn = !forbidden && prefs.getBoolean(policy.name + WAS_ON, false)
        prefs.edit(commit = true) {
            if (forbidden) putBoolean(policy.name, true) else remove(policy.name)
            if (wasOn) putBoolean(policy.name + WAS_ON, true) else if (!forbidden) remove(policy.name + WAS_ON)
        }
        return if (switchOn) radio?.switchOn(context) else null
    }

    fun liftOwn(): List<String> =
        Policy.entries.filter { prefs.contains(it.name) }.mapNotNull { set(it, forbidden = false) }

    private companion object {
        /** Added to a policy's name: what it switched off was on before. */
        const val WAS_ON = ".was_on"
        const val TRIES = 10
        const val TRY_MILLIS = 100L
    }
}
