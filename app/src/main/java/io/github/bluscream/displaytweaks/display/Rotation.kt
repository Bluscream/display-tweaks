package io.github.bluscream.displaytweaks.display

import io.github.bluscream.displaytweaks.privilege.Privileges
import io.github.bluscream.displaytweaks.settings.SettingKey
import io.github.bluscream.displaytweaks.settings.SystemSettings

/** [degrees] is null while the screen follows the sensor. [forced] also turns apps that ask for another angle. */
data class Rotation(val degrees: Int? = null, val forced: Boolean = false) {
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

class RotationController(private val settings: SystemSettings) {
    fun read() = Rotation.of(settings.read(Rotation.KEYS), isForced())

    /** Returns an error, or null on success. */
    fun set(rotation: Rotation): String? {
        val (turns, sensor) = Rotation.KEYS
        val degrees = rotation.degrees
        val error = if (degrees == null) {
            settings.write(sensor, "1")
        } else {
            settings.write(turns, (degrees / 90).toString()) ?: settings.write(sensor, "0")
        }
        // Forcing ignores the sensor, so it only makes sense for a fixed angle.
        return error ?: force(rotation.forced && degrees != null)
    }

    fun stopForcing() = force(false)

    private fun force(on: Boolean): String? {
        if (on == isForced()) return null
        val result = Privileges.exec("wm", COMMAND, if (on) FORCED else "default")
        return if (result.ok && isForced() == on) null else "Android didn't accept it: ${result.output}"
    }

    private fun isForced() = Privileges.exec("wm", COMMAND).output.trim() == FORCED

    private companion object {
        const val COMMAND = "fixed-to-user-rotation"
        const val FORCED = "enabled"
    }
}
