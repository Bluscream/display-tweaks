package io.github.bluscream.displaytweaks.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.bluscream.displaytweaks.R
import io.github.bluscream.displaytweaks.settings.SettingKey
import io.github.bluscream.displaytweaks.tweaks.Choice
import io.github.bluscream.displaytweaks.tweaks.PRIVACY_TWEAKS
import io.github.bluscream.displaytweaks.tweaks.TWEAKS
import io.github.bluscream.displaytweaks.tweaks.Toggle
import io.github.bluscream.displaytweaks.tweaks.Tweak

@Composable
fun PrivacyPage(state: UiState, model: MainViewModel) {
    Section(stringResource(R.string.privacy_block)) {
        val privacy = state.privacy
        BlockRow(R.string.privacy_sensors, privacy.sensors) { model.changePrivacy { setSensors(it) } }
        BlockRow(R.string.privacy_camera, privacy.camera) { model.changePrivacy { setCamera(it) } }
        BlockRow(R.string.privacy_microphone, privacy.microphone) { model.changePrivacy { setMicrophone(it) } }
        BlockRow(R.string.privacy_location, privacy.location) { model.changePrivacy { setLocation(it) } }
        Text(stringResource(R.string.privacy_hint), style = MaterialTheme.typography.bodySmall)
    }
    Section(stringResource(R.string.privacy_more)) { Tweaks(PRIVACY_TWEAKS, state, model) }
}

@Composable
private fun BlockRow(label: Int, blocked: Boolean?, onChange: (Boolean) -> Unit) =
    SwitchRow(stringResource(label), blocked == true, enabled = blocked != null, onChange = onChange)

@Composable
fun TweaksPage(state: UiState, model: MainViewModel) {
    TWEAKS.filterIsInstance<Choice>().forEach { choice ->
        Section(stringResource(choice.label)) { Tweaks(listOf(choice), state, model) }
    }
    Section(stringResource(R.string.tweaks_switches)) { Tweaks(TWEAKS.filterIsInstance<Toggle>(), state, model) }
}

@Composable
private fun Tweaks(tweaks: List<Tweak>, state: UiState, model: MainViewModel) = tweaks.forEach { tweak ->
    val value = tweak.current(state.tweaks)
    val enabled = state.access.canRunCommands
    when (tweak) {
        is Toggle -> SwitchRow(stringResource(tweak.label), value == tweak.on, enabled) {
            model.changeTweak(tweak, if (it) tweak.on else tweak.off)
        }
        is Choice -> FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val known = tweak.options.any { it.second.toFloat() == value.toFloatOrNull() }
            // A value set elsewhere is shown as it is stored.
            (if (known) tweak.options else tweak.options + (value to value)).forEach { (text, option) ->
                FilterChip(
                    selected = value.toFloatOrNull() == option.toFloatOrNull(),
                    onClick = { model.changeTweak(tweak, option) },
                    enabled = enabled,
                    label = { Text(text) },
                )
            }
        }
    }
}

private fun Tweak.current(values: Map<SettingKey, String>) = values[keys.first()] ?: default
