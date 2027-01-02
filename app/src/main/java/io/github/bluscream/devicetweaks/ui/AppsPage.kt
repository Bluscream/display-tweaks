package io.github.bluscream.devicetweaks.ui

import android.Manifest
import android.content.Context
import android.os.Build
import android.text.format.DateFormat
import android.text.format.Formatter
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.core.graphics.drawable.toBitmap
import io.github.bluscream.devicetweaks.R
import io.github.bluscream.devicetweaks.apps.AppInfo
import io.github.bluscream.devicetweaks.apps.AppKind
import io.github.bluscream.devicetweaks.apps.AppShortcut
import io.github.bluscream.devicetweaks.apps.AppState
import io.github.bluscream.devicetweaks.apps.GameLimits
import io.github.bluscream.devicetweaks.apps.InstalledApp
import io.github.bluscream.devicetweaks.apps.InstalledApps
import io.github.bluscream.devicetweaks.vr.Headset
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Date

private val SCALES = listOf(null, "0.9", "0.8", "0.7", "0.6", "0.5")
private val FRAME_RATES = listOf(null, 30, 45, 60, 90, 120)
private val LIST_WIDTH = 720.dp

/** Scrolls by itself, because only the visible part of several hundred apps may be loaded. [apps] is null while loading. */
@Composable
fun AppList(
    apps: List<InstalledApp>?,
    search: String,
    onSearch: (String) -> Unit,
    list: LazyListState,
    modifier: Modifier = Modifier,
    onOpen: (InstalledApp) -> Unit,
) = Column(modifier.widthIn(max = LIST_WIDTH), horizontalAlignment = Alignment.CenterHorizontally) {
    OutlinedTextField(
        search, onSearch, Modifier.fillMaxWidth(), singleLine = true, label = { Text(stringResource(R.string.apps_search)) },
    )
    if (apps == null) {
        CircularProgressIndicator(Modifier.padding(24.dp))
    } else {
        LazyColumn(Modifier.fillMaxWidth(), list) {
            items(apps.filter { it.matches(search) }, key = { it.packageName }) { app ->
                Row(
                    Modifier.fillMaxWidth().clickable { onOpen(app) }.padding(vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    AppTitle(app, 40.dp, Modifier.weight(1f))
                    Pills(app)
                }
            }
        }
    }
}

@Composable
private fun AppTitle(app: InstalledApp, iconSize: Dp, modifier: Modifier = Modifier) = Row(
    modifier, horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically,
) {
    AppIcon(app.packageName, iconSize)
    Column {
        Text(app.label)
        Text(app.packageName, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun AppIcon(packageName: String, size: Dp) {
    val context = LocalContext.current
    val pixels = with(LocalDensity.current) { size.roundToPx() }
    val icon by produceState<ImageBitmap?>(null, packageName) {
        value = withContext(Dispatchers.IO) {
            InstalledApps(context).icon(packageName)?.toBitmap(pixels, pixels)?.asImageBitmap()
        }
    }
    Box(Modifier.size(size)) { icon?.let { Image(it, contentDescription = null) } }
}

@Composable
private fun Pills(app: InstalledApp) = Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
    val colors = MaterialTheme.colorScheme
    val frozen = stringResource(R.string.app_frozen)
    if (app.offline) {
        Surface(shape = CircleShape, color = colors.errorContainer) {
            Icon(
                Icons.Rounded.WifiOff, stringResource(R.string.app_offline),
                Modifier.padding(horizontal = 8.dp, vertical = 2.dp).size(16.dp),
            )
        }
    }
    if (app.frozen) Pill("❄️", colors.primaryContainer, Modifier.semantics { contentDescription = frozen })
    Pill(
        stringResource(app.kind.label),
        when (app.kind) {
            AppKind.USER -> colors.secondaryContainer
            AppKind.SYSTEM -> colors.surfaceContainerHighest
            AppKind.VENDOR -> colors.tertiaryContainer
        },
    )
}

@Composable
private fun Pill(text: String, color: Color, modifier: Modifier = Modifier) = Surface(modifier, CircleShape, color) {
    Text(text, Modifier.padding(horizontal = 8.dp, vertical = 2.dp), style = MaterialTheme.typography.labelMedium)
}

/** Everything about one app, with the settings that Android keeps for it. */
@Composable
fun AppDetails(state: AppState, access: AccessState, model: MainViewModel, onOpenAccess: () -> Unit) {
    BackHandler(onBack = model::closeApp)
    Row(verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = model::closeApp) {
            Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.app_back))
        }
        AppTitle(state.app, 56.dp, Modifier.weight(1f))
        Pills(state.app)
    }
    AppButtons(state, access, model)
    CardGrid {
        if (access.couldHave(Right.SHELL)) {
            Section(stringResource(R.string.app_settings)) {
                if (access.canRunCommands) {
                    AppControls(state, model)
                } else {
                    Text(stringResource(R.string.app_needs_access))
                    Button(onClick = onOpenAccess) { Text(stringResource(R.string.open_access)) }
                }
            }
        }
        state.info?.let { info ->
            Section(stringResource(R.string.app_about)) {
                facts(info, LocalContext.current).forEach { (label, value) ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(stringResource(label), Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(value, Modifier.weight(1.5f))
                    }
                }
            }
        }
    }
}

/** What the list of targets is open for. */
private enum class Picking { SHORTCUT, BUTTON }

