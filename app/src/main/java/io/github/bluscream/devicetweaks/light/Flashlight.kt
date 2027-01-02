package io.github.bluscream.devicetweaks.light

import android.content.Context
import android.hardware.camera2.CameraAccessException
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.os.Handler
import android.os.Looper
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/** The flashlight, whichever app switches it. It needs no permission. */
class Flashlight private constructor(context: Context) {
    private val cameras = context.getSystemService(CameraManager::class.java)

    /** The one on the back, because some devices have a second one for selfies. Null without any. */
    private val camera: String? = try {
        cameras.cameraIdList.filter { cameras.getCameraCharacteristics(it)[CameraCharacteristics.FLASH_INFO_AVAILABLE] == true }
            .minByOrNull { if (cameras.getCameraCharacteristics(it)[CameraCharacteristics.LENS_FACING] == CameraCharacteristics.LENS_FACING_BACK) 0 else 1 }
    } catch (e: CameraAccessException) {
        Log.w(TAG, "The cameras can't be listed", e)
        null
    }
    private val mutable = MutableStateFlow<Boolean?>(null)

    /** Null while a camera app uses it. */
    val isOn = mutable.asStateFlow()
    val exists get() = camera != null

    init {
        if (exists) cameras.registerTorchCallback(Callback(), Handler(Looper.getMainLooper()))
    }

    /** Returns an error, or null on success. */
    fun set(on: Boolean): String? = try {
        camera?.let { cameras.setTorchMode(it, on) }
        null
    } catch (e: CameraAccessException) {
        Log.w(TAG, "The flashlight can't be switched", e)
        "The flashlight is in use: ${e.message}"
    }

    private inner class Callback : CameraManager.TorchCallback() {
        override fun onTorchModeChanged(cameraId: String, enabled: Boolean) {
            if (cameraId == camera) mutable.value = enabled
        }

        override fun onTorchModeUnavailable(cameraId: String) {
            if (cameraId == camera) mutable.value = null
        }
    }

    companion object {
        private const val TAG = "Flashlight"

        @Volatile
        private var instance: Flashlight? = null

        fun of(context: Context): Flashlight = instance ?: synchronized(this) {
            instance ?: Flashlight(context.applicationContext).also { instance = it }
        }
    }
}
