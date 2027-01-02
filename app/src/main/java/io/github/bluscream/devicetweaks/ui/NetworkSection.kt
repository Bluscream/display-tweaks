package io.github.bluscream.devicetweaks.ui

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardType
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.bluscream.devicetweaks.R
import io.github.bluscream.devicetweaks.help.HelpTopic
import io.github.bluscream.devicetweaks.network.API_PATH
import io.github.bluscream.devicetweaks.network.Certificate
import io.github.bluscream.devicetweaks.network.DASHBOARD_PATH
import io.github.bluscream.devicetweaks.network.MCP_PATH
import io.github.bluscream.devicetweaks.network.NetworkService
import io.github.bluscream.devicetweaks.network.NetworkSettings
import io.github.bluscream.devicetweaks.network.NetworkState
import io.github.bluscream.devicetweaks.network.NetworkStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Opens the app to other devices: an API, MCP and a dashboard. */
@Composable
fun NetworkSection(token: String, model: MainViewModel) = Section(stringResource(R.string.network), HelpTopic.NETWORK) {
    val saved by model.network.collectAsStateWithLifecycle()
    val state by NetworkService.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var isBlocked by remember { mutableStateOf(!mayUseNetwork(context)) }
    val askForNetwork = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { isBlocked = !mayUseNetwork(context) }
    fun change(on: Boolean, change: NetworkSettings.() -> NetworkSettings) {
        model.changeNetwork(change)
        // Android 17 also keeps connections away that come in from the home network.
        if (on && !mayUseNetwork(context)) askForNetwork.launch(LOCAL_NETWORK)
    }
    SwitchRow(stringResource(R.string.network_dashboard), saved.dashboard) { change(it) { copy(dashboard = it) } }
    SwitchRow(stringResource(R.string.network_api), saved.api) { change(it) { copy(api = it) } }
    SwitchRow(stringResource(R.string.network_mcp), saved.mcp) { change(it) { copy(mcp = it) } }
    SwitchRow(stringResource(R.string.network_http), !saved.tls) { model.changeNetwork { copy(tls = !it) } }
    Text(
        stringResource(if (saved.tls) R.string.network_tls_text else R.string.network_plain), style = MaterialTheme.typography.bodySmall,
        color = if (saved.tls) Color.Unspecified else MaterialTheme.colorScheme.error,
    )
    var port by remember(saved.port) { mutableIntStateOf(saved.port) }
    Field(R.string.network_port, if (port == 0) "" else "$port", KeyboardType.Number) { text ->
        if (text.length <= 5 && text.all(Char::isDigit)) port = text.toIntOrNull() ?: 0
    }
    if (port != saved.port) {
        Button(onClick = { change(saved.isOn) { copy(port = port) } }, enabled = port in NetworkSettings.PORTS) { Text(stringResource(R.string.save)) }
    }
    if (saved.isOn) {
        Addresses(saved, state)
        if (isBlocked) {
            Text(stringResource(R.string.network_blocked), color = MaterialTheme.colorScheme.error)
            Button(onClick = { askForNetwork.launch(LOCAL_NETWORK) }) { Text(stringResource(R.string.allow)) }
        }
        Text(stringResource(R.string.network_token))
        SecretRow(token, model::newToken)
    }
    Text(stringResource(R.string.network_warning), color = MaterialTheme.colorScheme.error)
}

private fun mayUseNetwork(context: Context) =
    Build.VERSION.SDK_INT < LOCAL_NETWORK_SDK || context.checkSelfPermission(LOCAL_NETWORK) == PackageManager.PERMISSION_GRANTED

@Composable
private fun Addresses(saved: NetworkSettings, state: NetworkState) {
    if (state.status == NetworkStatus.FAILED) {
        Text(stringResource(R.string.network_failed, saved.port, state.error.orEmpty()), color = MaterialTheme.colorScheme.error)
        return
    }
    val addresses by produceState(emptyList<String>(), saved, state) { value = withContext(Dispatchers.IO) { NetworkService.addresses() } }
    val paths = listOfNotNull(DASHBOARD_PATH.takeIf { saved.dashboard }, API_PATH.takeIf { saved.api }, MCP_PATH.takeIf { saved.mcp })
    if (addresses.isEmpty()) return Text(stringResource(R.string.network_none))
    val fingerprint by produceState<String?>(null, saved.tls, state) {
        value = if (saved.tls && state.status == NetworkStatus.RUNNING) withContext(Dispatchers.IO) { runCatching { Certificate.fingerprint() }.getOrNull() } else null
    }
    SelectionContainer {
        Text(
            addresses.flatMap { address -> paths.map { "${saved.scheme}://$address:${saved.port}$it" } }.joinToString("\n"),
            style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace,
        )
    }
    fingerprint?.let {
        Text(stringResource(R.string.network_fingerprint), style = MaterialTheme.typography.bodySmall)
        SelectionContainer { Text(it, style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace) }
    }
}
