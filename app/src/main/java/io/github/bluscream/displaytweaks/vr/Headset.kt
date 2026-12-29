package io.github.bluscream.displaytweaks.vr

import android.content.Context
import android.os.Build
import io.github.bluscream.displaytweaks.display.ScreenSize

/** Meta's own page for repairing or updating a headset from the browser of another device. */
const val META_UPDATE_TOOL = "https://www.meta.com/help/quest/software_update/"

private const val FIRMWARE_ARCHIVE = "https://cocaine.trade/"

/**
 * The page that lists the firmware for [product], newest first. An unknown headset gets the overview instead,
 * because firmware for another model must never look like the right one.
 */
fun firmwarePage(product: String): String = FIRMWARE_ARCHIVE + when (product) {
    "hollywood" -> "Quest_2_firmware"
    "seacliff" -> "Quest_Pro_firmware"
    "eureka" -> "Quest_3_firmware"
    "panther" -> "Quest_3S_firmware"
    "xse_panther" -> "Quest_3S_Xbox_Edition_firmware"
    else -> ""
}

/** A Quest, by the name in `ro.product.device`. [eye] is what a game renders per eye unless it asks for something else. */
enum class Headset(val device: String, val eye: ScreenSize, val refreshRates: List<Int>) {
    QUEST_2("hollywood", ScreenSize(1440, 1584), listOf(72, 80, 90, 120)),
    QUEST_PRO("seacliff", ScreenSize(1440, 1584), listOf(72, 80, 90)),
    QUEST_3("eureka", ScreenSize(1680, 1760), listOf(72, 80, 90, 120)),
    QUEST_3S("panther", ScreenSize(1680, 1760), listOf(72, 80, 90, 120)),
    ;

    companion object {
        private const val VR_FEATURE = "oculus.hardware.standalone_vr"

        /** Null on everything that isn't a Quest. A model newer than this app counts as a Quest 3. */
        fun of(context: Context): Headset? =
            if (context.packageManager.hasSystemFeature(VR_FEATURE)) named(Build.DEVICE) ?: QUEST_3 else null

        fun named(device: String): Headset? = entries.firstOrNull { it.device == device }
    }
}
