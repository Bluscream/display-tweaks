package io.github.bluscream.devicetweaks.privilege

import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

data class ExecResult(val exitCode: Int, val output: String) {
    val ok: Boolean get() = exitCode == 0
}

enum class BackendState { MISSING, NEEDS_PERMISSION, READY }

/** One way to run commands with more rights than the app has. */
interface Backend {
    val name: String

    fun state(): BackendState

    /** Runs [argv] and returns its combined output. Never throws; a failure to start is exit code -1. */
    fun exec(argv: List<String>): ExecResult
}

/** Joins [argv] for the tools that only take one command string, such as `su -c`. */
fun shellCommand(argv: List<String>): String =
    argv.joinToString(" ") { "'" + it.replace("'", "'\\''") + "'" }

/** Reads the process to its end. Callers merge stderr into stdout, so a full pipe can't block it. */
internal fun Process.collect(): ExecResult {
    outputStream.close()
    val isStuck = AtomicBoolean()
    val end = watchdog.schedule({ isStuck.set(true); destroy() }, LONGEST_SECONDS, TimeUnit.SECONDS)
    try {
        val output = inputStream.bufferedReader().use { it.readText() }
        // One that ignores the order to end would be waited for without an end.
        return if (isStuck.get()) ExecResult(-1, "The command took too long.") else ExecResult(waitFor(), output.trim())
    } finally {
        end.cancel(false)
    }
}

/** Long enough to answer a prompt for root. A command that hangs would otherwise block everything that waits for its turn. */
private const val LONGEST_SECONDS = 90L
private val watchdog = Executors.newSingleThreadScheduledExecutor { Thread(it, "watchdog").apply { isDaemon = true } }
