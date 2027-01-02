package io.github.bluscream.devicetweaks.ui

import android.content.ClipData
import android.content.ClipDescription
import android.os.Build
import android.os.PersistableBundle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.bluscream.devicetweaks.R
import io.github.bluscream.devicetweaks.automation.AutomationSettings
import io.github.bluscream.devicetweaks.automation.Command
import io.github.bluscream.devicetweaks.settings.Opening
import io.github.bluscream.devicetweaks.settings.SettingsFile
import kotlinx.coroutines.launch

private const val FILE_TYPE = "application/json"

@Composable
fun SettingsPage(access: AccessState, serviceRunning: Boolean, automation: AutomationSettings, model: MainViewModel) {
    Section(stringResource(R.string.access)) { AccessRows(access, serviceRunning, model) }
    PanicSection(automation, access, serviceRunning, model)
    Automation(automation, serviceRunning, model)
    NetworkSection(automation.token, model)
    MqttSection(model)
    FileSection(model)
}

@Composable
private fun FileSection(model: MainViewModel) = Section(stringResource(R.string.file)) {
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(FILE_TYPE)) { it?.let(model::saveSettings) }
    val load = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { it?.let(model::readSettings) }
    val name = stringResource(R.string.file_name)
    val withSecrets by model.withSecrets.collectAsStateWithLifecycle()
    Text(stringResource(R.string.file_text))
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(onClick = { model.choosingFile { save.launch(name) } }) { Text(stringResource(R.string.file_save)) }
        // Any type, because not every file manager knows this one.
        OutlinedButton(onClick = { model.choosingFile { load.launch(arrayOf("*/*")) } }) { Text(stringResource(R.string.file_load)) }
    }
    SwitchRow(stringResource(R.string.file_secrets), withSecrets, onChange = model::setWithSecrets)
    if (withSecrets) Text(stringResource(R.string.file_secrets_warning), color = MaterialTheme.colorScheme.error)
    val chosen by model.chosenFile.collectAsStateWithLifecycle()
    chosen?.let { LoadDialog(it, withSecrets, onLoad = { model.loadSettings(it) }, onCancel = model::forgetFile) }
}

private val Opening.label
    get() = when (this) {
        Opening.MQTT -> R.string.file_opens_mqtt
        Opening.NETWORK -> R.string.file_opens_network
        Opening.AUTOMATION -> R.string.file_opens_automation
        Opening.WINDOWS -> R.string.file_opens_windows
        Opening.ADB -> R.string.file_opens_adb
    }

/** A made-up file could put whole sentences of its own into the question. */
private fun short(text: String) = text.filterNot(Char::isISOControl).take(40)

@Composable
private fun LoadDialog(file: SettingsFile, withSecrets: Boolean, onLoad: () -> Unit, onCancel: () -> Unit) = AlertDialog(
    onDismissRequest = onCancel,
    title = { Text(stringResource(R.string.file_ask)) },
    text = {
        Column(Modifier.verticalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.file_ask_text, short(file.model)))
            val openings = remember(file) { file.openings(Build.MODEL) }
            if (openings.isNotEmpty()) Text(stringResource(R.string.file_opens))
            openings.forEach { Text("• " + stringResource(it.label, short(file.broker.orEmpty()))) }
            if (withSecrets && file.hasSecrets) Text(stringResource(R.string.file_ask_secrets), color = MaterialTheme.colorScheme.error)
        }
    },
    confirmButton = { Button(onClick = onLoad) { Text(stringResource(R.string.file_ask_load)) } },
    dismissButton = { TextButton(onClick = onCancel) { Text(stringResource(R.string.app_cancel)) } },
)

@Composable
private fun PanicSection(automation: AutomationSettings, access: AccessState, serviceRunning: Boolean, model: MainViewModel) =
    Section(stringResource(R.string.undo_all)) {
        Text(stringResource(R.string.restore_text))
        OutlinedButton(onClick = model::restoreEverything, enabled = access.canRunCommands) {
            Text(stringResource(R.string.restore))
        }
        Part(stringResource(R.string.panic))
        Text(stringResource(R.string.panic_text))
        ServiceHint(serviceRunning)
        SwitchRow(stringResource(R.string.panic_privacy), automation.panicLiftsPrivacy) {
            model.changeAutomation { copy(panicLiftsPrivacy = it) }
        }
        Text(stringResource(R.string.panic_privacy_hint), style = MaterialTheme.typography.bodySmall)
        Button(onClick = model::panic) { Text(stringResource(R.string.panic_now)) }
    }

@Composable
private fun Automation(automation: AutomationSettings, serviceRunning: Boolean, model: MainViewModel) =
    Section(stringResource(R.string.automation)) {
        Text(stringResource(R.string.automation_text))
        SwitchRow(stringResource(R.string.automation_allow), automation.enabled) {
            model.changeAutomation { copy(enabled = it) }
        }
        SwitchRow(stringResource(R.string.automation_token_required), automation.requireToken, automation.enabled) {
            model.changeAutomation { copy(requireToken = it) }
        }
        if (automation.enabled && automation.requireToken) SecretRow(automation.token, model::newToken)
        if (automation.enabled && !automation.requireToken) {
            Text(stringResource(R.string.automation_open), color = MaterialTheme.colorScheme.error)
        }
        Text(stringResource(R.string.automation_always, names(needsAuth = false)))
        Text(stringResource(R.string.automation_others, names(needsAuth = true)))
        SelectionContainer {
            Text(
                stringResource(R.string.automation_example),
                style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace,
            )
        }
        DialogSettings(serviceRunning, model)
    }

private fun names(needsAuth: Boolean) = Command.entries.filter { it.needsAuth == needsAuth }.joinToString { it.name }

@Composable
fun SecretRow(token: String, onNew: () -> Unit) {
    var shown by remember { mutableStateOf(false) }
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    if (shown) {
        SelectionContainer { Text(token, fontFamily = FontFamily.Monospace) }
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(onClick = { shown = !shown }) {
            Text(stringResource(if (shown) R.string.token_hide else R.string.token_show))
        }
        OutlinedButton(onClick = { scope.launch { clipboard.setClipEntry(secret(token)) } }) {
            Text(stringResource(R.string.token_copy))
        }
        OutlinedButton(onClick = onNew) { Text(stringResource(R.string.token_new)) }
    }
}

/** Marked as sensitive, so that Android hides it in the clipboard preview. */
private fun secret(text: String) = ClipEntry(
    ClipData.newPlainText("token", text).apply {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            description.extras = PersistableBundle().apply { putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true) }
        }
    },
)
