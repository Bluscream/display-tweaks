package io.github.bluscream.displaytweaks.ui

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.size
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.bluscream.displaytweaks.R
import io.github.bluscream.displaytweaks.display.Rotation
import io.github.bluscream.displaytweaks.display.panelSize
import io.github.bluscream.displaytweaks.rotation.RotationMode

@Composable
fun RotationSection(rotation: Rotation, enabled: Boolean, serviceRunning: Boolean, model: MainViewModel) = Section(stringResource(R.string.rotation)) {
    val context = LocalContext.current
    val isBuiltUpright = remember { panelSize(context).run { width <= height } }
    val current = RotationMode.of(rotation, isBuiltUpright)
    ModeChips(RotationMode.entries - RotationMode.GUARD - RotationMode.LOCK, isOn = { it == current }, isEnabled = { enabled && (it.sensor == null || serviceRunning) }) {
        model.chooseRotation(it)
    }
    SwitchRow(stringResource(R.string.rotation_force), rotation.isGuarded, enabled && (rotation.degrees != null || serviceRunning)) {
        model.chooseRotation(RotationMode.GUARD)
    }
    Text(stringResource(R.string.rotation_hint), style = MaterialTheme.typography.bodySmall)
    SwitchRow(stringResource(R.string.rotation_ignore), rotation.ignoringApps, enabled) { model.setRotation(rotation.copy(ignoringApps = it)) }
    Text(stringResource(R.string.rotation_ignore_text), style = MaterialTheme.typography.bodySmall)

    val settings by model.rotationButtons.collectAsStateWithLifecycle()
    val askForNotifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { allowed ->
        if (allowed) model.changeRotationButtons { copy(showsNotification = true) }
    }
    SwitchRow(stringResource(R.string.rotation_notification_show), settings.showsNotification, enabled) { on ->
        if (on && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            askForNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            model.changeRotationButtons { copy(showsNotification = on) }
        }
    }
    if (settings.showsNotification) {
        ModeChips(RotationMode.entries, isOn = { it in settings.buttons }, isEnabled = { settings.buttons != setOf(it) }) { mode ->
            model.changeRotationButtons { copy(buttons = if (mode in buttons) buttons - mode else buttons + mode) }
        }
    }
    Text(stringResource(R.string.rotation_notification_text), style = MaterialTheme.typography.bodySmall)
}

@Composable
private fun ModeChips(modes: List<RotationMode>, isOn: (RotationMode) -> Boolean, isEnabled: (RotationMode) -> Boolean, onClick: (RotationMode) -> Unit) =
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        modes.forEach { mode ->
            FilterChip(
                isOn(mode), onClick = { onClick(mode) }, enabled = isEnabled(mode), label = { Text(stringResource(mode.label)) },
                leadingIcon = { Icon(painterResource(mode.icon), contentDescription = null, Modifier.size(18.dp)) },
            )
        }
    }
