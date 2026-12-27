package io.github.bluscream.displaytweaks.privilege

import android.content.pm.PackageManager
import android.util.Log
import rikka.shizuku.Shizuku
import java.io.IOException

object ShizukuBackend : Backend {
    private const val TAG = "ShizukuBackend"
    private const val REQUEST_CODE = 1

    override val name = "Shizuku"

    override fun state(): BackendState = try {
        when {
            !Shizuku.pingBinder() || Shizuku.isPreV11() -> BackendState.MISSING
            Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED -> BackendState.NEEDS_PERMISSION
            else -> BackendState.READY
        }
    } catch (e: RuntimeException) {
        // Shizuku can die between the ping and the next call.
        Log.w(TAG, "Shizuku went away", e)
        BackendState.MISSING
    }

    fun isRoot(): Boolean = state() == BackendState.READY && Shizuku.getUid() == 0

    fun requestPermission() = Shizuku.requestPermission(REQUEST_CODE)

    override fun exec(argv: List<String>): ExecResult = try {
        start(argv).collect()
    } catch (e: IOException) {
        failed(e)
    } catch (e: RuntimeException) {
        // A binder that dies mid-command surfaces as a RuntimeException.
        failed(e)
    }

    /** Starts [argv] with stderr merged into its output. It ends with this app. Throws [IOException] if it can't start. */
    fun start(argv: List<String>): Process = try {
        // Shizuku 13 hides newProcess in favour of AIDL services, which is far more machinery than commands need.
        val newProcess = Shizuku::class.java.getDeclaredMethod(
            "newProcess", Array<String>::class.java, Array<String>::class.java, String::class.java,
        )
        newProcess.isAccessible = true
        // The remote process has separate pipes, so a wrapper shell merges stderr; argv stays separate in "$@".
        val merged = arrayOf("sh", "-c", "exec \"\$@\" 2>&1", "sh") + argv
        newProcess.invoke(null, merged, null, null) as Process
    } catch (e: ReflectiveOperationException) {
        throw IOException((e.cause ?: e).message, e)
    }

    private fun failed(cause: Throwable): ExecResult {
        Log.w(TAG, "Command failed to run", cause)
        return ExecResult(-1, cause.message ?: cause.javaClass.simpleName)
    }
}
