package io.github.bluscream.devicetweaks.apps

import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import androidx.core.content.edit
import io.github.bluscream.devicetweaks.privilege.ExecResult
import io.github.bluscream.devicetweaks.privilege.Privileges
import io.github.bluscream.devicetweaks.vr.Headset

/** Null means that the game decides. [scale] is the part of the resolution that is rendered, such as "0.7". */
data class GameLimits(val scale: String? = null, val fps: Int? = null)

/** What can be chosen for [GameLimits]. Null leaves it to the game. */
val GAME_SCALES = listOf(null, "0.9", "0.8", "0.7", "0.6", "0.5")
val GAME_FRAME_RATES = listOf(null, 30, 45, 60, 90, 120)

/** What is known and set for one [app]. A part is null until it is read, and where this device or app doesn't have it. */
data class AppState(
    val app: InstalledApp,
    val info: AppInfo? = null,
    val mayPauseOthers: Boolean? = null,
    val muted: Boolean? = null,
    val notifications: Boolean? = null,
    val game: GameLimits? = null,
)

/** The mode of [op] in the answer of `appops get`, which names the default when nothing is set for the app. */
fun opMode(op: String, answer: String): String? =
    listOf("""$op: (\w+)""", """Default mode: (\w+)""").firstNotNullOfOrNull {
        Regex(it).find(answer)?.groupValues?.get(1)
    }

/** From `game list-modes` and `game list-configs`; null for apps that aren't marked as games. */
fun gameLimits(modes: String, configs: String): GameLimits? {
    val available = Regex("""available game modes: \[(.*)]""").find(modes)?.groupValues?.get(1).orEmpty()
    if (CUSTOM !in available.split(',')) return null
    // The limits stay listed after leaving the custom mode, but do nothing.
    if ("current mode: $CUSTOM" !in modes) return GameLimits()
    val limits = Regex("""Game Mode:4,Scaling:([\d.-]+),.*?Fps:(\d+)""").find(configs) ?: return GameLimits()
    val (scale, fps) = limits.destructured
    return GameLimits(scale.takeIf { it.toFloat() > 0f && it.toFloat() < 1f }, fps.toInt().takeIf { it > 0 })
}

private const val CUSTOM = "custom"

