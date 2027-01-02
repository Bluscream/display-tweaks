package io.github.bluscream.devicetweaks.help

import io.github.bluscream.devicetweaks.automation.Command
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class HelpPageTest {
    private val pages = File("../docs/pages/help").listFiles().orEmpty().map { parseHelpPage(it.nameWithoutExtension, it.readText()) }
    private val links = Regex("]\\(([^)]+)\\)")

    @Test
    fun `every page has a title, its own place and an address of its own`() {
        assertTrue(pages.size >= 9)
        pages.forEach { assertTrue(it.name, it.title.isNotBlank() && it.description.isNotBlank() && it.sections.isNotEmpty()) }
        assertEquals(pages.size, pages.map { it.order }.toSet().size)
        pages.forEach { assertEquals(if (it.name == "index") "/" else "/${it.name}/", it.path) }
    }

    private fun exists(target: String): Boolean {
        val page = pages.firstOrNull { it.name == target.substringBefore('#') } ?: return false
        return '#' !in target || page.sections.any { it.title?.let(::anchorOf) == target.substringAfter('#') }
    }

    @Test
    fun `every card leads to a chapter that exists`() = HelpTopic.entries.forEach { assertTrue("$it: ${it.target}", exists(it.target)) }

    @Test
    fun `chapters are named as on the website`() = assertEquals("as-a-device-through-mqtt", anchorOf("As a device, through MQTT"))

    @Test
    fun `links lead to a page that exists or to a secure address`() = pages.forEach { page ->
        links.findAll(page.text).map { it.groupValues[1] }.forEach { link ->
            val name = linkedPage(link)
            assertTrue("${page.name}: $link", if (name == null) link.startsWith("https://") else exists(name))
        }
    }

    @Test
    fun `the automation page lists every command and the real package`() {
        val text = pages.single { it.name == "automation" }.text
        Command.entries.forEach { assertTrue(it.name, "`${it.name}`" in text) }
        assertTrue("`${Command::class.java.packageName.substringBeforeLast('.')}/.automation.CommandReceiver`" in text)
    }

    @Test
    fun `marks for the website stay out of the app`() = pages.forEach { assertFalse(it.name, "{%" in it.text) }

    @Test
    fun `chapters keep their order, and text before the first one has no title`() {
        val page = parseHelpPage("x", "---\ntitle: T\ndescription: D: d\norder: 3\npermalink: /x/\n---\n\nIntro\n\n## One\n\n### Small\n\na\n\n## Two\n\nb\n")
        assertEquals("D: d", page.description)
        assertEquals(listOf(HelpSection(null, "Intro"), HelpSection("One", "### Small\n\na"), HelpSection("Two", "b")), page.sections)
    }

    @Test
    fun `a chapter has its own address on the website`() {
        val page = pages.single { it.name == "safety" }
        assertTrue(page.addressOf(page.sections.single { it.title == "Settings as a file" }).endsWith("/device-tweaks-app/safety/#settings-as-a-file"))
        assertEquals(page.address, page.addressOf(HelpSection(null, "")))
    }

    @Test
    fun `wrapped lists are joined, and code isn't`() {
        val page = parseHelpPage("x", "---\ntitle: T\ndescription: D\norder: 3\npermalink: /x/\n---\n\n- one\n  more\n- two\n\n```sh\na \\\n  b\n```\n")
        assertEquals("- one more\n- two\n\n```sh\na \\\n  b\n```", page.text)
    }

    @Test
    fun `only links to pages stay in the app`() {
        assertEquals("home-assistant", linkedPage("home-assistant.md"))
        assertEquals("safety#panic", linkedPage("safety.md#panic"))
        assertNull(linkedPage("https://example.org/readme.md"))
    }
}
