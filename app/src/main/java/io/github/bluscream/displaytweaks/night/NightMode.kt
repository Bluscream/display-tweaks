package io.github.bluscream.displaytweaks.night

import android.content.Context
import androidx.core.content.edit
import io.github.bluscream.displaytweaks.light.LightKeys
import io.github.bluscream.displaytweaks.privilege.Privileges
import io.github.bluscream.displaytweaks.settings.SettingKey
import io.github.bluscream.displaytweaks.settings.SystemSettings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/** The parts of night mode, each of which can be left out. */
enum class NightPart { DARK_THEME, NIGHT_LIGHT, EXTRA_DIM, DO_NOT_DISTURB, TORCH_OFF, LEDS_OFF }

data class NightState(val active: Boolean, val parts: Set<NightPart>)

/** `cmd uimode night` prints "Night mode: yes". */
fun parseDarkTheme(output: String): String? = Regex("""Night mode: (\w+)""").find(output)?.groupValues?.get(1)

private val ZEN_MODES = mapOf("0" to "off", "1" to "priority", "2" to "none", "3" to "alarms")

/** One switch for the night. What was set before is saved first and put back when it is turned off. */
class NightMode private constructor(private val context: Context) {
    private val prefs = context.getSharedPreferences("night_mode", Context.MODE_PRIVATE)
    private val settings = SystemSettings(context)
    private val leds = LedBlocker(context)
    private val mutable = MutableStateFlow(
        NightState(
            active = prefs.getBoolean(ACTIVE, false),
            parts = prefs.getStringSet(PARTS, null)
                ?.mapNotNull { name -> NightPart.entries.firstOrNull { it.name == name } }?.toSet()
                ?: NightPart.entries.toSet(),
        ),
    )
    val state = mutable.asStateFlow()

    /** Parts can only be chosen while night mode is off, so that turning it off undoes exactly what it did. */
    fun setPart(part: NightPart, on: Boolean) = synchronized(this) {
        if (state.value.active) return@synchronized
        val parts = if (on) state.value.parts + part else state.value.parts - part
        prefs.edit(commit = true) { putStringSet(PARTS, parts.map { it.name }.toSet()) }
        mutable.value = state.value.copy(parts = parts)
    }

    /** Returns the errors. Parts that fail don't stop the others. */
    fun set(active: Boolean): List<String> = synchronized(this) {
        if (active == state.value.active) return emptyList()
        if (active && Privileges.active() == null) return listOf("Allow Shizuku or root in Settings first.")
        if (active) turnOn() else turnOff().also { mark(active = false) }
    }

    private fun mark(active: Boolean) {
        prefs.edit(commit = true) { putBoolean(ACTIVE, active) }
        mutable.value = state.value.copy(active = active)
    }

    /** The LEDs come back after a reboot; everything else lasts. */
    fun reapply(): String? =
        if (state.value.active && NightPart.LEDS_OFF in state.value.parts && Privileges.hasRoot()) leds.block() else null

    private fun turnOn(): List<String> {
        val parts = state.value.parts
        val before = settings.read(listOf(LightKeys.NIGHT_LIGHT, LightKeys.EXTRA_DIM, ZEN))
        val theme = parseDarkTheme(Privileges.exec("cmd", "uimode", "night").output)
        prefs.edit(commit = true) {
            putString(OLD_THEME, theme)
            putString(OLD_ZEN, before[ZEN])
            putString(OLD_NIGHT_LIGHT, before[LightKeys.NIGHT_LIGHT])
            putString(OLD_EXTRA_DIM, before[LightKeys.EXTRA_DIM])
        }
        // Before the parts: the dark theme alone takes seconds, and if the app dies then, it can still be undone.
        mark(active = true)
        return parts.mapNotNull { part ->
            when (part) {
                NightPart.DARK_THEME -> run("cmd", "uimode", "night", "yes")
                NightPart.NIGHT_LIGHT -> settings.write(LightKeys.NIGHT_LIGHT, "1")
                NightPart.EXTRA_DIM -> settings.write(LightKeys.EXTRA_DIM, "1")
                NightPart.DO_NOT_DISTURB -> run("cmd", "notification", "set_dnd", "priority")
                NightPart.LEDS_OFF -> if (Privileges.hasRoot()) leds.block() else null // Its switch says that it needs root.
                // The service watches the torch for as long as night mode is on.
                NightPart.TORCH_OFF -> null
            }
        }
    }

    private fun turnOff(): List<String> = state.value.parts.mapNotNull { part ->
        when (part) {
            NightPart.DARK_THEME -> prefs.getString(OLD_THEME, null)?.let { run("cmd", "uimode", "night", it) }
            NightPart.NIGHT_LIGHT -> settings.write(LightKeys.NIGHT_LIGHT, prefs.getString(OLD_NIGHT_LIGHT, null))
            NightPart.EXTRA_DIM -> settings.write(LightKeys.EXTRA_DIM, prefs.getString(OLD_EXTRA_DIM, null))
            NightPart.DO_NOT_DISTURB ->
                run("cmd", "notification", "set_dnd", ZEN_MODES[prefs.getString(OLD_ZEN, null)] ?: "off")
            NightPart.LEDS_OFF -> leds.unblock()
            NightPart.TORCH_OFF -> null
        }
    }

    private fun run(vararg argv: String): String? =
        Privileges.exec(*argv).let { if (it.ok) null else "${argv[1]} failed: ${it.output}" }

    companion object {
        private val ZEN = SettingKey("global", "zen_mode")
        private const val ACTIVE = "active"
        private const val PARTS = "parts"
        private const val OLD_THEME = "old_theme"
        private const val OLD_ZEN = "old_zen"
        private const val OLD_NIGHT_LIGHT = "old_night_light"
        private const val OLD_EXTRA_DIM = "old_extra_dim"

        // Holds the application context only.
        @android.annotation.SuppressLint("StaticFieldLeak")
        @Volatile
        private var instance: NightMode? = null

        fun of(context: Context): NightMode = instance ?: synchronized(this) {
            instance ?: NightMode(context.applicationContext).also { instance = it }
        }
    }
}
