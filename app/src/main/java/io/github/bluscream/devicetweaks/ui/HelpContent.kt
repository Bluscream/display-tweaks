package io.github.bluscream.devicetweaks.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.LocalWindowInfo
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
import io.github.bluscream.devicetweaks.R
import io.github.bluscream.devicetweaks.help.ABOUT
import io.github.bluscream.devicetweaks.help.HelpPage
import io.github.bluscream.devicetweaks.help.HelpSection
import io.github.bluscream.devicetweaks.help.anchorOf
import io.github.bluscream.devicetweaks.help.helpPages
import io.github.bluscream.devicetweaks.help.linkedPage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
private fun rememberHelp(): List<HelpPage> {
    val assets = LocalContext.current.assets
    val pages by produceState(emptyList<HelpPage>()) { value = withContext(Dispatchers.IO) { helpPages(assets) } }
    return pages
}

/** The list of pages, or the one that [open] names, as "page" or "page#chapter". */
@Composable
fun HelpContent(open: String?, onOpen: (String?) -> Unit, onBack: () -> Unit, onLink: (String) -> Unit, onWeb: (String) -> Unit) {
    val pages = rememberHelp()
    val page = pages.firstOrNull { it.name == open?.substringBefore('#') }
    if (page == null) {
        CardGrid {
            pages.filter { it.name != ABOUT }.forEach {
                Card(onClick = { onOpen(it.name) }, Modifier.fillMaxWidth()) {
                    Row(Modifier.padding(start = 16.dp, top = 8.dp, end = 8.dp, bottom = 16.dp)) {
                        Column(Modifier.weight(1f).padding(top = 8.dp), Arrangement.spacedBy(4.dp)) {
                            Text(it.title, style = MaterialTheme.typography.titleMedium)
                            Text(it.description)
                        }
                        WebIcon(it.title) { onWeb(it.address) }
                    }
                }
            }
        }
        return
    }
    BackHandler(onBack = onBack)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        OutlinedButton(onClick = { onOpen(null) }) { Text(stringResource(R.string.help_back)) }
        Text(page.title, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
        WebIcon(page.title) { onWeb(page.address) }
    }
    // One column, unlike everywhere else: a page is read from top to bottom, and its tables need the width.
    Links(onLink, onWeb) {
        Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp)) {
            key(open) {
                val wanted = open?.substringAfter('#', "").orEmpty()
                page.sections.forEach { section ->
                    val isWanted = wanted.isNotEmpty() && section.title?.let(::anchorOf) == wanted
                    Box(if (isWanted) Modifier.broughtToTop() else Modifier) { Chapter(section) { onWeb(page.addressOf(section)) } }
                }
            }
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
            Section(stringResource(R.string.app_name), action = { WebIcon(page.title) { onWeb(page.address) } }) {
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Image(icon, contentDescription = null, Modifier.size(64.dp))
                    Text(stringResource(R.string.about_version, info.versionName.orEmpty(), PackageInfoCompat.getLongVersionCode(info)))
                }
                page.sections.filter { it.title == null }.forEach { MarkdownText(it.text) }
            }
            page.sections.filter { it.title != null }.forEach { Chapter(it) { onWeb(page.addressOf(it)) } }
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
private fun Chapter(section: HelpSection, onWeb: () -> Unit) =
    if (section.title == null) Card(Modifier.fillMaxWidth()) { Column(Modifier.padding(16.dp)) { MarkdownText(section.text) } }
    else Section(section.title, action = { WebIcon(section.title, onWeb) }) { MarkdownText(section.text) }

/** Opens the same place on the website. */
@Composable
private fun WebIcon(title: String, onClick: () -> Unit) = IconButton(onClick, Modifier.size(36.dp)) {
    Icon(
        Icons.AutoMirrored.Rounded.OpenInNew, stringResource(R.string.help_web, title), Modifier.size(20.dp),
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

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

/** Scrolls so far that this is at the top, or as far as the page goes. */
@Composable
private fun Modifier.broughtToTop(): Modifier {
    val requester = remember { BringIntoViewRequester() }
    val height = LocalWindowInfo.current.containerSize.height.toFloat()
    // Not again after the screen was turned: the position is kept then.
    var isDone by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        if (isDone) return@LaunchedEffect
        // Once its place is known.
        withFrameNanos {}
        // As high as the window, because something smaller would only be moved to the lower edge.
        requester.bringIntoView(Rect(0f, 0f, 1f, height))
        isDone = true
    }
    return bringIntoViewRequester(requester)
}
