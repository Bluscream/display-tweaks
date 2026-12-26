package io.github.bluscream.displaytweaks.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.selection.toggleable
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
import androidx.compose.ui.semantics.Role

@Composable
fun SwitchRow(label: String, on: Boolean, enabled: Boolean = true, onChange: (Boolean) -> Unit) = Row(
    Modifier.fillMaxWidth().toggleable(on, enabled = enabled, role = Role.Switch, onValueChange = onChange),
    verticalAlignment = Alignment.CenterVertically,
) {
    Text(label, Modifier.weight(1f))
    Switch(checked = on, onCheckedChange = null, enabled = enabled)
}

/**
 * A slider that follows [value] but keeps its own position while it is dragged. [onDrag] runs on every step,
 * for changes that are cheap; [onDone] runs once, when the finger lifts.
 */
@Composable
fun LabelledSlider(
    label: @Composable (Float) -> String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    enabled: Boolean = true,
    onDrag: (Float) -> Unit = {},
    onDone: (Float) -> Unit = {},
) = Column {
    var position by remember { mutableFloatStateOf(value) }
    val slider = remember { SliderState(value, 0, range) }
    LaunchedEffect(value) {
        position = value
        slider.value = value
    }
    Text(label(position))
    Slider(
        state = slider,
        enabled = enabled,
        onValueChange = {
            slider.value = it
            position = it
            onDrag(it)
        },
        onValueChangeFinished = { onDone(position) },
    )
}
