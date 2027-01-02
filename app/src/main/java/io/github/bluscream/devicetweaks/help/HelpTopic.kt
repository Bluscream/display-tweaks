package io.github.bluscream.devicetweaks.help

/** The chapters that cards lead to. A test checks that each of them exists. */
enum class HelpTopic(page: String, title: String? = null) {
    ACCESS("access"),
    SIZE("display", "Resolution, density and refresh rate"),
    ROTATION("display", "Rotation"),
    PICTURE("display", "Size of the picture"),
    BRIGHTNESS("display", "Brightness"),
    COLORS("display", "Colours"),
    FILTER("display", "Colour filter"),
    NIGHT_LIGHT("display", "Night light"),
    CORRECTION("display", "Colour correction"),
    NIGHT_MODE("display", "Night mode"),
    TOUCH_LOCK("touch-lock", "Lock touches"),
    QUICK_BLOCKS("privacy", "Quick blocks"),
    STRICT_BLOCKS("privacy", "Strict blocks"),
    MORE_PRIVACY("privacy", "More privacy"),
    ADB("adb"),
    SCREEN("tweaks", "Screen"),
    TOUCH("tweaks", "Touch and gestures"),
    NOTIFICATIONS("tweaks", "Notifications"),
    POWER("tweaks", "Power and radios"),
    WINDOWS("tweaks", "Apps"),
    POWER_MENU("tweaks", "Power menu"),
    VOLUME("audio", "Beyond the volume"),
    FREEZING("apps", "Freezing and shortcuts"),
    ONE_APP("apps", "Settings for this app"),
    UNDO("safety", "Restore everything"),
    PANIC("safety", "Panic"),
    FILE("safety", "Settings as a file"),
    AUTOMATION("automation", "Broadcasts"),
    DIALOGS("home-assistant", "Windows from other devices"),
    MQTT("home-assistant", "As a device, through MQTT"),
    NETWORK("api"),
    HEADSET("vr", "Headset"),
    VR_PICTURE("vr", "Picture"),
    VR_SPEED("vr", "Performance"),
    VR_RECORDING("vr", "Recording"),
    VR_FIRMWARE("vr", "Firmware"),
    VR_SHORTCUTS("vr", "Hidden settings"),
    ;

    val target = page + title?.let { "#" + anchorOf(it) }.orEmpty()
}

/** As GitHub and its websites name a heading in an address. */
fun anchorOf(title: String): String = title.lowercase().filter { it.isLetterOrDigit() || it == ' ' || it == '-' }.replace(' ', '-')
