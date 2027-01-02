package io.github.bluscream.devicetweaks.overlay

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import io.github.bluscream.devicetweaks.color.ColorAdjustment
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.abs

enum class AtTimeout { KEEP, DIM }

/** What the service draws and does. Percentages are overlay opacities. */
data class Effects(
    val darkPercent: Int = 0,
    val whitePercent: Int = 0,
    /** A coloured layer over the picture. Its colour is a place on the colour wheel, in degrees. */
    val filterPercent: Int = 0,
    val filterHue: Int = 0,
    val color: ColorAdjustment = ColorAdjustment(),
    /** Saturation shown by a mirror of the screen, for devices without root. 1 is off. */
    val mirrorSaturation: Float = 1f,
    val zoomPercent: Int = 0,
    /** Which part a zoomed picture shows, from -1 (left, top) to 1 (right, bottom). */
    val shiftX: Float = 0f,
    val shiftY: Float = 0f,
    /** Key code that ends the touch lock when held, or 0 for none. */
    val unlockKey: Int = 0,
    /** The last key that unlocked the touch lock. */
    val provenKey: Int = 0,
    /** Hardware keys that were pressed at least once. */
    val seenKeys: Set<Int> = emptySet(),
    val floatingButton: Boolean = true,
    val atTimeout: AtTimeout = AtTimeout.DIM,
) {
    val scale get() = 1 + zoomPercent / 100f

    /** Without a key that has worked, the button is the only sure way out, so it can't be turned off. */
    val showsButton get() = floatingButton || unlockKey == 0 || unlockKey != provenKey
}

/** Above this the screen would be too dark to find the slider again. */
const val MAX_DARK_PERCENT = 90
const val MAX_WHITE_PERCENT = 60
const val MAX_FILTER_PERCENT = 80
const val MAX_HUE = 359

/** The fully saturated colour at [hue], as red, green and blue from 0 to 1. */
fun hueColor(hue: Int): List<Float> = listOf(0, 120, 240).map { centre ->
    val distance = abs(hue - centre).let { minOf(it, 360 - it) }
    (2 - distance / 60f).coerceIn(0f, 1f)
}

/** One layer that looks like the dark or white one with the coloured one on top: opacity, red, green and blue from 0 to 1. Null for none. */
fun tintLayer(effects: Effects): List<Float>? {
    val (below, shade) = if (effects.darkPercent > 0) effects.darkPercent / 100f to 0f else effects.whitePercent / 100f to 1f
    val above = effects.filterPercent / 100f
    val opacity = above + below * (1 - above)
    if (opacity == 0f) return null
    return listOf(opacity) + hueColor(effects.filterHue).map { (it * above + shade * below * (1 - above)) / opacity }
}

/** The one copy of [Effects], shared by the app and the service, which run in the same process. */
class EffectsStore internal constructor(private val prefs: SharedPreferences) {
    private val mutable = MutableStateFlow(load())
    val effects = mutable.asStateFlow()

    /** Shows a [change] without saving it, while a finger still moves a slider. */
    fun preview(change: (Effects) -> Effects) = synchronized(this) { mutable.value = change(mutable.value) }

    fun endPreview() = synchronized(this) { mutable.value = load() }

    /** What the next start of the app would show. */
    fun saved(): Effects = load()

    fun update(change: (Effects) -> Effects) = synchronized(this) {
        val next = change(mutable.value)
        prefs.edit {
            putInt(DARK, next.darkPercent)
            putInt(WHITE, next.whitePercent)
            putInt(FILTER, next.filterPercent)
            putInt(FILTER_HUE, next.filterHue)
            putFloat(GAIN, next.color.gain)
            putFloat(CONTRAST, next.color.contrast)
            putFloat(SATURATION, next.color.saturation)
            putFloat(RED, next.color.red)
            putFloat(GREEN, next.color.green)
            putFloat(BLUE, next.color.blue)
            putFloat(MIRROR_SATURATION, next.mirrorSaturation)
            putInt(ZOOM, next.zoomPercent)
            putFloat(SHIFT_X, next.shiftX)
            putFloat(SHIFT_Y, next.shiftY)
            putInt(UNLOCK_KEY, next.unlockKey)
            putInt(PROVEN_KEY, next.provenKey)
            putStringSet(SEEN_KEYS, next.seenKeys.map { it.toString() }.toSet())
            putBoolean(BUTTON, next.floatingButton)
            putString(AT_TIMEOUT, next.atTimeout.name)
        }
        mutable.value = next
    }

    /** Within what the sliders offer, because the picture could turn black otherwise. */
    private fun factor(key: String, range: ClosedFloatingPointRange<Float>) = prefs.getFloat(key, 1f).let { if (it.isNaN()) 1f else it.coerceIn(range) }

    private fun load() = Effects(
        darkPercent = prefs.getInt(DARK, 0).coerceIn(0, MAX_DARK_PERCENT),
        whitePercent = prefs.getInt(WHITE, 0).coerceIn(0, MAX_WHITE_PERCENT),
        filterPercent = prefs.getInt(FILTER, 0).coerceIn(0, MAX_FILTER_PERCENT),
        filterHue = prefs.getInt(FILTER_HUE, 0).coerceIn(0, MAX_HUE),
        color = ColorAdjustment(
            gain = factor(GAIN, 1f..2f),
            contrast = factor(CONTRAST, 0.5f..1.5f),
            saturation = factor(SATURATION, 0f..2f),
            red = factor(RED, 0.2f..1.5f),
            green = factor(GREEN, 0.2f..1.5f),
            blue = factor(BLUE, 0.2f..1.5f),
        ),
        mirrorSaturation = prefs.getFloat(MIRROR_SATURATION, 1f).coerceIn(0f, 2f),
        zoomPercent = prefs.getInt(ZOOM, 0).coerceIn(0, MAX_ZOOM_PERCENT),
        shiftX = prefs.getFloat(SHIFT_X, 0f).coerceIn(-1f, 1f),
        shiftY = prefs.getFloat(SHIFT_Y, 0f).coerceIn(-1f, 1f),
        unlockKey = prefs.getInt(UNLOCK_KEY, 0),
        provenKey = prefs.getInt(PROVEN_KEY, 0),
        seenKeys = prefs.getStringSet(SEEN_KEYS, null).orEmpty().mapNotNull { it.toIntOrNull() }.toSet(),
        floatingButton = prefs.getBoolean(BUTTON, true),
        atTimeout = AtTimeout.entries.firstOrNull { it.name == prefs.getString(AT_TIMEOUT, null) } ?: AtTimeout.DIM,
    )

    companion object {
        private const val DARK = "dark"
        private const val WHITE = "white"
        private const val FILTER = "filter"
        private const val FILTER_HUE = "filter_hue"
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
        private const val PROVEN_KEY = "proven_key"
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
