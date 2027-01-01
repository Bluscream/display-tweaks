package io.github.bluscream.displaytweaks.overlay

import android.os.Handler
import android.os.Looper
import io.github.bluscream.displaytweaks.display.Trial

/**
 * Undoes a zoom that isn't confirmed in time, because it can push the app's own controls off the screen.
 * The timer belongs to the process, so it also runs out when the app is closed. If the process ends first,
 * nothing is left to undo: [EffectsStore] doesn't save a zoom that is only being tried.
 */
class ZoomTrial(private val store: EffectsStore) : Trial {
    private val timer = Handler(Looper.getMainLooper())
    private val timeUp = Runnable { revert() }

    fun start(millis: Long, change: (Effects) -> Effects) {
        store.tryZoom(change)
        timer.removeCallbacks(timeUp)
        timer.postDelayed(timeUp, millis)
    }

    override fun confirm(): Boolean {
        timer.removeCallbacks(timeUp)
        return store.endZoomTrial(keep = true)
    }

    override fun revert() {
        timer.removeCallbacks(timeUp)
        store.endZoomTrial(keep = false)
    }
}
