package io.github.bluscream.displaytweaks.button

import android.content.ComponentName
import android.content.Context
import androidx.core.content.edit
import io.github.bluscream.displaytweaks.overlay.ServiceAccess
import io.github.bluscream.displaytweaks.overlay.withService
import io.github.bluscream.displaytweaks.settings.SettingKey
import io.github.bluscream.displaytweaks.settings.SystemSettings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/** The list without [service], or null when nothing is left. */
fun withoutService(list: String?, service: String): String? =
    list.orEmpty().split(':').filter { it.isNotBlank() && it != service }.joinToString(":").ifEmpty { null }

/** The apps behind Android's accessibility button, the one that was opened last first. */
class ButtonApps private constructor(context: Context) {
    private val prefs = context.getSharedPreferences("app_button", Context.MODE_PRIVATE)
    private val mutable = MutableStateFlow(prefs.getString(APPS, null).orEmpty().split(' ').filter { it.isNotEmpty() })
    val apps = mutable.asStateFlow()

    fun add(app: String) = save { listOf(app) + (it - app) }

    fun remove(app: String) = save { it - app }

    private fun save(change: (List<String>) -> List<String>) = synchronized(this) {
        val next = change(mutable.value)
        prefs.edit(commit = true) { putString(APPS, next.joinToString(" ")) }
        mutable.value = next
    }

    companion object {
        private const val APPS = "apps"

        @Volatile
        private var instance: ButtonApps? = null

        fun of(context: Context): ButtonApps = instance ?: synchronized(this) {
            instance ?: ButtonApps(context.applicationContext).also { instance = it }
        }
    }
}

/** Puts apps behind the accessibility button. Blocks. Errors are user-facing text. */
class AppButton(private val context: Context, private val settings: SystemSettings) {
    private val apps = ButtonApps.of(context)
    private val service = ComponentName(context, AppButtonService::class.java).flattenToString()

    fun set(app: String, on: Boolean): String? {
        if (!on) {
            apps.remove(app)
            return if (apps.apps.value.isEmpty()) release() else null
        }
        val error = if (AppButtonService.running.value) null else take()
        if (error == null) apps.add(app)
        return error
    }

    /** The service comes first, because Android drops buttons of services that don't run. */
    private fun take(): String? = ServiceAccess.enable(context, AppButtonService::class.java)
        ?: settings.write(TARGETS, withService(settings.read(listOf(TARGETS))[TARGETS], service))
        ?: settings.write(CHOSEN, service)

    /** The app that had the button before gets it back. Others that use it too are left alone. */
    private fun release(): String? {
        val left = withoutService(settings.read(listOf(TARGETS))[TARGETS], service)
        val error = settings.restore(CHOSEN) ?: settings.write(TARGETS, left)
        AppButtonService.stop()
        return error
    }

    private companion object {
        /** Everything that may use the button, and the one that a tap opens. */
        val TARGETS = SettingKey("secure", "accessibility_button_targets")
        val CHOSEN = SettingKey("secure", "accessibility_button_target_component")
    }
}
