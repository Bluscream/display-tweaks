package io.github.bluscream.displaytweaks.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Card
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.core.content.pm.PackageInfoCompat
import androidx.core.graphics.drawable.toBitmap
import com.mikepenz.markdown.compose.components.markdownComponents
import com.mikepenz.markdown.compose.elements.MarkdownTable
import com.mikepenz.markdown.compose.elements.MarkdownTableRow
import com.mikepenz.markdown.m3.Markdown
import com.mikepenz.markdown.m3.markdownColor
import com.mikepenz.markdown.m3.markdownTypography
import com.mikepenz.markdown.model.MarkdownTableColumnWidth
import com.mikepenz.markdown.model.markdownDimens
import com.mikepenz.markdown.model.rememberMarkdownState
import io.github.bluscream.displaytweaks.R
import io.github.bluscream.displaytweaks.help.ABOUT
import io.github.bluscream.displaytweaks.help.HelpPage
import io.github.bluscream.displaytweaks.help.HelpSection
import io.github.bluscream.displaytweaks.help.helpPages
import io.github.bluscream.displaytweaks.help.linkedPage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
private fun rememberHelp(): List<HelpPage> {
    val assets = LocalContext.current.assets
    val pages by produceState(emptyList<HelpPage>()) { value = withContext(Dispatchers.IO) { helpPages(assets) } }
    return pages
}

/** The list of pages, or the one called [open]. */
@Composable
fun HelpContent(open: String?, onOpen: (String?) -> Unit, onLink: (String) -> Unit, onWeb: (String) -> Unit) {
    val pages = rememberHelp()
    val page = pages.firstOrNull { it.name == open }
    if (page == null) {
        Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp)) {
            pages.filter { it.name != ABOUT }.forEach {
                Card(onClick = { onOpen(it.name) }, Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), Arrangement.spacedBy(4.dp)) {
                        Text(it.title, style = MaterialTheme.typography.titleMedium)
                        Text(it.description)
                    }
                }
            }
        }
        return
    }
    BackHandler { onOpen(null) }
    Text(page.title, style = MaterialTheme.typography.titleLarge)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(onClick = { onOpen(null) }) { Text(stringResource(R.string.help_back)) }
        OutlinedButton(onClick = { onWeb(page.address) }) { Text(stringResource(R.string.help_web)) }
    }
    // One column, unlike everywhere else: a page is read from top to bottom, and its tables need the width.
    Links(onLink, onWeb) {
        Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp)) {
            key(page.name) { page.sections.forEach { Chapter(it) } }
        }
    }
}

@Composable
fun AboutContent(onLink: (String) -> Unit, onWeb: (String) -> Unit) {
    val page = rememberHelp().firstOrNull { it.name == ABOUT } ?: return
    val context = LocalContext.current
    val info = remember { context.packageManager.getPackageInfo(context.packageName, 0) }
    val icon = remember { context.packageManager.getApplicationIcon(context.packageName).toBitmap().asImageBitmap() }
    Links(onLink, onWeb) {
        CardGrid {
            Section(stringResource(R.string.app_name)) {
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Image(icon, contentDescription = null, Modifier.size(64.dp))
                    Text(stringResource(R.string.about_version, info.versionName.orEmpty(), PackageInfoCompat.getLongVersionCode(info)))
                }
                page.sections.filter { it.title == null }.forEach { MarkdownText(it.text) }
                OutlinedButton(onClick = { onWeb(page.address) }) { Text(stringResource(R.string.help_web)) }
            }
            page.sections.filter { it.title != null }.forEach { Chapter(it) }
        }
    }
}

/** Links between the pages stay in the app. */
@Composable
private fun Links(onPage: (String) -> Unit, onWeb: (String) -> Unit, content: @Composable () -> Unit) {
    val handler = object : UriHandler {
        override fun openUri(uri: String) = linkedPage(uri)?.let(onPage) ?: onWeb(uri)
    }
    CompositionLocalProvider(LocalUriHandler provides handler, content)
}

@Composable
private fun Chapter(section: HelpSection) =
    if (section.title == null) Card(Modifier.fillMaxWidth()) { Column(Modifier.padding(16.dp)) { MarkdownText(section.text) } }
    else Section(section.title) { MarkdownText(section.text) }

@Composable
private fun MarkdownText(text: String) = Markdown(
    // At once, because the grid places the cards by their first height.
    rememberMarkdownState(text, immediate = true),
    modifier = Modifier.fillMaxWidth(),
    colors = markdownColor(text = LocalContentColor.current),
    typography = markdownTypography(
        table = MaterialTheme.typography.bodyMedium,
        inlineCode = TextStyle(fontFamily = FontFamily.Monospace),
        // Only the colour and the line, so that a link is as large as the text around it.
        textLink = TextLinkStyles(SpanStyle(color = MaterialTheme.colorScheme.primary, textDecoration = TextDecoration.Underline)),
    ),
    dimens = markdownDimens(tableCellPadding = 8.dp),
    components = markdownComponents(
        table = { table ->
            MarkdownTable(
                table.content, table.node, table.typography.table,
                columnWidth = { MarkdownTableColumnWidth.Fit() },
                // Whole cells: on their own they end after one line.
                rowBlock = { content, row, width, style ->
                    MarkdownTableRow(content, row, width, style, verticalAlignment = Alignment.Top, maxLines = Int.MAX_VALUE)
                },
            )
        },
    ),
)
