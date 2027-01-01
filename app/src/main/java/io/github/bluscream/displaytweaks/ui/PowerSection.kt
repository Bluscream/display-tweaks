package io.github.bluscream.displaytweaks.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.bluscream.displaytweaks.R
import io.github.bluscream.displaytweaks.apps.AppShortcut
import io.github.bluscream.displaytweaks.power.PowerMenuActivity
import io.github.bluscream.displaytweaks.power.PowerMenuService

@Composable
fun PowerSection(state: UiState, model: MainViewModel) = Section(stringResource(R.string.power_menu)) {
    val context = LocalContext.current
    val replaced by PowerMenuService.running.collectAsStateWithLifecycle()
    Text(stringResource(R.string.power_text))
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(onClick = { context.startActivity(PowerMenuActivity.intent(context)) }) { Text(stringResource(R.string.power_open)) }
        if (remember { AppShortcut.isSupported(context) }) {
            OutlinedButton(onClick = { PowerMenuActivity.createShortcut(context) }) { Text(stringResource(R.string.app_shortcut)) }
        }
    }
    // Horizon OS has its own menu, which isn't Android's.
    if (state.vr == null) {
        SwitchRow(stringResource(R.string.power_replace), replaced, replaced || state.access.canStartServices) {
            model.replacePowerMenu(it)
        }
        Text(stringResource(R.string.power_replace_text), style = MaterialTheme.typography.bodySmall)
    }
}
