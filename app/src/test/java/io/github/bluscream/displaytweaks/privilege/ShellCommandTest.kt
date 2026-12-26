package io.github.bluscream.displaytweaks.privilege

import org.junit.Assert.assertEquals
import org.junit.Test

class ShellCommandTest {
    @Test
    fun `a real shell gets every argument back unchanged`() {
        val argv = listOf("printf", "%s\\n", "a b", "it's", "\$HOME;`id`", "\"q\"", "")
        val process = ProcessBuilder("sh", "-c", shellCommand(argv)).redirectErrorStream(true).start()
        val output = process.inputStream.bufferedReader().readText()
        assertEquals("a b\nit's\n\$HOME;`id`\n\"q\"\n\n", output)
    }
}
