package io.github.bluscream.devicetweaks.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.bluscream.devicetweaks.R
import io.github.bluscream.devicetweaks.color.ColorAdjustment
import io.github.bluscream.devicetweaks.color.SaturationMethod
import io.github.bluscream.devicetweaks.color.currentSaturation
import io.github.bluscream.devicetweaks.color.saturationMethod
import io.github.bluscream.devicetweaks.light.BRIGHTNESS_PRESETS
import io.github.bluscream.devicetweaks.light.COOLEST_KELVIN
import io.github.bluscream.devicetweaks.light.ChipColor
import io.github.bluscream.devicetweaks.light.ChipPreset
import io.github.bluscream.devicetweaks.light.ColorCorrection
import io.github.bluscream.devicetweaks.light.DEFAULT_BRIGHTNESS
import io.github.bluscream.devicetweaks.light.DEFAULT_EXTRA_DIM
import io.github.bluscream.devicetweaks.light.DEFAULT_KELVIN
import io.github.bluscream.devicetweaks.light.LightKeys
import io.github.bluscream.devicetweaks.light.LightState
import io.github.bluscream.devicetweaks.light.WARMEST_KELVIN
import io.github.bluscream.devicetweaks.light.brightnessSetting
import io.github.bluscream.devicetweaks.light.currentPreset
import io.github.bluscream.devicetweaks.overlay.Effects
import io.github.bluscream.devicetweaks.overlay.EffectsService
import io.github.bluscream.devicetweaks.overlay.MAX_DARK_PERCENT
import io.github.bluscream.devicetweaks.overlay.MAX_FILTER_PERCENT
import io.github.bluscream.devicetweaks.overlay.MAX_HUE
import io.github.bluscream.devicetweaks.overlay.MAX_WHITE_PERCENT
import io.github.bluscream.devicetweaks.overlay.hueColor
import io.github.bluscream.devicetweaks.safety.Guard
import kotlin.math.roundToInt

@Composable
fun LightPage(state: UiState, effects: Effects, serviceRunning: Boolean, model: MainViewModel, onOpenAccess: () -> Unit) {
    val access = state.access
    // Without a shell the real values can't be read, so the grey controls show what Android starts with.
    val light = state.light ?: UNREAD
    AccessHint(access, usesRoot = true, onOpenAccess)
    Section(stringResource(R.string.brightness)) {
        Needs(Right.SHELL, access) { Brightness(light, effects, access.hasRoot || serviceRunning, model) }
        Part(stringResource(R.string.darker))
        Needs(Right.SHELL, access) { ExtraDim(light, model) }
        DarkOverlay(effects, serviceRunning, model)
        Part(stringResource(R.string.brighter))
        Needs(Right.ROOT, access) { Boost(effects, model) }
        WhiteOverlay(effects, serviceRunning, model)
        ServiceHint(serviceRunning)
    }
    if (access.couldHave(Right.SHELL)) {
        Section(stringResource(R.string.colors)) {
            Needs(Right.SHELL, access) {
                light.chipColor?.let { ChipColors(it, access.hasRoot, model) }
                if (!access.hasRoot) Saturation(light, effects, serviceRunning, model)
            }
            Needs(Right.ROOT, access) { Colors(effects.color, access.hasRoot, model) }
        }
    }
    ColorFilter(effects, serviceRunning, model)
    Needs(Right.SHELL, access) { SystemColors(light, model) }
}

private val UNREAD = LightState(
    DEFAULT_BRIGHTNESS, auto = false, extraDim = false, DEFAULT_EXTRA_DIM, nightLight = false, DEFAULT_KELVIN, inverted = false, ColorCorrection.OFF,
)

@Composable
private fun percentLabel(@StringRes text: Int): @Composable (Float) -> String =
    { stringResource(text, it.roundToInt()) }

@Composable
private fun Brightness(
    light: LightState,
    effects: Effects,
    canBoost: Boolean,
    model: MainViewModel,
) {
    SwitchRow(stringResource(R.string.brightness_auto), light.auto) { on ->
        model.changeLight(Guard.BRIGHTNESS, { copy(auto = on) }) { set(LightKeys.AUTO_BRIGHTNESS, on) }
    }
    LabelledSlider(
        label = { stringResource(R.string.percent, (it * 100).roundToInt()) },
        value = light.brightness,
        range = 0f..1f,
        default = DEFAULT_BRIGHTNESS,
        onDone = { to -> model.changeLight(Guard.BRIGHTNESS, { copy(brightness = to) }) { set(LightKeys.BRIGHTNESS, brightnessSetting(to)) } },
    )
    val current = currentPreset(light, effects)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        BRIGHTNESS_PRESETS.forEach { preset ->
            FilterChip(
                selected = preset == current,
                onClick = { model.setBrightnessPreset(preset) },
                enabled = LocalMayChange.current && (preset <= 100 || canBoost),
                label = { Text(stringResource(R.string.percent, preset)) },
            )
        }
    }
    Text(stringResource(R.string.presets_hint), style = MaterialTheme.typography.bodySmall)
}

