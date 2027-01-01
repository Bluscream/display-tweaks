package io.github.bluscream.displaytweaks.tweaks

import androidx.annotation.StringRes
import io.github.bluscream.displaytweaks.R
import io.github.bluscream.displaytweaks.settings.SettingKey

/** A system setting with a fixed set of values. [default] is what Android assumes while the key is missing. */
sealed interface Tweak {
    val label: Int
    val keys: List<SettingKey>
    val default: String

    /** What to store for [value]. */
    fun writes(value: String): Map<SettingKey, String> = keys.associateWith { value }

    /** The value among everything that is [stored]. */
    fun read(stored: Map<SettingKey, String>): String = stored[keys.first()] ?: default
}

/** [inverse] is a second key for the same thing on other Android versions, where 1 means off. */
data class Toggle(
    @param:StringRes override val label: Int,
    val key: SettingKey,
    override val default: String,
    val on: String = "1",
    val off: String = "0",
    val inverse: SettingKey? = null,
) : Tweak {
    override val keys get() = listOfNotNull(key, inverse)

    override fun writes(value: String) =
        mapOf(key to value) + listOfNotNull(inverse).associateWith { if (value == on) "0" else "1" }
}

/** [options] maps the text on the button to the stored value. All [keys] get the same value. */
data class Choice(
    @param:StringRes override val label: Int,
    override val keys: List<SettingKey>,
    override val default: String,
    val options: List<Pair<String, String>>,
) : Tweak

/** Like [Choice], but every key gets its own value: a stored value is one per key, joined by commas. */
data class Combination(
    @param:StringRes override val label: Int,
    override val keys: List<SettingKey>,
    val options: List<Pair<String, String>>,
) : Tweak {
    /** Nothing set. */
    override val default = keys.joinToString(",") { "" }

    override fun writes(value: String) = keys.zip(value.split(',')).toMap()

    override fun read(stored: Map<SettingKey, String>) = keys.joinToString(",") { stored[it].orEmpty() }
}

/**
 * Any number of [options] at once, stored as a list with commas. [options] maps the text on the button to the entry.
 * Entries that were stored elsewhere and have no button are kept.
 */
data class Several(
    @param:StringRes override val label: Int,
    val key: SettingKey,
    override val default: String,
    val options: List<Pair<String, String>>,
) : Tweak {
    override val keys get() = listOf(key)

    fun entries(value: String): List<String> = value.split(',').map { it.trim() }.filter { it.isNotEmpty() }

    /** [value] with [entry] added, or removed if it was there. */
    fun switched(value: String, entry: String): String =
        entries(value).let { if (entry in it) it - entry else it + entry }.joinToString(",")
}

private fun global(name: String) = SettingKey("global", name)
private fun secure(name: String) = SettingKey("secure", name)
private fun system(name: String) = SettingKey("system", name)

val PRIVACY_TWEAKS: List<Tweak> = listOf(
    Toggle(R.string.tweak_private_notifications, secure("lock_screen_allow_private_notifications"), "1"),
    Toggle(R.string.tweak_clipboard, secure("clipboard_show_access_notifications"), "1"),
    Toggle(R.string.tweak_wifi_scan, global("wifi_scan_always_enabled"), "0"),
    Toggle(R.string.tweak_ble_scan, global("ble_scan_always_enabled"), "0"),
)

/** 2 means that Android is steered with gestures instead of buttons. */
val NAVIGATION_MODE = secure("navigation_mode")
const val GESTURES = "2"

private fun backEdge(@StringRes label: Int, side: String) = Choice(
    label, listOf(secure("back_gesture_inset_scale_$side")), "1",
    listOf("Off" to "0", "Narrow" to "0.5", "Normal" to "1", "Wide" to "1.5"),
)

/** Does nothing with navigation buttons, so it is only shown with gestures. */
val GESTURE_TWEAKS: List<Tweak> = listOf(
    backEdge(R.string.tweak_back_left, "left"),
    backEdge(R.string.tweak_back_right, "right"),
)

private val SCREEN_TWEAKS = listOf(
    Choice(
        R.string.tweak_timeout, listOf(system("screen_off_timeout")), "60000",
        listOf(
            "30 s" to "30000", "1 min" to "60000", "5 min" to "300000", "10 min" to "600000", "30 min" to "1800000",
            // Android has no "never". This is the longest it can store, almost 25 days without a touch.
            "Infinite" to Int.MAX_VALUE.toString(),
        ),
    ),
    // 15 is every kind of charger at once.
    Toggle(R.string.tweak_stay_on, global("stay_on_while_plugged_in"), "0", on = "15"),
    Choice(
        R.string.tweak_lock_delay, listOf(secure("lock_screen_lock_after_timeout")), "5000",
        listOf("At once" to "0", "5 s" to "5000", "1 min" to "60000", "5 min" to "300000", "30 min" to "1800000"),
    ),
    Choice(
        R.string.tweak_font, listOf(system("font_scale")), "1.0",
        listOf("85%" to "0.85", "100%" to "1.0", "115%" to "1.15", "130%" to "1.3", "150%" to "1.5"),
    ),
    Choice(
        R.string.tweak_animations,
        listOf(global("window_animation_scale"), global("transition_animation_scale"), global("animator_duration_scale")),
        "1", listOf("Off" to "0", "0.5×" to "0.5", "1×" to "1", "1.5×" to "1.5", "2×" to "2"),
    ),
    Toggle(R.string.tweak_seconds, secure("clock_seconds"), "0"),
    // What Android hides by itself while the key is missing.
    Several(
        R.string.tweak_icons, secure("icon_blacklist"), "rotate,headset",
        listOf(
            "Rotation" to "rotate", "Headset" to "headset", "Volume" to "volume", "Alarm" to "alarm_clock",
            "Bluetooth" to "bluetooth", "NFC" to "nfc", "VPN" to "vpn", "Location" to "location", "Cast" to "cast",
            "Hotspot" to "hotspot", "Do not disturb" to "zen", "Wi-Fi" to "wifi", "Mobile" to "mobile",
        ),
    ),
    Toggle(R.string.tweak_blur, global("disable_window_blurs"), "0", on = "0", off = "1"),
)

