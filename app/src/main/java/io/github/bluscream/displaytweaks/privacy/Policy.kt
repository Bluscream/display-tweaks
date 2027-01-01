package io.github.bluscream.displaytweaks.privacy

import android.os.Build
import androidx.annotation.StringRes
import io.github.bluscream.displaytweaks.R

/**
 * What a device owner can forbid. Unlike Android's own switches, no app and no quick setting can lift these.
 * [restriction] is Android's user restriction, or null where it has a separate call.
 */
enum class Policy(
    @param:StringRes val label: Int,
    val restriction: String?,
    val minSdk: Int = Build.VERSION_CODES.S,
    /** The others are only offered in Home Assistant. */
    val inApp: Boolean = true,
) {
    CAMERA(R.string.policy_camera, null),
    MICROPHONE(R.string.policy_microphone, "no_unmute_microphone"),
    LOCATION(R.string.policy_location, "no_share_location"),
    SCREENSHOTS(R.string.policy_screenshots, null),
    BLUETOOTH(R.string.policy_bluetooth, "no_bluetooth"),
    NFC(R.string.policy_nfc, "no_near_field_communication_radio", Build.VERSION_CODES.VANILLA_ICE_CREAM),
    USB_FILES(R.string.policy_usb, "no_usb_file_transfer"),
    CONTENT_CAPTURE(R.string.policy_content, "no_content_capture"),
    SOUND(R.string.policy_sound, "no_adjust_volume", inApp = false),

    /** Android only tells since version 14 whether it is on. */
    STATUS_BAR(R.string.policy_status_bar, null, Build.VERSION_CODES.UPSIDE_DOWN_CAKE, inApp = false),
    ;

    companion object {
        val supported get() = entries.filter { Build.VERSION.SDK_INT >= it.minSdk }
    }
}

/** Restrictions that could lock the owner out of adb, the network or their own apps. Never used. */
val FORBIDDEN_RESTRICTIONS = setOf(
    "no_debugging_features", "no_safe_boot", "no_factory_reset", "no_config_wifi", "no_change_wifi_state",
    "no_config_vpn", "no_config_mobile_networks", "no_control_apps", "no_install_apps", "no_uninstall_apps",
    "no_config_credentials", "no_config_date_time",
)
