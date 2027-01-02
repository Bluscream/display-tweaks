package io.github.bluscream.devicetweaks.help

import android.content.res.AssetManager

/** The page of this name has a tab of its own. */
const val ABOUT = "about"

private const val FOLDER = "help"
private const val WEBSITE = "https://bluscream.github.io/device-tweaks-app"

/** One chapter of a page. The text before the first heading has no title. */
data class HelpSection(val title: String?, val text: String)

/** A page that the website shows too. Its settings for the website are at the top of the file. */
data class HelpPage(val name: String, val title: String, val description: String, val order: Int, val path: String, val text: String) {
    val address get() = WEBSITE + path

    /** Where the website has this [section]. What comes before the first heading is at the top. */
    fun addressOf(section: HelpSection) = address + section.title?.let { "#" + anchorOf(it) }.orEmpty()

    val sections: List<HelpSection>
        get() = text.split(Regex("^## ", RegexOption.MULTILINE)).mapIndexedNotNull { index, part ->
            if (index == 0) part.trim().takeIf(String::isNotEmpty)?.let { HelpSection(null, it) }
            else HelpSection(part.substringBefore('\n').trim(), part.substringAfter('\n', "").trim())
        }
}

fun parseHelpPage(name: String, file: String): HelpPage {
    val (_, head, text) = file.split(Regex("^---\n", RegexOption.MULTILINE), limit = 3)
    val values = head.trim().lines().associate { it.substringBefore(": ") to it.substringAfter(": ") }
    return HelpPage(
        name, values.getValue("title"), values.getValue("description"), values.getValue("order").toInt(), values.getValue("permalink"),
        // Only tells the website's template language to leave the text alone.
        unwrapped(text.replace("{% raw %}", "").replace("{% endraw %}", "").trim()),
    )
}

/** Joins the wrapped lines of lists, because the app would show their indentation as extra spaces. Code stays as it is. */
private fun unwrapped(text: String): String {
    var isCode = false
    return text.lines().fold(mutableListOf<String>()) { lines, line ->
        if (line.startsWith("```")) isCode = !isCode
        val goesOn = !isCode && line.startsWith("  ") && line.trim().let { it.isNotEmpty() && !it.startsWith("- ") }
        if (goesOn && lines.lastOrNull().orEmpty().isNotBlank()) lines[lines.lastIndex] += " " + line.trim() else lines += line
        lines
    }.joinToString("\n")
}

/** Where a link inside of the help leads to, as "page" or "page#chapter", or null if it leads out. */
fun linkedPage(link: String): String? = Regex("([a-z-]+)\\.md(#[a-z0-9-]+)?").matchEntire(link)?.destructured?.let { (page, chapter) -> page + chapter }

fun helpPages(assets: AssetManager): List<HelpPage> = assets.list(FOLDER).orEmpty().map { file ->
    parseHelpPage(file.removeSuffix(".md"), assets.open("$FOLDER/$file").bufferedReader().use { it.readText() })
}.sortedBy { it.order }
