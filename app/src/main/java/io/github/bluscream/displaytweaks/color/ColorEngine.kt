package io.github.bluscream.displaytweaks.color

import android.content.Context
import androidx.core.content.edit
import io.github.bluscream.displaytweaks.privilege.Privileges
import kotlin.math.abs

private const val SIZE = 16
private const val TOLERANCE = 0.002f

val IDENTITY = FloatArray(SIZE) { if (it % 5 == 0) 1f else 0f }

/** The matrix that applies [this] after [first]. Both are column-major. */
fun FloatArray.after(first: FloatArray) = FloatArray(SIZE) { index ->
    val column = index / 4
    val row = index % 4
    (0..3).sumOf { (this[it * 4 + row] * first[column * 4 + it]).toDouble() }.toFloat()
}

fun FloatArray.isCloseTo(other: FloatArray) = indices.all { abs(this[it] - other[it]) <= TOLERANCE }

/** The matrix in use according to `dumpsys SurfaceFlinger`, which prints it row by row. */
fun parseMatrix(dump: String): FloatArray? {
    val line = Regex("""colorTransformMatrix=\[(\[.*])]""").find(dump)?.groupValues?.get(1) ?: return null
    val rows = Regex("""-?\d+(?:\.\d+)?""").findAll(line).map { it.value.toFloat() }.toList()
    return if (rows.size == SIZE) FloatArray(SIZE) { rows[(it % 4) * 4 + it / 4] } else null
}

/**
 * Applies a [ColorAdjustment] to the whole screen. SurfaceFlinger has a single matrix, which Android also uses
 * for night light, Extra Dim and colour correction. So this tells Android's matrix apart from the ones written
 * here, and writes the product of both. Needs root.
 */
class ColorEngine(context: Context) {
    // The matrix itself is lost on reboot, but these survive the app being killed.
    private val prefs = context.getSharedPreferences("color_engine", Context.MODE_PRIVATE)

    /** Returns an error, or null on success. Blocks. The screen has to be on, or the dump is out of date. */
    fun apply(adjustment: ColorAdjustment): String? {
        if (applyOnce(adjustment) == null) return null
        // Night light and Extra Dim fade in, and each step of the fade overwrites the matrix.
        Thread.sleep(FADE_MILLIS)
        return applyOnce(adjustment)
    }

    private fun applyOnce(adjustment: ColorAdjustment): String? = synchronized(LOCK) {
        val current = current() ?: return "The colour matrix can't be read."
        val ours = listOf(LAST, BEFORE_LAST).mapNotNull(::load)
        val system = if (ours.any(current::isCloseTo)) load(SYSTEM) ?: IDENTITY else current
        val wanted = system.after(adjustment.toMatrix())
        if (wanted.isCloseTo(current)) return null
        prefs.edit(commit = true) {
            putString(SYSTEM, system.joinToString(" "))
            putString(BEFORE_LAST, prefs.getString(LAST, null))
            putString(LAST, wanted.joinToString(" "))
        }
        val floats = wanted.flatMap { listOf("f", it.toString()) }
        val result = Privileges.execAsRoot(listOf("service", "call", "SurfaceFlinger", "1015", "i32", "1") + floats)
        if (!result.ok) return "The colours can't be changed: ${result.output}"
        repeat(READ_BACK_TRIES) {
            // The dump shows the new matrix once the next frame is drawn.
            Thread.sleep(READ_BACK_MILLIS)
            if (current()?.isCloseTo(wanted) == true) return null
        }
        "Android didn't accept the colours."
    }

    private fun current() =
        parseMatrix(Privileges.execAsRoot(listOf("sh", "-c", "dumpsys SurfaceFlinger | grep -m1 colorTransformMatrix=")).output)

    private fun load(key: String): FloatArray? =
        prefs.getString(key, null)?.split(' ')?.map { it.toFloat() }?.toFloatArray()

    private companion object {
        /** The app and its service share one matrix. */
        val LOCK = Any()
        const val SYSTEM = "system"
        const val LAST = "last"
        const val BEFORE_LAST = "before_last"
        const val FADE_MILLIS = 3500L
        const val READ_BACK_TRIES = 8
        const val READ_BACK_MILLIS = 150L
    }
}
