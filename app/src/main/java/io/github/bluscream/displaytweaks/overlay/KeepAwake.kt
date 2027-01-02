package io.github.bluscream.displaytweaks.overlay

import android.os.SystemClock
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/** How long a tap on the tile keeps the screen on, in minutes. Null is without an end. */
val AWAKE_MINUTES = listOf(5, 10, 30, null)

/** What the next tap does: soon after the last one it goes on to the next [AWAKE_MINUTES], later it turns it off. */
fun nextAwake(current: Awake?, now: Long): Awake? {
    if (current == null) return Awake.of(AWAKE_MINUTES.first(), now)
    if (now - current.chosenAt > Awake.AGAIN_MILLIS) return null
    val next = AWAKE_MINUTES.indexOf(current.minutes) + 1
    return if (next in AWAKE_MINUTES.indices) Awake.of(AWAKE_MINUTES[next], now) else null
}

/** The screen stays on until [endsAt], or without an end. Times count from the start of the device. */
data class Awake(val minutes: Int?, val chosenAt: Long, val endsAt: Long?) {
    companion object {
        const val AGAIN_MILLIS = 5000L
        private const val MINUTE_MILLIS = 60_000L

        fun of(minutes: Int?, now: Long) = Awake(minutes, now, minutes?.let { now + it * MINUTE_MILLIS })
    }
}

/**
 * Keeps the screen on for a while, whatever the display timeout. The overlay service holds an invisible window for it.
 * Not saved on purpose: after a restart nobody expects it any more, and the power button ends it too.
 */
object KeepAwake {
    private val mutable = MutableStateFlow<Awake?>(null)
    val state = mutable.asStateFlow()

    fun tap() {
        mutable.value = nextAwake(mutable.value, SystemClock.elapsedRealtime())
    }

    fun set(on: Boolean) {
        mutable.value = if (on) Awake.of(null, SystemClock.elapsedRealtime()) else null
    }
}
