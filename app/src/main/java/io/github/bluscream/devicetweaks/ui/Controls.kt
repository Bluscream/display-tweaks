package io.github.bluscream.devicetweaks.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedIconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import io.github.bluscream.devicetweaks.R

@Composable
fun SwitchRow(label: String, on: Boolean, enabled: Boolean = true, onChange: (Boolean) -> Unit) {
    val mayChange = enabled && LocalMayChange.current
    Row(
        Modifier.fillMaxWidth().toggleable(on, enabled = mayChange, role = Role.Switch, onValueChange = onChange),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, Modifier.weight(1f))
        Switch(checked = on, onCheckedChange = null, enabled = mayChange)
    }
}

/**
 * A slider that follows [value] but keeps its own position while it is dragged. [onDrag] runs on every step,
 * for changes that are cheap; [onDone] runs once, when the finger lifts. The button next to it goes back to [default].
 */
@Composable
fun LabelledSlider(
    label: @Composable (Float) -> String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    default: Float,
    enabled: Boolean = true,
    onDrag: (Float) -> Unit = {},
    onDone: (Float) -> Unit = {},
) = Column {
    val mayChange = enabled && LocalMayChange.current
    var position by remember { mutableFloatStateOf(value) }
    val slider = remember { SliderState(value, 0, range) }
    LaunchedEffect(value) {
        position = value
        slider.value = value
    }
    Text(label(position))
    fun move(to: Float) {
        slider.value = to
        position = to
        onDrag(to)
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Slider(
            state = slider,
            modifier = Modifier.weight(1f),
            enabled = mayChange,
            onValueChange = ::move,
            onValueChangeFinished = { onDone(position) },
        )
        // Compared as shown, because stored values are rounded.
        ResetButton(mayChange && label(position) != label(default)) {
            move(default)
            onDone(default)
        }
    }
}

/** A small circle that puts the slider next to it back to its default. */
@Composable
fun ResetButton(enabled: Boolean, onClick: () -> Unit) =
    OutlinedIconButton(onClick, Modifier.padding(start = 8.dp).size(36.dp), enabled) {
        Icon(Icons.Rounded.RestartAlt, stringResource(R.string.reset), Modifier.size(20.dp))
    }
