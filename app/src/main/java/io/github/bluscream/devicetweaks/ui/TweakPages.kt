package io.github.bluscream.devicetweaks.ui

import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.bluscream.devicetweaks.R
import io.github.bluscream.devicetweaks.overlay.KeepAwakeTile
import io.github.bluscream.devicetweaks.privacy.CameraTile
import io.github.bluscream.devicetweaks.privacy.MicrophoneTile
import io.github.bluscream.devicetweaks.privacy.Policy
import io.github.bluscream.devicetweaks.privacy.SensorsTile
import io.github.bluscream.devicetweaks.tweaks.Choice
import io.github.bluscream.devicetweaks.tweaks.Combination
import io.github.bluscream.devicetweaks.tweaks.GESTURES
import io.github.bluscream.devicetweaks.tweaks.GESTURE_TWEAKS
import io.github.bluscream.devicetweaks.tweaks.NAVIGATION_MODE
import io.github.bluscream.devicetweaks.tweaks.PRIVACY_TWEAKS
import io.github.bluscream.devicetweaks.tweaks.Several
import io.github.bluscream.devicetweaks.tweaks.TWEAK_SECTIONS
import io.github.bluscream.devicetweaks.tweaks.Toggle
import io.github.bluscream.devicetweaks.tweaks.Tweak

@Composable
fun PrivacyPage(state: UiState, model: MainViewModel, onOpenAccess: () -> Unit) {
    AccessHint(state.access, onOpenAccess = onOpenAccess)
    Needs(Right.SHELL, state.access) { QuickBlocks(state, model) }
    Needs(Right.OWNER, state.access) {
        Section(stringResource(R.string.policies)) {
            Text(stringResource(R.string.policies_text), style = MaterialTheme.typography.bodySmall)
            if (!state.access.has(Right.OWNER)) {
                Text(stringResource(R.string.policies_need_dhizuku), color = MaterialTheme.colorScheme.error)
                Button(onClick = onOpenAccess) { Text(stringResource(R.string.open_access)) }
            }
            val policies = state.policies.orEmpty()
            // One that Home Assistant switched on can always be lifted here.
            Policy.supported.filter { it.inApp || it in policies }.forEach { policy ->
                SwitchRow(stringResource(policy.label), policy in policies) { model.setPolicy(policy, it) }
            }
        }
    }
    AdbSection(state, model)
    Needs(Right.SHELL, state.access) { Section(stringResource(R.string.privacy_more)) { Tweaks(PRIVACY_TWEAKS, state, model) } }
}

@Composable
private fun QuickBlocks(state: UiState, model: MainViewModel) = Section(stringResource(R.string.privacy_block)) {
    val privacy = state.privacy
    BlockRow(R.string.privacy_sensors, privacy.sensors) { model.changePrivacy { setSensors(it) } }
    BlockRow(R.string.privacy_camera, privacy.camera) { model.changePrivacy { setCamera(it) } }
    BlockRow(R.string.privacy_microphone, privacy.microphone) { model.changePrivacy { setMicrophone(it) } }
    BlockRow(R.string.privacy_location, privacy.location) { model.changePrivacy { setLocation(it) } }
    Text(stringResource(R.string.privacy_hint), style = MaterialTheme.typography.bodySmall)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        Part(stringResource(R.string.privacy_tiles))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TileButton(SensorsTile::class.java, R.string.tile_sensors, R.drawable.ic_sensors_off)
            TileButton(CameraTile::class.java, R.string.tile_camera, R.drawable.ic_camera_off)
            TileButton(MicrophoneTile::class.java, R.string.tile_microphone, R.drawable.ic_mic_off)
        }
    }
}

@Composable
private fun BlockRow(label: Int, blocked: Boolean?, onChange: (Boolean) -> Unit) =
    SwitchRow(stringResource(label), blocked == true, enabled = blocked != null, onChange = onChange)

@Composable
fun TweaksPage(state: UiState, model: MainViewModel, onOpenAccess: () -> Unit) {
    AccessHint(state.access, onOpenAccess = onOpenAccess)
    TWEAK_SECTIONS.forEach { (title, tweaks) ->
        Needs(Right.SHELL, state.access) {
            Section(stringResource(title)) {
                Tweaks(tweaks, state, model)
                if (title == R.string.tweaks_screen) {
                    Text(stringResource(R.string.awake_text), style = MaterialTheme.typography.bodySmall)
                    TileButton(KeepAwakeTile::class.java, R.string.awake_tile, R.drawable.ic_awake)
                }
                if (title == R.string.tweaks_touch && state.tweaks[NAVIGATION_MODE] == GESTURES) {
                    Tweaks(GESTURE_TWEAKS, state, model)
                }
            }
        }
    }
    PowerSection(state, model)
}

@Composable
fun Tweaks(tweaks: List<Tweak>, state: UiState, model: MainViewModel) = tweaks.forEach { tweak ->
    val value = tweak.read(state.tweaks)
    val enabled = state.access.canRunCommands
    when (tweak) {
        is Toggle -> SwitchRow(stringResource(tweak.label), value == tweak.on, enabled) {
            model.changeTweak(tweak, if (it) tweak.on else tweak.off)
        }
        is Choice -> Options(tweak, tweak.options, value, enabled, model)
        is Combination -> Options(tweak, tweak.options, value, enabled, model)
        is Several -> SeveralOptions(tweak, value, enabled, model)
    }
}

@Composable
private fun Options(tweak: Tweak, options: List<Pair<String, String>>, value: String, enabled: Boolean, model: MainViewModel) =
    Column {
        Text(stringResource(tweak.label))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val known = options.any { same(it.second, value) }
            // A value set elsewhere is shown as it is stored.
            (if (known) options else options + (value.replace(",", " × ") to value)).forEach { (text, option) ->
                FilterChip(
                    selected = same(option, value),
                    onClick = { model.changeTweak(tweak, option) },
                    enabled = enabled,
                    label = { Text(text) },
                )
            }
        }
    }

@Composable
private fun SeveralOptions(tweak: Several, value: String, enabled: Boolean, model: MainViewModel) = Column {
    Text(stringResource(tweak.label))
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        tweak.options.forEach { (text, entry) ->
            FilterChip(
                selected = entry in tweak.entries(value),
                onClick = { model.changeTweak(tweak, tweak.switched(value, entry)) },
                enabled = enabled,
                label = { Text(text) },
            )
        }
    }
}

/** "1" and "1.0" are the same, but not every value is a number. */
private fun same(a: String, b: String) = a == b || a.toFloatOrNull().let { it != null && it == b.toFloatOrNull() }
