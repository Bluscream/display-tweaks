package io.github.bluscream.devicetweaks.mqtt

import android.content.Context
import androidx.annotation.StringRes
import io.github.bluscream.devicetweaks.R
import io.github.bluscream.devicetweaks.automation.Command
import io.github.bluscream.devicetweaks.automation.CommandRunner
import io.github.bluscream.devicetweaks.color.currentSaturation
import io.github.bluscream.devicetweaks.display.Rotation
import io.github.bluscream.devicetweaks.display.RotationController
import io.github.bluscream.devicetweaks.light.COOLEST_KELVIN
import io.github.bluscream.devicetweaks.light.ColorCorrection
import io.github.bluscream.devicetweaks.light.Flashlight
import io.github.bluscream.devicetweaks.light.Lamp
import io.github.bluscream.devicetweaks.light.LightController
import io.github.bluscream.devicetweaks.light.LightKeys
import io.github.bluscream.devicetweaks.light.LightState
import io.github.bluscream.devicetweaks.light.NotificationLed
import io.github.bluscream.devicetweaks.light.WARMEST_KELVIN
import io.github.bluscream.devicetweaks.night.NightMode
import io.github.bluscream.devicetweaks.overlay.Effects
import io.github.bluscream.devicetweaks.overlay.EffectsStore
import io.github.bluscream.devicetweaks.overlay.MAX_DARK_PERCENT
import io.github.bluscream.devicetweaks.overlay.MAX_WHITE_PERCENT
import io.github.bluscream.devicetweaks.privacy.Policy
import io.github.bluscream.devicetweaks.privacy.PolicyController
import io.github.bluscream.devicetweaks.privacy.PrivacyController
import io.github.bluscream.devicetweaks.privacy.PrivacyState
import io.github.bluscream.devicetweaks.privilege.Privileges
import io.github.bluscream.devicetweaks.settings.SettingKey
import io.github.bluscream.devicetweaks.settings.SystemSettings
import io.github.bluscream.devicetweaks.tweaks.Choice
import io.github.bluscream.devicetweaks.tweaks.Combination
import io.github.bluscream.devicetweaks.tweaks.PRIVACY_TWEAKS
import io.github.bluscream.devicetweaks.tweaks.Several
import io.github.bluscream.devicetweaks.tweaks.TWEAKS
import io.github.bluscream.devicetweaks.tweaks.Toggle
import io.github.bluscream.devicetweaks.tweaks.Tweak
import io.github.bluscream.devicetweaks.vr.BOUNDARY
import io.github.bluscream.devicetweaks.vr.PROPERTY
import io.github.bluscream.devicetweaks.vr.VR_SETTING_KEYS
import io.github.bluscream.devicetweaks.vr.VrController
import io.github.bluscream.devicetweaks.vr.VrState
import io.github.bluscream.devicetweaks.vr.vrSections
import kotlin.math.roundToInt

/** Everything the controls show, read in one go. A part is null while it can't be read. */
class Snapshot(
    val values: Map<SettingKey, String>?,
    val light: LightState?,
    val rotation: Rotation?,
    val privacy: PrivacyState?,
    val policies: Set<Policy>?,
    val vr: VrState?,
    val night: Boolean,
    val effects: Effects,
    val hasRoot: Boolean,
    val flashlight: Boolean?,
    val led: Lamp?,
)

private typealias Control = Entity<Snapshot>

/**
 * What Home Assistant can see and change. Left out on purpose: the screen size, which could make the device unusable
 * from afar, the answers to adb prompts, and Meta's updater, because allowing it can be final.
 */
class DeviceEntities(private val context: Context) {
    private val settings = SystemSettings(context)
    private val light = LightController(settings)
    private val rotation = RotationController(context, settings)
    private val privacy = PrivacyController(context)
    private val policies = PolicyController(context)
    private val night = NightMode.of(context)
    private val effects = EffectsStore.of(context)
    private val vr = VrController.of(context)
    private val runner = CommandRunner(context)
    private val flashlight = Flashlight.of(context)
    private val led = NotificationLed()
    private val headset = vr.read()?.headset
    private val tweaks = PRIVACY_TWEAKS + TWEAKS

    fun snapshot(): Snapshot {
        val hasShell = Privileges.active() != null
        val vrState = vr.read()
        val values = if (hasShell) settings.read(tweaks.flatMap { it.keys } + VR_SETTING_KEYS) else null
        return Snapshot(
            values = values?.plus(vrState?.properties.orEmpty()),
            light = if (hasShell) light.read() else null,
            rotation = if (hasShell) rotation.read() else null,
            privacy = if (hasShell) privacy.read() else null,
            policies = policies.read(),
            vr = vrState,
            night = night.state.value.active,
            effects = effects.effects.value,
            hasRoot = hasShell && Privileges.hasRoot(),
            flashlight = flashlight.isOn.value,
            led = led.read(),
        )
    }