@Composable
private fun ExtraDim(light: LightState, model: MainViewModel) {
    SwitchRow(stringResource(R.string.extra_dim), light.extraDim) { on ->
        model.changeLight(Guard.EXTRA_DIM, { copy(extraDim = on) }) { set(LightKeys.EXTRA_DIM, on) }
    }
    LabelledSlider(
        percentLabel(R.string.intensity), light.extraDimLevel.toFloat(), 0f..100f, DEFAULT_EXTRA_DIM.toFloat(), enabled = light.extraDim,
        onDone = { to ->
            val level = to.roundToInt()
            model.changeLight(Guard.EXTRA_DIM, { copy(extraDimLevel = level) }) { set(LightKeys.EXTRA_DIM_LEVEL, level) }
        },
    )
}

@Composable
private fun DarkOverlay(effects: Effects, serviceRunning: Boolean, model: MainViewModel) = LabelledSlider(
    percentLabel(R.string.dark_overlay), effects.darkPercent.toFloat(), 0f..MAX_DARK_PERCENT.toFloat(), default = 0f,
    enabled = serviceRunning,
    onDrag = { model.previewTint { copy(darkPercent = it.roundToInt(), whitePercent = 0) } },
    onDone = { model.setTint { copy(darkPercent = it.roundToInt(), whitePercent = 0) } },
)

@Composable
private fun Boost(effects: Effects, model: MainViewModel) {
    ColorSlider(R.string.gain, effects.color.gain, 1f..2f, enabled = true) { model.changeColor { copy(gain = it) } }
    Text(stringResource(R.string.gain_hint), style = MaterialTheme.typography.bodySmall)
}

@Composable
private fun WhiteOverlay(effects: Effects, serviceRunning: Boolean, model: MainViewModel) {
    LabelledSlider(
        percentLabel(R.string.white_overlay), effects.whitePercent.toFloat(), 0f..MAX_WHITE_PERCENT.toFloat(), default = 0f,
        enabled = serviceRunning,
        onDrag = { model.previewTint { copy(whitePercent = it.roundToInt(), darkPercent = 0) } },
        onDone = { model.setTint { copy(whitePercent = it.roundToInt(), darkPercent = 0) } },
    )
    Text(stringResource(R.string.white_hint), style = MaterialTheme.typography.bodySmall)
}

/** Where the usual filters lie on the colour wheel. */
private val FILTER_HUES = listOf(
    R.string.filter_red to 0, R.string.filter_orange to 30, R.string.filter_yellow to 55, R.string.filter_green to 120,
    R.string.filter_blue to 220, R.string.filter_purple to 280, R.string.filter_pink to 330,
)

@Composable
private fun ColorFilter(effects: Effects, serviceRunning: Boolean, model: MainViewModel) = Section(stringResource(R.string.filter)) {
    LabelledSlider(
        percentLabel(R.string.intensity), effects.filterPercent.toFloat(), 0f..MAX_FILTER_PERCENT.toFloat(), default = 0f, enabled = serviceRunning,
        onDrag = { model.previewTint { copy(filterPercent = it.roundToInt()) } },
        onDone = { model.setTint { copy(filterPercent = it.roundToInt()) } },
    )
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FILTER_HUES.forEach { (name, hue) ->
            FilterChip(
                effects.filterHue == hue, onClick = { model.setTint { copy(filterHue = hue) } }, enabled = serviceRunning,
                label = { Text(stringResource(name)) }, leadingIcon = { Swatch(hue) },
            )
        }
    }
    LabelledSlider(
        label = { stringResource(R.string.filter_hue, it.roundToInt()) },
        value = effects.filterHue.toFloat(), range = 0f..MAX_HUE.toFloat(), default = 0f, enabled = serviceRunning,
        onDrag = { model.previewTint { copy(filterHue = it.roundToInt()) } },
        onDone = { model.setTint { copy(filterHue = it.roundToInt()) } },
    )
    Text(stringResource(R.string.filter_hint), style = MaterialTheme.typography.bodySmall)
    ServiceHint(serviceRunning)
}

@Composable
private fun Swatch(hue: Int) {
    val (red, green, blue) = hueColor(hue)
    Box(Modifier.size(16.dp).background(Color(red, green, blue), CircleShape))
}

@Composable
fun ServiceHint(serviceRunning: Boolean) {
    if (!serviceRunning) Text(stringResource(R.string.service_needed), color = MaterialTheme.colorScheme.error)
}

