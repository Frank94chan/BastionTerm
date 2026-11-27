package io.github.frank94chan.bastionterm.core.terminal

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.StringWriter

class TerminalBufferAndParserTest {

    @Test
    fun testBufferWriteAndLineFeed() {
        val buffer = TerminalBuffer(columns = 20, rows = 5)
        val parser = TerminalParser(buffer)

        parser.feed("Hello SSH!\nWorld\n")

        val rows = buffer.getVisibleRows()
        val firstRowChars = rows[0].map { it.char }.joinToString("").trimEnd()
        val secondRowChars = rows[1].map { it.char }.joinToString("").trimEnd()

        assertEquals("Hello SSH!", firstRowChars)
        assertEquals("World", secondRowChars)
    }

    @Test
    fun testChineseCharactersDoubleWidthGrid() {
        val buffer = TerminalBuffer(columns = 40, rows = 5)
        val parser = TerminalParser(buffer)

        // 写入中文字符串与连接信息
        parser.feed("目标主机: 127.0.0.1")

        val rows = buffer.getVisibleRows()
        val row0 = rows[0]

        // 验证每个中文字符占用 2 个单元格 (主单元格 width=2, 延续单元格 width=0)
        // '目'
        assertEquals('目', row0[0].char)
        assertEquals(2, row0[0].width)
        assertEquals(0, row0[1].width)

        // '标'
        assertEquals('标', row0[2].char)
        assertEquals(2, row0[2].width)
        assertEquals(0, row0[3].width)

        // '主'
        assertEquals('主', row0[4].char)
        assertEquals(2, row0[4].width)
        assertEquals(0, row0[5].width)

        // '机'
        assertEquals('机', row0[6].char)
        assertEquals(2, row0[6].width)
        assertEquals(0, row0[7].width)

        // ':' 和 ' ' 和 '127.0.0.1' 为单列宽 (width=1)
        assertEquals(':', row0[8].char)
        assertEquals(1, row0[8].width)
        assertEquals(' ', row0[9].char)
        assertEquals(1, row0[9].width)
        assertEquals('1', row0[10].char)
        assertEquals(1, row0[10].width)

        // 验证光标最终正确位于第 19 列 (4*2 + 1 + 1 + 9 = 19)
        assertEquals(19, buffer.cursorX)
    }

    @Test
    fun testChineseProgressCheckmarkSymbols() {
        val buffer = TerminalBuffer(columns = 50, rows = 5)
        val parser = TerminalParser(buffer)

        // 写入包含 [✔] 与中文字符的握手进度信息
        parser.feed("[✔] 连接建立成功！")

        val row0 = buffer.getVisibleRows()[0]

        assertEquals('[', row0[0].char)
        assertEquals(1, row0[0].width)

        assertEquals('✔', row0[1].char)
        assertEquals(2, row0[1].width)
        assertEquals(0, row0[2].width)

        assertEquals(']', row0[3].char)
        assertEquals(1, row0[3].width)

        assertEquals(' ', row0[4].char)
        assertEquals(1, row0[4].width)

        // '连' (2 cols), '接' (2 cols), '建' (2 cols), '立' (2 cols), '成' (2 cols), '功' (2 cols), '！' (2 cols)
        assertEquals('连', row0[5].char)
        assertEquals(2, row0[5].width)
        assertEquals(0, row0[6].width)

        assertEquals('！', row0[17].char)
        assertEquals(2, row0[17].width)
        assertEquals(0, row0[18].width)

        assertEquals(19, buffer.cursorX)
    }

    @Test
    fun testWideCharacterLineEndSoftWrap() {
        // 列宽为 5，写入 2 个中文字符 '中文'（占用 4 列），再写入一个中文字符 '字'
        // '字' 无法塞入第 4 列（只剩 1 列），必须自动软折行到下一行第 0 列
        val buffer = TerminalBuffer(columns = 5, rows = 3)
        val parser = TerminalParser(buffer)

        parser.feed("中文字")

        val rows = buffer.getVisibleRows()
        val line0 = rows[0]
        val line1 = rows[1]

        assertEquals('中', line0[0].char)
        assertEquals('文', line0[2].char)
        assertEquals(' ', line0[4].char) // 行末空出 1 列软折行

        assertEquals('字', line1[0].char)
        assertEquals(2, line1[0].width)
        assertEquals(0, line1[1].width)
        assertEquals(2, buffer.cursorX)
        assertEquals(1, buffer.cursorY)
    }

