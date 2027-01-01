package io.github.bluscream.displaytweaks.overlay

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityService.MagnificationController
import android.accessibilityservice.MagnificationConfig
import android.graphics.Region
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.WindowManager

const val MAX_ZOOM_PERCENT = 25

/** The point to keep in the middle, along one axis, for a [shift] from -1 (start) to 1 (end). */
fun zoomCenter(length: Int, scale: Float, shift: Float): Float = length / 2f + shift * (length - length / scale) / 2f

/** Which share of the screen's width or height a zoom cuts off at each side. */
data class HiddenEdges(val left: Float = 0f, val top: Float = 0f, val right: Float = 0f, val bottom: Float = 0f)

/** With [pinned], Android shows the top left corner whatever the position says. */
fun hiddenEdges(effects: Effects, pinned: Boolean): HiddenEdges {
    val hidden = 1 - 1 / effects.scale
    fun start(shift: Float) = if (pinned) 0f else hidden * (1 + shift) / 2
    val left = start(effects.shiftX)
    val top = start(effects.shiftY)
    return HiddenEdges(left, top, hidden - left, hidden - top)
}

/**
 * How many pixels of a window are hidden at its start and end, along one axis of a [screen] that hides the shares
 * [before] and [after]. The window begins at [start] and is [length] long.
 */
fun coveredEnds(screen: Int, before: Float, after: Float, start: Int, length: Int): Pair<Float, Float> = Pair(
    (screen * before - start).coerceIn(0f, length / 2f),
    (start + length - screen * (1 - after)).coerceIn(0f, length / 2f),
)

/**
 * Overscan: enlarges the picture past the edges of the screen with Android's magnifier, which keeps touches
 * matching. Android zooms out again when another app opens, so this zooms back in.
 */
class Zoom(private val service: AccessibilityService, private val onPinned: (Boolean) -> Unit) {
    private val magnifier = service.magnificationController
    private val listener = MagnificationController.OnMagnificationChangedListener { _, _: Region, scale, _, _ ->
        // A larger scale is the user's own magnification gesture.
        if (scale < wanted.scale - TOLERANCE) apply(wanted)
    }
    private var wanted = Effects()
    private val timers = Handler(Looper.getMainLooper())
    private val checkPosition = Runnable {
        // Some full-screen windows, such as a ROM's battery ring, leave Android with an empty area to zoom.
        // It then reports 0 as the centre and ignores every position.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) onPinned(magnifier.magnificationConfig?.centerX == 0f)
    }

    fun set(effects: Effects) {
        val was = wanted
        wanted = effects
        if (was.scale == effects.scale && was.shiftX == effects.shiftX && was.shiftY == effects.shiftY) return
        magnifier.removeListener(listener)
        timers.removeCallbacks(checkPosition)
        if (effects.zoomPercent == 0) {
            magnifier.reset(false)
            onPinned(false)
        } else {
            apply(effects)
            timers.postDelayed(checkPosition, CHECK_AFTER_MILLIS)
            magnifier.addListener(listener)
        }
    }

    fun stop() {
        magnifier.removeListener(listener)
        timers.removeCallbacks(checkPosition)
        if (wanted.zoomPercent > 0) magnifier.reset(false)
    }

    private fun apply(effects: Effects) {
        val bounds = service.getSystemService(WindowManager::class.java).maximumWindowMetrics.bounds
        val x = zoomCenter(bounds.width(), effects.scale, effects.shiftX)
        val y = zoomCenter(bounds.height(), effects.scale, effects.shiftY)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val config = MagnificationConfig.Builder().setMode(MagnificationConfig.MAGNIFICATION_MODE_FULLSCREEN)
                .setScale(effects.scale).setCenterX(x).setCenterY(y).build()
            magnifier.setMagnificationConfig(config, false)
        } else {
            @Suppress("DEPRECATION")
            magnifier.setScale(effects.scale, false)
            @Suppress("DEPRECATION")
            magnifier.setCenter(x, y, false)
        }
    }

    private companion object {
        const val CHECK_AFTER_MILLIS = 300L
        const val TOLERANCE = 0.005f
    }
}