/** Shows a factor as a percentage and applies it when the finger lifts, because each change runs commands. */
@Composable
private fun ColorSlider(
    @StringRes label: Int,
    factor: Float,
    range: ClosedFloatingPointRange<Float>,
    enabled: Boolean,
    onDone: (Float) -> Unit,
) = LabelledSlider(
    label = { stringResource(label, (it * 100).roundToInt()) },
    value = factor,
    range = range,
    default = 1f,
    enabled = enabled,
    onDone = { onDone((it * 100).roundToInt() / 100f) },
)

@Composable
private fun Colors(color: ColorAdjustment, hasRoot: Boolean, model: MainViewModel) {
    if (hasRoot) {
        ColorSlider(R.string.saturation, color.saturation, 0f..2f, enabled = true) { model.changeColor { copy(saturation = it) } }
    }
    ColorSlider(R.string.contrast, color.contrast, 0.5f..1.5f, enabled = true) { model.changeColor { copy(contrast = it) } }
    ColorSlider(R.string.red, color.red, 0.2f..1.5f, enabled = true) { model.changeColor { copy(red = it) } }
    ColorSlider(R.string.green, color.green, 0.2f..1.5f, enabled = true) { model.changeColor { copy(green = it) } }
    ColorSlider(R.string.blue, color.blue, 0.2f..1.5f, enabled = true) { model.changeColor { copy(blue = it) } }
    OutlinedButton(onClick = { model.changeColor { ColorAdjustment() } }, enabled = LocalMayChange.current && color != ColorAdjustment()) {
        Text(stringResource(R.string.reset_colors))
    }
}

private val ChipPreset.label
    @StringRes get() = when (this) {
        ChipPreset.MUTED -> R.string.chip_muted
        ChipPreset.NORMAL -> R.string.chip_normal
        ChipPreset.VIVID -> R.string.chip_vivid
    }

@Composable
private fun ChipColors(color: ChipColor, hasRoot: Boolean, model: MainViewModel) {
    Text(stringResource(R.string.chip_colors))
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        ChipPreset.entries.forEach { preset ->
            FilterChip(
                selected = color.preset == preset,
                enabled = LocalMayChange.current,
                onClick = {
                    // Without root the slider below has to follow, and the mirror has to go.
                    if (hasRoot) model.changeLight { set(LightKeys.CHIP_COLOR, preset.value) } else model.setSaturation(preset.saturation)
                },
                label = { Text(stringResource(preset.label)) },
            )
        }
    }
    Text(stringResource(R.string.chip_hint), style = MaterialTheme.typography.bodySmall)
}

private val SaturationMethod.label
    @StringRes get() = when (this) {
        SaturationMethod.NONE -> R.string.saturation_normal
        SaturationMethod.CHIP -> R.string.saturation_chip
        SaturationMethod.GRAYSCALE -> R.string.saturation_gray
        SaturationMethod.MIRROR -> R.string.saturation_mirror
    }

/** For devices without root. */
@Composable
private fun Saturation(light: LightState, effects: Effects, serviceRunning: Boolean, model: MainViewModel) {
    val status by EffectsService.status.collectAsStateWithLifecycle()
    val saturation = currentSaturation(light, effects)
    ColorSlider(R.string.saturation, saturation, 0f..2f, serviceRunning, model::setSaturation)
    val method = saturationMethod(saturation, light.chipColor != null)
    Text(stringResource(method.label), style = MaterialTheme.typography.bodySmall)
    status.mirrorError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
    ServiceHint(serviceRunning)
}

private val ColorCorrection.label
    @StringRes get() = when (this) {
        ColorCorrection.OFF -> R.string.correction_off
        ColorCorrection.GRAYSCALE -> R.string.correction_gray
        ColorCorrection.PROTANOMALY -> R.string.correction_red_green
        ColorCorrection.DEUTERANOMALY -> R.string.correction_green_red
        ColorCorrection.TRITANOMALY -> R.string.correction_blue_yellow
    }

@Composable
private fun SystemColors(light: LightState, model: MainViewModel) {
    Section(stringResource(R.string.night_light)) {
        SwitchRow(stringResource(R.string.night_light), light.nightLight) {
            model.changeLight { set(LightKeys.NIGHT_LIGHT, it) }
        }
        LabelledSlider(
            label = percentLabel(R.string.warmth),
            value = light.nightLightKelvin.toFloat(),
            range = WARMEST_KELVIN.toFloat()..COOLEST_KELVIN.toFloat(),
            default = DEFAULT_KELVIN.toFloat(),
            enabled = light.nightLight,
            onDone = { model.changeLight { set(LightKeys.NIGHT_LIGHT_KELVIN, it.roundToInt()) } },
        )
    }
    Section(stringResource(R.string.correction)) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ColorCorrection.entries.forEach { correction ->
                FilterChip(
                    selected = light.correction == correction,
                    enabled = LocalMayChange.current,
                    onClick = { model.changeLight { setCorrection(correction) } },
                    label = { Text(stringResource(correction.label)) },
                )
            }
        }
        SwitchRow(stringResource(R.string.invert), light.inverted, onChange = model::setInverted)
    }
}
