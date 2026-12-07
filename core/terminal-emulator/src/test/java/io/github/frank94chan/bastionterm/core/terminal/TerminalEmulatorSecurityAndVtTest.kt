package io.github.frank94chan.bastionterm.core.terminal

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TerminalEmulatorSecurityAndVtTest {

    @Test
    fun testColonTrueColorAndBgAndDimItalicStrike() {
        val buf = TerminalBuffer(80, 24)
        val parser = TerminalParser(buf)
        // Modern colon-separated TrueColor foreground (38:2::12:34:56), SGR 41 red bg, 2 dim, 3 italic, 9 strike
        parser.feed("\u001B[38:2::12:34:56;41;2;3;9mA\u001B[0m")
        val cell = buf.getLine(0)!!.cells[0]
        assertEquals('A', cell.char)
        assertEquals(TerminalColorEncoding.trueColor((12 shl 16) or (34 shl 8) or 56), cell.fgColor)
        assertEquals(TerminalColorEncoding.ansiIndex(1), cell.bgColor)
        assertTrue(cell.isDim)
        assertTrue(cell.isItalic)
        assertTrue(cell.isStrikethrough)
    }

    @Test
    fun testDecckmDectcemBracketedPasteDsrRiAndScroll() {
        val buf = TerminalBuffer(80, 5)
        var bellCount = 0
        val responses = mutableListOf<String>()
        val decoded = StringBuilder()
        val parser = TerminalParser(
            buffer = buf,
            onDecodedText = { decoded.append(it) },
            onBell = { bellCount++ },
            onResponse = { responses.add(it) }
        )

        parser.feed("\u001B[?1h\u001B[?25l\u001B[?2004h")
        assertTrue(buf.applicationCursorKeys)
        assertFalse(buf.cursorVisible)
        assertTrue(buf.bracketedPasteEnabled)

        parser.feed("\u001B[?1l\u001B[?25h\u001B[?2004l")
        assertFalse(buf.applicationCursorKeys)
        assertTrue(buf.cursorVisible)
        assertFalse(buf.bracketedPasteEnabled)

        // Move to (row=3, col=4) -> 1-based DSR response should be ESC[3;4R
        parser.feed("\u001B[3;4H\u001B[6n")
        assertEquals(listOf("\u001B[3;4R"), responses)

        // Bell
        parser.feed("\u0007")
        assertEquals(1, bellCount)

        // UTF-8 streaming split across two byte arrays + onDecodedText captures complete Chinese char
        val bytes = "你好\n".toByteArray(Charsets.UTF_8)
        parser.feed(bytes.copyOfRange(0, 2), 2)
        parser.feed(bytes.copyOfRange(2, bytes.size), bytes.size - 2)
        assertTrue(decoded.toString().contains("你好"))
    }

    @Test
    fun testViewportSnapshotReusesSlotsWithoutAllocation() {
        val buf = TerminalBuffer(40, 10)
        val parser = TerminalParser(buf)
        parser.feed("hello\r\nworld")
        val snap = TerminalBuffer.ViewportSnapshotState()
        buf.snapshotViewport(scrollOffset = 0, dest = snap)
        assertEquals(10, snap.rows.size)
        assertEquals('h', snap.rows[0].cells[0].char)
        assertEquals('w', snap.rows[1].cells[0].char)

        val row0Ref = snap.rows[0]
        // Repeated snapshot when dirty version hasn't changed should preserve exact row object
        buf.snapshotViewport(scrollOffset = 0, dest = snap)
        assertTrue(snap.rows[0] === row0Ref)
    }

    @Test
    fun testViewportSnapshotSupportsExtraTopRowAndAlternateScreenIsolation() {
        val buf = TerminalBuffer(20, 4)
        val parser = TerminalParser(buf)
        for (i in 1..8) {
            parser.feed("line$i\r\n")
        }
        val sbSize = buf.getScrollbackSize()
        assertTrue(sbSize >= 4)

        val snap = TerminalBuffer.ViewportSnapshotState()
        buf.snapshotViewport(scrollOffset = 0, dest = snap, extraTopRows = 1)
        assertEquals(5, snap.activeRowCount)
        assertEquals(5, snap.rows.size)
        assertEquals(sbSize - 1, snap.startGlobalIndex)

        // At top of scrollback, extraTopRows cannot exceed available lines above start
        buf.snapshotViewport(scrollOffset = sbSize, dest = snap, extraTopRows = 1)
        assertEquals(4, snap.activeRowCount)
        assertEquals(0, snap.startGlobalIndex)

        // Alternate screen isolates scrollback and extraTopRows
        buf.setAlternateBuffer(true)
        buf.snapshotViewport(scrollOffset = 2, dest = snap, extraTopRows = 1)
        assertEquals(0, snap.scrollbackSize)
        assertEquals(4, snap.activeRowCount)
    }

    @Test
    fun testOscTitleSanitizesControlAndBidiCharactersAndCapsLength() {
        val buf = TerminalBuffer(80, 24)
        val parser = TerminalParser(buf)
        val longTitle = "prod\r\n-evil\u202E" + "a".repeat(200)
        parser.feed("\u001B]2;$longTitle\u0007")
        val sanitized = buf.windowTitle.orEmpty()
        assertFalse(sanitized.contains('\r'))
        assertFalse(sanitized.contains('\n'))
        assertFalse(sanitized.contains('\u202E'))
        assertEquals(128, sanitized.length)
        assertTrue(sanitized.startsWith("prod-evila"))
    }
}