    @Test
    fun testWideCharacterReflowOnResize() {
        val buffer = TerminalBuffer(columns = 10, rows = 5)
        val parser = TerminalParser(buffer)

        // 写入 5 个中文字 "一二三四五" (共 10 列宽，刚好填满第 0 行)
        parser.feed("一二三四五")
        assertEquals(10, buffer.cursorX)
        assertEquals(0, buffer.cursorY)

        // 1. 缩小到 6 列宽：
        // 第 0 行放 3 个中文字 "一二三" (6 列满)
        // 第 1 行放 2 个中文字 "四五" (4 列)
        buffer.resize(newCols = 6, newRows = 5)
        var rows = buffer.getVisibleRows()

        assertEquals('一', rows[0][0].char)
        assertEquals('二', rows[0][2].char)
        assertEquals('三', rows[0][4].char)
        assertEquals('四', rows[1][0].char)
        assertEquals('五', rows[1][2].char)

        // 2. 缩小到 5 列宽（奇数列宽）：
        // 第 0 行放 "一二" (4列，剩下第4列放不下"三"，软折行)
        // 第 1 行放 "三四" (4列，剩下第4列放不下"五"，软折行)
        // 第 2 行放 "五" (2列)
        buffer.resize(newCols = 5, newRows = 5)
        rows = buffer.getVisibleRows()

        assertEquals('一', rows[0][0].char)
        assertEquals('二', rows[0][2].char)
        assertEquals(' ', rows[0][4].char)
        assertEquals('三', rows[1][0].char)
        assertEquals('四', rows[1][2].char)
        assertEquals(' ', rows[1][4].char)
        assertEquals('五', rows[2][0].char)
    }

    @Test
    fun testTerminalReflowOnResize() {
        // 创建初始列宽为 20 的终端
        val buffer = TerminalBuffer(columns = 20, rows = 5)
        val parser = TerminalParser(buffer)

        // 写入连续 35 个字符（超出 20 列边界，产生自动软折行）
        val text35 = "12345678901234567890ABCDEFGHIJKLMNO"
        parser.feed(text35)

        // 初始状态下：第一行 20 个字符，第二行 15 个字符
        var rows = buffer.getVisibleRows()
        assertEquals(20, rows[0].map { it.char }.joinToString("").trimEnd().length)
        assertEquals(15, rows[1].map { it.char }.joinToString("").trimEnd().length)

        // 放大宽度到 40 列：自动重排 (Reflow) 汇聚为完整的一行 35 字符
        buffer.resize(newCols = 40, newRows = 5)
        rows = buffer.getVisibleRows()
        val reflowedLine0 = rows[0].map { it.char }.joinToString("").trimEnd()
        assertEquals(text35, reflowedLine0)

        // 缩小宽度到 10 列：自动重排为 4 行 (10, 10, 10, 5)
        buffer.resize(newCols = 10, newRows = 5)
        rows = buffer.getVisibleRows()
        assertEquals("1234567890", rows[0].map { it.char }.joinToString("").trimEnd())
        assertEquals("1234567890", rows[1].map { it.char }.joinToString("").trimEnd())
        assertEquals("ABCDEFGHIJ", rows[2].map { it.char }.joinToString("").trimEnd())
        assertEquals("KLMNO", rows[3].map { it.char }.joinToString("").trimEnd())
    }

    @Test
    fun testOscWindowTitleSequenceNotPrinted() {
        val buffer = TerminalBuffer(columns = 80, rows = 10)
        val parser = TerminalParser(buffer)

        // OpenWrt / ImmortalWrt default PROMPT_COMMAND OSC title sequence + prompt
        val stream = "\u001B]0;root@ImmortalWrt-TX-PPPoE: ~\u0007root@ImmortalWrt-TX-PPPoE:~# "
        parser.feed(stream)

        val rows = buffer.getVisibleRows()
        val firstRowChars = rows[0].map { it.char }.joinToString("").trimEnd()

        // 验证 OSC 序列已被完全拦截，窗口标题正确解析，而屏幕上只纯净显示提示符，绝无 0;root@... 残留
        assertEquals("root@ImmortalWrt-TX-PPPoE:~#", firstRowChars)
        assertEquals("root@ImmortalWrt-TX-PPPoE: ~", buffer.windowTitle)
    }

