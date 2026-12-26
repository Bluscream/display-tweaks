package io.github.bluscream.displaytweaks.privilege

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
    val output = inputStream.bufferedReader().use { it.readText() }
    return ExecResult(waitFor(), output.trim())
}
