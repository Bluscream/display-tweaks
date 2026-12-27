package io.github.bluscream.displaytweaks.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.bluscream.displaytweaks.R
import io.github.bluscream.displaytweaks.display.Borders
import io.github.bluscream.displaytweaks.display.MAX_BORDER_PERCENT
import io.github.bluscream.displaytweaks.display.ScreenSize
import io.github.bluscream.displaytweaks.overlay.Effects
import io.github.bluscream.displaytweaks.overlay.EffectsService
import io.github.bluscream.displaytweaks.overlay.MAX_ZOOM_PERCENT
import kotlin.math.roundToInt

@Composable
fun Underscan(borders: Borders, hasRoot: Boolean, model: MainViewModel) = Section(stringResource(R.string.underscan)) {
    Text(stringResource(R.string.underscan_text), style = MaterialTheme.typography.bodySmall)
    if (!hasRoot) {
        Text(stringResource(R.string.needs_root))
        return@Section
    }
    // The mode keeps the panel's own size while the picture is shrunk.
    val mode = LocalContext.current.display.mode
    val panel = ScreenSize(mode.physicalWidth, mode.physicalHeight)
    var draft by remember(borders) { mutableStateOf(borders) }
    var together by rememberSaveable { mutableStateOf(borders.run { left == top && top == right && right == bottom }) }
    SwitchRow(stringResource(R.string.all_sides), together) { together = it }
    val widest = panel.width * MAX_BORDER_PERCENT / 100
    val tallest = panel.height * MAX_BORDER_PERCENT / 100
    if (together) {
        Border(R.string.border_all, draft.left, widest) { draft = Borders(it, it, it, it) }
    } else {
        Border(R.string.border_left, draft.left, widest) { draft = draft.copy(left = it) }
        Border(R.string.border_right, draft.right, widest) { draft = draft.copy(right = it) }
        Border(R.string.border_top, draft.top, tallest) { draft = draft.copy(top = it) }
        Border(R.string.border_bottom, draft.bottom, tallest) { draft = draft.copy(bottom = it) }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(onClick = { model.tryBorders(draft, panel) }, enabled = draft != borders) {
            Text(stringResource(R.string.try_out))
        }
        OutlinedButton(onClick = { model.tryBorders(Borders(), panel) }, enabled = !borders.isNone) {
            Text(stringResource(R.string.reset))
        }
    }
}

@Composable
private fun Border(@StringRes label: Int, pixels: Int, most: Int, onChange: (Int) -> Unit) = LabelledSlider(
    label = { stringResource(label, it.roundToInt()) },
    value = pixels.toFloat(),
    range = 0f..most.toFloat(),
    default = 0f,
    onDrag = { onChange(it.roundToInt()) },
)

@Composable
fun Overscan(effects: Effects, hasRoot: Boolean, service: EffectsService.Status, model: MainViewModel) =
    Section(stringResource(R.string.overscan)) {
        Text(stringResource(R.string.overscan_text), style = MaterialTheme.typography.bodySmall)
        if (!hasRoot) Text(stringResource(R.string.overscan_frame), style = MaterialTheme.typography.bodySmall)
        LabelledSlider(
            label = { stringResource(R.string.zoom, it.roundToInt()) },
            value = effects.zoomPercent.toFloat(),
            range = 0f..MAX_ZOOM_PERCENT.toFloat(),
            default = 0f,
            enabled = service.running,
            // Not while dragging: the slider would move away under the finger.
            onDone = { model.setZoom(it.roundToInt()) },
        )
        if (service.zoomPinned) Text(stringResource(R.string.zoom_pinned), color = MaterialTheme.colorScheme.error)
        val zoomed = service.running && !service.zoomPinned && effects.zoomPercent > 0
        LabelledSlider(
            label = { stringResource(R.string.shift_x, (it * 100).roundToInt()) },
            value = effects.shiftX, range = -1f..1f, default = 0f, enabled = zoomed,
            onDone = { model.changeEffects { copy(shiftX = it) } },
        )
        LabelledSlider(
            label = { stringResource(R.string.shift_y, (it * 100).roundToInt()) },
            value = effects.shiftY, range = -1f..1f, default = 0f, enabled = zoomed,
            onDone = { model.changeEffects { copy(shiftY = it) } },
        )
        OutlinedButton(
            onClick = { model.setZoom(0) },
            enabled = effects.zoomPercent > 0,
        ) { Text(stringResource(R.string.reset)) }
        ServiceHint(service.running)
    }