    @Test
    fun testAnsiCursorMovementAndColors() {
        val buffer = TerminalBuffer(columns = 20, rows = 5)
        val parser = TerminalParser(buffer)

        // ANSI escape sequence: Red color (\u001B[31m) + Cursor to (2, 2) (\u001B[2;2H)
        parser.feed("\u001B[31m\u001B[2;2HX")

        val rows = buffer.getVisibleRows()
        val targetCell = rows[1][1] // (row 2, col 2) -> index 1, 1

        assertEquals('X', targetCell.char)
        assertEquals(TerminalColorEncoding.ansiIndex(1), targetCell.fgColor)
    }

    @Test
    fun testDchDeleteCharacters() {
        val buffer = TerminalBuffer(columns = 20, rows = 5)
        val parser = TerminalParser(buffer)

        // 写入 ABCDEF，光标移动到第 3 列 (C)，发送 DCH 2 (删除 2 个字符 CD)
        parser.feed("ABCDEF\u001B[1;3H\u001B[2P")

        val rows = buffer.getVisibleRows()
        val line0 = rows[0].map { it.char }.joinToString("").trimEnd()
        assertEquals("ABEF", line0)
    }

    @Test
    fun testEchEraseCharacters() {
        val buffer = TerminalBuffer(columns = 20, rows = 5)
        val parser = TerminalParser(buffer)

        // 写入 ABCDEF，光标移到第 3 列 (C)，发送 ECH 2 (擦除 CD 为 2 个空格)
        parser.feed("ABCDEF\u001B[1;3H\u001B[2X")

        val rows = buffer.getVisibleRows()
        val line0 = rows[0].map { it.char }.joinToString("").trimEnd()
        assertEquals("AB  EF", line0)
    }

    @Test
    fun testAsciinemaRecording() {
        val writer = StringWriter()
        val recorder = AsciinemaRecorder(writer, widthCols = 80, heightRows = 24, title = "Test Record")

        recorder.recordOutput("ls -la\r\n")
        recorder.close()

        val jsonOutput = writer.toString()
        assertTrue("必须包含 Asciinema v2 header", jsonOutput.contains("\"version\":2"))
        assertTrue("必须包含输出事件", jsonOutput.contains("\"o\""))
        assertTrue("必须包含文本内容", jsonOutput.contains("ls -la"))
    }

    @Test
    fun testLeftArrowNavigationPreservesCharacters() {
        val buffer = TerminalBuffer(columns = 20, rows = 5)
        val parser = TerminalParser(buffer)

        // 写入 abc 后，按左箭头（Shell 发送 \b 回退光标）
        parser.feed("abc\b")
        var line0 = buffer.getVisibleRows()[0].map { it.char }.joinToString("").trimEnd()
        // 验证字符 c 仍然保留在屏幕上，光标在第 2 列 (c 的位置)
        assertEquals("abc", line0)
        assertEquals(2, buffer.cursorX)

        // 再次左移
        parser.feed("\b")
        line0 = buffer.getVisibleRows()[0].map { it.char }.joinToString("").trimEnd()
        assertEquals("abc", line0)
        assertEquals(1, buffer.cursorX)

        // 按右箭头（Shell 发送 b 或 \u001B[C 重绘/右移）
        parser.feed("b")
        line0 = buffer.getVisibleRows()[0].map { it.char }.joinToString("").trimEnd()
        assertEquals("abc", line0)
        assertEquals(2, buffer.cursorX)
    }

    @Test
    fun testBackspaceWithSpaceSequence() {
        val buffer = TerminalBuffer(columns = 20, rows = 5)
        val parser = TerminalParser(buffer)

        // 写入 ls 后接收标准 Unix PTY 擦除序列 "\b \b"
        parser.feed("ls\b \b")
        val line0 = buffer.getVisibleRows()[0].map { it.char }.joinToString("").trimEnd()
        assertEquals("l", line0)
        assertEquals(1, buffer.cursorX)
    }

