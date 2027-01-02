package io.github.bluscream.devicetweaks.ui

import android.content.Context
import android.util.DisplayMetrics
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import io.github.bluscream.devicetweaks.R
import io.github.bluscream.devicetweaks.display.DisplayState
import io.github.bluscream.devicetweaks.display.MIN_SMALLEST_WIDTH_DP
import io.github.bluscream.devicetweaks.display.Overridable
import io.github.bluscream.devicetweaks.display.Overrides
import io.github.bluscream.devicetweaks.display.ScreenSize
import io.github.bluscream.devicetweaks.display.rejectionReason
import io.github.bluscream.devicetweaks.display.smallestWidthDp
import io.github.bluscream.devicetweaks.night.NightState
import io.github.bluscream.devicetweaks.overlay.Effects
import io.github.bluscream.devicetweaks.overlay.EffectsService
import kotlin.math.roundToInt

private val SCALES = listOf(100, 85, 75, 67, 50)

enum class DisplayTab(@param:StringRes val title: Int) {
    SCREEN(R.string.tab_screen), LIGHT(R.string.page_light), NIGHT(R.string.night_mode)
}

@Composable
fun DisplayTabs(
    tab: DisplayTab,
    onTab: (DisplayTab) -> Unit,
    state: UiState,
    effects: Effects,
    night: NightState,
    service: EffectsService.Status,
    model: MainViewModel,
    onOpenAccess: () -> Unit,
) {
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
        DisplayTab.entries.forEachIndexed { index, entry ->
            SegmentedButton(
                selected = tab == entry,
                onClick = { onTab(entry) },
                shape = SegmentedButtonDefaults.itemShape(index, DisplayTab.entries.size),
                icon = {},
                label = { Text(stringResource(entry.title)) },
            )
        }
    }
    // Each tab has other cards, so the columns are worked out anew.
    key(tab) {
        CardGrid {
            when (tab) {
                DisplayTab.SCREEN -> DisplayPage(state, effects, service, model, onOpenAccess)
                DisplayTab.LIGHT -> LightPage(state, effects, service.running, model, onOpenAccess)
                DisplayTab.NIGHT -> {
                    AccessHint(state.access, usesRoot = true, onOpenAccess)
                    Needs(Right.SHELL, state.access) { NightSection(night, state.access, service.running, model) }
                }
            }
        }
    }
}

@Composable
private fun DisplayPage(
    state: UiState,
    effects: Effects,
    service: EffectsService.Status,
    model: MainViewModel,
    onOpenAccess: () -> Unit,
) {
    AccessHint(state.access, usesRoot = true, onOpenAccess)
    Section(stringResource(R.string.size)) {
        Needs(Right.SHELL, state.access) {
            val display = if (state.access.canRunCommands) state.display else displayWithoutShell(LocalContext.current)
            if (display == null) Text(stringResource(R.string.reading)) else SizeAndDensity(display, model)
        }
        RefreshRates()
    }
    Needs(Right.SHELL, state.access) {
        RotationSection(state.rotation, state.access.canRunCommands, service.running && state.vr == null, model)
    }
    val zooms = state.vr == null
    if (zooms || state.access.couldHave(Right.ROOT)) {
        Section(stringResource(R.string.picture)) {
            if (zooms) Overscan(effects, state.access.hasRoot, service, model)
            if (state.access.couldHave(Right.ROOT)) {
                Part(stringResource(R.string.underscan))
                Needs(Right.ROOT, state.access) { Underscan(state.borders, model) }
            }
        }
    }
}

/** What Android tells every app, for reading only. */
private fun displayWithoutShell(context: Context): DisplayState {
    val mode = context.display.mode
    return DisplayState(
        Overridable(ScreenSize(mode.physicalWidth, mode.physicalHeight), null),
        Overridable(DisplayMetrics.DENSITY_DEVICE_STABLE, context.resources.displayMetrics.densityDpi),
    )
}

