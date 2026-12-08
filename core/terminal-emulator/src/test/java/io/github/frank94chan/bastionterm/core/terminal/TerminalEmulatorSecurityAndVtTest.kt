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

    @Test
    fun testAsciiBatchFastPathWrappingWideOverwriteAndSearchSnapshot() {
        val buf = TerminalBuffer(10, 4)
        val parser = TerminalParser(buf)
        parser.feed("\u001B[1;31m中文\u001B[0m\r\n")
        // Overwrite column 1 (wide char continuation) with ASCII span
        parser.feed("\u001B[1;2HABCDEFGH")
        val row0 = buf.getLine(0)!!
        assertEquals(' ', row0.getChar(0))
        assertEquals('A', row0.getChar(1))
        assertEquals('H', row0.getChar(8))

        // Wrap across multiple rows via contiguous ASCII batch (> columns)
        parser.feed("\r\n0123456789xyz")
        assertEquals("0123456789", buf.getLineText(1))
        assertEquals("xyz", buf.getLineText(2))
        assertTrue(buf.getLine(1)!!.isWrapped)
        assertFalse(buf.getLine(2)!!.isWrapped)

        // Lightweight search snapshot maps columns cleanly without blank lines
        parser.feed("\r\n\u001B[32mok中\u001B[0m")
        val snaps = buf.snapshotNonBlankSearchLines()
        val lastSnap = snaps.last()
        assertTrue(lastSnap.text.startsWith("ok中"))
        assertEquals(0, lastSnap.colMap[0]) // 'o'
        assertEquals(1, lastSnap.colEndMap[0])
        assertEquals(2, lastSnap.colMap[2]) // '中'
        assertEquals(4, lastSnap.colEndMap[2])
    }

    @Test
    fun testConcurrentFeedAndViewportSnapshotRemainsConsistent() {
        val buf = TerminalBuffer(80, 24, maxScrollback = 500)
        val parser = TerminalParser(buf)
        val payload = ("INFO 2026-12-08 streaming rapid log output line ABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789\r\n")
            .repeat(80)
        val snapshot = TerminalBuffer.ViewportSnapshotState()
        val errors = java.util.concurrent.CopyOnWriteArrayList<Throwable>()

        val writer = Thread {
            try {
                repeat(20) {
                    val bytes = payload.toByteArray(Charsets.UTF_8)
                    parser.feed(bytes, bytes.size)
                }
            } catch (t: Throwable) {
                errors.add(t)
            }
        }
        val reader = Thread {
            try {
                repeat(60) {
                    buf.snapshotViewport(scrollOffset = 0, dest = snapshot, extraTopRows = 1)
                    assertEquals(80, snapshot.columns)
                    assertTrue(snapshot.activeRowCount in 24..25)
                }
            } catch (t: Throwable) {
                errors.add(t)
            }
        }
        writer.start()
        reader.start()
        writer.join()
        reader.join()
        assertTrue("Unexpected concurrency errors: $errors", errors.isEmpty())
    }

    @Test
    fun testConfigurableScrollbackBeyond5036AndLogicalLinesSnapshot() {
        val buf = TerminalBuffer(columns = 10, rows = 4, maxScrollback = 10000)
        val parser = TerminalParser(buf)
        val sb = StringBuilder()
        for (i in 1..6000) {
            sb.append("L").append(i).append("\r\n")
        }
        parser.feed(sb.toString())

        val logical = buf.getLogicalLinesSnapshot()
        assertEquals(6000, logical.size)
        assertEquals("L1", logical.first())
        assertEquals("L6000", logical.last())

        // Wrapped long physical line collapses back into one logical line
        val wrapBuf = TerminalBuffer(columns = 6, rows = 4, maxScrollback = 100)
        val wrapParser = TerminalParser(wrapBuf)
        wrapParser.feed("1234567890\r\nok")
        assertEquals(listOf("1234567890", "ok"), wrapBuf.getLogicalLinesSnapshot())
    }

    @Test
    fun testGetTailTextRespectsWrappedLogicalLinesAndMaxLines() {
        val buf = TerminalBuffer(columns = 6, rows = 4, maxScrollback = 200)
        val parser = TerminalParser(buf)
        parser.feed("line1\r\nline2\r\n1234567890\r\ntail\r\n")

        assertEquals("1234567890\ntail", buf.getTailText(maxLines = 2))
        assertEquals("line2\n1234567890\ntail", buf.getTailText(maxLines = 3))
    }

    @Test
    fun testSnapshotViewportTryLockAndAsciinemaRecorderAsyncFlush() {
        val buf = TerminalBuffer(columns = 20, rows = 4)
        TerminalParser(buf).feed("hello")
        val snap = TerminalBuffer.ViewportSnapshotState()

        val held = java.util.concurrent.CountDownLatch(1)
        val release = java.util.concurrent.CountDownLatch(1)
        val holder = Thread {
            buf.withBufferLock {
                held.countDown()
                release.await()
            }
        }
        holder.start()
        held.await()
        assertFalse(buf.snapshotViewport(scrollOffset = 0, dest = snap, waitLockTimeoutMs = 0L))
        release.countDown()
        holder.join()
        assertTrue(buf.snapshotViewport(scrollOffset = 0, dest = snap, waitLockTimeoutMs = 50L))
        assertEquals('h', snap.rows[0].getChar(0))

        val writer = java.io.StringWriter()
        val recorder = AsciinemaRecorder(writer, widthCols = 80, heightRows = 24, title = "Test")
        recorder.recordOutput("first-chunk")
        recorder.recordOutput("second-chunk")
        recorder.close()
        val lines = writer.toString().trim().lines()
        assertEquals(3, lines.size)
        assertTrue(lines[0].contains("\"version\":2"))
        assertTrue(lines[1].contains("first-chunk"))
        assertTrue(lines[2].contains("second-chunk"))
    }
}
