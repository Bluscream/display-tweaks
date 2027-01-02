package io.github.bluscream.devicetweaks.network

private const val WINDOW_MILLIS = 10_000L
private const val MAX_ADDRESSES = 200

/** Lets each address in at most [most] times within ten seconds. Not for several threads at once. */
class Pace(private val most: Int, private val now: () -> Long = { System.nanoTime() / 1_000_000 }) {
    private class Window(val start: Long, var count: Int = 0)

    private val windows = HashMap<String, Window>()

    fun allows(address: String): Boolean {
        val time = now()
        if (windows.size >= MAX_ADDRESSES) windows.values.removeAll { time - it.start >= WINDOW_MILLIS }
        val window = windows[address]?.takeIf { time - it.start < WINDOW_MILLIS } ?: Window(time).also { windows[address] = it }
        window.count++
        return window.count <= most
    }
}