    val all: List<Control> = blocks() + lights() + lamps() + overlays() + turning() + buttons() + RemoteControl(context).controls() +
        tweaks.flatMap(::controls) + vrControls()

    private fun text(@StringRes id: Int) = context.getString(id)

    private fun blocks(): List<Control> = listOf<Control>(
        Entity.switch("block_sensors", block(R.string.privacy_sensors), read = { it.privacy?.sensors }, write = privacy::setSensors),
        Entity.switch("block_camera", block(R.string.privacy_camera), read = { it.privacy?.camera }, write = privacy::setCamera),
        Entity.switch(
            "block_microphone", block(R.string.privacy_microphone), read = { it.privacy?.microphone }, write = privacy::setMicrophone,
        ),
        Entity.switch("block_location", block(R.string.privacy_location), read = { it.privacy?.location }, write = privacy::setLocation),
    ) + Policy.supported.map<Policy, Control> { policy ->
        Entity.switch(
            "policy_${policy.name.lowercase()}", context.getString(R.string.mqtt_policy, text(policy.label)),
            read = { state -> state.policies?.let { policy in it } }, write = { policies.set(policy, it) },
        )
    }

    private fun block(@StringRes what: Int) = context.getString(R.string.mqtt_block, text(what))

    private fun lights(): List<Control> = listOf(
        Entity.number("brightness", text(R.string.mqtt_brightness), 0..100, read = { it.light?.run { (brightness * 100).roundToInt() } }) {
            run(Command.BRIGHTNESS, "percent" to it)
        },
        Entity.switch("auto_brightness", text(R.string.mqtt_auto_brightness), read = { it.light?.auto }) {
            light.set(LightKeys.AUTO_BRIGHTNESS, it)
        },
        Entity.switch("extra_dim", text(R.string.mqtt_extra_dim), read = { it.light?.extraDim }) { light.set(LightKeys.EXTRA_DIM, it) },
        Entity.number("extra_dim_level", text(R.string.mqtt_extra_dim_level), 0..100, read = { it.light?.extraDimLevel }) {
            light.set(LightKeys.EXTRA_DIM_LEVEL, it)
        },
        Entity.switch("night_light", text(R.string.mqtt_night_light), read = { it.light?.nightLight }) {
            light.set(LightKeys.NIGHT_LIGHT, it)
        },
        Entity.number(
            "night_light_kelvin", text(R.string.mqtt_night_light_kelvin), WARMEST_KELVIN..COOLEST_KELVIN, "K",
            read = { it.light?.nightLightKelvin },
        ) { light.set(LightKeys.NIGHT_LIGHT_KELVIN, it) },
        Entity.switch("inverted", text(R.string.mqtt_inverted), read = { it.light?.inverted }) { light.set(LightKeys.INVERSION, it) },
        Entity.select(
            "color_correction", text(R.string.mqtt_correction),
            ColorCorrection.entries.map { it.name.lowercase().replaceFirstChar(Char::uppercase) to it.name },
            read = { it.light?.correction?.name },
        ) { light.setCorrection(ColorCorrection.valueOf(it)) },
        Entity.switch("night_mode", text(R.string.night_mode), read = { it.night }) { on -> night.set(on).joinToString("\n").ifEmpty { null } },
    )

    /** Only what the device has. */
    private fun lamps(): List<Control> = listOfNotNull<Control>(
        if (flashlight.exists) Entity.light("flashlight", text(R.string.mqtt_flashlight), read = { it.flashlight }, write = flashlight::set) else null,
        if (led.names != null) Entity.lamp("led", text(R.string.mqtt_led), led.isColored, read = { it.led }, write = led::set) else null,
    )

    private fun overlays(): List<Control> = listOf(
        Entity.number("dark_overlay", text(R.string.mqtt_dark), 0..MAX_DARK_PERCENT, read = { it.effects.darkPercent }) {
            run(Command.DARK_OVERLAY, "percent" to it)
        },
        Entity.number("white_overlay", text(R.string.mqtt_white), 0..MAX_WHITE_PERCENT, read = { it.effects.whitePercent }) {
            run(Command.WHITE_OVERLAY, "percent" to it)
        },
        color("saturation", R.string.mqtt_saturation, 0..200) { state ->
            if (state.hasRoot) state.effects.color.saturation else state.light?.let { currentSaturation(it, state.effects) }
        },
        // Without root, only the saturation can be changed.
        color("contrast", R.string.mqtt_contrast, 50..150) { state -> state.effects.color.contrast.takeIf { state.hasRoot } },
        color("boost", R.string.mqtt_boost, 100..200) { state -> state.effects.color.gain.takeIf { state.hasRoot } },
    )

