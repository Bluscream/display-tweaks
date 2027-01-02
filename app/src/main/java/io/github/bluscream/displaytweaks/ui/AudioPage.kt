package io.github.bluscream.displaytweaks.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.bluscream.displaytweaks.R
import io.github.bluscream.displaytweaks.audio.LOUDEST_BOOST
import io.github.bluscream.displaytweaks.audio.QUIETEST_GAIN
import io.github.bluscream.displaytweaks.audio.USUAL_BOOST
import io.github.bluscream.displaytweaks.tweaks.SOUND_TWEAKS
import kotlin.math.roundToInt

@Composable
fun AudioPage(state: UiState, model: MainViewModel) {
    Section(stringResource(R.string.gain_title)) {
        var isMore by rememberSaveable { mutableStateOf(false) }
        val problem by model.boostProblem.collectAsStateWithLifecycle()
        val gain = state.gain ?: 0
        if (state.gain == null) Text(stringResource(R.string.gain_unknown), color = MaterialTheme.colorScheme.error)
        val loudest = if (isMore || gain > USUAL_BOOST) LOUDEST_BOOST else USUAL_BOOST
        // Quieter needs a shell, louder doesn't.
        val quietest = if (state.access.canRunCommands) QUIETEST_GAIN else 0
        androidx.compose.runtime.key(loudest, quietest) {
            LabelledSlider(
                label = { stringResource(R.string.gain_value, it.roundToInt()) },
                value = gain.toFloat(), range = quietest.toFloat()..loudest.toFloat(), default = 0f,
                onDone = { model.setGain(it.roundToInt()) },
            )
        }
        problem?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        SwitchRow(stringResource(R.string.gain_more, LOUDEST_BOOST), isMore) { isMore = it }
        Text(stringResource(R.string.gain_text), style = MaterialTheme.typography.bodySmall)
        Text(stringResource(R.string.gain_warning), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
    }
    Section(stringResource(R.string.tweaks_sound)) { Tweaks(SOUND_TWEAKS, state, model) }
}
