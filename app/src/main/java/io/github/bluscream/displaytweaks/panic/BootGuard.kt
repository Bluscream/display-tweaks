package io.github.bluscream.displaytweaks.panic

import android.content.Context
import android.os.UserManager
import android.util.Log
import androidx.core.content.edit
import io.github.bluscream.displaytweaks.privilege.Privileges
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

const val PANIC_BOOTS = 3
private const val WINDOW_MILLIS = 5 * 60 * 1000L

/** The restarts that still count at [now], which is one of them. Times from before a clock change are dropped. */
fun recentBoots(earlier: List<Long>, now: Long): List<Long> =
    earlier.filter { now - it in 0..WINDOW_MILLIS } + now

/**
 * Three restarts within five minutes mean that something is badly wrong, so everything gets turned off. The first
 * part runs before the device is unlocked; the rest waits until the app's data and a shell are available.
 */
class BootGuard(private val context: Context) {
    // Device-protected: normal storage can't be read before the first unlock.
    private val prefs = context.createDeviceProtectedStorageContext()
        .getSharedPreferences("boot_guard", Context.MODE_PRIVATE)

    val isPending: Boolean get() = prefs.getBoolean(PENDING, false)

    /** Counts a restart. Returns true when it is one too many. */
    fun countBoot(now: Long): Boolean {
        val boots = recentBoots(prefs.getString(BOOTS, null).orEmpty().split(' ').mapNotNull { it.toLongOrNull() }, now)
        val panic = boots.size >= PANIC_BOOTS
        prefs.edit(commit = true) {
            if (panic) remove(BOOTS) else putString(BOOTS, boots.joinToString(" "))
            if (panic) putBoolean(PENDING, true)
        }
        return panic
    }

    /** Runs what a panic at boot still owes. Safe to call at any time. */
    fun finishPanic() {
        if (!isPending || !context.getSystemService(UserManager::class.java).isUserUnlocked) return
        // Straight away, so that the service never draws the old overlays.
        Panic.clearOverlays(context)
        CoroutineScope(Dispatchers.IO).launch {
            synchronized(LOCK) {
                if (!isPending || Privileges.active() == null) return@launch
                Panic(context).run(liftPrivacy = true).forEach { Log.w(TAG, it) }
                prefs.edit(commit = true) { remove(PENDING) }
                Log.i(TAG, "Turned everything off after $PANIC_BOOTS restarts")
            }
        }
    }

    private companion object {
        val LOCK = Any()
        const val TAG = "BootGuard"
        const val BOOTS = "boots"
        const val PENDING = "pending"
    }
}
