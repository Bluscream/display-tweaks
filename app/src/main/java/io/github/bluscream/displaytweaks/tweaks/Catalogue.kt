package io.github.bluscream.displaytweaks.tweaks

import androidx.annotation.StringRes
import io.github.bluscream.displaytweaks.R
import io.github.bluscream.displaytweaks.settings.SettingKey

/** A system setting with a fixed set of values. [default] is what Android assumes while the key is missing. */
sealed interface Tweak {
    val label: Int
    val keys: List<SettingKey>
    val default: String
}

data class Toggle(
    @param:StringRes override val label: Int,
    val key: SettingKey,
    override val default: String,
    val on: String = "1",
    val off: String = "0",
) : Tweak {
    override val keys get() = listOf(key)
}

/** [options] maps the text on the button to the stored value. All [keys] get the same value. */
data class Choice(
    @param:StringRes override val label: Int,
    override val keys: List<SettingKey>,
    override val default: String,
    val options: List<Pair<String, String>>,
) : Tweak

private fun global(name: String) = SettingKey("global", name)
private fun secure(name: String) = SettingKey("secure", name)
private fun system(name: String) = SettingKey("system", name)

val PRIVACY_TWEAKS: List<Tweak> = listOf(
    Toggle(R.string.tweak_private_notifications, secure("lock_screen_allow_private_notifications"), "1"),
    Toggle(R.string.tweak_clipboard, secure("clipboard_show_access_notifications"), "1"),
    Toggle(R.string.tweak_wifi_scan, global("wifi_scan_always_enabled"), "0"),
    Toggle(R.string.tweak_ble_scan, global("ble_scan_always_enabled"), "0"),
)

val TWEAKS: List<Tweak> = listOf(
    Choice(
        R.string.tweak_animations,
        listOf(global("window_animation_scale"), global("transition_animation_scale"), global("animator_duration_scale")),
        "1", listOf("Off" to "0", "0.5×" to "0.5", "1×" to "1", "1.5×" to "1.5", "2×" to "2"),
    ),
    Choice(
        R.string.tweak_timeout, listOf(system("screen_off_timeout")), "60000",
        listOf(
            "30 s" to "30000", "1 min" to "60000", "5 min" to "300000", "10 min" to "600000", "30 min" to "1800000",
            // Android has no "never". This is the longest it can store, almost 25 days without a touch.
            "Infinite" to Int.MAX_VALUE.toString(),
        ),
    ),
    Choice(
        R.string.tweak_font, listOf(system("font_scale")), "1.0",
        listOf("85%" to "0.85", "100%" to "1.0", "115%" to "1.15", "130%" to "1.3", "150%" to "1.5"),
    ),
    Choice(
        R.string.tweak_long_press, listOf(secure("long_press_timeout")), "400",
        listOf("0.25 s" to "250", "0.4 s" to "400", "1 s" to "1000", "1.5 s" to "1500"),
    ),
    // 15 is every kind of charger at once.
    Toggle(R.string.tweak_stay_on, global("stay_on_while_plugged_in"), "0", on = "15"),
    Toggle(R.string.tweak_heads_up, global("heads_up_notifications_enabled"), "1"),
    Toggle(R.string.tweak_charging_sound, secure("charging_sounds_enabled"), "1"),
    Toggle(R.string.tweak_charging_vibration, secure("charging_vibration_enabled"), "1"),
    Toggle(R.string.tweak_blur, global("disable_window_blurs"), "0", on = "0", off = "1"),
    Toggle(R.string.tweak_resizable, global("force_resizable_activities"), "0"),
    Toggle(R.string.tweak_freeform, global("enable_freeform_support"), "0"),
    Toggle(
        R.string.tweak_phantom, global("settings_enable_monitor_phantom_procs"), "true", on = "true", off = "false",
    ),
    Toggle(R.string.tweak_show_touches, system("show_touches"), "0"),
    Toggle(R.string.tweak_pointer, system("pointer_location"), "0"),
)

/** Settings that could cut off adb, and with it the way back. No tweak may touch them. */
val FORBIDDEN_KEYS = setOf(
    "adb_enabled", "adb_wifi_enabled", "development_settings_enabled", "enabled_accessibility_services",
    "accessibility_enabled", "wifi_on", "airplane_mode_on", "device_provisioned", "user_setup_complete",
)
