package io.github.bluscream.displaytweaks.ui

import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedSecureTextField
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.bluscream.displaytweaks.R
import io.github.bluscream.displaytweaks.mqtt.MqttService
import io.github.bluscream.displaytweaks.mqtt.MqttSettings
import io.github.bluscream.displaytweaks.mqtt.MqttState
import io.github.bluscream.displaytweaks.mqtt.MqttStatus

/** From this version on, reaching devices in the home network needs a permission. */
private const val LOCAL_NETWORK_SDK = 37
private const val LOCAL_NETWORK = "android.permission.ACCESS_LOCAL_NETWORK"

/** Shows this device in Home Assistant, through an MQTT broker. */
@Composable
fun MqttSection(model: MainViewModel) = Section(stringResource(R.string.mqtt)) {
    val saved by model.mqtt.collectAsStateWithLifecycle()
    val state by MqttService.state.collectAsStateWithLifecycle()
    var draft by remember(saved) { mutableStateOf(saved) }
    val askForNetwork = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { model.setMqtt(draft) }
    fun save(wanted: MqttSettings) {
        draft = wanted
        if (wanted.enabled && Build.VERSION.SDK_INT >= LOCAL_NETWORK_SDK) askForNetwork.launch(LOCAL_NETWORK) else model.setMqtt(wanted)
    }
    Text(stringResource(R.string.mqtt_text))
    Field(R.string.mqtt_host, draft.host) { draft = draft.copy(host = it.trim()) }
    Field(R.string.mqtt_port, if (draft.port == 0) "" else "${draft.port}", KeyboardType.Number) { text ->
        if (text.length <= 5 && text.all(Char::isDigit)) draft = draft.copy(port = text.toIntOrNull() ?: 0)
    }
    SwitchRow(stringResource(R.string.mqtt_tls), draft.tls) { on ->
        val usual = if (draft.tls) MqttSettings.TLS_PORT else MqttSettings.PLAIN_PORT
        val port = if (draft.port != usual) draft.port else if (on) MqttSettings.TLS_PORT else MqttSettings.PLAIN_PORT
        draft = draft.copy(tls = on, port = port)
    }
    if (!draft.tls) Text(stringResource(R.string.mqtt_plain), style = MaterialTheme.typography.bodySmall)
    Field(R.string.mqtt_user, draft.user) { draft = draft.copy(user = it) }
    key(saved) { PasswordField(saved.password) { draft = draft.copy(password = it) } }
    Field(R.string.mqtt_prefix, draft.prefix) { draft = draft.copy(prefix = it.trim().trim('/')) }
    SwitchRow(stringResource(R.string.mqtt_enable), draft.enabled, draft.isComplete) { save(draft.copy(enabled = it)) }
    if (saved.enabled) Text(status(state))
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (draft != saved) Button(onClick = { save(draft.copy(enabled = true)) }, enabled = draft.isComplete) { Text(stringResource(R.string.mqtt_save)) }
        if (!saved.enabled && saved.isComplete) {
            OutlinedButton(onClick = model::removeFromHomeAssistant) { Text(stringResource(R.string.mqtt_remove)) }
        }
    }
    Text(stringResource(R.string.mqtt_warning), style = MaterialTheme.typography.bodySmall)
}

@Composable
private fun status(state: MqttState): String = when (state.status) {
    MqttStatus.OFF, MqttStatus.CONNECTING -> stringResource(R.string.mqtt_connecting)
    MqttStatus.CONNECTED -> stringResource(R.string.mqtt_connected)
    MqttStatus.FAILED -> stringResource(R.string.mqtt_failed, state.error.orEmpty())
}

@Composable
private fun Field(@StringRes label: Int, value: String, type: KeyboardType = KeyboardType.Text, onChange: (String) -> Unit) =
    OutlinedTextField(
        value, onChange, Modifier.fillMaxWidth(), singleLine = true, label = { Text(stringResource(label)) },
        keyboardOptions = KeyboardOptions(keyboardType = type, autoCorrectEnabled = false),
    )

@Composable
private fun PasswordField(saved: String, onChange: (String) -> Unit) {
    val text = rememberTextFieldState(saved)
    LaunchedEffect(text) { snapshotFlow { text.text.toString() }.collect { onChange(it) } }
    OutlinedSecureTextField(text, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.mqtt_password)) })
}
