package io.github.bluscream.displaytweaks.overlay

import android.accessibilityservice.AccessibilityService
import android.content.ComponentName
import android.content.Context
import android.provider.Settings
import io.github.bluscream.displaytweaks.privilege.Privileges

/** Adds [service] to Android's list of enabled accessibility services, keeping the others. */
fun withService(enabled: String?, service: String): String =
    (enabled.orEmpty().split(':').filter { it.isNotBlank() && it != service } + service).joinToString(":")

/** Switches the app's accessibility services on without the trip through Android's accessibility settings. */
object ServiceAccess {
    /** Returns an error, or null on success. */
    fun enable(context: Context, type: Class<out AccessibilityService> = EffectsService::class.java): String? {
        val service = ComponentName(context, type).flattenToString()
        val enabled = Settings.Secure.getString(
            context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
        )
        val list = withService(enabled, service)
        // The app's own permission lasts across restarts, when Shizuku may not be running yet.
        if (Privileges.canWriteSecureSettings(context)) {
            val resolver = context.contentResolver
            val written = Settings.Secure.putString(resolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES, list) &&
                Settings.Secure.putString(resolver, Settings.Secure.ACCESSIBILITY_ENABLED, "1")
            if (written) return null
        }
        val result = Privileges.exec("settings", "put", "secure", Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES, list)
        if (!result.ok) return "The service can't be switched on: ${result.output}"
        Privileges.exec("settings", "put", "secure", Settings.Secure.ACCESSIBILITY_ENABLED, "1")
        return null
    }
}
