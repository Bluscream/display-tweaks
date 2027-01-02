package io.github.bluscream.devicetweaks.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Card
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.bluscream.devicetweaks.R
import io.github.bluscream.devicetweaks.help.HelpTopic
import io.github.bluscream.devicetweaks.privilege.BackendState

/** What every card needs to know for its pills. */
data class CardLinks(val access: AccessState = AccessState(), val openHelp: (String) -> Unit = {}, val openAccess: () -> Unit = {})

val LocalCardLinks = compositionLocalOf { CardLinks() }

/** Lower than Android's 48 dp, or the pills would push the text away from the heading. */
private val PILL_TOUCH = 36.dp

/** A card. [help] is its chapter, [needs] what it can't be changed without, and [action] goes into its upper right corner. */
@Composable
fun Section(
    title: String,
    help: HelpTopic? = null,
    needs: List<Right> = emptyList(),
    action: @Composable () -> Unit = {},
    content: @Composable ColumnScope.() -> Unit,
) = Card(Modifier.fillMaxWidth()) {
    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            Locks(needs)
            if (help != null) HelpPill(help, title)
            action()
        }
        content()
    }
}

/** A heading inside of a card. */
@Composable
fun Part(title: String, needs: List<Right> = emptyList(), help: HelpTopic? = null) {
    HorizontalDivider()
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
        Locks(needs)
        if (help != null) HelpPill(help, title)
    }
}

@Composable
fun HelpPill(topic: HelpTopic, title: String) {
    val links = LocalCardLinks.current
    val about = stringResource(R.string.help_about, title)
    LinkPill("?", MaterialTheme.colorScheme.secondaryContainer, Modifier.semantics { contentDescription = about }) { links.openHelp(topic.target) }
}

/** One for each right that the device could give but the app doesn't have. They lead to where it can be allowed. */
@Composable
fun Locks(needs: List<Right>) {
    val links = LocalCardLinks.current
    links.access.missing(needs).forEach { right ->
        val name = stringResource(links.access.nameOf(right))
        LinkPill("🔒 $name", MaterialTheme.colorScheme.tertiaryContainer, onClick = links.openAccess)
    }
}

/** Which of these [needs] to show a lock for. */
fun AccessState.missing(needs: List<Right>) = needs.filter { couldHave(it) && !has(it) }

/** Root can run everything that Shizuku can, so without Shizuku that is what to ask for. */
private fun AccessState.nameOf(right: Right) = when (right) {
    Right.SHELL -> if (hasShizukuApp || shizuku != BackendState.MISSING) R.string.shizuku else R.string.root
    Right.ROOT -> R.string.root
    Right.OWNER -> R.string.dhizuku
}

@Composable
private fun LinkPill(text: String, color: Color, modifier: Modifier = Modifier, onClick: () -> Unit) =
    CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides PILL_TOUCH) {
        Surface(onClick, modifier, shape = CircleShape, color = color) {
            Text(text, Modifier.padding(horizontal = 10.dp, vertical = 2.dp), style = MaterialTheme.typography.labelMedium)
        }
    }
