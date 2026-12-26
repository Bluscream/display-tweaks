package io.github.bluscream.displaytweaks.privilege

import android.content.Context
import android.util.Log
import com.rosan.dhizuku.api.Dhizuku
import com.rosan.dhizuku.api.DhizukuRequestPermissionListener

/** Device-owner rights shared by Dhizuku. It is not a [Backend]: it offers policy calls, not commands. */
object DhizukuAccess {
    fun state(context: Context): BackendState = try {
        when {
            !Dhizuku.init(context) -> BackendState.MISSING
            Dhizuku.isPermissionGranted() -> BackendState.READY
            else -> BackendState.NEEDS_PERMISSION
        }
    } catch (e: RuntimeException) {
        // The Dhizuku server can be killed between the two calls.
        Log.w("DhizukuAccess", "Dhizuku went away", e)
        BackendState.MISSING
    }

    fun requestPermission(onResult: () -> Unit) =
        Dhizuku.requestPermission(object : DhizukuRequestPermissionListener() {
            override fun onRequestPermission(grantResult: Int) = onResult()
        })
}
