package io.github.bluscream.displaytweaks.privilege

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager

object Privileges {
    private val backends = listOf(ShizukuBackend, SuBackend)

    /** The first backend that can run commands now, or null. */
    fun active(): Backend? = backends.firstOrNull { it.state() == BackendState.READY }

    fun exec(vararg argv: String): ExecResult =
        active()?.exec(argv.toList()) ?: ExecResult(-1, "Allow Shizuku or root on the Access page first.")

    fun hasRoot(): Boolean = ShizukuBackend.isRoot() || SuBackend.state() == BackendState.READY

    /** Like [exec], but only through a backend that runs as root. */
    fun execAsRoot(argv: List<String>): ExecResult = when {
        ShizukuBackend.isRoot() -> ShizukuBackend.exec(argv)
        SuBackend.state() == BackendState.READY -> SuBackend.exec(argv)
        else -> ExecResult(-1, "This needs root.")
    }

    fun canWriteSecureSettings(context: Context): Boolean =
        context.checkSelfPermission(Manifest.permission.WRITE_SECURE_SETTINGS) == PackageManager.PERMISSION_GRANTED

    /** Grants the app its own WRITE_SECURE_SETTINGS, which stays until it is uninstalled. */
    fun grantSecureSettings(context: Context): ExecResult =
        exec("pm", "grant", context.packageName, Manifest.permission.WRITE_SECURE_SETTINGS)
}
