package io.github.bluscream.displaytweaks.vr

import io.github.bluscream.displaytweaks.R
import io.github.bluscream.displaytweaks.settings.SettingKey
import io.github.bluscream.displaytweaks.tweaks.Choice
import io.github.bluscream.displaytweaks.tweaks.Combination
import io.github.bluscream.displaytweaks.tweaks.Toggle
import io.github.bluscream.displaytweaks.tweaks.Tweak

/** Marks a [SettingKey] that is a system property instead of a row in Android's settings tables. */
const val PROPERTY = "property"

fun property(name: String) = SettingKey(PROPERTY, name)

private fun oculus(name: String) = property("debug.oculus.$name")

private fun system(name: String) = SettingKey("system", name)

val TEXTURE_WIDTH = oculus("textureWidth")
val TEXTURE_HEIGHT = oculus("textureHeight")

/** The brightness row is a real Android setting, not a `debug.` property, so it survives a restart. */
val VR_SETTING_KEYS = listOf(system("screen_brightness"))

/** An empty property leaves the decision to the game or to Horizon OS. */
private const val AUTO = ""

/** Three-way for a `debug.` flag whose empty value means "let Horizon OS decide". */
private val ON_OFF = listOf("Auto" to AUTO, "On" to "1", "Off" to "0")

private fun levels(range: IntRange) = listOf("Auto" to AUTO) + range.map { "$it" to "$it" }

private fun pictureTweaks(headset: Headset): List<Tweak> = listOf(
    Choice(
        R.string.vr_refresh, listOf(oculus("refreshRate")), AUTO,
        listOf("Auto" to AUTO) + headset.refreshRates.map { "$it Hz" to "$it" },
    ),
    Choice(
        R.string.vr_foveation, listOf(oculus("foveation.level")), AUTO,
        listOf("Auto" to AUTO, "Off" to "0", "Low" to "1", "Medium" to "2", "High" to "3", "Highest" to "4"),
    ),
    Choice(
        R.string.vr_foveation_dynamic, listOf(oculus("foveation.dynamic")), AUTO,
        listOf("Auto" to AUTO, "Fixed" to "0", "Dynamic" to "1"),
    ),
    Choice(
        R.string.vr_gamut, listOf(oculus("colorspace.overrideColorspace")), AUTO,
        listOf("Auto" to AUTO, "Default" to "0", "Rec. 2020" to "1", "P3" to "2", "Rec. 709" to "3", "Rift CV1" to "4"),
    ),
    // CABC dims the backlight in dark scenes to save power; off keeps it steady, so dark content bands less.
    Toggle(R.string.vr_backlight, oculus("CABC.enable"), default = "1", on = "0", off = "1"),
    Choice(
        R.string.vr_brightness, listOf(system("screen_brightness")), "128",
        listOf("10%" to "26", "25%" to "64", "50%" to "128", "75%" to "191", "100%" to "255"),
    ),
)

/** Boosting the clocks on a charger is only known from the chip of the Quest 3 and 3S. */
private fun speedTweaks(headset: Headset): List<Tweak> = listOfNotNull(
    Choice(R.string.vr_cpu, listOf(oculus("cpuLevel")), AUTO, levels(0..4)),
    Choice(R.string.vr_gpu, listOf(oculus("gpuLevel")), AUTO, levels(0..5)),
    Choice(R.string.vr_arr, listOf(oculus("adaptiveRefreshRate")), AUTO, ON_OFF),
    Choice(R.string.vr_dynres, listOf(oculus("dynResScaler")), AUTO, ON_OFF),
    Choice(R.string.vr_asw, listOf(oculus("adaptiveSpaceWarp")), AUTO, ON_OFF),
    Toggle(R.string.vr_charging_boost, property("debug.crcs.disable_charging_boost"), AUTO, on = "1", off = AUTO)
        .takeIf { headset == Headset.QUEST_3 || headset == Headset.QUEST_3S },
)

private val RECORDING_TWEAKS: List<Tweak> = listOf(
    Combination(
        R.string.vr_capture_size, listOf(oculus("capture.width"), oculus("capture.height")),
        listOf(
            "Auto" to ",", "1024 × 1024" to "1024,1024", "1280 × 720" to "1280,720",
            "1920 × 1080" to "1920,1080", "2560 × 1440" to "2560,1440",
        ),
    ),
    Choice(
        R.string.vr_capture_bitrate, listOf(oculus("capture.bitrate")), AUTO,
        listOf("Auto" to AUTO) + listOf(5, 10, 20, 40).map { "$it" to "${it}000000" },
    ),
    Choice(
        R.string.vr_capture_fps, listOf(oculus("capture.fps")), AUTO,
        listOf("Auto" to AUTO, "24" to "24", "30" to "30", "60" to "60"),
    ),
    Toggle(R.string.vr_capture_full, oculus("fullRateCapture"), AUTO, on = "1", off = "0"),
    Choice(
        R.string.vr_cast_bitrate, listOf(oculus("videoBitrate")), AUTO,
        listOf("Auto" to AUTO) + listOf(10, 20, 30, 50).map { "$it" to "${it}000000" },
    ),
)

/** Pausing the boundary hides the walls only; the headset goes on tracking. */
val BOUNDARY = Toggle(R.string.vr_boundary, oculus("guardian_pause"), AUTO, on = "1", off = AUTO)

/** The cards with plain settings, by title. */
fun vrSections(headset: Headset): List<Pair<Int, List<Tweak>>> = listOf(
    R.string.vr_picture to pictureTweaks(headset),
    R.string.vr_speed to speedTweaks(headset),
    R.string.vr_recording to RECORDING_TWEAKS,
)
