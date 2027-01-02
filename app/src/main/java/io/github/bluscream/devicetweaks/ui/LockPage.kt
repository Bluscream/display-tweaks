package io.github.bluscream.devicetweaks.ui

import android.view.KeyEvent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.bluscream.devicetweaks.R
import io.github.bluscream.devicetweaks.help.HelpTopic
import io.github.bluscream.devicetweaks.overlay.AtTimeout
import io.github.bluscream.devicetweaks.overlay.Effects
import io.github.bluscream.devicetweaks.overlay.EffectsService
import io.github.bluscream.devicetweaks.overlay.TouchLockTile

/** "KEYCODE_VOLUME_UP" becomes "Volume up". */
fun keyName(keyCode: Int): String = KeyEvent.keyCodeToString(keyCode).removePrefix("KEYCODE_")
    .replace('_', ' ').lowercase().replaceFirstChar(Char::uppercase)

@Composable
fun LockPage(effects: Effects, service: EffectsService.Status, model: MainViewModel) {
    Section(stringResource(R.string.page_lock), HelpTopic.TOUCH_LOCK) {
        Button(onClick = { EffectsService.lockTouches() }, enabled = service.running) {
            Text(stringResource(R.string.lock_now))
        }
        TileButton(TouchLockTile::class.java, R.string.lock_tile, R.drawable.ic_lock)
        ServiceHint(service.running)
        Part(stringResource(R.string.unlock_with))
        val key = if (effects.unlockKey == 0) stringResource(R.string.no_key) else keyName(effects.unlockKey)
        Text(stringResource(if (service.learningKey) R.string.press_key else R.string.unlock_key, key))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = { EffectsService.learnKey(!service.learningKey) },
                enabled = service.running,
            ) { Text(stringResource(if (service.learningKey) R.string.undo else R.string.choose_key)) }
            OutlinedButton(onClick = { model.changeEffects { copy(unlockKey = 0) } }, enabled = effects.unlockKey != 0) {
                Text(stringResource(R.string.clear_key))
            }
        }
        SwitchRow(stringResource(R.string.floating_button), effects.floatingButton || effects.unlockKey == 0, enabled = effects.unlockKey != 0) {
            model.changeEffects { copy(floatingButton = it) }
        }
        if (effects.unlockKey == 0) {
            Text(stringResource(R.string.floating_button_required), style = MaterialTheme.typography.bodySmall)
        } else if (!effects.floatingButton && effects.showsButton) {
            Text(stringResource(R.string.floating_button_until), style = MaterialTheme.typography.bodySmall)
        }
        Part(stringResource(R.string.at_timeout))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AtTimeout.entries.forEach { choice ->
                FilterChip(
                    selected = effects.atTimeout == choice,
                    onClick = { model.changeEffects { copy(atTimeout = choice) } },
                    label = {
                        Text(stringResource(if (choice == AtTimeout.KEEP) R.string.timeout_keep else R.string.timeout_dim))
                    },
                )
            }
        }
    }
    // A key pressed after leaving the page must not become the unlock key.
    DisposableEffect(Unit) { onDispose { EffectsService.learnKey(false) } }
}
