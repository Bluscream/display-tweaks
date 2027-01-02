package io.github.bluscream.devicetweaks.network

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class McpEndpointTest {
    private val device = FakeDevice()

    private fun post(body: String, headers: Map<String, String> = emptyMap()) = device.ask("POST", "/mcp", body, headers = headers)

    /** As a program of an earlier revision sends it. */
    private fun legacy(method: String, params: String = "{}", version: String? = "2025-11-25") =
        post("""{"jsonrpc":"2.0","id":1,"method":"$method","params":$params}""", listOfNotNull(version?.let { "MCP-Protocol-Version" to it }).toMap())

    private fun modern(method: String, params: String = "", headers: Map<String, String> = emptyMap(), version: String = MCP_VERSION): HttpResponse {
        val meta = """"_meta":{"io.modelcontextprotocol/protocolVersion":"$version","io.modelcontextprotocol/clientCapabilities":{}}"""
        val body = """{"jsonrpc":"2.0","id":"a","method":"$method","params":{$params${if (params.isEmpty()) "" else ","}$meta}}"""
        return post(body, mapOf("MCP-Protocol-Version" to version, "Mcp-Method" to method) + headers)
    }

    private fun call(tool: String, arguments: String): JSONObject = legacy("tools/call", """{"name":"$tool","arguments":$arguments}""").content.getJSONObject("result")

    private val HttpResponse.code get() = content.getJSONObject("error").getInt("code")
    private val JSONObject.text get() = getJSONArray("content").getJSONObject(0).getString("text")

    @Test
    fun `initialize agrees on a version that both know`() {
        fun agreed(wanted: String) = legacy("initialize", """{"protocolVersion":"$wanted","capabilities":{},"clientInfo":{"name":"x","version":"1"}}""", version = null)
            .content.getJSONObject("result")
        assertEquals("2025-06-18", agreed("2025-06-18").getString("protocolVersion"))
        assertEquals("2025-11-25", agreed("1999-01-01").getString("protocolVersion"))
        assertEquals("device-tweaks", agreed("2025-06-18").getJSONObject("serverInfo").getString("name"))
        assertTrue(agreed("2025-06-18").getJSONObject("capabilities").has("tools"))
    }

    @Test
    fun `notifications get no answer`() {
        val answer = post("""{"jsonrpc":"2.0","method":"notifications/initialized"}""")
        assertEquals(ACCEPTED, answer.status)
        assertEquals(0, answer.body.size)
    }

    @Test
    fun `there are four tools with valid descriptions`() {
        val tools = legacy("tools/list").content.getJSONObject("result").getJSONArray("tools").objects()
        assertEquals(listOf("list_controls", "read_controls", "set_control", "press_button"), tools.map { it.getString("name") })
        tools.forEach { assertEquals("object", it.getJSONObject("inputSchema").getString("type")) }
        assertEquals(listOf(true, true, false, false), tools.map { it.getJSONObject("annotations").getBoolean("readOnlyHint") })
        assertEquals("earlier programs also come without the header", OK, legacy("tools/list", version = null).status)
    }

    @Test
    fun `controls can be listed, filtered and read`() {
        fun ids(result: JSONObject) = result.getJSONObject("structuredContent").getJSONArray("controls").objects().map { it.getString("id") }
        assertEquals(listOf("reboot", "crash"), ids(call("list_controls", """{"kind":"button"}""")))
        assertEquals(listOf("dim"), ids(call("list_controls", """{"page":"display","search":"DIM"}""")))
        assertEquals(emptyList<String>(), device.events)
        val read = call("read_controls", """{"ids":["blur"]}""")
        assertTrue(read.getJSONObject("structuredContent").getJSONArray("controls").getJSONObject(0).getBoolean("value"))
        assertEquals("the same as text", read.getJSONObject("structuredContent").toString(), JSONObject(read.text).toString())
        assertEquals(7, ids(call("read_controls", "{}")).size)
        assertTrue(call("read_controls", """{"ids":["nothing"]}""").getBoolean("isError"))
    }

    @Test
    fun `controls can be set and pressed, each with its own tool`() {
        assertFalse(call("set_control", """{"id":"dim","value":55}""").getBoolean("isError"))
        assertEquals(55, device.state["dim"])
        assertEquals("Pressed.", call("press_button", """{"id":"reboot"}""").text)
        device.events.clear()
        listOf(
            "set_control" to """{"id":"reboot","value":"press"}""", "press_button" to """{"id":"dim"}""", "set_control" to """{"id":"dim","value":200}""",
            "set_control" to """{"id":"dim"}""", "set_control" to "{}", "press_button" to """{"id":"nothing"}""",
        ).forEach { (tool, arguments) -> assertTrue("$tool $arguments", call(tool, arguments).getBoolean("isError")) }
        assertEquals(emptyList<String>(), device.events)
        assertEquals("This needs root.", call("set_control", """{"id":"gone","value":true}""").text)
    }

    @Test
    fun `unknown methods and tools are errors`() {
        assertEquals(-32601, legacy("resources/list").code)
        assertEquals(OK, legacy("resources/list").status)
        assertEquals("the current revision wants this", NOT_FOUND, modern("resources/list").status)
        assertEquals(-32602, legacy("tools/call", """{"name":"rm"}""").code)
        assertEquals(0, legacy("ping").content.getJSONObject("result").length())
    }

    @Test
    fun `broken messages are errors`() {
        listOf("{" to -32700, "[]" to -32700, "{}" to -32600, """{"jsonrpc":"1.0","id":1,"method":"ping"}""" to -32600, """{"jsonrpc":"2.0","id":null,"method":"ping"}""" to -32600)
            .forEach { (body, code) ->
                val answer = post(body)
                assertEquals(body, BAD_REQUEST, answer.status)
                assertEquals(body, code, answer.code)
            }
        assertEquals(METHOD_NOT_ALLOWED, device.ask("GET", "/mcp").status)
        assertEquals(METHOD_NOT_ALLOWED, device.ask("DELETE", "/mcp").status)
        assertEquals(FORBIDDEN, post("{}", mapOf("Origin" to "http://evil.com")).status)
    }

    @Test
    fun `the current revision works without a handshake`() {
        val found = modern("server/discover").content.getJSONObject("result")
        assertEquals(MCP_VERSION, found.getJSONArray("supportedVersions").getString(0))
        listOf("resultType" to "complete", "cacheScope" to "private").forEach { (key, value) -> assertEquals(value, found.getString(key)) }
        assertTrue(found.getInt("ttlMs") >= 0)
        assertEquals("1.0", found.getJSONObject("_meta").getJSONObject("io.modelcontextprotocol/serverInfo").getString("version"))
        assertEquals(4, modern("tools/list").content.getJSONObject("result").getJSONArray("tools").length())
        val params = """"name":"set_control","arguments":{"id":"dim","value":5}"""
        val set = modern("tools/call", params, mapOf("Mcp-Name" to "set_control"))
        assertEquals("complete", set.content.getJSONObject("result").getString("resultType"))
        assertEquals(5, device.state["dim"])
        assertEquals("encoded", OK, modern("tools/call", params, mapOf("Mcp-Name" to "=?base64?c2V0X2NvbnRyb2w=?=")).status)
        assertNull("only for earlier programs", modern("ping").content.optJSONObject("result"))
    }

    @Test
    fun `headers that differ from the body are refused`() {
        val params = """"name":"set_control","arguments":{"id":"dim","value":5}"""
        listOf(
            modern("tools/call", params), modern("tools/call", params, mapOf("Mcp-Name" to "press_button")), modern("tools/call", params, mapOf("Mcp-Name" to "=?base64?!?=")),
            modern("tools/list", headers = mapOf("Mcp-Method" to "ping")), modern("tools/list", headers = mapOf("MCP-Protocol-Version" to "2025-11-25")),
        ).forEach {
            assertEquals(BAD_REQUEST, it.status)
            assertEquals(-32020, it.code)
        }
        assertEquals(20, device.state["dim"])
        val unknown = modern("tools/list", version = "2999-01-01")
        assertEquals(-32022, unknown.code)
        assertEquals("2999-01-01", unknown.content.getJSONObject("error").getJSONObject("data").getString("requested"))
        assertEquals("the header alone isn't enough", -32602, legacy("tools/list", version = MCP_VERSION).code)
    }

    @Test
    fun `what isn't offered doesn't exist`() {
        val endpoint = McpEndpoint(device.desk) { it != "reboot" }
        fun ask(tool: String, arguments: String): String {
            val body = """{"jsonrpc":"2.0","id":1,"method":"tools/call","params":{"name":"$tool","arguments":$arguments}}"""
            return String(endpoint.answer(HttpRequest("POST", "/mcp", mapOf("content-type" to "application/json"), "a") { body.toByteArray() }).body)
        }
        listOf("list_controls", "read_controls").forEach { assertFalse(it, "reboot" in ask(it, "{}")) }
        assertTrue("There is no control" in ask("read_controls", """{"ids":["reboot"]}"""))
        assertTrue("There is no control" in ask("press_button", """{"id":"reboot"}"""))
        assertEquals(emptyList<String>(), device.events)
    }
}