    @Test
    fun testHistoryNavigationLineEraseWithCsiJ() {
        val buffer = TerminalBuffer(columns = 40, rows = 5)
        val parser = TerminalParser(buffer)

        // 1. 初始提示符
        parser.feed("root@host:~# ")
        assertEquals("root@host:~#", buffer.getVisibleRows()[0].map { it.char }.joinToString("").trimEnd())

        // 2. 按上箭头，远端 shell 打印历史命令 "cat /etc/hosts"
        parser.feed("cat /etc/hosts")
        assertEquals("root@host:~# cat /etc/hosts", buffer.getVisibleRows()[0].map { it.char }.joinToString("").trimEnd())

        // 3. 按下箭头，远端 shell 回退到空行，发送回车+提示符+CSI J (Erase to End of Display)
        parser.feed("\rroot@host:~# \u001B[J")
        val lineAfterDown = buffer.getVisibleRows()[0].map { it.char }.joinToString("").trimEnd()
        assertEquals("root@host:~#", lineAfterDown)
        assertEquals(13, buffer.cursorX)
    }

    @Test
    fun testHistoryNavigationLineEraseWithCsiK() {
        val buffer = TerminalBuffer(columns = 40, rows = 5)
        val parser = TerminalParser(buffer)

        // 1. 历史命令 "ifconfig -a"
        parser.feed("root@host:~# ifconfig -a")

        // 2. 远端 shell 发送光标左移 11 列并触发 CSI K (Erase in Line)
        parser.feed("\u001B[11D\u001B[K")
        val lineAfterErase = buffer.getVisibleRows()[0].map { it.char }.joinToString("").trimEnd()
        assertEquals("root@host:~#", lineAfterErase)
        assertEquals(13, buffer.cursorX)
    }

    @Test
    fun testSaveAndRestoreCursor() {
        val buffer = TerminalBuffer(columns = 20, rows = 5)
        val parser = TerminalParser(buffer)

        // 写入 ABC，保存光标 (x=3, y=0)
        parser.feed("ABC\u001B[s")
        assertEquals(3, buffer.cursorX)

        // 移动到 (10, 2) 写入 X
        parser.feed("\u001B[3;11HX")
        assertEquals(11, buffer.cursorX)
        assertEquals(2, buffer.cursorY)

        // 恢复光标，验证回到 (3, 0)
        parser.feed("\u001B[u")
        assertEquals(3, buffer.cursorX)
        assertEquals(0, buffer.cursorY)
    }

    @Test
    fun testVerticalResizeShrinkAndExpandPreservesScrollbackAndCursor() {
        val buffer = TerminalBuffer(columns = 20, rows = 6)
        val parser = TerminalParser(buffer)

        // Write 6 lines (cursor ends on row 5)
        parser.feed("line-0\r\nline-1\r\nline-2\r\nline-3\r\nline-4\r\nline-5")
        assertEquals(5, buffer.cursorY)
        assertEquals(0, buffer.getScrollbackSize())

        // Shrink height to 3 rows (keyboard open): top 3 lines move to scrollback, cursor stays on row 2
        buffer.resize(newCols = 20, newRows = 3)
        assertEquals(3, buffer.getScrollbackSize())
        assertEquals(2, buffer.cursorY)
        val shrunkRows = buffer.getVisibleRows()
        assertEquals("line-3", shrunkRows[0].map { it.char }.joinToString("").trimEnd())
        assertEquals("line-4", shrunkRows[1].map { it.char }.joinToString("").trimEnd())
        assertEquals("line-5", shrunkRows[2].map { it.char }.joinToString("").trimEnd())

        // Expand height back to 6 rows (keyboard close): scrollback lines restored in exact order
        buffer.resize(newCols = 20, newRows = 6)
        assertEquals(0, buffer.getScrollbackSize())
        assertEquals(5, buffer.cursorY)
        val restoredRows = buffer.getVisibleRows()
        for (i in 0..5) {
            assertEquals("line-$i", restoredRows[i].map { it.char }.joinToString("").trimEnd())
        }
    }

    @Test
    fun testVerticalResizeShrinkWithBlankBottomRowsDoesNotPushTopLines() {
        val buffer = TerminalBuffer(columns = 20, rows = 8)
        val parser = TerminalParser(buffer)

        parser.feed("prompt$ ")
        assertEquals(0, buffer.cursorY)

        buffer.resize(newCols = 20, newRows = 4)
        assertEquals(0, buffer.getScrollbackSize())
        assertEquals(0, buffer.cursorY)
        assertEquals("prompt$", buffer.getVisibleRows()[0].map { it.char }.joinToString("").trimEnd())
    }
}
