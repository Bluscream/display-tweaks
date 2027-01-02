package io.github.bluscream.devicetweaks.privilege

import android.util.Log
import java.io.File
import java.io.IOException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Magisk's `su`. Asking for permission means running it: Magisk then shows its own prompt. */
object SuBackend : Backend {
    private const val TAG = "SuBackend"

    override val name = "Root"

    private val mutableGranted = MutableStateFlow(false)

    /** Only known once a prompt was answered since the app started. */
    val isGranted = mutableGranted.asStateFlow()

    override fun state(): BackendState = when {
        isGranted.value -> BackendState.READY
        System.getenv("PATH").orEmpty().split(':').any { File(it, "su").exists() } -> BackendState.NEEDS_PERMISSION
        else -> BackendState.MISSING
    }

    /** Blocks until the prompt is answered. */
    fun requestPermission(): Boolean {
        mutableGranted.value = exec(listOf("id", "-u")).let { it.ok && it.output == "0" }
        return isGranted.value
    }

    override fun exec(argv: List<String>): ExecResult = try {
        ProcessBuilder("su", "-c", shellCommand(argv)).redirectErrorStream(true).start().collect()
    } catch (e: IOException) {
        Log.w(TAG, "Can't run su", e)
        ExecResult(-1, e.message ?: "su can't be started")
    }
}
