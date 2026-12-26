package io.github.bluscream.displaytweaks.privacy

import android.annotation.SuppressLint
import android.content.Context
import android.os.IBinder
import android.util.Log
import androidx.core.content.edit
import io.github.bluscream.displaytweaks.privilege.BackendState
import io.github.bluscream.displaytweaks.privilege.Privileges
import io.github.bluscream.displaytweaks.privilege.ShizukuBackend
import rikka.shizuku.ShizukuBinderWrapper

/** True means blocked. Null means that this device or the current access can't tell. */
data class PrivacyState(
    val sensors: Boolean? = null,
    val camera: Boolean? = null,
    val microphone: Boolean? = null,
    val location: Boolean? = null,
)

/** Android's own sensor, camera, microphone and location switches. */
class PrivacyController(context: Context) {
    /** What was blocked here, so that [liftOwn] leaves blocks from elsewhere alone. */
    private val prefs = context.getSharedPreferences("blocks", Context.MODE_PRIVATE)

    fun read() = PrivacyState(
        sensors = SensorPrivacy.sensorsOff(),
        camera = SensorPrivacy.isBlocked(SensorPrivacy.CAMERA),
        microphone = SensorPrivacy.isBlocked(SensorPrivacy.MICROPHONE),
        location = Privileges.exec("cmd", "location", "is-location-enabled").output.toBooleanStrictOrNull()?.not(),
    )

    fun setSensors(blocked: Boolean) =
        finish("sensors", blocked, SensorPrivacy.setSensorsOff(blocked) && SensorPrivacy.sensorsOff() == blocked)

    fun setCamera(blocked: Boolean) = setToggle("camera", SensorPrivacy.CAMERA, blocked)

    fun setMicrophone(blocked: Boolean) = setToggle("microphone", SensorPrivacy.MICROPHONE, blocked)

    fun setLocation(blocked: Boolean): String? {
        Privileges.exec("cmd", "location", "set-location-enabled", (!blocked).toString())
        return finish("location", blocked, read().location == blocked)
    }

    private fun setToggle(name: String, sensor: Int, blocked: Boolean): String? {
        Privileges.exec("cmd", "sensor_privacy", if (blocked) "enable" else "disable", "0", name)
        // Android ignores this without an error while the lock screen is up.
        return finish(name, blocked, SensorPrivacy.isBlocked(sensor) == blocked)
    }

    fun liftOwn(): List<String> = prefs.all.keys.toList().mapNotNull {
        when (it) {
            "sensors" -> setSensors(false)
            "camera" -> setCamera(false)
            "microphone" -> setMicrophone(false)
            else -> setLocation(false)
        }
    }

    private fun finish(name: String, blocked: Boolean, worked: Boolean): String? {
        if (!worked) return "Android didn't accept it. Is the device unlocked?"
        prefs.edit(commit = true) { if (blocked) putBoolean(name, true) else remove(name) }
        return null
    }
}

/** The hidden sensor privacy service, called with Shizuku's rights because no shell command reads it. */
@SuppressLint("PrivateApi")
private object SensorPrivacy {
    const val MICROPHONE = 1
    const val CAMERA = 2
    private const val SOFTWARE_TOGGLE = 1

    fun sensorsOff() = call("isSensorPrivacyEnabled") as? Boolean

    fun isBlocked(sensor: Int) = call("isToggleSensorPrivacyEnabled", SOFTWARE_TOGGLE, sensor) as? Boolean

    fun setSensorsOff(off: Boolean) = call("setSensorPrivacy", off) != null

    /** The method's result, [Unit] for void methods, or null when the call failed. */
    private fun call(name: String, vararg args: Any): Any? {
        if (ShizukuBackend.state() != BackendState.READY) return null
        return try {
            val binder = Class.forName("android.os.ServiceManager")
                .getMethod("getService", String::class.java).invoke(null, "sensor_privacy") as IBinder
            val service = Class.forName("android.hardware.ISensorPrivacyManager\$Stub")
                .getMethod("asInterface", IBinder::class.java).invoke(null, ShizukuBinderWrapper(binder))
            val method = Class.forName("android.hardware.ISensorPrivacyManager").methods
                .first { it.name == name && it.parameterCount == args.size }
            method.invoke(service, *args) ?: Unit
        } catch (e: ReflectiveOperationException) {
            Log.w("SensorPrivacy", "$name failed", e)
            null
        } catch (e: NoSuchElementException) {
            Log.w("SensorPrivacy", "$name doesn't exist on this Android version", e)
            null
        }
    }
}