    private fun color(name: String, @StringRes label: Int, range: IntRange, read: (Snapshot) -> Float?): Control =
        Entity.number(name, text(label), range, read = { state -> read(state)?.let { (it * 100).roundToInt() } }) {
            run(Command.COLORS, name to it)
        }

    private fun turning(): List<Control> = listOf(
        Entity.select(
            "rotation", text(R.string.rotation),
            listOf(text(R.string.rotation_auto) to AUTO) + Rotation.ANGLES.map { "$it°" to "$it" },
            read = { state -> state.rotation?.let { "${it.degrees ?: AUTO}" } },
        ) { angle -> rotation.set(rotation.read().copy(degrees = angle.toIntOrNull(), sensor = null)) },
        Entity.switch("rotation_ignore_apps", text(R.string.rotation_ignore), read = { it.rotation?.ignoringApps }) {
            rotation.set(rotation.read().copy(ignoringApps = it))
        },
    )

    private fun buttons(): List<Control> = listOf(
        Entity.button("panic", text(R.string.panic)) { run(Command.PANIC) },
        Entity.button("lock_touches", text(R.string.mqtt_lock)) { run(Command.LOCK_TOUCHES) },
        Entity.button("unlock_touches", text(R.string.mqtt_unlock)) { run(Command.UNLOCK_TOUCHES) },
        Entity.button("undo_display", text(R.string.mqtt_undo)) { run(Command.UNDO_DISPLAY) },
    )

    /** Whoever may use the broker may lift blocks one by one anyway, so a panic lifts them too. */
    private fun run(command: Command, vararg values: Pair<String, Int>): String? {
        val extras = values.toMap()
        return runner.run(command, liftPrivacy = true) { extras[it]?.toString() }.joinToString("\n").ifEmpty { null }
    }

    private fun controls(tweak: Tweak): List<Control> {
        val id = "${tweak.keys.first()}".lowercase().replace(Regex("[^a-z0-9]+"), "_")
        val name = text(tweak.label)
        fun read(state: Snapshot) = state.values?.let(tweak::read)
        fun write(value: String): String? {
            val (properties, rows) = tweak.writes(value).entries.partition { it.key.namespace == PROPERTY }
            if (properties.isNotEmpty()) return vr.write(properties.associate { it.key to it.value })
            return rows.firstNotNullOfOrNull { (key, text) -> settings.write(key, text) }
        }
        return when (tweak) {
            is Toggle -> listOf(
                Entity.switch(id, name, isConfig = true, read = { state -> read(state)?.let { it == tweak.on } }) {
                    write(if (it) tweak.on else tweak.off)
                },
            )
            is Choice -> listOf(Entity.select(id, name, tweak.options, isConfig = true, same = ::sameNumber, read = ::read, write = ::write))
            is Combination -> listOf(Entity.select(id, name, tweak.options, isConfig = true, read = ::read, write = ::write))
            is Several -> tweak.options.map<Pair<String, String>, Control> { (option, entry) ->
                Entity.switch(
                    "${id}_$entry", "$name: $option", isConfig = true, isRare = true,
                    read = { state -> read(state)?.let { entry in tweak.entries(it) } },
                ) { on ->
                    val stored = tweak.read(settings.read(tweak.keys))
                    if (entry in tweak.entries(stored) == on) null else write(tweak.switched(stored, entry))
                }
            }
        }
    }

    private fun vrControls(): List<Control> {
        if (headset == null) return emptyList()
        return (vrSections(headset).flatMap { it.second } + BOUNDARY).flatMap(::controls) + listOf<Control>(
            Entity.switch("vr_sensor_off", text(R.string.vr_sensor), read = { it.vr?.sensorOff }, write = vr::setSensor),
            Entity.number("vr_render", text(R.string.mqtt_vr_render), 50..150, read = { it.vr?.renderPercent }, write = vr::setRenderPercent),
            Entity.button("vr_sleep", text(R.string.vr_sleep), press = vr::sleepNow),
            Entity.button("vr_passthrough", text(R.string.vr_passthrough), press = vr::togglePassthrough),
            Entity.button("vr_menu", text(R.string.vr_menu), press = vr::toggleMenu),
            Entity.button("vr_windows", text(R.string.vr_windows), press = vr::toggleWindows),
            Entity.button("vr_stationary", text(R.string.vr_stationary)) { vr.forceBoundary(stationary = true) },
            Entity.button("vr_roomscale", text(R.string.vr_roomscale)) { vr.forceBoundary(stationary = false) },
        )
    }

    private companion object {
        const val AUTO = "auto"
    }
}

/** "1" and "1.0" are the same, but not every value is a number. */
private fun sameNumber(a: String, b: String) = a == b || a.toFloatOrNull().let { it != null && it == b.toFloatOrNull() }
