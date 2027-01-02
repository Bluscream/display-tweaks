package io.github.bluscream.devicetweaks.ui

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.edit
import io.github.bluscream.devicetweaks.R

private const val ACCEPTED = "accepted"

/** Shows [content] only after the warning was accepted once. */
@Composable
fun Consent(onLeave: () -> Unit, content: @Composable () -> Unit) {
    val prefs = LocalContext.current.let { remember { it.getSharedPreferences("consent", Context.MODE_PRIVATE) } }
    var isAccepted by remember { mutableStateOf(prefs.getBoolean(ACCEPTED, false)) }
    if (isAccepted) return content()
    AlertDialog(
        // A tap beside it is no answer; Back leaves the app.
        onDismissRequest = onLeave,
        properties = DialogProperties(dismissOnClickOutside = false),
        icon = { Icon(Icons.Rounded.Warning, contentDescription = null) },
        title = { Text(stringResource(R.string.consent_title)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.consent_quote), fontStyle = FontStyle.Italic)
                Text(stringResource(R.string.consent_by), Modifier.fillMaxWidth(), textAlign = TextAlign.End)
                Text(stringResource(R.string.consent_text))
            }
        },
        confirmButton = {
            Button(onClick = {
                prefs.edit(commit = true) { putBoolean(ACCEPTED, true) }
                isAccepted = true
            }) { Text(stringResource(R.string.consent_accept)) }
        },
        dismissButton = { TextButton(onClick = onLeave) { Text(stringResource(R.string.consent_leave)) } },
    )
}