@Composable
private fun SizeAndDensity(display: DisplayState, model: MainViewModel) {
    val physical = display.size.physical
    // Drafts start over whenever the real values change.
    var width by remember(display) { mutableStateOf(display.size.effective.width.toString()) }
    var height by remember(display) { mutableStateOf(display.size.effective.height.toString()) }
    var density by remember(display) { mutableIntStateOf(display.density.effective) }
    val size = ScreenSize(width.toIntOrNull() ?: 0, height.toIntOrNull() ?: 0)
    val wanted = Overrides(size.takeIf { it != physical }, density.takeIf { it != display.density.physical })
    val problem = rejectionReason(physical, display.density.physical, wanted)

    Text(stringResource(R.string.panel_size, physical.width, physical.height))
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        SCALES.forEach { percent ->
            val scaled = physical.scaled(percent)
            FilterChip(
                selected = size == scaled,
                enabled = LocalMayChange.current,
                onClick = {
                    width = scaled.width.toString()
                    height = scaled.height.toString()
                    // Scaling the density along keeps everything the same size on screen.
                    density = display.density.physical * percent / 100
                },
                label = { Text(stringResource(R.string.percent, percent)) },
            )
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        NumberField(stringResource(R.string.width), width, Modifier.weight(1f)) { width = it }
        NumberField(stringResource(R.string.height), height, Modifier.weight(1f)) { height = it }
    }
    Part(stringResource(R.string.density))
    // The densest setting that still leaves the smallest allowed layout width.
    val densest = (minOf(size.width, size.height) * 160 / MIN_SMALLEST_WIDTH_DP).coerceAtLeast(121)
    Text(stringResource(R.string.density_value, density, smallestWidthDp(size, density)))
    val slider = remember(display, densest) { SliderState(density.toFloat(), 0, 120f..densest.toFloat()) }
    // The percentage chips change the density too.
    LaunchedEffect(slider, density) { slider.value = density.toFloat() }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Slider(
            state = slider,
            enabled = LocalMayChange.current,
            modifier = Modifier.weight(1f),
            onValueChange = {
                slider.value = it
                density = it.roundToInt()
            },
        )
        ResetButton(LocalMayChange.current && density != display.density.physical) { density = display.density.physical }
    }
    Text(stringResource(R.string.density_hint), style = MaterialTheme.typography.bodySmall)
    if (problem != null) Text(problem, color = MaterialTheme.colorScheme.error)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(onClick = { model.setScreen(wanted) }, enabled = LocalMayChange.current && problem == null && wanted != display.overrides) {
            Text(stringResource(R.string.try_out))
        }
        OutlinedButton(
            onClick = { model.setScreen(Overrides(null, null)) },
            enabled = LocalMayChange.current && display.overrides != Overrides(null, null),
        ) { Text(stringResource(R.string.reset)) }
    }
}

private fun ScreenSize.scaled(percent: Int) = ScreenSize(width * percent / 100, height * percent / 100)

@Composable
private fun RefreshRates() {
    val rates = LocalContext.current.display.supportedModes.map { it.refreshRate.roundToInt() }.distinct().sorted()
    Part(stringResource(R.string.refresh_rate))
    Text(if (rates.size == 1) stringResource(R.string.single_rate, rates.single()) else stringResource(R.string.several_rates, rates.joinToString()))
}

@Composable
private fun NumberField(label: String, value: String, modifier: Modifier, onChange: (String) -> Unit) =
    OutlinedTextField(
        value = value,
        onValueChange = { text -> if (text.length <= 5 && text.all(Char::isDigit)) onChange(text) },
        modifier = modifier,
        enabled = LocalMayChange.current,
        label = { Text(label) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
    )

@Composable
fun Section(title: String, content: @Composable ColumnScope.() -> Unit) = Card(Modifier.fillMaxWidth()) {
    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        content()
    }
}

@Composable
fun ConfirmDialog(secondsLeft: Int, visible: PaddingValues, onKeep: () -> Unit, onUndo: () -> Unit) = AlertDialog(
    modifier = Modifier.padding(visible),
    properties = DialogProperties(usePlatformDefaultWidth = false),
    // Only the buttons decide: a stray tap must not keep an unusable size.
    onDismissRequest = {},
    title = { Text(stringResource(R.string.keep_title)) },
    text = { Text(stringResource(R.string.keep_text, secondsLeft)) },
    confirmButton = { Button(onClick = onKeep) { Text(stringResource(R.string.keep)) } },
    dismissButton = { TextButton(onClick = onUndo) { Text(stringResource(R.string.undo)) } },
)
