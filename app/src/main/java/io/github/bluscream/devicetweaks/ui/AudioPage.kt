package io.github.bluscream.devicetweaks.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.bluscream.devicetweaks.R
import io.github.bluscream.devicetweaks.audio.LOUDEST_BOOST
import io.github.bluscream.devicetweaks.audio.QUIETEST_GAIN
import io.github.bluscream.devicetweaks.help.HelpTopic
import io.github.bluscream.devicetweaks.tweaks.SOUND_TWEAKS
import kotlin.math.roundToInt

@Composable
fun AudioPage(state: UiState, model: MainViewModel) {
    Section(stringResource(R.string.gain_title), HelpTopic.VOLUME, listOf(Right.SHELL)) {
        val problem by model.boostProblem.collectAsStateWithLifecycle()
        val gain = state.gain ?: 0
        if (state.gain == null) Text(stringResource(R.string.gain_unknown), color = MaterialTheme.colorScheme.error)
        // Quieter needs a shell, louder doesn't.
        val quietest = if (state.access.canRunCommands) QUIETEST_GAIN else 0
        key(quietest) {
            LabelledSlider(
                label = { stringResource(R.string.gain_value, it.roundToInt()) },
                value = gain.toFloat(), range = quietest.toFloat()..LOUDEST_BOOST.toFloat(), default = 0f,
                onDone = { model.setGain(it.roundToInt()) },
            )
        }
        problem?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        Text(stringResource(R.string.gain_warning), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
        if (state.access.couldHave(Right.SHELL)) {
            Part(stringResource(R.string.tweaks_sound))
            Needs(Right.SHELL, state.access) { Tweaks(SOUND_TWEAKS, state, model) }
        }
    }
}
