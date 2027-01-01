package io.github.bluscream.displaytweaks.overlay

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import io.github.bluscream.displaytweaks.color.ColorAdjustment
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class AtTimeout { KEEP, DIM }

/** What the service draws and does. Percentages are overlay opacities. */
data class Effects(
    val darkPercent: Int = 0,
    val whitePercent: Int = 0,
    val color: ColorAdjustment = ColorAdjustment(),
    /** Saturation shown by a mirror of the screen, for devices without root. 1 is off. */
    val mirrorSaturation: Float = 1f,
    val zoomPercent: Int = 0,
    /** Which part a zoomed picture shows, from -1 (left, top) to 1 (right, bottom). */
    val shiftX: Float = 0f,
    val shiftY: Float = 0f,
    /** Key code that ends the touch lock when held, or 0 for none. */
    val unlockKey: Int = 0,
    /** Hardware keys that were pressed at least once. */
    val seenKeys: Set<Int> = emptySet(),
    val floatingButton: Boolean = true,
    val atTimeout: AtTimeout = AtTimeout.DIM,
) {
    val scale get() = 1 + zoomPercent / 100f

    fun withZoomOf(other: Effects) = copy(zoomPercent = other.zoomPercent, shiftX = other.shiftX, shiftY = other.shiftY)

    /** Without a key the button is the only way out, so it can't be turned off. */
    val showsButton get() = floatingButton || unlockKey == 0
}

/** Above this the screen would be too dark to find the slider again. */
const val MAX_DARK_PERCENT = 90
const val MAX_WHITE_PERCENT = 60

/** The one copy of [Effects], shared by the app and the service, which run in the same process. */
class EffectsStore internal constructor(private val prefs: SharedPreferences) {
    private val mutable = MutableStateFlow(load())
    val effects = mutable.asStateFlow()

    /** The zoom to go back to while another one is being tried. That one isn't saved until it is confirmed. */
    private var beforeTrial: Effects? = null

    fun tryZoom(change: (Effects) -> Effects) = synchronized(this) {
        if (beforeTrial == null) beforeTrial = mutable.value
        update(change)
    }

    /** Returns false when no zoom was being tried any more. */
    fun endZoomTrial(keep: Boolean): Boolean {
        synchronized(this) {
            val before = beforeTrial ?: return false
            beforeTrial = null
            update { if (keep) it else it.withZoomOf(before) }
            return true
        }
    }

    fun update(change: (Effects) -> Effects) = synchronized(this) {
        val next = change(mutable.value)
        // Zooming out needs no confirmation.
        if (next.zoomPercent == 0) beforeTrial = null
        val saved = next.withZoomOf(beforeTrial ?: next)
        prefs.edit {
            putInt(DARK, next.darkPercent)
            putInt(WHITE, next.whitePercent)
            putFloat(GAIN, next.color.gain)
            putFloat(CONTRAST, next.color.contrast)
            putFloat(SATURATION, next.color.saturation)
            putFloat(RED, next.color.red)
            putFloat(GREEN, next.color.green)
            putFloat(BLUE, next.color.blue)
            putFloat(MIRROR_SATURATION, next.mirrorSaturation)
            putInt(ZOOM, saved.zoomPercent)
            putFloat(SHIFT_X, saved.shiftX)
            putFloat(SHIFT_Y, saved.shiftY)
            putInt(UNLOCK_KEY, next.unlockKey)
            putStringSet(SEEN_KEYS, next.seenKeys.map { it.toString() }.toSet())
            putBoolean(BUTTON, next.floatingButton)
            putString(AT_TIMEOUT, next.atTimeout.name)
        }
        mutable.value = next
    }

    private fun load() = Effects(
        darkPercent = prefs.getInt(DARK, 0).coerceIn(0, MAX_DARK_PERCENT),
        whitePercent = prefs.getInt(WHITE, 0).coerceIn(0, MAX_WHITE_PERCENT),
        color = ColorAdjustment(
            gain = prefs.getFloat(GAIN, 1f),
            contrast = prefs.getFloat(CONTRAST, 1f),
            saturation = prefs.getFloat(SATURATION, 1f),
            red = prefs.getFloat(RED, 1f),
            green = prefs.getFloat(GREEN, 1f),
            blue = prefs.getFloat(BLUE, 1f),
        ),
        mirrorSaturation = prefs.getFloat(MIRROR_SATURATION, 1f).coerceIn(0f, 2f),
        zoomPercent = prefs.getInt(ZOOM, 0).coerceIn(0, MAX_ZOOM_PERCENT),
        shiftX = prefs.getFloat(SHIFT_X, 0f).coerceIn(-1f, 1f),
        shiftY = prefs.getFloat(SHIFT_Y, 0f).coerceIn(-1f, 1f),
        unlockKey = prefs.getInt(UNLOCK_KEY, 0),
        seenKeys = prefs.getStringSet(SEEN_KEYS, null).orEmpty().mapNotNull { it.toIntOrNull() }.toSet(),
        floatingButton = prefs.getBoolean(BUTTON, true),
        atTimeout = AtTimeout.entries.firstOrNull { it.name == prefs.getString(AT_TIMEOUT, null) } ?: AtTimeout.DIM,
    )

    companion object {
        private const val DARK = "dark"
        private const val WHITE = "white"
        private const val GAIN = "gain"
        private const val CONTRAST = "contrast"
        private const val SATURATION = "saturation"
        private const val RED = "red"
        private const val GREEN = "green"
        private const val BLUE = "blue"
        private const val MIRROR_SATURATION = "mirror_saturation"
        private const val ZOOM = "zoom"
        private const val SHIFT_X = "shift_x"
        private const val SHIFT_Y = "shift_y"
        private const val UNLOCK_KEY = "unlock_key"
        private const val SEEN_KEYS = "seen_keys"
        private const val BUTTON = "button"
        private const val AT_TIMEOUT = "at_timeout"

        @Volatile
        private var instance: EffectsStore? = null

        fun of(context: Context): EffectsStore = instance ?: synchronized(this) {
            instance ?: EffectsStore(context.applicationContext.getSharedPreferences("effects", Context.MODE_PRIVATE))
                .also { instance = it }
        }
    }
}
