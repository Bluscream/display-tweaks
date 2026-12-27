package io.github.bluscream.displaytweaks.light

import android.os.Build
import io.github.bluscream.displaytweaks.settings.SettingKey
import io.github.bluscream.displaytweaks.settings.SystemSettings
import kotlin.math.roundToInt
import kotlin.math.sqrt

object LightKeys {
    val BRIGHTNESS = SettingKey("system", "screen_brightness")
    val AUTO_BRIGHTNESS = SettingKey("system", "screen_brightness_mode")
    val EXTRA_DIM = SettingKey("secure", "reduce_bright_colors_activated")
    val EXTRA_DIM_LEVEL = SettingKey("secure", "reduce_bright_colors_level")
    val NIGHT_LIGHT = SettingKey("secure", "night_display_activated")
    val NIGHT_LIGHT_KELVIN = SettingKey("secure", "night_display_color_temperature")
    val INVERSION = SettingKey("secure", "accessibility_display_inversion_enabled")
    val CORRECTION = SettingKey("secure", "accessibility_display_daltonizer_enabled")
    val CORRECTION_MODE = SettingKey("secure", "accessibility_display_daltonizer")

    /** Only on Unisoc chips. The chip applies it, so the shared matrix below stays untouched. */
    val CHIP_COLOR = SettingKey("system", "sprd_display_color_temperature_mode")

    /** Android rewrites the shared colour matrix when one of these changes. */
    val COLOR_TRANSFORMS = listOf(
        EXTRA_DIM, EXTRA_DIM_LEVEL, NIGHT_LIGHT, NIGHT_LIGHT_KELVIN, INVERSION, CORRECTION, CORRECTION_MODE,
    )
    val ALL = COLOR_TRANSFORMS + BRIGHTNESS + AUTO_BRIGHTNESS + CHIP_COLOR
}

/** Android's colour correction, with the values it stores in [LightKeys.CORRECTION_MODE]. */
enum class ColorCorrection(val value: Int?) { OFF(null), GRAYSCALE(0), PROTANOMALY(11), DEUTERANOMALY(12), TRITANOMALY(13) }

data class LightState(
    /** 0 to 1 along the slider. */
    val brightness: Float,
    val auto: Boolean,
    val extraDim: Boolean,
    val extraDimLevel: Int,
    val nightLight: Boolean,
    val nightLightKelvin: Int,
    val inverted: Boolean,
    val correction: ColorCorrection,
    /** Null without a Unisoc chip. */
    val chipColor: ChipColor? = null,
)

const val WARMEST_KELVIN = 2596
const val COOLEST_KELVIN = 4082
const val DEFAULT_KELVIN = 3339
const val DEFAULT_EXTRA_DIM = 50

/** Android has no fixed default, so the middle of the slider stands in. */
const val DEFAULT_BRIGHTNESS = 0.5f
private const val MAX_BRIGHTNESS = 255

// The eye notices small steps more in the dark, so the slider is quadratic.
fun brightnessSetting(slider: Float): Int = 1 + ((MAX_BRIGHTNESS - 1) * slider * slider).roundToInt()

fun brightnessSlider(setting: Int): Float =
    sqrt((setting.coerceIn(1, MAX_BRIGHTNESS) - 1f) / (MAX_BRIGHTNESS - 1))

/** Android's own light and colour settings. Every call blocks on a shell command. */
class LightController(private val settings: SystemSettings) {
    fun read(): LightState? {
        val values = settings.read(LightKeys.ALL)
        fun int(key: SettingKey, default: Int) = values[key]?.toIntOrNull() ?: default
        fun on(key: SettingKey) = int(key, 0) == 1
        val brightness = values[LightKeys.BRIGHTNESS]?.toFloatOrNull() ?: return null
        return LightState(
            brightness = brightnessSlider(brightness.roundToInt()),
            auto = on(LightKeys.AUTO_BRIGHTNESS),
            extraDim = on(LightKeys.EXTRA_DIM),
            extraDimLevel = int(LightKeys.EXTRA_DIM_LEVEL, DEFAULT_EXTRA_DIM),
            nightLight = on(LightKeys.NIGHT_LIGHT),
            nightLightKelvin = int(LightKeys.NIGHT_LIGHT_KELVIN, DEFAULT_KELVIN).coerceIn(WARMEST_KELVIN, COOLEST_KELVIN),
            inverted = on(LightKeys.INVERSION),
            correction = if (on(LightKeys.CORRECTION)) {
                ColorCorrection.entries.firstOrNull { it.value == int(LightKeys.CORRECTION_MODE, 12) }
                    ?: ColorCorrection.OFF
            } else {
                ColorCorrection.OFF
            },
            chipColor = chipColor(Build.SOC_MANUFACTURER, values[LightKeys.CHIP_COLOR]),
        )
    }

    fun set(key: SettingKey, on: Boolean) = settings.write(key, if (on) "1" else "0")

    fun set(key: SettingKey, value: Int) = settings.write(key, value.toString())

    fun setCorrection(correction: ColorCorrection): String? {
        if (correction.value == null) return set(LightKeys.CORRECTION, false)
        return set(LightKeys.CORRECTION_MODE, correction.value) ?: set(LightKeys.CORRECTION, true)
    }
}
