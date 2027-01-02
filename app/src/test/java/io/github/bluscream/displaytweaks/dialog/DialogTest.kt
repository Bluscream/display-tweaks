package io.github.bluscream.displaytweaks.dialog

import org.json.JSONObject
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class DialogTest {
    private val hosts = listOf("192.168.1.5", "home.example.org:8123")

    private fun parse(vararg extras: Pair<String, String>) = dialogRequest(hosts, { "new" }, extras.toMap()::get)

    private fun refuse(vararg extras: Pair<String, String>) {
        val all = arrayOf("title" to "Hi") + extras
        assertThrows(all.joinToString(), RefusedException::class.java) { parse(*all) }
    }

    @Test
    fun `a full request is read and a short one gets defaults`() {
        val full = parse(
            "id" to "door", "title" to "Door", "message" to "Open?", "from" to "Home Assistant",
            "buttons" to """[{"id":"yes","label":"Yes, \"now\""},{"id":"no","label":"No"}]""",
            "answer_url" to "http://192.168.1.5:8123/api/webhook/abc", "image" to "https://home.example.org:8123/local/a.png",
            "timeout" to "60", "dismissible" to "false", "wake" to "true",
        )
        assertEquals(listOf(DialogButton("yes", "Yes, \"now\""), DialogButton("no", "No")), full.buttons)
        assertEquals(60, full.timeoutSeconds)
        assertTrue(full.wake && !full.dismissible)
        assertEquals(DialogRequest("new", "", "Hi", ""), parse("message" to " Hi ", "buttons" to "", "timeout" to "", "wake" to ""))
    }

    @Test
    fun `what doesn't fit is refused and not cut`() {
        assertThrows(RefusedException::class.java) { parse("from" to "me") }
        refuse("message" to "x".repeat(10_001))
        refuse("timeout" to "0")
        refuse("timeout" to "soon")
        refuse("wake" to "yes")
        refuse("buttons" to "yes|Yes")
        refuse("buttons" to """[{"id":"yes"}]""")
        refuse("buttons" to """[{"id":"","label":"Yes"}]""")
        refuse("buttons" to """[{"id":"a","label":"A"},{"id":"a","label":"B"}]""")
        refuse("buttons" to (1..4).joinToString(",", "[", "]") { """{"id":"$it","label":"$it"}""" })
    }

    @Test
    fun `only allowed hosts are ever opened`() {
        listOf("http://192.168.1.5/x", "https://192.168.1.5:8123/x", "https://HOME.example.org:8123/").forEach { assertNull(it, refusedUrl(it, hosts)) }
        listOf(
            "https://home.example.org/", "http://evil.org/", "http://192.168.1.5@evil.org/", "http://evil.org/192.168.1.5",
            "http://evil.org#@192.168.1.5/", "http://192.168.1.5.evil.org/", "http://user@192.168.1.5/", "http://evil.org\\@192.168.1.5/",
            "file:///data/x", "content://192.168.1.5/x", "javascript:alert(1)", "//192.168.1.5/x", "192.168.1.5/x", "http:///x", "",
        ).forEach { assertNotNull(it, refusedUrl(it, hosts)) }
        refuse("answer_url" to "http://evil.org/")
        refuse("image" to "http://evil.org/a.png")
        assertNotNull(refusedUrl("http://192.168.1.5/", emptyList()))
        assertEquals(listOf("a.org", "b:80"), parseHosts(" A.org, b:80\na.org ,"))
        assertEquals(listOf("192.168.1.5:8123"), parseHosts("http://192.168.1.5:8123/, 192.168.1.5:8123/x"))
        refuse("buttons" to "[".repeat(100_000))
    }

    @Test
    fun `the key counts only while windows are allowed`() {
        val settings = DialogSettings(enabled = true, key = "secret")
        assertNull(settings.refusal("secret"))
        assertNotNull(settings.refusal("Secret"))
        assertNotNull(settings.refusal(null))
        assertNotNull(settings.copy(enabled = false).refusal("secret"))
        assertNotNull(settings.copy(key = "").refusal(""))
    }

    @Test
    fun `the answer names the button only when one was pressed`() {
        val request = DialogRequest("door", "Door", "", "")
        val pressed = JSONObject(answerJson(request, DialogResult.Pressed(DialogButton("yes", "Yes")), "Tablet"))
        assertEquals(listOf("door", "pressed", "yes", "Yes", "Tablet"), listOf("id", "result", "button", "label", "device").map(pressed::getString))
        assertEquals("timeout", JSONObject(answerJson(request, DialogResult.TimedOut, "")).getString("result"))
        assertFalse(JSONObject(answerJson(request, DialogResult.Dismissed, "")).has("button"))
    }

    private fun request(id: String, timeout: Int? = null, wake: Boolean = false) = DialogRequest(id, id, "", "", timeoutSeconds = timeout, wake = wake)

    @Test
    fun `windows come one after another and the same id replaces`() {
        val queue = DialogQueue { 0 }
        queue.add(request("a"))
        queue.add(request("b"))
        val first = queue.entries.value.first()
        queue.add(request("a", timeout = 5))
        assertEquals(listOf("a", "b"), queue.entries.value.map { it.request.id })
        // The old one was pressed at the same moment: the new one stays.
        assertFalse(queue.remove(first))
        assertTrue(queue.remove("a"))
        assertFalse(queue.remove("a"))
        assertEquals("b", queue.entries.value.next(Surroundings())?.request?.id)
    }

    @Test
    fun `too many are refused, but replacing still works`() {
        val queue = DialogQueue { 0 }
        repeat(MAX_WAITING) { assertNull(queue.add(request("$it"))) }
        assertNotNull(queue.add(request("more")))
        assertNull(queue.add(request("3")))
    }

    @Test
    fun `time runs from the arrival, also while waiting`() {
        var now = 1000L
        val queue = DialogQueue { now }
        queue.add(request("slow"))
        queue.add(request("quick", timeout = 10))
        assertEquals(10_000L, queue.untilNextEnd())
        assertTrue(queue.takeExpired().isEmpty())
        now = 11_000
        assertEquals(listOf("quick"), queue.takeExpired().map { it.request.id })
        assertTrue(queue.takeExpired().isEmpty())
        assertNull(queue.untilNextEnd())
    }

    @Test
    fun `more important things go first`() {
        val quiet = DialogQueue.Entry(request("quiet"), null)
        val loud = DialogQueue.Entry(request("loud", wake = true), null)
        val both = listOf(quiet, loud)
        assertSame(quiet, both.next(Surroundings()))
        assertSame(loud, both.next(Surroundings(screenOn = false, unlocked = false)))
        assertSame(loud, both.next(Surroundings(unlocked = false)))
        listOf(Surroundings(inCall = true), Surroundings(touchesLocked = true), Surroundings(safeguardAsks = true)).forEach { assertNull(both.next(it)) }
    }

    @Test
    fun `on a secured lock screen nothing can be pressed`() {
        val secured = Surroundings(unlocked = false, secured = true)
        val ask = request("ask", wake = true).copy(buttons = listOf(DialogButton("yes", "Yes")))
        assertFalse(secured.mayAnswer(ask))
        assertTrue(secured.mayAnswer(request("info", wake = true)))
        assertTrue(Surroundings(unlocked = false).mayAnswer(ask))

        val queue = DialogQueue { 0 }
        queue.add(ask)
        queue.waitForUnlock(queue.entries.value.single())
        assertNull(queue.entries.value.next(secured))
        assertNotNull(queue.entries.value.next(Surroundings()))
    }

    @Test
    fun `what is no longer allowed is taken out`() {
        val queue = DialogQueue { 0 }
        queue.add(request("a"))
        queue.add(request("b"))
        queue.retain { it.id == "b" }
        assertEquals(listOf("b"), queue.entries.value.map { it.request.id })
    }

    @Test
    fun `a download that is too large is given up`() {
        val bytes = ByteArray(20_000) { it.toByte() }
        assertArrayEquals(bytes, bytes.inputStream().readAtMost(20_000))
        assertNull(bytes.inputStream().readAtMost(19_999))
    }
}
