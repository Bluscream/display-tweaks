package io.github.bluscream.displaytweaks.light

/**
 * Colour presets inside Unisoc's display chip, with the values stored in [LightKeys.CHIP_COLOR]. The chip applies
 * them itself, so they work without root and cost no extra power. It has no steps in between. [saturation] is the
 * average, calculated from the colour tables of a T616.
 */
enum class ChipPreset(val value: Int, val saturation: Float) { MUTED(3, 0.77f), NORMAL(1, 1f), VIVID(2, 1.08f) }

/** The chip's presets are available; [preset] is null while the setting holds something else, such as "off". */
data class ChipColor(val preset: ChipPreset?)

/** Unisoc was called Spreadtrum, and its chips still report the old name. */
private val UNISOC_NAMES = setOf("spreadtrum", "unisoc")

/** Null when the device has another chip, or when its Android lacks the [setting]. */
fun chipColor(socManufacturer: String, setting: String?): ChipColor? {
    if (socManufacturer.lowercase() !in UNISOC_NAMES || setting == null) return null
    return ChipColor(ChipPreset.entries.firstOrNull { it.value == setting.toIntOrNull() })
}
