package io.github.bluscream.displaytweaks.privilege

import android.util.Log
import java.io.File
import java.io.IOException

/** Magisk's `su`. Asking for permission means running it: Magisk then shows its own prompt. */
object SuBackend : Backend {
    private const val TAG = "SuBackend"

    override val name = "Root"

    @Volatile
    private var granted = false

    override fun state(): BackendState = when {
        granted -> BackendState.READY
        System.getenv("PATH").orEmpty().split(':').any { File(it, "su").exists() } -> BackendState.NEEDS_PERMISSION
        else -> BackendState.MISSING
    }

    /** Blocks until the prompt is answered. */
    fun requestPermission(): Boolean {
        granted = exec(listOf("id", "-u")).let { it.ok && it.output == "0" }
        return granted
    }

    override fun exec(argv: List<String>): ExecResult = try {
        ProcessBuilder("su", "-c", shellCommand(argv)).redirectErrorStream(true).start().collect()
    } catch (e: IOException) {
        Log.w(TAG, "Can't run su", e)
        ExecResult(-1, e.message ?: "su can't be started")
    }
}
