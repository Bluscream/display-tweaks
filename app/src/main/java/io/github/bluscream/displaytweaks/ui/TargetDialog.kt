package io.github.bluscream.displaytweaks.ui

import android.app.Activity
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.IntentCompat
import androidx.core.graphics.drawable.toBitmap
import io.github.bluscream.displaytweaks.R
import io.github.bluscream.displaytweaks.apps.AppLink
import io.github.bluscream.displaytweaks.apps.AppTarget
import io.github.bluscream.displaytweaks.apps.AppTargets
import io.github.bluscream.displaytweaks.apps.InstalledApp
import io.github.bluscream.displaytweaks.apps.OfferedTarget
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val ICON_PIXELS = 96

/** More than this is easier to search than to scroll. */
private const val MANY = 12

/**
 * Everything that can be opened in [app]. With [chosen], each can be switched on and off and the list stays open; without
 * it, one tap is the answer.
 */
@Composable
fun TargetDialog(app: InstalledApp, chosen: Set<AppLink>?, onPick: (AppLink) -> Unit, onClose: () -> Unit) {
    val context = LocalContext.current
    val targets = remember { AppTargets(context) }
    val offered by produceState<List<OfferedTarget>?>(null) { value = withContext(Dispatchers.IO) { targets.of(app.packageName) } }
    val wizards = remember { targets.wizards(app.packageName) }
    var search by remember { mutableStateOf("") }
    val askWizard = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) made(context, result.data)?.let { onPick(AppLink(app.packageName, it)) }
    }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(stringResource(R.string.target_title)) },
        text = {
            val all = offered
            if (all == null) CircularProgressIndicator() else Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (all.size > MANY) OutlinedTextField(search, { search = it }, Modifier.fillMaxWidth(), singleLine = true, label = { Text(stringResource(R.string.apps_search)) })
                // What a wizard made isn't on offer by itself.
                val made = chosen.orEmpty().filter { it.app == app.packageName && it.target is AppTarget.Made }.mapNotNull(targets::find)
                LazyColumn {
                    items((all + made).filter { search in it.label || it.label.contains(search, ignoreCase = true) || it.detail.contains(search, ignoreCase = true) }) { offer ->
                        val link = AppLink(app.packageName, offer.target)
                        Offer(offer, chosen?.contains(link)) { onPick(link) }
                    }
                    items(wizards) { wizard ->
                        Row(
                            Modifier.fillMaxWidth().clickable {
                                askWizard.launch(Intent(Intent.ACTION_CREATE_SHORTCUT).setComponent(ComponentName(wizard.packageName, wizard.name)))
                            }.padding(vertical = 12.dp),
                        ) { Text(stringResource(R.string.target_wizard, wizard.loadLabel(context.packageManager)), color = MaterialTheme.colorScheme.primary) }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onClose) { Text(stringResource(if (chosen == null) R.string.app_cancel else R.string.target_done)) } },
    )
}

@Composable
private fun Offer(offer: OfferedTarget, isOn: Boolean?, onClick: () -> Unit) = Row(
    Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 8.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
) {
    val icon = remember(offer) { offer.icon?.toBitmap(ICON_PIXELS, ICON_PIXELS)?.asImageBitmap() }
    if (icon != null) Image(icon, contentDescription = null, Modifier.size(32.dp))
    Column(Modifier.weight(1f)) {
        Text(offer.label)
        Text(offer.detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    if (isOn != null) Checkbox(isOn, onCheckedChange = null)
}

/** The answer of a wizard, in the form that every version of Android still understands. */
@Suppress("DEPRECATION")
private fun made(context: Context, answer: Intent?): AppTarget.Made? {
    val intent = answer?.let { IntentCompat.getParcelableExtra(it, Intent.EXTRA_SHORTCUT_INTENT, Intent::class.java) } ?: return null
    val name = answer.getStringExtra(Intent.EXTRA_SHORTCUT_NAME) ?: context.getString(R.string.target_unnamed)
    return AppTargets(context).safe(intent)?.let { AppTarget.Made(name, it.toUri(Intent.URI_INTENT_SCHEME)) }
}