private val TOUCH_TWEAKS = listOf(
    Choice(
        R.string.tweak_long_press, listOf(secure("long_press_timeout")), "400",
        listOf("0.25 s" to "250", "0.4 s" to "400", "1 s" to "1000", "1.5 s" to "1500"),
    ),
    // Android 17 ignores the older, inverse key.
    Toggle(
        R.string.tweak_double_power, secure("double_tap_power_button_gesture_enabled"), "1",
        inverse = secure("camera_double_tap_power_gesture_disabled"),
    ),
)

private val NOTIFICATION_TWEAKS = listOf(
    Toggle(R.string.tweak_heads_up, global("heads_up_notifications_enabled"), "1"),
    Choice(
        R.string.tweak_snooze, listOf(global("heads_up_snooze_length_ms")), "60000",
        listOf("Off" to "0", "1 min" to "60000", "5 min" to "300000", "15 min" to "900000"),
    ),
)

private val SOUND_TWEAKS = listOf(
    Toggle(R.string.tweak_mono, system("master_mono"), "0"),
    Choice(
        R.string.tweak_balance, listOf(system("master_balance")), "0.0",
        listOf("Left" to "-1.0", "More left" to "-0.5", "Centre" to "0.0", "More right" to "0.5", "Right" to "1.0"),
    ),
    Toggle(R.string.tweak_charging_sound, secure("charging_sounds_enabled"), "1"),
    Toggle(R.string.tweak_charging_vibration, secure("charging_vibration_enabled"), "1"),
)

private val POWER_TWEAKS = listOf(
    Choice(
        R.string.tweak_saver_level, listOf(global("low_power_trigger_level")), "0",
        listOf("Never" to "0", "10%" to "10", "15%" to "15", "20%" to "20", "30%" to "30"),
    ),
    Choice(
        R.string.tweak_saver_limits, listOf(global("battery_saver_constants")), "",
        listOf(
            "Everything" to "",
            "Not animations and vibration" to "disable_animation=false,disable_vibration=false",
            "Also not the colours" to "disable_animation=false,disable_vibration=false,enable_night_mode=false",
        ),
    ),
    Choice(
        R.string.tweak_airplane, listOf(global("airplane_mode_radios")), ALL_RADIOS,
        listOf(
            "Everything" to ALL_RADIOS,
            "Not Bluetooth" to "cell,uwb,wifi,wimax",
            "Not Wi-Fi and Bluetooth" to "cell,uwb,wimax",
        ),
    ),
)

private const val ALL_RADIOS = "cell,bluetooth,uwb,wifi,wimax"

private val APP_TWEAKS = listOf(
    Toggle(R.string.tweak_resizable, global("force_resizable_activities"), "0"),
    Toggle(R.string.tweak_freeform, global("enable_freeform_support"), "0"),
    Toggle(
        R.string.tweak_phantom, global("settings_enable_monitor_phantom_procs"), "true", on = "true", off = "false",
    ),
)

/** The sections of the Tweaks page. Kept short: only what affects every app and is hard to reach elsewhere. */
val TWEAK_SECTIONS: List<Pair<Int, List<Tweak>>> = listOf(
    R.string.tweaks_screen to SCREEN_TWEAKS,
    R.string.tweaks_touch to TOUCH_TWEAKS,
    R.string.tweaks_notifications to NOTIFICATION_TWEAKS,
    R.string.tweaks_sound to SOUND_TWEAKS,
    R.string.tweaks_power to POWER_TWEAKS,
    R.string.tweaks_apps to APP_TWEAKS,
)

val TWEAKS: List<Tweak> = TWEAK_SECTIONS.flatMap { it.second } + GESTURE_TWEAKS

/** Settings that could cut off adb, and with it the way back. No tweak may touch them. */
val FORBIDDEN_KEYS = setOf(
    "adb_enabled", "adb_wifi_enabled", "development_settings_enabled", "enabled_accessibility_services",
    "accessibility_enabled", "wifi_on", "airplane_mode_on", "device_provisioned", "user_setup_complete",
)
