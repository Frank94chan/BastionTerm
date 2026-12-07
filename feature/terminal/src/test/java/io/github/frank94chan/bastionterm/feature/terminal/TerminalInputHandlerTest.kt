package io.github.frank94chan.bastionterm.feature.terminal

import android.view.KeyEvent
import io.github.frank94chan.bastionterm.feature.terminal.ui.TerminalInputHandler
import io.github.frank94chan.bastionterm.feature.terminal.ui.TerminalSearchAnchor
import io.github.frank94chan.bastionterm.feature.terminal.ui.TerminalView
import io.github.frank94chan.bastionterm.feature.terminal.ui.normalizeSelectedLineRange
import io.github.frank94chan.bastionterm.feature.terminal.ui.searchLogicalLines
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TerminalInputHandlerTest {

    private fun createHarness(
        ctrlInitially: Boolean = false,
        altInitially: Boolean = false
    ): Harness {
        return Harness(ctrlInitially, altInitially)
    }

    private class Harness(
        var ctrlActive: Boolean,
        var altActive: Boolean
    ) {
        val sent = mutableListOf<String>()
        var beforeSendCount = 0

        val handler = TerminalInputHandler(
            sendRaw = { sent.add(it) },
            getBackspaceSequence = { "\u007F" },
            getArrowSequence = { code ->
                when (code) {
                    KeyEvent.KEYCODE_DPAD_UP -> "\u001B[A"
                    KeyEvent.KEYCODE_DPAD_DOWN -> "\u001B[B"
                    KeyEvent.KEYCODE_DPAD_RIGHT -> "\u001B[C"
                    KeyEvent.KEYCODE_DPAD_LEFT -> "\u001B[D"
                    else -> null
                }
            },
            isCtrlActive = { ctrlActive },
            isAltActive = { altActive },
            onModifiersConsumed = {
                ctrlActive = false
                altActive = false
            },
            onBeforeSend = { beforeSendCount++ }
        )
    }

    @Test
    fun `setComposingText followed by commitText does not duplicate characters`() {
        val h = createHarness()

        val composeRes = h.handler.handleSetComposingText("w")
        assertEquals(TerminalInputHandler.ActionResult.DelegateToEditable, composeRes)
        assertTrue(h.sent.isEmpty())

        assertTrue(h.handler.handleCommitText("w"))
        assertEquals(listOf("w"), h.sent)
        assertEquals(1, h.beforeSendCount)
    }

    @Test
    fun `chinese ime mode delegates composing text and flushes before enter or tab`() {
        val h = createHarness()
        var pendingComposing = "ls"

        val composeRes = h.handler.handleSetComposingText("ls")
        assertEquals(TerminalInputHandler.ActionResult.DelegateToEditable, composeRes)
        assertTrue(h.sent.isEmpty())

        val enterRes = h.handler.handleKeyDown(
            keyCode = KeyEvent.KEYCODE_ENTER,
            unicodeChar = '\n'.code,
            isCtrlPressed = false,
            hasComposing = true,
            flushComposing = {
                if (pendingComposing.isNotEmpty()) {
                    h.handler.sendWithModifiers(pendingComposing)
                    pendingComposing = ""
                }
            }
        )

        assertEquals(TerminalInputHandler.ActionResult.Handled, enterRes)
        assertEquals(listOf("ls", "\r"), h.sent)
    }

    @Test
    fun `del key delegates to editable during composing and sends backspace when empty`() {
        val h = createHarness()

        val duringCompose = h.handler.handleKeyDown(
            keyCode = KeyEvent.KEYCODE_DEL,
            unicodeChar = 0,
            isCtrlPressed = false,
            hasComposing = true,
            flushComposing = {}
        )
        assertEquals(TerminalInputHandler.ActionResult.DelegateToEditable, duringCompose)
        assertTrue(h.sent.isEmpty())

        val afterClear = h.handler.handleKeyDown(
            keyCode = KeyEvent.KEYCODE_DEL,
            unicodeChar = 0,
            isCtrlPressed = false,
            hasComposing = false,
            flushComposing = {}
        )
        assertEquals(TerminalInputHandler.ActionResult.Handled, afterClear)
        assertEquals(listOf("\u007F"), h.sent)
    }

    @Test
    fun `ctrl modifier applies immediately even in composing mode and resets modifier state`() {
        val h = createHarness(ctrlInitially = true)

        val res = h.handler.handleSetComposingText("c")
        assertEquals(TerminalInputHandler.ActionResult.Handled, res)
        assertEquals(listOf("\u0003"), h.sent)
        assertFalse(h.ctrlActive)
    }

    @Test
    fun `deleteSurroundingText batches multi-character deletes into one write`() {
        val h = createHarness()

        val res = h.handler.handleDeleteSurroundingText(beforeLength = 3, hasComposing = false)
        assertEquals(TerminalInputHandler.ActionResult.Handled, res)
        assertEquals(listOf("\u007F\u007F\u007F"), h.sent)
    }

    @Test
    fun `sanitizeClipboardPasteText strips bracketed paste escape and c1 sequences`() {
        val malicious = "echo ok\u001B[201~\rrm -rf /\u001B[200~\u009B31m\u0000\t\nline2"
        val sanitized = TerminalInputHandler.sanitizeClipboardPasteText(malicious)
        assertEquals("echo ok[201~\rrm -rf /[200~31m\t\nline2", sanitized)
        assertFalse(sanitized.contains('\u001B'))
        assertFalse(sanitized.contains('\u009B'))
        assertFalse(sanitized.contains('\u0000'))
    }

    @Test
    fun `shouldTreatCommitAsPaste detects multiline or control clipboard commits only`() {
        assertFalse(TerminalInputHandler.shouldTreatCommitAsPaste(null))
        assertFalse(TerminalInputHandler.shouldTreatCommitAsPaste(""))
        assertFalse(TerminalInputHandler.shouldTreatCommitAsPaste("\n"))
        assertFalse(TerminalInputHandler.shouldTreatCommitAsPaste("a"))
        assertFalse(TerminalInputHandler.shouldTreatCommitAsPaste("kubectl get pods"))
        assertTrue(TerminalInputHandler.shouldTreatCommitAsPaste("cd /var/log\nls -la"))
        assertTrue(TerminalInputHandler.shouldTreatCommitAsPaste("echo 1\recho 2"))
        assertTrue(TerminalInputHandler.shouldTreatCommitAsPaste("echo\u001B[201~"))
    }

    @Test
    fun `terminalSearchAnchor preserves matched occurrence across background output updates`() {
        val m0 = TerminalView.TerminalSearchMatch(lineIndex = 10, startCol = 0, endCol = 5)
        val m1 = TerminalView.TerminalSearchMatch(lineIndex = 20, startCol = 2, endCol = 7)
        val m2 = TerminalView.TerminalSearchMatch(lineIndex = 30, startCol = 4, endCol = 9)
        val m3 = TerminalView.TerminalSearchMatch(lineIndex = 45, startCol = 0, endCol = 5)

        // New output appended below: previously selected m1 stays at index 1 (2/4)
        assertEquals(
            1,
            TerminalSearchAnchor.resolveMatchIndex(
                newMatches = listOf(m0, m1, m2, m3),
                previousMatch = m1,
                previousIndex = 1,
                preservePosition = true
            )
        )

        // Older scrollback match evicted at top: m1 shifted from index 1 to index 0
        assertEquals(
            0,
            TerminalSearchAnchor.resolveMatchIndex(
                newMatches = listOf(m1, m2, m3),
                previousMatch = m1,
                previousIndex = 1,
                preservePosition = true
            )
        )

        // Shrank list without m1 clamps cleanly
        assertEquals(
            1,
            TerminalSearchAnchor.resolveMatchIndex(
                newMatches = listOf(m2, m3),
                previousMatch = m1,
                previousIndex = 5,
                preservePosition = true
            )
        )

        // Explicit new search from -1 selects latest match
        assertEquals(
            2,
            TerminalSearchAnchor.resolveMatchIndex(
                newMatches = listOf(m0, m1, m2),
                previousMatch = null,
                previousIndex = -1,
                preservePosition = false
            )
        )
    }

    @Test
    fun `searchLogicalLines and normalizeSelectedLineRange handle large index and invalid regex safely`() {
        val lines = List(6000) { idx -> if (idx == 5500) "ERROR node_5500 failed" else "ok line $idx" }
        val (matches, invalid) = searchLogicalLines(lines, "node_5500", isRegex = false, caseSensitive = true)
        assertFalse(invalid)
        assertEquals(1, matches.size)
        assertEquals(5500, matches[0].lineIndex)
        assertEquals(6 until 15, matches[0].rangeInLine)

        val (badMatches, badFlag) = searchLogicalLines(lines, "[unclosed", isRegex = true, caseSensitive = false)
        assertTrue(badFlag)
        assertTrue(badMatches.isEmpty())

        assertEquals(12..5500, normalizeSelectedLineRange(5500, 12, lines.size))
        assertEquals(null, normalizeSelectedLineRange(null, 5, lines.size))
    }
}
