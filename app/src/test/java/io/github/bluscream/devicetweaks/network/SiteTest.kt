package io.github.bluscream.devicetweaks.network

import io.github.bluscream.devicetweaks.remote.RemotePage
import io.github.bluscream.devicetweaks.remote.key
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class SiteTest {
    private val device = FakeDevice()
    private val data = "/dashboard/data/controls"

    private fun status(method: String, path: String, body: String = "", token: String? = TOKEN, headers: Map<String, String> = emptyMap()) =
        device.ask(method, path, body, token, headers).status

    @Test
    fun `every switch opens its own paths only`() {
        val paths = listOf("/api/v1/", "/api/v1", "/api/v1/controls", "/mcp", "/", "/dashboard/dashboard.js", data)
        fun open(settings: NetworkSettings): List<String> {
            device.settings = settings
            return paths.filter { status("GET", it) != NOT_FOUND }
        }
        assertEquals(emptyList<String>(), open(NetworkSettings()))
        assertEquals(paths.take(3), open(NetworkSettings(api = true)))
        assertEquals(listOf("/mcp"), open(NetworkSettings(mcp = true)))
        assertEquals(paths.takeLast(3), open(NetworkSettings(dashboard = true)))
        assertFalse(NetworkSettings().isOn)
        assertFalse(NetworkSettings(api = true, port = 1000).isOn)
    }

    @Test
    fun `nothing but the empty page comes without the token`() {
        listOf("/api/v1/", "/api/v1/controls", "/api/v1/controls/dim", "/api/v1/nothing", data, "/mcp").forEach {
            assertEquals(it, UNAUTHORIZED, status("GET", it, token = null))
            assertEquals(it, UNAUTHORIZED, status("POST", it, """{"value":1}""", token = null))
        }
        listOf("/", "/dashboard/dashboard.css", "/dashboard/dashboard.js", "/dashboard/icon.svg").forEach { assertEquals(it, OK, status("GET", it, token = null)) }
        assertEquals("Bearer", device.ask("GET", "/mcp", token = null).headers["WWW-Authenticate"])
        assertEquals(emptyList<String>(), device.events)
    }

    @Test
    fun `without a token in the app nobody gets in`() {
        device.token = ""
        listOf("", " ", TOKEN).forEach { assertEquals(UNAUTHORIZED, status("GET", data, token = it)) }
    }

    @Test
    fun `the overview names the device, the pages in use and the links`() {
        val json = device.ask("GET", "/api/v1/").content
        assertEquals("Tablet", json.getJSONObject("device").getString("name"))
        assertEquals("1.0", json.getString("version"))
        assertEquals(listOf("display", "remote"), json.getJSONArray("pages").objects().map { it.getString("id") })
        assertEquals("/api/v1/controls", json.getJSONObject("links").getString("controls"))
    }

    @Test
    fun `controls come with their values, and with null where nothing can be read`() {
        val all = device.ask("GET", "/api/v1/controls").content.getJSONArray("controls").objects().associateBy { it.getString("id") }
        assertEquals(20, all.getValue("dim").getInt("value"))
        assertEquals(listOf(0, 90, 0), listOf("min", "max", "default").map(all.getValue("dim")::getInt))
        assertEquals("Small", all.getValue("size").getString("value"))
        assertEquals(100, all.getValue("led").getJSONObject("value").getInt("brightness"))
        assertTrue(all.getValue("gone").isNull("value"))
        assertFalse(all.getValue("gone").getBoolean("available"))
        assertEquals("Card", device.ask("GET", "$data/blur").content.getString("card"))
        device.state["size"] = "7"
        val size = device.ask("GET", "$data/size").content
        assertTrue("a value without a name can still be changed", size.isNull("value") && size.getBoolean("available"))
    }

    @Test
    fun `a change answers with the new state, after what waited on the screen was undone`() {
        val answer = device.ask("POST", "/api/v1/controls/dim", """{"value": 40}""")
        assertEquals(OK, answer.status)
        assertEquals(40, answer.content.getInt("value"))
        assertEquals(listOf("prepare", "dim=40", "changed"), device.events)
        assertEquals("Big", device.ask("POST", "$data/size", """{"value":"Big"}""").content.getString("value"))
        assertEquals("OFF", device.ask("POST", "$data/led", """{"value":false}""").content.getJSONObject("value").getString("state"))
        listOf("""{"value":"press"}""", "{}").forEach { assertEquals(OK, status("POST", "$data/reboot", it)) }
    }

    @Test
    fun `nonsense never reaches the device`() {
        listOf("91", "-1", "\"40\"", "true", "null", "1e99", "[1]").forEach { assertEquals(it, BAD_REQUEST, status("POST", "$data/dim", """{"value":$it}""")) }
        listOf("\"true\"", "1", "\"ON\"").forEach { assertEquals(it, BAD_REQUEST, status("POST", "$data/blur", """{"value":$it}""")) }
        listOf("\"1\"", "\"; reboot\"").forEach { assertEquals(it, BAD_REQUEST, status("POST", "$data/size", """{"value":$it}""")) }
        listOf("", "[]", "{", "hello", "[".repeat(60_000)).forEach { assertEquals(BAD_REQUEST, status("POST", "$data/dim", it)) }
        assertEquals(BAD_REQUEST, status("POST", "$data/reboot", """{"value":false}"""))
        assertEquals(emptyList<String>(), device.events)
        assertTrue("0 to 90" in device.ask("POST", "$data/dim", """{"value":91}""").content.getString("error"))
    }

    @Test
    fun `failures, wrong methods, types and ids have their own status`() {
        val failed = device.ask("POST", "$data/gone", """{"value":true}""")
        assertEquals(FAILED, failed.status)
        assertEquals("This needs root.", failed.content.getString("error"))
        val crashed = device.ask("POST", "$data/crash", "{}")
        assertEquals(FAILED, crashed.status)
        assertFalse("secret" in String(crashed.body))
        assertEquals(NOT_FOUND, status("GET", "$data/nothing"))
        assertEquals(NOT_FOUND, status("POST", "$data/../controls", "{}"))
        assertEquals(METHOD_NOT_ALLOWED, status("DELETE", "$data/dim"))
        assertEquals("GET", device.ask("POST", "/api/v1/controls", "{}").headers["Allow"])
        assertEquals(UNSUPPORTED_TYPE, status("POST", "$data/dim", """{"value":1}""", headers = mapOf("Content-Type" to "text/plain")))
        assertEquals(METHOD_NOT_ALLOWED, status("POST", "/", "{}"))
    }

    @Test
    fun `windows keep their own key, and only the API has them`() {
        assertEquals(FORBIDDEN, status("POST", "/api/v1/dialog", """{"title":"x"}"""))
        assertEquals(OK, status("POST", "/api/v1/dialog", """{"key":"k","timeout":30,"buttons":[{"id":"y","label":"Yes"}]}"""))
        val (_, buttons, timeout) = device.events.single().split(' ')
        assertEquals("30", timeout)
        assertTrue(buttons.startsWith("[{"))
        assertEquals(BAD_REQUEST, status("POST", "/api/v1/dialog/close", """{"key":"k","id":"door"}"""))
        assertEquals(NOT_FOUND, status("POST", "/dashboard/data/dialog", """{"key":"k"}"""))
    }

    @Test
    fun `names that a website could own are refused`() {
        listOf("192.168.1.5", "192.168.1.5:10001", "[fd00::1]:10001", "localhost:1", "tablet", "tablet.local", "Tablet.tail1.ts.net:10001", "x.home.arpa").forEach { assertTrue(it, isPrivateHost(it)) }
        listOf(null, "", "evil.com", "192.168.1.5.evil.com", "ts.net.evil.com", "evil.com:10001", "a b", "localhost@evil.com", "[evil.com]", "host:port").forEach { assertFalse("$it", isPrivateHost(it)) }
        assertEquals(FORBIDDEN, status("GET", "/", headers = mapOf("Host" to "evil.com:10001")))
    }

    @Test
    fun `other websites are refused, also with the token`() {
        fun from(origin: String) = status("GET", data, headers = mapOf("Origin" to origin))
        assertEquals(OK, from("http://192.168.1.5:10001"))
        listOf("null", "", "http://evil.com", "http://192.168.1.5", "http://192.168.1.5:10002", "file://", "http://192.168.1.5:10001.evil.com").forEach { assertEquals(it, FORBIDDEN, from(it)) }
    }

    @Test
    fun `wrong tokens have to wait longer and longer, but only at their own address`() {
        fun guess(token: String? = "wrong", address: String = "10.0.0.1") = device.ask("GET", data, token = token, address = address)
        repeat(20) { assertEquals(UNAUTHORIZED, guess(token = null).status) }
        repeat(5) { assertEquals(UNAUTHORIZED, guess().status) }
        assertEquals("1", guess().headers["Retry-After"])
        assertEquals("the right one has to wait too", TOO_MANY_REQUESTS, guess(TOKEN).status)
        assertEquals(OK, guess(TOKEN, "10.0.0.2").status)
        device.now += 1000
        assertEquals(UNAUTHORIZED, guess().status)
        assertEquals("2", guess().headers["Retry-After"])
        repeat(10) {
            device.now += 60_000
            guess()
        }
        assertEquals("60", guess().headers["Retry-After"])
        device.now += 60_000
        assertEquals(OK, guess(TOKEN).status)
        assertEquals("the right one starts anew", UNAUTHORIZED, guess().status)
        assertEquals(UNAUTHORIZED, guess().status)
    }

    @Test
    fun `the dashboard only loads its own files, and has an icon for every page`() {
        val folder = File("src/main/assets/dashboard")
        val page = File(folder, "index.html").readText()
        val links = Regex("(?:src|href)=\"([^\"]+)\"").findAll(page).map { it.groupValues[1] }.toSet()
        assertEquals(setOf("/dashboard/icon.svg", "/dashboard/dashboard.css", "/dashboard/dashboard.js"), links)
        links.forEach { link ->
            assertEquals(OK, status("GET", link, token = null))
            assertTrue(link, File(folder, link.substringAfterLast('/')).isFile)
        }
        // The safety headers forbid both.
        assertFalse(Regex("<style|<script>|\\son\\w+=|style=").containsMatchIn(page))
        val script = File(folder, "dashboard.js").readText()
        assertNull(Regex("innerHTML|insertAdjacentHTML|document\\.write|eval\\(").find(script))
        RemotePage.entries.forEach { assertTrue(it.key, Regex("\\b${it.key}: \"M").containsMatchIn(script)) }
    }

    @Test
    fun `the app list needs the token too, and can only be read`() {
        listOf("/api/v1/apps", "/dashboard/data/apps").forEach { path ->
            assertEquals(UNAUTHORIZED, device.ask("GET", path, token = null).status)
            assertEquals("Example", device.ask("GET", path).content.getJSONArray("apps").getJSONObject(0).getString("name"))
            assertEquals(405, device.ask("POST", path, "{}").status)
        }
    }

    @Test
    fun `an app has details and targets, and takes orders`() {
        listOf("/api/v1/apps/org.example", "/dashboard/data/apps/org.example").forEach { path ->
            assertEquals(UNAUTHORIZED, status("GET", path, token = null))
            assertEquals(UNAUTHORIZED, status("POST", path, """{"action":"launch","link":"org.example"}""", token = null))
            assertEquals("org.example", device.ask("GET", path).content.getString("package"))
            assertEquals(1, device.ask("GET", "$path/targets").content.getJSONArray("targets").length())
            assertEquals(METHOD_NOT_ALLOWED, status("POST", "$path/targets", "{}"))
        }
        assertEquals(emptyList<String>(), device.events)
        assertEquals(OK, status("POST", "/api/v1/apps/org.example", """{"action":"freeze","value":true}"""))
        assertEquals(listOf("org.example Freeze(on=true)"), device.events)
        assertEquals(FAILED, status("POST", "/api/v1/apps/org.example", """{"action":"firewall"}"""))
        assertEquals(NOT_FOUND, status("GET", "/api/v1/apps/org.other"))
        assertEquals(NOT_FOUND, status("GET", "/api/v1/apps/org.other/targets"))
    }

    @Test
    fun `icons come in parcels of limited size`() {
        fun ask(count: Int) = device.ask("POST", "/dashboard/data/apps/icons", """{"packages":[${List(count) { "\"p$it\"" }.joinToString()}]}""")
        assertEquals(60, ask(60).content.getJSONObject("icons").length())
        assertEquals(BAD_REQUEST, ask(61).status)
        assertEquals(BAD_REQUEST, status("POST", "/dashboard/data/apps/icons", "{}"))
    }
}
