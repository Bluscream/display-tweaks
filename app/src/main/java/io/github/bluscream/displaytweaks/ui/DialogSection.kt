package io.github.bluscream.displaytweaks.ui

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.bluscream.displaytweaks.R
import io.github.bluscream.displaytweaks.dialog.parseHosts

/** Lets Home Assistant and others show windows on this device. A part of the automation card. */
@Composable
fun DialogSettings(serviceRunning: Boolean, model: MainViewModel) {
    HorizontalDivider(Modifier.padding(vertical = 8.dp))
    Text(stringResource(R.string.dialogs), style = MaterialTheme.typography.titleMedium)
    val saved by model.dialogs.collectAsStateWithLifecycle()
    Text(stringResource(R.string.dialogs_text))
    ServiceHint(serviceRunning)
    // Before the switch, because the service looks for the permission when the settings change. It also works without.
    val askForCalls = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { model.changeDialogs { copy(enabled = true) } }
    SwitchRow(stringResource(R.string.dialogs_allow), saved.enabled) { on ->
        if (on) askForCalls.launch(Manifest.permission.READ_PHONE_STATE) else model.changeDialogs { copy(enabled = false) }
    }
    Text(stringResource(R.string.dialogs_calls), style = MaterialTheme.typography.bodySmall)
    if (!saved.enabled) return
    SecretRow(saved.key, model::newDialogKey)
    var hosts by remember(saved.hosts) { mutableStateOf(saved.hosts.joinToString(", ")) }
    // Without it, Android 17 keeps apps away from the home network, where the answers usually go.
    val askForNetwork = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    OutlinedTextField(hosts, { hosts = it }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.dialogs_hosts)) })
    Text(stringResource(R.string.dialogs_hosts_text), style = MaterialTheme.typography.bodySmall)
    if (parseHosts(hosts) != saved.hosts) {
        Button(onClick = {
            model.changeDialogs { copy(hosts = parseHosts(hosts)) }
            if (Build.VERSION.SDK_INT >= LOCAL_NETWORK_SDK) askForNetwork.launch(LOCAL_NETWORK)
        }) { Text(stringResource(R.string.save)) }
    }
    Text(stringResource(R.string.dialogs_warning), style = MaterialTheme.typography.bodySmall)
}