/** Changes that Android keeps per app. [journal] holds what was there before, so that it can be put back. */
class AppTweaks(
    private val journal: SharedPreferences,
    private val isQuest: Boolean,
    private val hasGameCommand: Boolean,
    private val freezer: Freezer,
    private val isInstalled: (String) -> Boolean,
    private val exec: (List<String>) -> ExecResult,
) {
    fun read(app: InstalledApp): AppState {
        val name = app.packageName
        return AppState(
            app,
            mayPauseOthers = mode(FOCUS_OP, name)?.let { it != IGNORE },
            muted = mode(PLAY_OP, name)?.let { it == IGNORE || it == "deny" },
            notifications = if (isQuest) notifications(name) != "false" else null,
            game = if (hasGameCommand) gameLimits(gameList("modes", name), gameList("configs", name)) else null,
        )
    }

    /** Without the right to pause others, an app's sound plays along with theirs. */
    fun allowPausingOthers(app: String, allowed: Boolean): String? {
        return allow(FOCUS, FOCUS_OP, app, allowed)
    }

    /** The app goes on playing, but nothing can be heard of it. */
    fun mute(app: String, on: Boolean): String? = allow(MUTE, PLAY_OP, app, !on)

    private fun allow(kind: String, op: String, app: String, allowed: Boolean): String? {
        val before = mode(op, app) ?: return "Android doesn't tell what this app may do with sound."
        if (allowed) return restore(kind, app) ?: if (mode(op, app) == IGNORE) setMode(op, app, "allow") else null
        remember(kind, app, before)
        return setMode(op, app, IGNORE)
    }

    /** Only Horizon OS has this row; it is the one that its own settings write. */
    fun showNotifications(app: String, show: Boolean): String? {
        remember(NOTIFICATIONS, app, notifications(app))
        return setNotifications(app, show.toString())
    }

    fun limitGame(app: String, limits: GameLimits): String? {
        remember(GAME, app, "")
        val wanted = listOfNotNull(limits.scale?.let { listOf("--downscale", it) }, limits.fps?.let { listOf("--fps", "$it") }).flatten()
        // Starts from nothing, because no single value for "no limit" works on every version of Android.
        return resetGame(app) ?: if (wanted.isEmpty()) null else error(run("cmd", "game", "set", *wanted.toTypedArray(), app))
    }

    /** Freezing means that Android disables the app: it vanishes from the home screen and can't run. */
    fun freeze(app: String, on: Boolean): String? {
        if (!on && journal.getString("$FROZEN/$app", null) == "false") return restore(FROZEN, app)
        remember(FROZEN, app, freezer.isFrozen(app).toString())
        return setFrozen(app, on)
    }

    /** Like [freeze], but without a record, for an app that is only thawed for a while. */
    fun setFrozen(app: String, on: Boolean): String? = freezer.set(app, on)

    /** Puts back what this app changed in all of them. Returns the errors. */
    fun restoreAll(): List<String> = journal.all.keys.mapNotNull { restore(it.substringBefore('/'), it.substringAfter('/')) }

    private fun restore(kind: String, app: String): String? {
        val id = "$kind/$app"
        val before = journal.getString(id, null) ?: return null
        // Nothing to put back once the app is gone.
        val error = if (!isInstalled(app)) null else when (kind) {
            FOCUS -> setMode(FOCUS_OP, app, before)
            MUTE -> setMode(PLAY_OP, app, before)
            NOTIFICATIONS -> setNotifications(app, before)
            // Never frozen again: by now the device may depend on it, for example as the keyboard.
            FROZEN -> if (before == "true") null else setFrozen(app, false)
            else -> resetGame(app)
        }
        if (error == null) journal.edit(commit = true) { remove(id) }
        return error
    }

    private fun remember(kind: String, app: String, before: String) {
        if (!journal.contains("$kind/$app")) journal.edit(commit = true) { putString("$kind/$app", before) }
    }

    private fun mode(op: String, app: String) = opMode(op, run("cmd", "appops", "get", app, op).output)

    /** Never "default": Android then refuses the app, although its real default may be to allow it. */
    private fun setMode(op: String, app: String, mode: String): String? {
        val result = run("cmd", "appops", "set", app, op, mode)
        return if (result.ok && mode(op, app) == mode) null else "Android didn't accept it: ${result.output}"
    }

    private fun notifications(app: String) = run("settings", "get", "package", app, ROW).output

    private fun setNotifications(app: String, value: String): String? {
        if (value == UNSET) run("settings", "delete", "package", app, ROW) else run("settings", "put", "package", app, ROW, value)
        return if (notifications(app) == value) null else "Horizon OS didn't accept it."
    }

    private fun gameList(what: String, app: String) = run("cmd", "game", "list-$what", app).output

    private fun resetGame(app: String) =
        error(run("cmd", "game", "mode", "standard", app)) ?: error(run("cmd", "game", "reset", app))

    private fun error(result: ExecResult) = if (result.ok) null else "Android didn't accept it: ${result.output}"

    private fun run(vararg argv: String) = exec(argv.toList())

    companion object {
        private const val FOCUS = "focus"
        private const val MUTE = "mute"
        private const val FOCUS_OP = "TAKE_AUDIO_FOCUS"
        private const val PLAY_OP = "PLAY_AUDIO"
        private const val NOTIFICATIONS = "notifications"
        private const val GAME = "game"
        private const val FROZEN = "frozen"
        private const val IGNORE = "ignore"
        private const val ROW = "notification_setting_for_app"

        /** What `settings get` prints for a missing row. */
        private const val UNSET = "null"

        fun of(context: Context) = AppTweaks(
            context.getSharedPreferences("app_journal", Context.MODE_PRIVATE),
            Headset.of(context) != null,
            // Android 12 and 13 have an older command with other words.
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE,
            Freezer.of(context),
            { InstalledApps(context).find(it) != null },
        ) { Privileges.exec(*it.toTypedArray()) }
    }
}
