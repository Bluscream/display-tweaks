package io.github.bluscream.devicetweaks.ui

import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.bluscream.devicetweaks.R
import io.github.bluscream.devicetweaks.vr.BOUNDARY
import io.github.bluscream.devicetweaks.vr.META_UPDATE_TOOL
import io.github.bluscream.devicetweaks.vr.VrShortcut
import io.github.bluscream.devicetweaks.vr.VrState
import io.github.bluscream.devicetweaks.vr.firmwarePage
import io.github.bluscream.devicetweaks.vr.renderSize
import io.github.bluscream.devicetweaks.vr.vrSections
import kotlin.math.roundToInt

private val RENDER_PERCENT = 50f..150f
private const val PERCENT_STEP = 5

/** Only shown on a Quest. */
@Composable
fun VrPage(vr: VrState, state: UiState, model: MainViewModel, onOpenAccess: () -> Unit) {
    val enabled = state.access.canRunCommands
    if (!enabled) {
        Section(stringResource(R.string.access_needed)) {
            Text(stringResource(R.string.vr_access_text))
            Button(onClick = onOpenAccess) { Text(stringResource(R.string.open_access)) }
        }
    }
    if (enabled) AccessHint(state.access, usesRoot = true, onOpenAccess)
    Section(stringResource(R.string.vr_headset)) {
        SwitchRow(stringResource(R.string.vr_sensor), vr.sensorOff == true, enabled && vr.sensorOff != null) {
            model.changeVr { setSensor(it) }
        }
        Text(stringResource(R.string.vr_sensor_text), style = MaterialTheme.typography.bodySmall)
        Tweaks(listOf(BOUNDARY), state, model)
        Text(stringResource(R.string.vr_boundary_text), style = MaterialTheme.typography.bodySmall)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { model.changeVr { forceBoundary(stationary = true) } }, enabled = enabled) {
                Text(stringResource(R.string.vr_stationary))
            }
            OutlinedButton(onClick = { model.changeVr { forceBoundary(stationary = false) } }, enabled = enabled) {
                Text(stringResource(R.string.vr_roomscale))
            }
        }
        Text(stringResource(R.string.vr_boundary_switch_text), style = MaterialTheme.typography.bodySmall)
        SwitchRow(stringResource(R.string.vr_updates), vr.updatesBlocked == false, enabled && vr.updatesBlocked != null) {
            model.changeVr { blockUpdates(!it) }
        }
        Text(stringResource(R.string.vr_updates_text), style = MaterialTheme.typography.bodySmall)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { model.changeVr { togglePassthrough() } }, enabled = enabled) {
                Text(stringResource(R.string.vr_passthrough))
            }
            OutlinedButton(onClick = { model.changeVr { toggleMenu() } }, enabled = enabled) {
                Text(stringResource(R.string.vr_menu))
            }
            OutlinedButton(onClick = { model.changeVr { toggleWindows() } }, enabled = enabled) {
                Text(stringResource(R.string.vr_windows))
            }
            OutlinedButton(onClick = { model.changeVr { sleepNow() } }, enabled = enabled) {
                Text(stringResource(R.string.vr_sleep))
            }
        }
    }
    vrSections(vr.headset).forEach { (title, tweaks) ->
        Section(stringResource(title)) {
            if (title == R.string.vr_picture) RenderSlider(vr, enabled, model)
            Tweaks(tweaks, state, model)
            if (title == R.string.vr_speed) Needs(Right.ROOT, state.access) { Governor(vr, model) }
            if (title == R.string.vr_speed) {
                Text(stringResource(R.string.vr_heat), style = MaterialTheme.typography.bodySmall)
                Text(stringResource(R.string.vr_overlay))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(R.string.vr_overlay_show to true, R.string.vr_overlay_hide to false).forEach { (label, on) ->
                        OutlinedButton(onClick = { model.changeVr { showMetrics(on) } }, enabled = enabled) {
                            Text(stringResource(label))
                        }
                    }
                }
            }
            if (title != R.string.vr_recording) {
                Text(stringResource(R.string.vr_restart_game), style = MaterialTheme.typography.bodySmall)
            }
        }
    }
    Firmware(model)
    Section(stringResource(R.string.vr_shortcuts)) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            VrShortcut.entries.forEach { shortcut ->
                OutlinedButton(onClick = { model.open(shortcut) }) { Text(stringResource(shortcut.label)) }
            }
        }
    }
}

/** Flashing needs a second device, because no app runs on the headset meanwhile. */
@Composable
private fun Firmware(model: MainViewModel) = Section(stringResource(R.string.vr_firmware)) {
    Text(stringResource(R.string.vr_firmware_installed, Build.MODEL, Build.VERSION.INCREMENTAL))
    Text(stringResource(R.string.vr_firmware_text), style = MaterialTheme.typography.bodySmall)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(onClick = { model.openPage(firmwarePage(Build.PRODUCT)) }) {
            Text(stringResource(R.string.vr_firmware_latest))
        }
        OutlinedButton(onClick = { model.openPage(META_UPDATE_TOOL) }) { Text(stringResource(R.string.vr_firmware_tool)) }
    }
}

@Composable
private fun RenderSlider(vr: VrState, enabled: Boolean, model: MainViewModel) {
    fun percent(position: Float) = (position / PERCENT_STEP).roundToInt() * PERCENT_STEP
    LabelledSlider(
        label = {
            val size = renderSize(vr.headset.eye, percent(it))
            stringResource(R.string.vr_render, percent(it), size.width, size.height)
        },
        value = vr.renderPercent.toFloat().coerceIn(RENDER_PERCENT),
        range = RENDER_PERCENT,
        default = 100f,
        enabled = enabled,
        onDone = { model.changeVr { setRenderPercent(percent(it)) } },
    )
}

/** Only root may change it, so without root it isn't offered. */
@Composable
private fun Governor(vr: VrState, model: MainViewModel) {
    if (vr.governors.isEmpty()) return
    Text(stringResource(R.string.vr_governor))
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        vr.governors.forEach { name ->
            FilterChip(name == vr.governor, onClick = { model.changeVr { setGovernor(name) } }, enabled = LocalMayChange.current, label = { Text(name) })
        }
    }
}
