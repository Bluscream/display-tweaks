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
