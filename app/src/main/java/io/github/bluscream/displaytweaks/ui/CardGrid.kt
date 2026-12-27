package io.github.bluscream.displaytweaks.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp

/** Narrower than this, buttons and slider labels start to wrap. */
private val MIN_COLUMN = 380.dp

/** Wider than this, a switch is too far from its label. */
private val MAX_COLUMN = 720.dp
private val GAP = 12.dp

/** Puts every item into the column that is the shortest so far, so that the first ones stay at the top. */
fun assignColumns(heights: List<Int>, columns: Int, gap: Int): List<Int> {
    val bottoms = IntArray(columns)
    return heights.map { height ->
        val column = bottoms.indices.minBy { bottoms[it] }
        bottoms[column] += height + gap
        column
    }
}

private class Placement {
    var columns = 0
    var assigned = emptyList<Int>()
}

/** Cards in as many columns as fit: one on a phone, several on a tablet. */
@Composable
fun CardGrid(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    // Kept while the cards stay the same: one that grows by a line must not send others to another column.
    val placement = remember { Placement() }
    Layout(content, modifier) { cards, constraints ->
        val gap = GAP.roundToPx()
        val fitting = (constraints.maxWidth + gap) / (MIN_COLUMN.roundToPx() + gap)
        val columns = fitting.coerceAtMost(cards.size).coerceAtLeast(1)
        val width = ((constraints.maxWidth - gap * (columns - 1)) / columns).coerceAtMost(MAX_COLUMN.roundToPx())
        val placeables = cards.map { it.measure(Constraints.fixedWidth(width)) }
        if (placement.columns != columns || placement.assigned.size != cards.size) {
            placement.columns = columns
            placement.assigned = assignColumns(placeables.map { it.height }, columns, gap)
        }
        val bottoms = IntArray(columns)
        val tops = placeables.mapIndexed { index, card ->
            val column = placement.assigned[index]
            bottoms[column].also { bottoms[column] += card.height + gap }
        }
        val left = (constraints.maxWidth - width * columns - gap * (columns - 1)) / 2
        layout(constraints.maxWidth, (bottoms.max() - gap).coerceAtLeast(0)) {
            placeables.forEachIndexed { index, card ->
                card.placeRelative(left + placement.assigned[index] * (width + gap), tops[index])
            }
        }
    }
}
