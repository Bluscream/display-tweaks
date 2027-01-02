package io.github.bluscream.displaytweaks.display

import android.content.Context
import androidx.core.content.edit
import io.github.bluscream.displaytweaks.privilege.Privileges
import io.github.bluscream.displaytweaks.rotation.RotationStore
import io.github.bluscream.displaytweaks.rotation.SensorMode
import io.github.bluscream.displaytweaks.settings.SettingKey
import io.github.bluscream.displaytweaks.settings.SystemSettings

/**
 * [degrees] is null while the screen follows the sensor. [forced] also turns apps that ask for another angle.
 * With [ignoringApps] such apps get bars around them, instead of turning the screen. [sensor] is a direction that only
 * the overlay service can ask for; it turns all apps as well.
 */
data class Rotation(
    val degrees: Int? = null, val forced: Boolean = false, val ignoringApps: Boolean = false, val sensor: SensorMode? = null,
) {
    /** Apps can't turn the screen another way. */
    val isGuarded get() = forced || sensor != null

    companion object {
        val KEYS = listOf(SettingKey("system", "user_rotation"), SettingKey("system", "accelerometer_rotation"))
        val ANGLES = listOf(0, 90, 180, 270)

        /** Android counts in quarter turns. */
        fun of(values: Map<SettingKey, String>, forced: Boolean): Rotation {
            val (turns, sensor) = KEYS.map { values[it]?.toIntOrNull() ?: 0 }
            return Rotation(if (sensor == 1) null else turns.coerceIn(0, 3) * 90, forced)
        }
    }
}

/** The same as [RotationController.set], for a shell. */
fun rotationCommand(rotation: Rotation): String = listOfNotNull(
    rotation.degrees?.let { "settings put system user_rotation ${it / 90}" },
    "settings put system accelerometer_rotation ${if (rotation.degrees == null) 1 else 0}",
    "wm fixed-to-user-rotation ${if (rotation.forced && rotation.degrees != null) "enabled" else "default"}",
    "wm set-ignore-orientation-request ${rotation.ignoringApps}",
).joinToString("; ")

class RotationController(context: Context, private val settings: SystemSettings) {
    /** What the device did before; some tablets ignore the apps from the start. */
    private val prefs = context.getSharedPreferences("rotation", Context.MODE_PRIVATE)
    private val store = RotationStore.of(context)

    fun read() = Rotation.of(settings.read(Rotation.KEYS), isForced()).copy(ignoringApps = isIgnoringApps(), sensor = store.settings.value.sensor)

    /** Returns an error, or null on success. */
    fun set(rotation: Rotation): String? {
        val (turns, sensor) = Rotation.KEYS
        val degrees = rotation.degrees
        val error = if (degrees == null) {
            settings.write(sensor, "1")
        } else {
            settings.write(turns, (degrees / 90).toString()) ?: settings.write(sensor, "0")
        }
        // Forcing ignores the sensor, so it only makes sense for a fixed angle. It would also win over the window.
        val forced = rotation.forced && degrees != null
        val failed = error ?: force(forced) ?: ignoreApps(rotation.ignoringApps)
        if (failed == null) store.update { copy(sensor = rotation.sensor, forced = forced) }
        return failed
    }

    /** Puts back what the settings journal doesn't know about. */
    fun restore() {
        store.update { copy(sensor = null, forced = false) }
        force(false)
        if (prefs.contains(IGNORED) && ignoreApps(prefs.getBoolean(IGNORED, false)) == null) prefs.edit(commit = true) { remove(IGNORED) }
    }

    private fun ignoreApps(on: Boolean): String? {
        val before = isIgnoringApps()
        if (on == before) return null
        if (!prefs.contains(IGNORED)) prefs.edit(commit = true) { putBoolean(IGNORED, before) }
        val result = Privileges.exec("wm", "set-$IGNORE", "$on")
        return if (result.ok && isIgnoringApps() == on) null else "Android didn't accept it: ${result.output}"
    }

    /** Answers "ignoreOrientationRequest true for displayId=0". */
    private fun isIgnoringApps() = "Request true" in Privileges.exec("wm", "get-$IGNORE").output

    private fun force(on: Boolean): String? {
        if (on == isForced()) return null
        val result = Privileges.exec("wm", COMMAND, if (on) FORCED else "default")
        return if (result.ok && isForced() == on) null else "Android didn't accept it: ${result.output}"
    }

    private fun isForced() = Privileges.exec("wm", COMMAND).output.trim() == FORCED

    private companion object {
        const val COMMAND = "fixed-to-user-rotation"
        const val FORCED = "enabled"
        const val IGNORE = "ignore-orientation-request"
        const val IGNORED = "ignoring_apps_before"
    }
}
