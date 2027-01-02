package io.github.bluscream.devicetweaks.ui

import android.Manifest
import android.content.Intent
import android.provider.Settings
import android.text.format.DateUtils
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.bluscream.devicetweaks.R
import io.github.bluscream.devicetweaks.adb.AdbPromptService
import io.github.bluscream.devicetweaks.help.HelpTopic

@Composable
fun AdbSection(state: UiState, model: MainViewModel) = Section(stringResource(R.string.adb), HelpTopic.ADB) {
    val guard by model.adbGuard.collectAsStateWithLifecycle()
    val running by AdbPromptService.running.collectAsStateWithLifecycle()
    val nearby by model.nearby.collectAsStateWithLifecycle()
    val context = LocalContext.current
    Text(stringResource(R.string.adb_text), style = MaterialTheme.typography.bodySmall)
    SwitchRow(stringResource(R.string.adb_answer), guard.enabled, onChange = model::setAdbGuard)
    if (guard.enabled && !running) {
        Text(stringResource(R.string.adb_service_needed), color = MaterialTheme.colorScheme.error)
        OutlinedButton(onClick = { context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }) {
            Text(stringResource(R.string.adb_open_accessibility))
        }
    }
    Text(stringResource(R.string.adb_trusted))
    if (guard.trusted.isEmpty()) Text(stringResource(R.string.adb_none), style = MaterialTheme.typography.bodySmall)
    guard.trusted.toSortedMap().forEach { (ssid, points) ->
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(ssid)
                Text(
                    if (points.isEmpty()) stringResource(R.string.adb_none_yet) else accessPoints(points.size),
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            IconButton(onClick = { model.distrust(ssid) }) {
                Icon(Icons.Rounded.Delete, stringResource(R.string.adb_remove, ssid))
            }
        }
    }
    OutlinedButton(onClick = model::lookForWifi) { Text(stringResource(R.string.adb_add)) }
    if (!state.mayLookForWifi) LocationAccess(model)
    guard.last?.let {
        val time = DateUtils.formatDateTime(
            context, guard.lastMillis, DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_TIME or DateUtils.FORMAT_ABBREV_ALL,
        )
        Text(stringResource(R.string.adb_last, time, it), style = MaterialTheme.typography.bodySmall)
    }
    nearby?.let { NetworkDialog(it, guard.trusted.keys, model) }
}

@Composable
private fun LocationAccess(model: MainViewModel) {
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { model.refresh() }
    Text(stringResource(R.string.adb_location), style = MaterialTheme.typography.bodySmall)
    OutlinedButton(
        onClick = { ask.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)) },
    ) { Text(stringResource(R.string.adb_location_allow)) }
}

@Composable
private fun accessPoints(count: Int) = pluralStringResource(R.plurals.adb_access_points, count, count)

/** Networks without a password can't be trusted, so they aren't listed. */
@Composable
private fun NetworkDialog(nearby: WifiSearch, trusted: Set<String>, model: MainViewModel) = AlertDialog(
    onDismissRequest = model::stopLookingForWifi,
    confirmButton = { TextButton(onClick = model::stopLookingForWifi) { Text(stringResource(R.string.adb_done)) } },
    title = { Text(stringResource(R.string.adb_add)) },
    text = {
        Column(Modifier.verticalScroll(rememberScrollState())) {
            Text(
                stringResource(
                    when {
                        nearby.searching -> R.string.adb_searching
                        nearby.names.isEmpty() -> R.string.adb_nothing_found
                        else -> R.string.adb_pick
                    },
                ),
                style = MaterialTheme.typography.bodySmall,
            )
            nearby.names.forEach { ssid ->
                Column(Modifier.fillMaxWidth().clickable { model.trust(ssid) }.padding(vertical = 10.dp)) {
                    Text(ssid)
                    val points = nearby.accessPoints(ssid).size
                    val details = listOfNotNull(
                        stringResource(R.string.adb_is_trusted).takeIf { ssid in trusted },
                        stringResource(R.string.adb_connected).takeIf { ssid == nearby.connected?.ssid },
                        stringResource(R.string.adb_saved).takeIf { ssid in nearby.saved },
                        // Only certain once the search is done.
                        if (points > 0) accessPoints(points)
                        else stringResource(R.string.adb_out_of_range).takeIf { !nearby.searching },
                    )
                    Text(details.joinToString(" · "), style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    },
)
