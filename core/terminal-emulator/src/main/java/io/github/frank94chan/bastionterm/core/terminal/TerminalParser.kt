package io.github.frank94chan.bastionterm.core.terminal

import java.nio.ByteBuffer
import java.nio.CharBuffer
import java.nio.charset.CodingErrorAction

/**
 * 高性能 ANSI / VT100 / xterm 终端转义序列解析器：
 * 1. 全路径同步锁保护与有状态 UTF-8 增量解码（并透传无损文本到 onDecodedText 供录像使用）；
 * 2. 零堆分配 CSI 参数解析，支持分号与现代冒号 (38:2::R:G:B) 语法；
 * 3. 输出主题无关语义 ANSI 色板编码，支持 UI 层秒切 6 套配色主题并实时重绘历史输出；
 * 4. 补全 SGR 41-47/100-107/2/3/9、DECCKM (?1h/l)、DECTCEM (?25h/l)、Bracketed Paste (?2004h/l)、DSR (6n)、RI (ESC M)、SU/SD、BEL。
 */
class TerminalParser(
    private val buffer: TerminalBuffer,
    var onDecodedText: ((String) -> Unit)? = null,
    var onBell: (() -> Unit)? = null,
    var onResponse: ((String) -> Unit)? = null
) {

    private enum class State {
        NORMAL,
        ESC,
        CHARSET_DESIGNATION,
        CSI,
        OSC,
        OSC_ESC
    }

    private var state = State.NORMAL
    private val csiParams = StringBuilder()
    private val oscBuffer = StringBuilder()

    private val csiIntParams = IntArray(16)
    private val csiDelimIsColon = BooleanArray(16)
    private var csiIntCount = 0

    private val maxCsiLength = 256
    private val maxOscLength = 4096

    private val utf8Decoder = Charsets.UTF_8.newDecoder()
        .onMalformedInput(CodingErrorAction.REPLACE)
        .onUnmappableCharacter(CodingErrorAction.REPLACE)
    private var leftoverBytes: ByteArray? = null
    private var decodeByteBuf = ByteArray(16384)
    private var decodeCharBuf = CharBuffer.allocate(16384)
    private val pendingResponses = ArrayList<String>(4)
    private var pendingBellCount = 0

    @Synchronized
    fun feed(data: ByteArray, length: Int) {
        if (length <= 0) return

        val inBuf: ByteBuffer
        val left = leftoverBytes
        if (left != null && left.isNotEmpty()) {
            val totalLen = left.size + length
            if (decodeByteBuf.size < totalLen) {
                decodeByteBuf = ByteArray(maxOf(totalLen, decodeByteBuf.size * 2))
            }
            System.arraycopy(left, 0, decodeByteBuf, 0, left.size)
            System.arraycopy(data, 0, decodeByteBuf, left.size, length)
            leftoverBytes = null
            inBuf = ByteBuffer.wrap(decodeByteBuf, 0, totalLen)
        } else {
            inBuf = ByteBuffer.wrap(data, 0, length)
        }

        val maxChars = (inBuf.remaining() * utf8Decoder.maxCharsPerByte()).toInt() + 4
        if (decodeCharBuf.capacity() < maxChars) {
            decodeCharBuf = CharBuffer.allocate(maxOf(maxChars, decodeCharBuf.capacity() * 2))
        } else {
            decodeCharBuf.clear()
        }

        utf8Decoder.decode(inBuf, decodeCharBuf, false)
        if (inBuf.hasRemaining()) {
            val rem = inBuf.remaining()
            val remBytes = ByteArray(rem)
            inBuf.get(remBytes)
            leftoverBytes = remBytes
        }

        decodeCharBuf.flip()
        if (decodeCharBuf.hasRemaining()) {
            val decoded = decodeCharBuf.toString()
            onDecodedText?.invoke(decoded)
            feed(decoded)
        }
    }

    @Synchronized
    fun feed(text: String) {
        if (text.isEmpty()) return
        var offset = 0
        while (offset < text.length) {
            pendingResponses.clear()
            pendingBellCount = 0
            offset = buffer.withBufferLock {
                feedChunkLocked(text, offset)
            }
            if (pendingBellCount > 0) {
                val bellCb = onBell
                if (bellCb != null) {
                    repeat(pendingBellCount) { bellCb() }
                }
                pendingBellCount = 0
            }
            if (pendingResponses.isNotEmpty()) {
                val respCb = onResponse
                if (respCb != null) {
                    for (r in pendingResponses) {
                        respCb(r)
                    }
                }
                pendingResponses.clear()
            }
            if (offset < text.length && buffer.hasQueuedLockWaiters()) {
                Thread.yield()
            }
        }
    }

    private fun feedChunkLocked(text: String, startOffset: Int): Int {
        var i = startOffset
        val len = text.length
        while (i < len) {
            val c = text[i]

            if (c == '\u0018' || c == '\u001A') {
                state = State.NORMAL
                csiParams.clear()
                oscBuffer.clear()
                i++
                continue
            }

            when (state) {
                State.NORMAL -> {
                    if (c in '\u0020'..'\u007E') {
                        var spanEnd = i + 1
                        val spanLimit = minOf(len, i + LOCK_YIELD_INTERVAL_CHARS)
                        while (spanEnd < spanLimit) {
                            val nc = text[spanEnd]
                            if (nc !in '\u0020'..'\u007E') break
                            spanEnd++
                        }
                        buffer.writeAsciiSpanLocked(text, i, spanEnd)
                        i = spanEnd
                        if (i - startOffset >= LOCK_YIELD_INTERVAL_CHARS && buffer.hasQueuedLockWaiters()) {
                            return i
                        }
                        continue
                    }
                    when {
                        c == '\u001B' -> state = State.ESC
                        c == '\u0007' -> pendingBellCount++
                        Character.isHighSurrogate(c) && i + 1 < len && Character.isLowSurrogate(text[i + 1]) -> {
                            val low = text[i + 1]
                            val codePoint = Character.toCodePoint(c, low)
                            buffer.writeCodePointLocked(codePoint, highSurrogate = c, lowSurrogate = low)
                            i++
                        }
                        else -> buffer.writeCodePointLocked(c.code)
                    }
                }
                State.ESC -> {
                    when (c) {
                        '[' -> {
                            state = State.CSI
                            csiParams.clear()
                        }
                        ']' -> {
                            state = State.OSC
                            oscBuffer.clear()
                        }
                        'c' -> {
                            buffer.clearScreen()
                            state = State.NORMAL
                        }
                        'M' -> {
                            buffer.reverseIndex()
                            state = State.NORMAL
                        }
                        '7' -> {
                            buffer.saveCursor()
                            state = State.NORMAL
                        }
                        '8' -> {
                            buffer.restoreCursor()
                            state = State.NORMAL
                        }
                        '(', ')', '*', '+' -> {
                            state = State.CHARSET_DESIGNATION
                        }
                        else -> state = State.NORMAL
                    }
                }
                State.CHARSET_DESIGNATION -> {
                    state = State.NORMAL
                }
                State.CSI -> {
                    if (c in '0'..'9' || c == ';' || c == ':' || c == '?' || c == '>' || c == ' ' || c == '$' || c == '\"') {
                        if (csiParams.length < maxCsiLength) {
                            csiParams.append(c)
                        } else {
                            state = State.NORMAL
                            csiParams.clear()
                        }
                    } else {
                        handleCsiCommand(c, csiParams.toString())
                        state = State.NORMAL
                    }
                }
                State.OSC -> {
                    when (c) {
                        '\u0007' -> {
                            handleOscCommand(oscBuffer.toString())
                            state = State.NORMAL
                        }
                        '\u001B' -> {
                            state = State.OSC_ESC
                        }
                        else -> {
                            if (oscBuffer.length < maxOscLength) {
                                oscBuffer.append(c)
                            } else {
                                state = State.NORMAL
                                oscBuffer.clear()
                            }
                        }
                    }
                }
                State.OSC_ESC -> {
                    when (c) {
                        '\\' -> {
                            handleOscCommand(oscBuffer.toString())
                            state = State.NORMAL
                        }
                        '[' -> {
                            state = State.CSI
                            csiParams.clear()
                        }
                        else -> state = State.NORMAL
                    }
                }
            }
            i++
            if (i - startOffset >= LOCK_YIELD_INTERVAL_CHARS && buffer.hasQueuedLockWaiters()) {
                return i
            }
        }
        return i
    }

    private fun handleOscCommand(content: String) {
        val semicolonIdx = content.indexOf(';')
        if (semicolonIdx >= 0) {
            val cmdCode = content.substring(0, semicolonIdx).trim()
            val rawTitle = content.substring(semicolonIdx + 1).trim()
            if (cmdCode == "0" || cmdCode == "2") {
                buffer.windowTitle = sanitizeOscTitle(rawTitle)
            }
        }
    }

    private fun sanitizeOscTitle(raw: String): String {
        if (raw.isEmpty()) return ""
        val sb = StringBuilder(minOf(raw.length, 128))
        for (ch in raw) {
            val code = ch.code
            val isControl = code < 0x20 || code in 0x7F..0x9F
            val isBidiOverride = code in 0x202A..0x202E || code in 0x2066..0x2069 || code == 0x200E || code == 0x200F
            if (!isControl && !isBidiOverride) {
                sb.append(ch)
                if (sb.length >= 128) break
            }
        }
        return sb.toString().trim()
    }

    private fun parseCsiParamsZeroAlloc(params: String) {
        csiIntCount = 0
        if (params.isEmpty()) return

        var startIdx = 0
        if (params.startsWith("?") || params.startsWith(">")) {
            startIdx = 1
        }

        var currentVal = 0
        var hasDigit = false
        var lastDelimWasColon = false

        for (i in startIdx until params.length) {
            val ch = params[i]
            if (ch in '0'..'9') {
                currentVal = currentVal * 10 + (ch - '0')
                hasDigit = true
            } else if (ch == ';' || ch == ':') {
                if (csiIntCount < csiIntParams.size) {
                    csiIntParams[csiIntCount] = if (hasDigit) currentVal else 0
                    csiDelimIsColon[csiIntCount] = lastDelimWasColon || (ch == ':')
                    csiIntCount++
                }
                lastDelimWasColon = (ch == ':')
                currentVal = 0
                hasDigit = false
            }
        }
        if ((hasDigit || lastDelimWasColon) && csiIntCount < csiIntParams.size) {
            csiIntParams[csiIntCount] = if (hasDigit) currentVal else 0
            csiDelimIsColon[csiIntCount] = lastDelimWasColon
            csiIntCount++
        }
    }

    private fun handleCsiCommand(command: Char, params: String) {
        parseCsiParamsZeroAlloc(params)

        when (command) {
            'H', 'f' -> {
                val row = if (csiIntCount > 0) (csiIntParams[0] - 1).coerceAtLeast(0) else 0
                val col = if (csiIntCount > 1) (csiIntParams[1] - 1).coerceAtLeast(0) else 0
                buffer.setCursor(col, row)
            }
            'A' -> {
                val count = if (csiIntCount > 0 && csiIntParams[0] > 0) csiIntParams[0] else 1
                buffer.setCursor(buffer.cursorX, (buffer.cursorY - count).coerceAtLeast(0))
            }
            'B' -> {
                val count = if (csiIntCount > 0 && csiIntParams[0] > 0) csiIntParams[0] else 1
                buffer.setCursor(buffer.cursorX, (buffer.cursorY + count).coerceAtMost(buffer.rows - 1))
            }
            'C' -> {
                val count = if (csiIntCount > 0 && csiIntParams[0] > 0) csiIntParams[0] else 1
                buffer.setCursor((buffer.cursorX + count).coerceAtMost(buffer.columns - 1), buffer.cursorY)
            }
            'D' -> {
                val count = if (csiIntCount > 0 && csiIntParams[0] > 0) csiIntParams[0] else 1
                buffer.setCursor((buffer.cursorX - count).coerceAtLeast(0), buffer.cursorY)
            }
            'G' -> {
                val col = if (csiIntCount > 0) (csiIntParams[0] - 1).coerceAtLeast(0) else 0
                buffer.setCursor(col, buffer.cursorY)
            }
            'd' -> {
                val row = if (csiIntCount > 0) (csiIntParams[0] - 1).coerceAtLeast(0) else 0
                buffer.setCursor(buffer.cursorX, row)
            }
            'J' -> {
                val mode = if (csiIntCount > 0) csiIntParams[0] else 0
                buffer.eraseInDisplay(mode)
            }
            'K' -> {
                val mode = if (csiIntCount > 0) csiIntParams[0] else 0
                buffer.eraseInLine(mode)
            }
            'P' -> {
                val count = if (csiIntCount > 0 && csiIntParams[0] > 0) csiIntParams[0] else 1
                buffer.deleteCharacters(count)
            }
            'X' -> {
                val count = if (csiIntCount > 0 && csiIntParams[0] > 0) csiIntParams[0] else 1
                buffer.eraseCharacters(count)
            }
            '@' -> {
                val count = if (csiIntCount > 0 && csiIntParams[0] > 0) csiIntParams[0] else 1
                buffer.insertBlankCharacters(count)
            }
            'L' -> {
                val count = if (csiIntCount > 0 && csiIntParams[0] > 0) csiIntParams[0] else 1
                buffer.insertLines(count)
            }
            'M' -> {
                val count = if (csiIntCount > 0 && csiIntParams[0] > 0) csiIntParams[0] else 1
                buffer.deleteLines(count)
            }
            'S' -> {
                val count = if (csiIntCount > 0 && csiIntParams[0] > 0) csiIntParams[0] else 1
                buffer.scrollUp(count)
            }
            'T' -> {
                val count = if (csiIntCount > 0 && csiIntParams[0] > 0) csiIntParams[0] else 1
                buffer.scrollDown(count)
            }
            's' -> buffer.saveCursor()
            'u' -> buffer.restoreCursor()
            'r' -> {
                if (csiIntCount >= 2) {
                    buffer.setScrollMargins(csiIntParams[0], csiIntParams[1])
                } else {
                    buffer.resetScrollMargins()
                }
            }
            'n' -> {
                if (csiIntCount > 0) {
                    when (csiIntParams[0]) {
                        5 -> pendingResponses.add("\u001B[0n")
                        6 -> pendingResponses.add("\u001B[${buffer.cursorY + 1};${buffer.cursorX + 1}R")
                    }
                }
            }
            'h', 'l' -> {
                if (params.startsWith("?")) {
                    val enable = (command == 'h')
                    for (k in 0 until csiIntCount) {
                        when (csiIntParams[k]) {
                            1 -> buffer.applicationCursorKeys = enable
                            25 -> buffer.cursorVisible = enable
                            47, 1047, 1049 -> buffer.setAlternateBuffer(enable)
                            2004 -> buffer.bracketedPasteEnabled = enable
                        }
                    }
                }
            }
            'm' -> handleSgr()
        }
    }

    private fun handleSgr() {
        if (csiIntCount == 0) {
            resetSgr()
            return
        }

        var idx = 0
        while (idx < csiIntCount) {
            val p = csiIntParams[idx]
            when (p) {
                0 -> resetSgr()
                1 -> buffer.isBold = true
                2 -> buffer.isDim = true
                3 -> buffer.isItalic = true
                4 -> buffer.isUnderline = true
                7 -> buffer.isInverse = true
                9 -> buffer.isStrikethrough = true
                22 -> {
                    buffer.isBold = false
                    buffer.isDim = false
                }
                23 -> buffer.isItalic = false
                24 -> buffer.isUnderline = false
                27 -> buffer.isInverse = false
                29 -> buffer.isStrikethrough = false
                in 30..37 -> buffer.currentFgColor = TerminalColorEncoding.ansiIndex(p - 30)
                38 -> idx += applyExtendedColor(idx, isForeground = true)
                39 -> buffer.currentFgColor = TerminalColorEncoding.DEFAULT
                in 40..47 -> buffer.currentBgColor = TerminalColorEncoding.ansiIndex(p - 40)
                48 -> idx += applyExtendedColor(idx, isForeground = false)
                49 -> buffer.currentBgColor = TerminalColorEncoding.DEFAULT
                in 90..97 -> buffer.currentFgColor = TerminalColorEncoding.ansiIndex(p - 90 + 8)
                in 100..107 -> buffer.currentBgColor = TerminalColorEncoding.ansiIndex(p - 100 + 8)
            }
            idx++
        }
    }

    private fun applyExtendedColor(startIdx: Int, isForeground: Boolean): Int {
        if (startIdx + 1 >= csiIntCount) return 0
        val mode = csiIntParams[startIdx + 1]
        if (mode == 5 && startIdx + 2 < csiIntCount) {
            val color = TerminalColorEncoding.ansiIndex(csiIntParams[startIdx + 2].coerceIn(0, 255))
            if (isForeground) buffer.currentFgColor = color else buffer.currentBgColor = color
            return 2
        }
        if (mode == 2) {
            val usesColon = csiDelimIsColon[startIdx] || csiDelimIsColon[startIdx + 1]
            if (usesColon && startIdx + 5 < csiIntCount) {
                // 38:2:<colorspace>:R:G:B
                val r = csiIntParams[startIdx + 3].coerceIn(0, 255)
                val g = csiIntParams[startIdx + 4].coerceIn(0, 255)
                val b = csiIntParams[startIdx + 5].coerceIn(0, 255)
                val color = TerminalColorEncoding.trueColor((r shl 16) or (g shl 8) or b)
                if (isForeground) buffer.currentFgColor = color else buffer.currentBgColor = color
                return 5
            } else if (startIdx + 4 < csiIntCount) {
                // 38;2;R;G;B
                val r = csiIntParams[startIdx + 2].coerceIn(0, 255)
                val g = csiIntParams[startIdx + 3].coerceIn(0, 255)
                val b = csiIntParams[startIdx + 4].coerceIn(0, 255)
                val color = TerminalColorEncoding.trueColor((r shl 16) or (g shl 8) or b)
                if (isForeground) buffer.currentFgColor = color else buffer.currentBgColor = color
                return 4
            }
        }
        return 0
    }

    private fun resetSgr() {
        buffer.currentFgColor = TerminalColorEncoding.DEFAULT
        buffer.currentBgColor = TerminalColorEncoding.DEFAULT
        buffer.isBold = false
        buffer.isDim = false
        buffer.isItalic = false
        buffer.isUnderline = false
        buffer.isInverse = false
        buffer.isStrikethrough = false
    }

    private companion object {
        private const val LOCK_YIELD_INTERVAL_CHARS = 2048
    }
}
