package io.github.bluscream.displaytweaks.color

import android.content.Context
import io.github.bluscream.displaytweaks.privilege.ShizukuBackend
import java.io.BufferedReader
import java.io.IOException
import java.io.OutputStream

const val MATRIX_SIZE = 9

/** The colour part of a 4x4 matrix, in the order [MirrorHost] expects. */
fun FloatArray.colorPart() = FloatArray(MATRIX_SIZE) { this[it / 3 * 4 + it % 3] }

/** Changes the saturation of the whole screen without root, through a [MirrorHost]. Every call blocks. */
class MirrorFilter(private val context: Context) {
    private class Host(val process: Process) {
        val input: OutputStream = process.outputStream
        val output: BufferedReader = process.inputStream.bufferedReader()
    }

    private var host: Host? = null

    /** Shows [saturation], or removes the filter when it is 1. Returns an error, or null on success. */
    @Synchronized
    fun set(saturation: Float): String? {
        if (saturation == 1f) {
            stop()
            return null
        }
        val line = ColorAdjustment(saturation = saturation).toMatrix().colorPart().joinToString(" ")
        // A host that was started earlier may have died together with Shizuku.
        host?.let { if (send(it, line) == null) return null }
        stop()
        return try {
            val started = Host(ShizukuBackend.start(command())).also { host = it }
            send(started, line)?.also { stop() }
        } catch (e: IOException) {
            "The colour filter can't start: ${e.message}"
        }
    }

    @Synchronized
    fun stop() {
        host?.run {
            try {
                input.close()
            } catch (_: IOException) {
                // Already gone, which is what this is for.
            }
            process.destroy()
        }
        host = null
    }

    private fun command() = listOf(
        "env", "CLASSPATH=${context.packageCodePath}", "app_process", "/", MirrorHost::class.java.name,
    )

    private fun send(to: Host, line: String): String? = try {
        to.input.write("$line\n".toByteArray())
        to.input.flush()
        // The runtime may print warnings of its own first.
        when (val answer = to.output.lineSequence().firstOrNull { it == MirrorHost.OK || it.startsWith(MirrorHost.ERROR) }) {
            MirrorHost.OK -> null
            null -> "The colour filter stopped."
            else -> "The colour filter failed: ${answer.removePrefix(MirrorHost.ERROR).trim()}"
        }
    } catch (e: IOException) {
        "The colour filter stopped: ${e.message}"
    }
}
