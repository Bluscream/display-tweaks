package io.github.bluscream.displaytweaks.display

data class ScreenSize(val width: Int, val height: Int)

/** A value the panel reports and the override that currently replaces it, if any. */
data class Overridable<T>(val physical: T, val override: T?) {
    val effective: T get() = override ?: physical
}

/** Parsers for the output of `wm size` and `wm density`; null when the output isn't understood. */
object WmOutput {
    fun size(output: String): Overridable<ScreenSize>? {
        fun find(label: String) = Regex("""$label size: (\d+)x(\d+)""").find(output)?.destructured
            ?.let { (w, h) -> ScreenSize(w.toInt(), h.toInt()) }
        return find("Physical")?.let { Overridable(it, find("Override")) }
    }

    fun density(output: String): Overridable<Int>? {
        fun find(label: String) = Regex("""$label density: (\d+)""").find(output)?.groupValues?.get(1)?.toInt()
        return find("Physical")?.let { Overridable(it, find("Override")) }
    }
}

/** The width in dp that apps use to choose a phone or tablet layout. */
fun smallestWidthDp(size: ScreenSize, density: Int): Int = minOf(size.width, size.height) * 160 / density

const val MIN_SMALLEST_WIDTH_DP = 320
private val DENSITY_RANGE = 80..1000

data class Overrides(val size: ScreenSize?, val density: Int?)

/** Why [wanted] would leave the screen unusable, or null when it is safe to try. */
fun rejectionReason(physicalSize: ScreenSize, physicalDensity: Int, wanted: Overrides): String? {
    val size = wanted.size ?: physicalSize
    val density = wanted.density ?: physicalDensity
    val widthRange = physicalSize.width / 4..physicalSize.width * 2
    val heightRange = physicalSize.height / 4..physicalSize.height * 2
    return when {
        size.width !in widthRange || size.height !in heightRange ->
            "The resolution must be between a quarter and twice the panel's own."
        density !in DENSITY_RANGE -> "The density must be between ${DENSITY_RANGE.first} and ${DENSITY_RANGE.last}."
        smallestWidthDp(size, density) < MIN_SMALLEST_WIDTH_DP ->
            "Everything would be too large to use. Lower the density or raise the resolution."
        else -> null
    }
}

fun sizeCommand(size: ScreenSize?) = listOf("wm", "size", size?.let { "${it.width}x${it.height}" } ?: "reset")

fun densityCommand(density: Int?) = listOf("wm", "density", density?.toString() ?: "reset")

fun restoreCommand(previous: Overrides) =
    (sizeCommand(previous.size) + ";" + densityCommand(previous.density)).joinToString(" ")

/** Runs in its own session after [seconds] and runs [restore], unless [marker] is gone or was replaced. */
fun revertScript(restore: String, marker: String, token: String, seconds: Int): String {
    val check = "[ \"\$(cat $marker 2>/dev/null)\" = $token ]"
    // Not `echo && setsid &`: that backgrounds a subshell which keeps the caller's pipe open until the timer ends.
    return "echo $token > $marker || exit 1; setsid sh -c 'sleep $seconds; if $check; then $restore; rm -f $marker; fi' " +
        "</dev/null >/dev/null 2>&1 &"
}
