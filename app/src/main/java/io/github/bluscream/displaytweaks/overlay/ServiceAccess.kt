package io.github.bluscream.displaytweaks.overlay

import android.content.ComponentName
import android.content.Context
import android.provider.Settings
import io.github.bluscream.displaytweaks.privilege.Privileges

/** Adds [service] to Android's list of enabled accessibility services, keeping the others. */
fun withService(enabled: String?, service: String): String =
    (enabled.orEmpty().split(':').filter { it.isNotBlank() && it != service } + service).joinToString(":")

/** Switches [EffectsService] on without the trip through Android's accessibility settings. */
object ServiceAccess {
    /** Returns an error, or null on success. */
    fun enable(context: Context): String? {
        val service = ComponentName(context, EffectsService::class.java).flattenToString()
        val enabled = Settings.Secure.getString(
            context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
        )
        val list = withService(enabled, service)
        val result = Privileges.exec("settings", "put", "secure", Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES, list)
        if (!result.ok) return "The service can't be switched on: ${result.output}"
        Privileges.exec("settings", "put", "secure", Settings.Secure.ACCESSIBILITY_ENABLED, "1")
        return null
    }
}
