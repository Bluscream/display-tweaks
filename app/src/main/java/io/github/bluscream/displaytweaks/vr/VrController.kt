package io.github.bluscream.displaytweaks.vr

import android.content.Context
import android.content.SharedPreferences
import android.provider.Settings
import androidx.core.content.edit
import io.github.bluscream.displaytweaks.display.ScreenSize
import io.github.bluscream.displaytweaks.privilege.ExecResult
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

/** [percent] of [eye], in steps of 16 pixels because the GPU renders in tiles. */
fun renderSize(eye: ScreenSize, percent: Int): ScreenSize {
    fun scale(length: Int) = (length * percent / 100f / RENDER_STEP).roundToInt() * RENDER_STEP
    return ScreenSize(scale(eye.width), scale(eye.height))
}

private const val RENDER_STEP = 16

/** Commands go through [exec], and through [execAsRoot] when only root may run them. [boot] counts the restarts. */
class VrController(
    private val headset: Headset?,
    private val prefs: SharedPreferences,
    journal: SharedPreferences,
    private val boot: () -> Int,
    private val exec: (List<String>) -> ExecResult,
    private val execAsRoot: (List<String>) -> ExecResult,
) {
    private val properties = SystemProperties(journal, boot, exec)
    private val updater = Updater(prefs, exec)

    /** Null on everything that isn't a Quest. Without Shizuku or root, only the headset is known. */
    fun read(): VrState? {
        if (headset == null) return null
        val properties = properties.read()
        if (properties.isEmpty()) return VrState(headset)
        val governors = run("cat", "$CPU/scaling_governor", "$CPU/scaling_available_governors")
        val lines = if (governors.ok) governors.output.lines() else emptyList()
        return VrState(
            headset,
            properties.mapKeys { property(it.key) },
            sensorOverridden(run("dumpsys", "vrpowermanager").output),
            updater.isBlocked(),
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
        // A restart ends the override by itself, so the record is only good until then.
        if (result.ok) prefs.edit(commit = true) { if (off) putInt(SENSOR, boot()) else remove(SENSOR) }
        return if (result.ok) null else "The proximity sensor can't be switched: ${result.output}"
    }

    fun blockUpdates(block: Boolean): String? = updater.setBlocked(block)

    /** Apart from [restore], because a panic must not let updates in: any app may cause one. */
    fun restoreUpdates(): String? = if (headset == null) null else updater.restore()

    /**
     * Snaps the current boundary to stationary or back to roomscale. It needs a boundary that already exists;
     * with none, Horizon OS does nothing. A broadcast, so the result isn't read back.
     */
    fun forceBoundary(stationary: Boolean): String? {
        val which = if (stationary) "force_stationary" else "force_roomscale"
        return run(
            "am", "broadcast", "-a", "com.oculus.vrguardianservice.JsonCmdUserBroadcast",
            "--es", "cmd", """{"automation":{"guardian":{"$which":{}}}}""",
        ).let { if (it.ok) null else it.output }
    }

    /** Horizon OS only offers a switch-over for these three, no "on" or "off". */
    fun togglePassthrough(): String? = toggle("UPDATE_FULL_PASSTHROUGH", "--es", "toggle_point", "QuickActionMenu")

    /** The menu bar that the Meta button opens. */
    fun toggleMenu(): String? = toggle("TOGGLE_NAVIGATOR_VISIBILITY")

    /** All flat windows at once. */
    fun toggleWindows(): String? = toggle("TOGGLE_DESKTOP_VISIBILITY")

    private fun toggle(action: String, vararg extra: String) = run(
        "am", "broadcast", "-a", "com.oculus.vrshell.intent.action.$action",
        "-n", "com.oculus.vrshell/.ShellControlBroadcastReceiver", *extra,
    ).let { if (it.ok) null else it.output }

    fun sleepNow(): String? = run("input", "keyevent", "KEYCODE_SLEEP").let { if (it.ok) null else it.output }

    /** Meta's OVR Metrics Tool draws the overlay. It doesn't tell whether it is showing. */
    fun showMetrics(on: Boolean): String? {
        if (!run("pm", "path", METRICS).ok) return "Install Meta's OVR Metrics Tool first."
        val action = "$METRICS.${if (on) "ENABLE" else "DISABLE"}_OVERLAY"
        val result = run("am", "broadcast", "-n", "$METRICS/.SettingsBroadcastReceiver", "-a", action)
        return if (result.ok) null else result.output
    }

    /** Until the next restart. Only root may do this. */
    fun setGovernor(name: String): String? {
        val script = "for f in /sys/devices/system/cpu/cpufreq/policy*/scaling_governor; do echo $name > \$f || exit 1; done"
        if (!name.matches(Regex("[a-z_]+"))) return "Unknown governor."
        val before = run("cat", "$CPU/scaling_governor")
        if (!before.ok) return "The governor can't be read: ${before.output}"
        if (prefs.getInt(GOVERNOR_BOOT, -1) != boot()) {
            prefs.edit(commit = true) { putString(GOVERNOR, before.output.trim()).putInt(GOVERNOR_BOOT, boot()) }
        }
        return execAsRoot(listOf("sh", "-c", script)).let { if (it.ok) null else it.output }
    }

    /** Puts back what this app changed, apart from the updates. Returns the errors. */
    fun restore(): List<String> = if (headset == null) {
        emptyList()
    } else {
        listOfNotNull(
            properties.restoreAll(),
            if (prefs.getInt(SENSOR, -1) == boot()) setSensor(off = false) else null,
            restoreGovernor(),
        )
    }

    private fun restoreGovernor(): String? {
        val original = prefs.getString(GOVERNOR, null)
        val error = if (original == null || prefs.getInt(GOVERNOR_BOOT, -1) != boot()) null else setGovernor(original)
        if (error == null) prefs.edit(commit = true) { remove(GOVERNOR).remove(GOVERNOR_BOOT) }
        return error
    }

    private fun run(vararg argv: String) = exec(argv.toList())

    private fun broadcast(action: String) = run("am", "broadcast", "-a", "com.oculus.vrpowermanager.$action")

    companion object {
        private const val CPU = "/sys/devices/system/cpu/cpufreq/policy0"
        private const val METRICS = "com.oculus.ovrmonitormetricsservice"

        /** The restart after which the sensor was switched off. */
        private const val SENSOR = "sensor_off_boot"
        private const val GOVERNOR = "governor"
        private const val GOVERNOR_BOOT = "governor_boot"

        fun of(context: Context) = VrController(
            Headset.of(context),
            context.getSharedPreferences("vr", Context.MODE_PRIVATE),
            context.getSharedPreferences("property_journal", Context.MODE_PRIVATE),
            { Settings.Global.getInt(context.contentResolver, Settings.Global.BOOT_COUNT, 0) },
            { Privileges.exec(*it.toTypedArray()) },
            Privileges::execAsRoot,
        )
    }
}
