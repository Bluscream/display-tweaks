package io.github.bluscream.displaytweaks.night

import android.content.Context
import android.hardware.camera2.CameraAccessException
import android.hardware.camera2.CameraManager
import android.os.Handler
import android.os.Looper
import android.util.Log

/** Switches the flashlight off again, whichever app turned it on, while [blocked] says so. */
class TorchGuard(context: Context, private val blocked: () -> Boolean) {
    private val cameras = context.getSystemService(CameraManager::class.java)
    private val lit = mutableSetOf<String>()
    private val callback = object : CameraManager.TorchCallback() {
        override fun onTorchModeChanged(cameraId: String, enabled: Boolean) {
            if (enabled) lit += cameraId else lit -= cameraId
            check()
        }
    }

    fun start() = cameras.registerTorchCallback(callback, Handler(Looper.getMainLooper()))

    fun stop() = cameras.unregisterTorchCallback(callback)

    fun check() {
        if (!blocked()) return
        lit.toList().forEach {
            try {
                cameras.setTorchMode(it, false)
            } catch (e: CameraAccessException) {
                Log.w("TorchGuard", "The torch of camera $it can't be switched off", e)
            }
        }
    }
}
