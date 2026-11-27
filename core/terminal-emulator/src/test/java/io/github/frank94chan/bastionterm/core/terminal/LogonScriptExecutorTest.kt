package io.github.frank94chan.bastionterm.core.terminal

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LogonScriptExecutorTest {

    @Test
    fun testParseScript_emptyLineAndSpaces() {
        val script = listOf(
            "system-view",
            "display current-configuration",
            "",
            " ",
            "  ",
            "[SPACE]",
            "[ENTER]",
            "[DELAY:1500ms]",
            "[WAIT:2s]",
            "^C"
        )

        val actions = LogonScriptExecutor.parseScript(script)

        // 1. system-view -> "system-view\r"
        assertEquals(LogonScriptExecutor.ScriptAction.SendData("system-view\r"), actions[0])

        // 2. display current-configuration -> "display current-configuration\r"
        assertEquals(LogonScriptExecutor.ScriptAction.SendData("display current-configuration\r"), actions[2])

        // 3. "" (empty line) -> "\r"
        assertEquals(LogonScriptExecutor.ScriptAction.SendData("\r"), actions[4])

        // 4. " " (single space) -> " " (NO carriage return)
        assertEquals(LogonScriptExecutor.ScriptAction.SendData(" "), actions[6])

        // 5. "  " (double space) -> "  "
        assertEquals(LogonScriptExecutor.ScriptAction.SendData("  "), actions[8])

        // 6. "[SPACE]" -> " "
        assertEquals(LogonScriptExecutor.ScriptAction.SendData(" "), actions[10])

        // 7. "[ENTER]" -> "\r"
        assertEquals(LogonScriptExecutor.ScriptAction.SendData("\r"), actions[12])

        // 8. "[DELAY:1500ms]" -> Delay(1500)
        assertEquals(LogonScriptExecutor.ScriptAction.Delay(1500L), actions[14])

        // 9. "[WAIT:2s]" -> Delay(2000)
        assertEquals(LogonScriptExecutor.ScriptAction.Delay(2000L), actions[15])

        // 10. "^C" -> "\u0003"
        assertEquals(LogonScriptExecutor.ScriptAction.SendData("\u0003"), actions[16])
    }

    @Test
    fun testExecuteScript_sendsDataInOrder() = runBlocking {
        val sentData = mutableListOf<String>()
        val script = listOf(
            "dis ip int brief",
            "[DELAY:10ms]",
            "[SPACE]",
            ""
        )

        LogonScriptExecutor.executeScript(
            lines = script,
            initialDelayMs = 10L,
            onSend = { sentData.add(it) },
            isSessionConnected = { true }
        )

        assertEquals(3, sentData.size)
        assertEquals("dis ip int brief\r", sentData[0])
        assertEquals(" ", sentData[1])
        assertEquals("\r", sentData[2])
    }
}
