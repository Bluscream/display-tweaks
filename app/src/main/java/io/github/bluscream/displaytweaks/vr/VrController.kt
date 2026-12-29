package io.github.bluscream.displaytweaks.vr

import android.content.Context
import androidx.core.content.edit
import io.github.bluscream.displaytweaks.display.ScreenSize
import io.github.bluscream.displaytweaks.privilege.Privileges
import io.github.bluscream.displaytweaks.settings.SettingKey
import kotlin.math.roundToInt

/**
 * What only a Quest has. [sensorOff] and [updatesBlocked] are null while the headset doesn't say; [governor] is null
 * when it can't be read.
 */
data class VrState(
    val headset: Headset,
    val properties: Map<SettingKey, String> = emptyMap(),
    val sensorOff: Boolean? = null,
    val updatesBlocked: Boolean? = null,
    val governor: String? = null,
    val governors: List<String> = emptyList(),
) {
    /** The render resolution in percent of the headset's own, 100 while nothing overrides it. */
    val renderPercent: Int
        get() = properties[TEXTURE_WIDTH]?.toIntOrNull()?.let { (it * 100f / headset.eye.width).roundToInt() } ?: 100
}

/** Whether `dumpsys vrpowermanager` reports that a broadcast stands in for the proximity sensor. */
fun sensorOverridden(dump: String): Boolean? =
    Regex("""Virtual proximity state: (\w+)""").find(dump)?.groupValues?.get(1)?.let { it == "CLOSE" }

/** Whether `pm list packages -d` names Meta's updater, which is a disabled app then. */
fun updaterDisabled(disabledPackages: String): Boolean = "package:$UPDATER" in disabledPackages.lines().map { it.trim() }

private const val UPDATER = "com.oculus.updater"

/** [percent] of [eye], in steps of 16 pixels because the GPU renders in tiles. */
fun renderSize(eye: ScreenSize, percent: Int): ScreenSize {
    fun scale(length: Int) = (length * percent / 100f / RENDER_STEP).roundToInt() * RENDER_STEP
    return ScreenSize(scale(eye.width), scale(eye.height))
}

private const val RENDER_STEP = 16

class VrController(private val context: Context) {
    private val headset = Headset.of(context)
    private val properties = SystemProperties(context)
    private val prefs = context.getSharedPreferences("vr", Context.MODE_PRIVATE)

    /** Null on everything that isn't a Quest. Without Shizuku or root, only the headset is known. */
    fun read(): VrState? {
        if (headset == null) return null
        if (Privileges.active() == null) return VrState(headset)
        val governors = Privileges.exec("cat", "$CPU/scaling_governor", "$CPU/scaling_available_governors")
        val lines = if (governors.ok) governors.output.lines() else emptyList()
        return VrState(
            headset,
            properties.read().mapKeys { property(it.key) },
            sensorOverridden(Privileges.exec("dumpsys", "vrpowermanager").output),
            Privileges.exec("pm", "list", "packages", "-d").let { if (it.ok) updaterDisabled(it.output) else null },
            lines.firstOrNull()?.trim(),
            lines.getOrNull(1)?.trim()?.split(' ').orEmpty(),
        )
    }

    fun write(values: Map<SettingKey, String>): String? = properties.write(values.mapKeys { it.key.name })

    fun setRenderPercent(percent: Int): String? {
        val size = headset?.takeIf { percent != 100 }?.let { renderSize(it.eye, percent) }
        return write(mapOf(TEXTURE_WIDTH to size?.width?.toString().orEmpty(), TEXTURE_HEIGHT to size?.height?.toString().orEmpty()))
    }

    /** With the sensor [off], the headset believes that it is worn. */
    fun setSensor(off: Boolean): String? {
        // Horizon OS has no "automation_enable", whatever guides say: "disable" ends the override.
        val result = broadcast(if (off) "prox_close" else "automation_disable")
        if (result.ok) prefs.edit(commit = true) { putBoolean(SENSOR, off) }
        return if (result.ok) null else "The proximity sensor can't be switched: ${result.output}"
    }

    /**
     * Switches Meta's updater app off or on. It stays that way across restarts, until this is called again. Newer
     * versions of Horizon OS protect the updater: there, updates are never allowed, because blocking them again
     * would be impossible.
     */
    fun blockUpdates(block: Boolean): String? {
        // Blocking what is blocked already changes nothing, but shows whether it could be done again.
        if (!block && !Privileges.exec("pm", "disable-user", "--user", "0", UPDATER).ok) return ONE_WAY
        // Shell may not use plain "disable" on system apps, only "disable-user".
        val result = Privileges.exec("pm", if (block) "disable-user" else "enable", "--user", "0", UPDATER)
        val now = updaterDisabled(Privileges.exec("pm", "list", "packages", "-d").output)
        if (now != block) return if ("protected" in result.output) PROTECTED else "The headset refused: ${result.output}"
        prefs.edit(commit = true) { putBoolean(UPDATES, block) }
        return null
    }

    /** Horizon OS only offers a switch-over, no "on" or "off". */
    fun togglePassthrough(): String? = Privileges.exec(
        "am", "broadcast", "-a", "com.oculus.vrshell.intent.action.UPDATE_FULL_PASSTHROUGH",
        "-n", "com.oculus.vrshell/.ShellControlBroadcastReceiver", "--es", "toggle_point", "QuickActionMenu",
    ).let { if (it.ok) null else it.output }

    fun sleepNow(): String? = Privileges.exec("input", "keyevent", "KEYCODE_SLEEP").let { if (it.ok) null else it.output }

    /** Meta's OVR Metrics Tool draws the overlay. It doesn't tell whether it is showing. */
    fun showMetrics(on: Boolean): String? {
        if (!Privileges.exec("pm", "path", METRICS).ok) return "Install Meta's OVR Metrics Tool first."
        val action = "$METRICS.${if (on) "ENABLE" else "DISABLE"}_OVERLAY"
        val result = Privileges.exec("am", "broadcast", "-n", "$METRICS/.SettingsBroadcastReceiver", "-a", action)
        return if (result.ok) null else result.output
    }

    /** Until the next restart. Only root may do this. */
    fun setGovernor(name: String): String? {
        val script = "for f in /sys/devices/system/cpu/cpufreq/policy*/scaling_governor; do echo $name > \$f || exit 1; done"
        if (!name.matches(Regex("[a-z_]+"))) return "Unknown governor."
        return Privileges.execAsRoot(listOf("sh", "-c", script)).let { if (it.ok) null else it.output }
    }

    /** Puts back what this app changed. Returns the errors. */
    fun restore(): List<String> = if (headset == null) {
        emptyList()
    } else {
        listOfNotNull(
            properties.restoreAll(),
            if (prefs.getBoolean(SENSOR, false)) setSensor(off = false) else null,
            // Only if this app blocked them: the owner may have done it another way, and means it.
            if (prefs.getBoolean(UPDATES, false)) blockUpdates(false) else null,
        )
    }

    private fun broadcast(action: String) = Privileges.exec("am", "broadcast", "-a", "com.oculus.vrpowermanager.$action")

    private companion object {
        const val PROTECTED = "This version of Horizon OS protects its updater, so updates can't be blocked."
        const val ONE_WAY =
            "Left as it is: this version of Horizon OS protects its updater, so you couldn't block updates again."
        const val CPU = "/sys/devices/system/cpu/cpufreq/policy0"
        const val METRICS = "com.oculus.ovrmonitormetricsservice"
        const val SENSOR = "sensor_off"
        const val UPDATES = "updates_blocked"
    }
}
