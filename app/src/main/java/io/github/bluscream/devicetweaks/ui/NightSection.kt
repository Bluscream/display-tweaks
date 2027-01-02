package io.github.bluscream.devicetweaks.ui

import androidx.annotation.StringRes
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import io.github.bluscream.devicetweaks.R
import io.github.bluscream.devicetweaks.help.HelpTopic
import io.github.bluscream.devicetweaks.night.NightModeTile
import io.github.bluscream.devicetweaks.night.NightPart
import io.github.bluscream.devicetweaks.night.NightState

private val NightPart.label
    @StringRes get() = when (this) {
        NightPart.DARK_THEME -> R.string.night_dark_theme
        NightPart.NIGHT_LIGHT -> R.string.night_light
        NightPart.EXTRA_DIM -> R.string.extra_dim
        NightPart.DO_NOT_DISTURB -> R.string.night_dnd
        NightPart.TORCH_OFF -> R.string.night_torch
        NightPart.LEDS_OFF -> R.string.night_leds
    }

@Composable
fun NightSection(night: NightState, access: AccessState, serviceRunning: Boolean, model: MainViewModel) =
    Section(stringResource(R.string.night_mode), HelpTopic.NIGHT_MODE, listOf(Right.SHELL, Right.ROOT)) {
        SwitchRow(stringResource(R.string.night_mode_on), night.active, access.canRunCommands || night.active) {
            model.setNightMode(it)
        }
        HorizontalDivider()
        Text(
            stringResource(if (night.active) R.string.night_parts_locked else R.string.night_parts),
            style = MaterialTheme.typography.bodySmall,
        )
        NightPart.entries.filter { it != NightPart.LEDS_OFF || access.couldHave(Right.ROOT) }.forEach { part ->
            val possible = part != NightPart.LEDS_OFF || access.hasRoot
            SwitchRow(stringResource(part.label), part in night.parts && possible, !night.active && possible) {
                model.setNightPart(part, it)
            }
        }
        TileButton(NightModeTile::class.java, R.string.night_tile, R.drawable.ic_night)
        if (NightPart.TORCH_OFF in night.parts) ServiceHint(serviceRunning)
    }