@Composable
private fun AppButtons(state: AppState, access: AccessState, model: MainViewModel) {
    val app = state.app
    val context = LocalContext.current
    val firewall = remember { InstalledApps(context).firewallApp() }
    val onButton by model.buttonLinks.collectAsStateWithLifecycle()
    var picking by remember { mutableStateOf<Picking?>(null) }
    var asking by remember { mutableStateOf(false) }
    // The shortcut works either way; the permission only shows what is thawed at the moment.
    val askForNotifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { picking = Picking.SHORTCUT }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (state.info?.mayFreeze == true && (access.couldHave(Right.SHELL) || access.couldHave(Right.OWNER))) {
            Button(
                onClick = { if (app.frozen || app.kind == AppKind.USER) model.freeze(app.packageName, !app.frozen) else asking = true },
                enabled = access.canFreeze,
            ) { Text(stringResource(if (app.frozen) R.string.app_unfreeze else R.string.app_freeze)) }
        }
        if (firewall != null) {
            OutlinedButton(onClick = { model.openFirewall(app, firewall) }, enabled = access.canStartServices) {
                Text(stringResource(R.string.app_firewall))
            }
        }
        if (remember { AppShortcut.isSupported(context) }) {
            OutlinedButton(
                onClick = {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        askForNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
                    } else {
                        picking = Picking.SHORTCUT
                    }
                },
            ) { Text(stringResource(R.string.app_shortcut)) }
        }
        if (remember { Headset.of(context) } == null) {
            FilterChip(
                onButton.any { it.app == app.packageName }, onClick = { picking = Picking.BUTTON },
                enabled = access.canStartServices, label = { Text(stringResource(R.string.app_button)) },
            )
        }
    }
    Text(stringResource(R.string.app_shortcut_text), style = MaterialTheme.typography.bodySmall)
    Text(stringResource(R.string.app_button_text), style = MaterialTheme.typography.bodySmall)
    if (firewall != null) Text(stringResource(R.string.app_firewall_text), style = MaterialTheme.typography.bodySmall)
    when (picking) {
        Picking.SHORTCUT -> TargetDialog(app, chosen = null, onPick = {
            picking = null
            model.createShortcut(app, it.target)
        }, onClose = { picking = null })
        Picking.BUTTON -> TargetDialog(app, onButton.toSet(), onPick = { model.putOnButton(it, it !in onButton) }, onClose = { picking = null })
        null -> Unit
    }
    if (asking) {
        AlertDialog(
            onDismissRequest = { asking = false },
            title = { Text(stringResource(R.string.app_freeze_title, app.label)) },
            text = { Text(stringResource(R.string.app_freeze_text)) },
            confirmButton = {
                Button(
                    onClick = {
                        asking = false
                        model.freeze(app.packageName, true)
                    },
                ) { Text(stringResource(R.string.app_freeze)) }
            },
            dismissButton = { TextButton(onClick = { asking = false }) { Text(stringResource(R.string.app_cancel)) } },
        )
    }
}

private fun facts(info: AppInfo, context: Context): List<Pair<Int, String>> {
    fun date(millis: Long) = DateFormat.getMediumDateFormat(context).format(Date(millis))
    return listOf(
        R.string.app_version to "${info.version} (${info.versionCode})",
        R.string.app_installed to date(info.installed),
        R.string.app_updated to date(info.updated),
        R.string.app_installer to (info.installer ?: "–"),
        R.string.app_size to Formatter.formatFileSize(context, info.apkBytes),
        R.string.app_sdk to "${info.targetSdk} (≥ ${info.minSdk})",
        R.string.app_uid to "${info.uid}",
    )
}

@Composable
private fun AppControls(state: AppState, model: MainViewModel) {
    val name = state.app.packageName
    state.mayPauseOthers?.let { allowed ->
        SwitchRow(stringResource(R.string.app_focus), allowed) { on -> model.changeApp { allowPausingOthers(name, on) } }
        Text(stringResource(R.string.app_focus_text), style = MaterialTheme.typography.bodySmall)
    }
    state.muted?.let { muted -> SwitchRow(stringResource(R.string.app_mute), muted) { on -> model.changeApp { mute(name, on) } } }
    state.game?.let { limits ->
        fun set(wanted: GameLimits) = model.changeApp { limitGame(name, wanted) }
        val scales = SCALES.associateWith { it?.let { scale -> "${(scale.toFloat() * 100).toInt()}%" } }
        Chips(R.string.app_scale, scales, limits.scale) { set(limits.copy(scale = it)) }
        Chips(R.string.app_fps, FRAME_RATES.associateWith { it?.toString() }, limits.fps) { set(limits.copy(fps = it)) }
        Text(stringResource(R.string.app_game_text), style = MaterialTheme.typography.bodySmall)
    }
    // Null on everything that isn't a Quest.
    state.notifications?.let { shown ->
        Text(stringResource(R.string.page_vr), style = MaterialTheme.typography.titleSmall)
        SwitchRow(stringResource(R.string.app_notifications), shown) { on -> model.changeApp { showNotifications(name, on) } }
    }
}

/** [options] maps each value to its text; the one without a text leaves the decision to the game. */
@Composable
private fun <T> Chips(@StringRes label: Int, options: Map<T, String?>, chosen: T, onChoose: (T) -> Unit) = Column {
    Text(stringResource(label))
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { (value, text) ->
            FilterChip(value == chosen, onClick = { onChoose(value) }, label = { Text(text ?: stringResource(R.string.app_no_limit)) })
        }
    }
}
