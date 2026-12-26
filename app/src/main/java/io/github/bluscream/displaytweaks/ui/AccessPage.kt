package io.github.bluscream.displaytweaks.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.bluscream.displaytweaks.R
import io.github.bluscream.displaytweaks.privilege.BackendState

@Composable
fun AccessPage(access: AccessState, serviceRunning: Boolean, model: MainViewModel) {
    val shizukuText = if (access.shizukuIsRoot) R.string.shizuku_root_text else R.string.shizuku_text
    AccessRow(stringResource(R.string.shizuku), stringResource(shizukuText), access.shizuku, model::requestShizuku)
    AccessRow(stringResource(R.string.root), stringResource(R.string.root_text), access.root, model::requestRoot)
    AccessRow(
        stringResource(R.string.dhizuku), stringResource(R.string.dhizuku_text), access.dhizuku, model::requestDhizuku,
    )
    AccessRow(
        stringResource(R.string.secure_settings),
        stringResource(R.string.secure_settings_text),
        when {
            access.secureSettings -> BackendState.READY
            access.canRunCommands -> BackendState.NEEDS_PERMISSION
            else -> BackendState.MISSING
        },
        model::grantSecureSettings,
    )
    AccessRow(
        stringResource(R.string.service),
        stringResource(R.string.service_text),
        when {
            serviceRunning -> BackendState.READY
            access.canRunCommands -> BackendState.NEEDS_PERMISSION
            else -> BackendState.MISSING
        },
        model::enableService,
    )
    Section(stringResource(R.string.restore)) {
        Text(stringResource(R.string.restore_text))
        OutlinedButton(onClick = model::restoreEverything, enabled = access.canRunCommands) {
            Text(stringResource(R.string.restore))
        }
    }
}

@Composable
private fun AccessRow(title: String, text: String, state: BackendState, onAllow: () -> Unit) =
    Card(Modifier.fillMaxWidth()) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(end = 12.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(text, style = MaterialTheme.typography.bodyMedium)
            }
            when (state) {
                BackendState.READY -> Icon(
                    Icons.Rounded.CheckCircle, stringResource(R.string.allowed), tint = MaterialTheme.colorScheme.primary,
                )
                BackendState.NEEDS_PERMISSION -> Button(onClick = onAllow) { Text(stringResource(R.string.allow)) }
                BackendState.MISSING -> Text(stringResource(R.string.not_available))
            }
        }
    }
