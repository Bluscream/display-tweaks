package io.github.bluscream.displaytweaks.button

import android.content.ComponentName
import android.content.Context
import androidx.core.content.edit
import io.github.bluscream.displaytweaks.apps.AppLink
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
    private val mutable = MutableStateFlow(prefs.getString(LINKS, null).orEmpty().lines().filter { it.isNotEmpty() }.map(AppLink::of))
    val links = mutable.asStateFlow()

    /** What the button opened before. */
    val owner get() = prefs.getString(OWNER, null)

    fun rememberOwner(component: String) = prefs.edit(commit = true) { putString(OWNER, component) }

    fun add(link: AppLink) = save { listOf(link) + (it - link) }

    fun remove(link: AppLink) = save { it - link }

    private fun save(change: (List<AppLink>) -> List<AppLink>) = synchronized(this) {
        val next = change(mutable.value)
        prefs.edit(commit = true) { putString(LINKS, next.joinToString("\n")) }
        mutable.value = next
    }

    companion object {
        private const val LINKS = "links"
        private const val OWNER = "owner"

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

    fun set(link: AppLink, on: Boolean): String? {
        if (!on) {
            apps.remove(link)
            return if (apps.links.value.isEmpty()) release() else null
        }
        val isReady = AppButtonService.running.value && service in settings.read(listOf(TARGETS))[TARGETS].orEmpty().split(':')
        val error = if (isReady) null else take()
        if (error == null) apps.add(link)
        return error
    }

    /** The service comes first, because Android drops buttons of services that don't run. */
    private fun take(): String? {
        val now = settings.read(listOf(TARGETS, CHOSEN))
        now[CHOSEN]?.takeIf { it != service }?.let(apps::rememberOwner)
        return ServiceAccess.enable(context, AppButtonService::class.java)
            ?: settings.put(TARGETS, withService(now[TARGETS], service)) ?: settings.put(CHOSEN, service)
    }

    /** Gives the button back to whatever had it before, unless something else has it by now. Others are left alone. */
    fun release(): String? {
        val now = settings.read(listOf(TARGETS, CHOSEN))
        if (service !in now[TARGETS].orEmpty() && now[CHOSEN] != service) return null
        val error = if (now[CHOSEN] == service) settings.put(CHOSEN, apps.owner) else null
        return (error ?: settings.put(TARGETS, withoutService(now[TARGETS], service))).also { AppButtonService.stop() }
    }

    private companion object {
        /** Everything that may use the button, and the one that a tap opens. */
        val TARGETS = SettingKey("secure", "accessibility_button_targets")
        val CHOSEN = SettingKey("secure", "accessibility_button_target_component")
    }
}
