package io.github.bluscream.displaytweaks.safety

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.content.edit
import io.github.bluscream.displaytweaks.automation.textExtra
import io.github.bluscream.displaytweaks.privilege.ExecResult
import io.github.bluscream.displaytweaks.privilege.Privileges
import java.util.UUID

/** Runs in its own session after [seconds] and runs [restore], unless [marker] is gone or was replaced. */
fun revertScript(restore: String, marker: String, token: String, seconds: Int): String {
    val check = "[ \"\$(cat $marker 2>/dev/null)\" = $token ]"
    // Not `echo && setsid &`: that backgrounds a subshell which keeps the caller's pipe open until the timer ends.
    return "echo $token > $marker || exit 1; setsid sh -c 'sleep $seconds; if $check && rm $marker; then $restore; fi' " +
        "</dev/null >/dev/null 2>&1 &"
}

/** A little after the app's own countdown, which normally ends the trial. */
private const val BACKUP_SECONDS = CONFIRM_SECONDS + 5

/**
 * A timer that Shizuku's or root's shell runs, so it goes on when the app is killed. It puts back what a shell can, and
 * then starts the app for the rest. Without a shell there is none: then only the app's own overlays can be changed,
 * and those end with it.
 */
class ShellTimer(private val context: Context) : Backup {
    private val prefs = context.createDeviceProtectedStorageContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    override fun start(commands: List<String>): String? {
        if (Privileges.active() == null) return null
        // One that was started as another user has another file.
        if (prefs.getString(MARKER, null) != marker()) stop()
        val token = UUID.randomUUID().toString()
        prefs.edit(commit = true) { putString(TOKEN, token).putString(MARKER, marker()) }
        val wake = "am broadcast -f $INCLUDE_STOPPED -n ${context.packageName}/${RevertReceiver::class.java.name} --es $TOKEN $token"
        val result = shell(revertScript((commands + wake).joinToString("; "), marker(), token, BACKUP_SECONDS))
        return if (result.ok) null else "The revert timer can't be started: ${result.output}"
    }

    override fun stop(): Boolean {
        if (!prefs.contains(TOKEN)) return true
        val marker = prefs.getString(MARKER, null)
        prefs.edit(commit = true) { clear() }
        // Fails when the timer has taken the marker, and when nothing can stop it any more.
        return shell("rm $marker").ok
    }

    /** As root where possible, because some changes need it. Apart, because neither may overwrite the other's file. */
    private fun shell(script: String): ExecResult =
        if (Privileges.hasRoot()) Privileges.execAsRoot(listOf("sh", "-c", script)) else Privileges.exec("sh", "-c", script)

    private fun marker() = "/data/local/tmp/displaytweaks.${if (Privileges.hasRoot()) "root" else "shell"}"

    companion object {
        private const val PREFS = "revert_timer"
        private const val TOKEN = "token"
        private const val MARKER = "marker"
        private const val INCLUDE_STOPPED = Intent.FLAG_INCLUDE_STOPPED_PACKAGES

        fun isToken(context: Context, token: String?): Boolean = token != null &&
            token == context.createDeviceProtectedStorageContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(TOKEN, null)
    }
}

/** Started by [ShellTimer]. Open to the shell and so to every app, hence the token. */
class RevertReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (!ShellTimer.isToken(context, intent.textExtra("token"))) return
        val done = goAsync()
        Safeguard.inBackground(context) {
            try {
                revert()
            } finally {
                done.finish()
            }
        }
    }
}
