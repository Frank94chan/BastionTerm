package io.github.frank94chan.bastionterm.core.terminal

import java.util.concurrent.atomic.AtomicLong

/**
 * 终端单元样式编码规范：
 * - `0`：跟随当前主题配色方案的默认前景色 / 默认背景色（允许 6 套主题实时动态重绘全部历史记录）；
 * - `0x0100_0000 or idx (0..255)`：标准 ANSI 16 色 / xterm 256 色调色板索引；
 * - `0xFF00_0000 or rgb24`：24-bit TrueColor 绝对色值。
 */
object TerminalColorEncoding {
    const val DEFAULT: Int = 0
    const val MASK_TYPE: Int = 0xFF00_0000.toInt()
    const val TAG_ANSI_INDEX: Int = 0x0100_0000
    const val TAG_TRUE_COLOR: Int = 0xFF00_0000.toInt()

    fun ansiIndex(index: Int): Int = TAG_ANSI_INDEX or (index and 0xFF)
    fun trueColor(rgb24: Int): Int = TAG_TRUE_COLOR or (rgb24 and 0x00FF_FFFF)
    fun isDefault(encoded: Int): Boolean = encoded == DEFAULT
    fun isAnsiIndex(encoded: Int): Boolean = (encoded and MASK_TYPE) == TAG_ANSI_INDEX
    fun extractAnsiIndex(encoded: Int): Int = encoded and 0xFF
}

class TerminalCell(
    var char: Char = ' ',
    var fgColor: Int = TerminalColorEncoding.DEFAULT,
    var bgColor: Int = TerminalColorEncoding.DEFAULT,
    var isBold: Boolean = false,
    var isDim: Boolean = false,
    var isItalic: Boolean = false,
    var isUnderline: Boolean = false,
    var isInverse: Boolean = false,
    var isStrikethrough: Boolean = false,
    var width: Int = 1,                    // 1: single-width, 2: double-width lead, 0: double-width continuation
    var surrogate: Char = '\u0000'         // Low surrogate for 32-bit Unicode CodePoint
) {
    fun reset() {
        char = ' '
        fgColor = TerminalColorEncoding.DEFAULT
        bgColor = TerminalColorEncoding.DEFAULT
        isBold = false
        isDim = false
        isItalic = false
        isUnderline = false
        isInverse = false
        isStrikethrough = false
        width = 1
        surrogate = '\u0000'
    }

    fun set(
        char: Char,
        fgColor: Int,
        bgColor: Int,
        isBold: Boolean,
        isDim: Boolean,
        isItalic: Boolean,
        isUnderline: Boolean,
        isInverse: Boolean,
        isStrikethrough: Boolean,
        width: Int,
        surrogate: Char = '\u0000'
    ) {
        this.char = char
        this.fgColor = fgColor
        this.bgColor = bgColor
        this.isBold = isBold
        this.isDim = isDim
        this.isItalic = isItalic
        this.isUnderline = isUnderline
        this.isInverse = isInverse
        this.isStrikethrough = isStrikethrough
        this.width = width
        this.surrogate = surrogate
    }

    fun copyFrom(other: TerminalCell) {
        this.char = other.char
        this.fgColor = other.fgColor
        this.bgColor = other.bgColor
        this.isBold = other.isBold
        this.isDim = other.isDim
        this.isItalic = other.isItalic
        this.isUnderline = other.isUnderline
        this.isInverse = other.isInverse
        this.isStrikethrough = other.isStrikethrough
        this.width = other.width
        this.surrogate = other.surrogate
    }

    fun copy(): TerminalCell = TerminalCell(
        char = char,
        fgColor = fgColor,
        bgColor = bgColor,
        isBold = isBold,
        isDim = isDim,
        isItalic = isItalic,
        isUnderline = isUnderline,
        isInverse = isInverse,
        isStrikethrough = isStrikethrough,
        width = width,
        surrogate = surrogate
    )
}

class TerminalLine(
    var cells: Array<TerminalCell>,
    var isWrapped: Boolean = false,
    val lineId: Long = nextLineId.incrementAndGet(),
    var version: Long = 1L
) {
    companion object {
        private val nextLineId = AtomicLong(0L)

        fun createBlank(columns: Int): TerminalLine =
            TerminalLine(Array(columns) { TerminalCell() }, false)
    }

    fun markDirty() {
        version++
    }

    fun reset(targetCols: Int) {
        if (cells.size != targetCols) {
            cells = Array(targetCols) { TerminalCell() }
        } else {
            for (c in cells) c.reset()
        }
        isWrapped = false
        version++
    }

    fun copyFrom(src: TerminalLine) {
        if (cells.size != src.cells.size) {
            cells = Array(src.cells.size) { idx -> src.cells[idx].copy() }
        } else {
            for (i in cells.indices) {
                cells[i].copyFrom(src.cells[i])
            }
        }
        isWrapped = src.isWrapped
        version = src.version
    }

    fun copy(): TerminalLine {
        val cloned = Array(cells.size) { idx -> cells[idx].copy() }
        return TerminalLine(cloned, isWrapped, version = version)
    }

    fun getTrimmedCells(): List<TerminalCell> {
        var lastNonSpace = cells.size - 1
        while (lastNonSpace >= 0) {
            val cell = cells[lastNonSpace]
            if (cell.width == 2) break
            if (cell.width == 0 && lastNonSpace > 0 && cells[lastNonSpace - 1].width == 2) break
            val c = cell.char
            if (cell.width == 1 && c != ' ' && c != '\u0000') break
            lastNonSpace--
        }
        return if (lastNonSpace < 0) emptyList() else cells.take(lastNonSpace + 1)
    }
}

/**
 * 带行对象回收池的环形历史行缓冲区：
 * 当覆盖最旧 head 行时直接返还旧行给行池复用，避免高频刷屏产生海量 TerminalCell/Array 分配。
 */
class CircularLineBuffer(val capacity: Int) {
    private val buffer: Array<TerminalLine?> = arrayOfNulls(capacity)
    private var head = 0
    var size = 0
        private set

    @Synchronized
    fun addReturningEvicted(line: TerminalLine): TerminalLine? {
        if (capacity <= 0) return line
        return if (size < capacity) {
            val idx = (head + size) % capacity
            buffer[idx] = line
            size++
            null
        } else {
            val evicted = buffer[head]
            buffer[head] = line
            head = (head + 1) % capacity
            evicted
        }
    }

    @Synchronized
    fun add(line: TerminalLine) {
        addReturningEvicted(line)
    }

    @Synchronized
    operator fun get(index: Int): TerminalLine {
        if (index !in 0 until size) {
            throw IndexOutOfBoundsException("Index $index out of bounds for size $size")
        }
        val realIndex = (head + index) % capacity
        return buffer[realIndex]!!
    }

    @Synchronized
    fun toList(): List<TerminalLine> {
        val list = ArrayList<TerminalLine>(size)
        for (i in 0 until size) {
            list.add(get(i))
        }
        return list
    }

    @Synchronized
    fun clear(): List<TerminalLine> {
        val collected = ArrayList<TerminalLine>(size)
        for (i in 0 until size) {
            val idx = (head + i) % capacity
            buffer[idx]?.let { collected.add(it) }
            buffer[idx] = null
        }
        head = 0
        size = 0
        return collected
    }

    @Synchronized
    fun popLast(): TerminalLine? {
        if (size <= 0) return null
        val lastIdx = (head + size - 1) % capacity
        val line = buffer[lastIdx]
        buffer[lastIdx] = null
        size--
        return line
    }
}

class TerminalLinePool(private val maxPoolSize: Int = 256) {
    private val pool = ArrayDeque<TerminalLine>(maxPoolSize)

    fun obtain(columns: Int): TerminalLine {
        while (pool.isNotEmpty()) {
            val line = pool.removeLast()
            if (line.cells.size == columns) {
                line.reset(columns)
                return line
            }
        }
        return TerminalLine.createBlank(columns)
    }

    fun recycle(line: TerminalLine?, expectedColumns: Int) {
        if (line != null && line.cells.size == expectedColumns && pool.size < maxPoolSize) {
            pool.addLast(line)
        }
    }

    fun clear() {
        pool.clear()
    }
}

/**
 * 高性能字符网格缓冲区：
 * - 真行池化复用 + 单元格原地 reset()/set()
 * - 行级 version 版本号追踪，供 Canvas 正则高亮缓存精准命中
 * - 支持 DECCKM (?1h/l)、DECTCEM (?25h/l)、Bracketed Paste (?2004h/l)、DECSTBM 与全/副屏隔离
 */
class TerminalBuffer(
    var columns: Int = 80,
    var rows: Int = 24,
    val maxScrollback: Int = 5000
) {
    private val scrollback = CircularLineBuffer(maxScrollback)
    private val linePool = TerminalLinePool(maxPoolSize = 512)

    private var primaryScreenLines = Array(rows) { TerminalLine.createBlank(columns) }
    private var alternateScreenLines = Array(rows) { TerminalLine.createBlank(columns) }
    var isAlternateBufferActive = false
        private set

    private val screenLines: Array<TerminalLine>
        get() = if (isAlternateBufferActive) alternateScreenLines else primaryScreenLines

    var scrollTop = 0
        private set
    var scrollBottom = rows - 1
        private set

    var cursorX = 0
        private set
    var cursorY = 0
        private set

    var currentFgColor = TerminalColorEncoding.DEFAULT
    var currentBgColor = TerminalColorEncoding.DEFAULT
    var isBold = false
    var isDim = false
    var isItalic = false
    var isUnderline = false
    var isInverse = false
    var isStrikethrough = false

    // VT100 交互模式状态
    @Volatile var applicationCursorKeys: Boolean = false
    @Volatile var bracketedPasteEnabled: Boolean = false
    @Volatile var cursorVisible: Boolean = true

    private var savedCursorX = 0
    private var savedCursorY = 0
    private var altSavedCursorX = 0
    private var altSavedCursorY = 0

    var windowTitle: String? = null

    @Synchronized
    fun setAlternateBuffer(enabled: Boolean) {
        if (isAlternateBufferActive == enabled) return
        if (enabled) {
            savedCursorX = cursorX
            savedCursorY = cursorY
            isAlternateBufferActive = true
            for (i in 0 until rows) {
                alternateScreenLines[i].reset(columns)
            }
            cursorX = 0
            cursorY = 0
        } else {
            isAlternateBufferActive = false
            cursorX = savedCursorX.coerceIn(0, columns - 1)
            cursorY = savedCursorY.coerceIn(0, rows - 1)
        }
    }

    @Synchronized
    fun setScrollMargins(top: Int, bottom: Int) {
        val t = (top - 1).coerceIn(0, rows - 1)
        val b = (bottom - 1).coerceIn(t, rows - 1)
        scrollTop = t
        scrollBottom = b
        cursorX = 0
        cursorY = 0
    }

    @Synchronized
    fun resetScrollMargins() {
        scrollTop = 0
        scrollBottom = rows - 1
    }

    @Synchronized
    fun writeCodePoint(codePoint: Int, highSurrogate: Char? = null, lowSurrogate: Char? = null) {
        val charWidth = UnicodeWidth.getCharWidth(codePoint)
        when (charWidth) {
            0 -> {
                val c = highSurrogate ?: codePoint.toChar()
                when (c) {
                    '\r' -> cursorX = 0
                    '\n' -> {
                        if (cursorY < rows) {
                            screenLines[cursorY].isWrapped = false
                        }
                        lineFeed()
                    }
                    '\b' -> {
                        if (cursorX > 0) {
                            cursorX--
                            if (cursorY < rows && cursorX > 0 && screenLines[cursorY].cells[cursorX].width == 0) {
                                cursorX--
                            }
                        }
                    }
                    '\t' -> {
                        val nextTab = (cursorX / 8 + 1) * 8
                        cursorX = nextTab.coerceAtMost(columns - 1)
                    }
                }
            }
            1 -> {
                if (cursorX >= columns) {
                    if (cursorY < rows) {
                        screenLines[cursorY].isWrapped = true
                        screenLines[cursorY].markDirty()
                    }
                    lineFeed()
                }
                if (cursorY < rows && cursorX < columns) {
                    val line = screenLines[cursorY]
                    if (line.cells[cursorX].width == 0 && cursorX > 0) {
                        line.cells[cursorX - 1].reset()
                    }
                    if (line.cells[cursorX].width == 2 && cursorX + 1 < columns) {
                        line.cells[cursorX + 1].reset()
                    }
                    val ch = highSurrogate ?: codePoint.toChar()
                    line.cells[cursorX].set(
                        char = ch,
                        fgColor = currentFgColor,
                        bgColor = currentBgColor,
                        isBold = isBold,
                        isDim = isDim,
                        isItalic = isItalic,
                        isUnderline = isUnderline,
                        isInverse = isInverse,
                        isStrikethrough = isStrikethrough,
                        width = 1,
                        surrogate = lowSurrogate ?: '\u0000'
                    )
                    line.markDirty()
                    cursorX++
                }
            }
            2 -> {
                if (cursorX >= columns - 1) {
                    if (cursorX == columns - 1 && cursorY < rows) {
                        screenLines[cursorY].cells[cursorX].reset()
                    }
                    if (cursorY < rows) {
                        screenLines[cursorY].isWrapped = true
                        screenLines[cursorY].markDirty()
                    }
                    lineFeed()
                }
                if (cursorY < rows && cursorX < columns - 1) {
                    val line = screenLines[cursorY]
                    if (line.cells[cursorX].width == 0 && cursorX > 0) {
                        line.cells[cursorX - 1].reset()
                    }
                    if (line.cells[cursorX].width == 2 && cursorX + 1 < columns) {
                        line.cells[cursorX + 1].reset()
                    }
                    val ch = highSurrogate ?: codePoint.toChar()
                    val surr = lowSurrogate ?: '\u0000'

                    line.cells[cursorX].set(
                        char = ch,
                        fgColor = currentFgColor,
                        bgColor = currentBgColor,
                        isBold = isBold,
                        isDim = isDim,
                        isItalic = isItalic,
                        isUnderline = isUnderline,
                        isInverse = isInverse,
                        isStrikethrough = isStrikethrough,
                        width = 2,
                        surrogate = surr
                    )
                    line.cells[cursorX + 1].set(
                        char = ' ',
                        fgColor = currentFgColor,
                        bgColor = currentBgColor,
                        isBold = isBold,
                        isDim = isDim,
                        isItalic = isItalic,
                        isUnderline = isUnderline,
                        isInverse = isInverse,
                        isStrikethrough = isStrikethrough,
                        width = 0,
                        surrogate = '\u0000'
                    )
                    line.markDirty()
                    cursorX += 2
                }
            }
        }
    }

    @Synchronized
    fun writeChar(c: Char) {
        writeCodePoint(c.code)
    }

    private fun lineFeed() {
        cursorX = 0
        if (cursorY < scrollBottom) {
            cursorY++
        } else if (cursorY == scrollBottom) {
            scrollUpRegion()
        } else if (cursorY < rows - 1) {
            cursorY++
        }
    }

    private fun scrollUpRegion() {
        if (scrollTop == 0 && scrollBottom == rows - 1) {
            val topLine = screenLines[0]
            if (!isAlternateBufferActive) {
                val evicted = scrollback.addReturningEvicted(topLine)
                val replacement = evicted?.apply { reset(columns) } ?: linePool.obtain(columns)
                for (i in 0 until rows - 1) {
                    screenLines[i] = screenLines[i + 1]
                }
                screenLines[rows - 1] = replacement
            } else {
                for (i in 0 until rows - 1) {
                    screenLines[i] = screenLines[i + 1]
                }
                topLine.reset(columns)
                screenLines[rows - 1] = topLine
            }
        } else {
            val recycled = screenLines[scrollTop]
            for (i in scrollTop until scrollBottom) {
                screenLines[i] = screenLines[i + 1]
            }
            recycled.reset(columns)
            screenLines[scrollBottom] = recycled
        }
    }

    private fun scrollDownRegion() {
        val bottomLine = screenLines[scrollBottom]
        for (i in scrollBottom downTo scrollTop + 1) {
            screenLines[i] = screenLines[i - 1]
        }
        bottomLine.reset(columns)
        screenLines[scrollTop] = bottomLine
    }

    @Synchronized
    fun reverseIndex() {
        if (cursorY == scrollTop) {
            scrollDownRegion()
        } else if (cursorY > 0) {
            cursorY--
        }
    }

    @Synchronized
    fun scrollUp(lines: Int) {
        val c = lines.coerceIn(1, rows)
        repeat(c) { scrollUpRegion() }
    }

    @Synchronized
    fun scrollDown(lines: Int) {
        val c = lines.coerceIn(1, rows)
        repeat(c) { scrollDownRegion() }
    }

    @Synchronized
    fun clearScreen() {
        for (i in 0 until rows) {
            screenLines[i].reset(columns)
        }
        cursorX = 0
        cursorY = 0
    }

    @Synchronized
    fun saveCursor() {
        if (isAlternateBufferActive) {
            altSavedCursorX = cursorX
            altSavedCursorY = cursorY
        } else {
            savedCursorX = cursorX
            savedCursorY = cursorY
        }
    }

    @Synchronized
    fun restoreCursor() {
        if (isAlternateBufferActive) {
            cursorX = altSavedCursorX.coerceIn(0, columns - 1)
            cursorY = altSavedCursorY.coerceIn(0, rows - 1)
        } else {
            cursorX = savedCursorX.coerceIn(0, columns - 1)
            cursorY = savedCursorY.coerceIn(0, rows - 1)
        }
    }

    @Synchronized
    fun setCursor(x: Int, y: Int) {
        cursorX = x.coerceIn(0, columns - 1)
        cursorY = y.coerceIn(0, rows - 1)
    }

    @Synchronized
    fun eraseInDisplay(mode: Int) {
        when (mode) {
            0 -> {
                eraseInLine(0)
                for (y in (cursorY + 1) until rows) {
                    screenLines[y].reset(columns)
                }
            }
            1 -> {
                for (y in 0 until cursorY) {
                    screenLines[y].reset(columns)
                }
                eraseInLine(1)
            }
            2, 3 -> {
                clearScreen()
            }
        }
    }

    @Synchronized
    fun eraseInLine(mode: Int) {
        if (cursorY < 0 || cursorY >= rows) return
        val line = screenLines[cursorY]
        val cells = line.cells
        when (mode) {
            0 -> for (x in cursorX until columns) cells[x].reset()
            1 -> for (x in 0..cursorX.coerceAtMost(columns - 1)) cells[x].reset()
            2 -> for (x in 0 until columns) cells[x].reset()
        }
        line.markDirty()
    }

    @Synchronized
    fun deleteCharacters(count: Int) {
        if (cursorY < 0 || cursorY >= rows || cursorX >= columns) return
        val line = screenLines[cursorY]
        val cells = line.cells
        val c = count.coerceAtLeast(1)
        for (x in cursorX until columns) {
            if (x + c < columns) {
                cells[x].copyFrom(cells[x + c])
            } else {
                cells[x].reset()
            }
        }
        line.markDirty()
    }

    @Synchronized
    fun eraseCharacters(count: Int) {
        if (cursorY < 0 || cursorY >= rows) return
        val line = screenLines[cursorY]
        val cells = line.cells
        val end = (cursorX + count).coerceAtMost(columns)
        for (x in cursorX until end) {
            cells[x].reset()
        }
        line.markDirty()
    }

    @Synchronized
    fun insertBlankCharacters(count: Int) {
        if (cursorY < 0 || cursorY >= rows || cursorX >= columns) return
        val line = screenLines[cursorY]
        val cells = line.cells
        val c = count.coerceAtLeast(1)
        for (x in columns - 1 downTo cursorX + c) {
            cells[x].copyFrom(cells[x - c])
        }
        for (x in cursorX until (cursorX + c).coerceAtMost(columns)) {
            cells[x].reset()
        }
        line.markDirty()
    }

    @Synchronized
    fun insertLines(count: Int) {
        val bottom = scrollBottom
        val c = count.coerceAtLeast(1).coerceAtMost(bottom - cursorY + 1)
        for (y in bottom downTo cursorY + c) {
            val recycled = screenLines[y]
            screenLines[y] = screenLines[y - c]
            screenLines[y - c] = recycled
        }
        for (y in cursorY until cursorY + c) {
            screenLines[y].reset(columns)
        }
    }

    @Synchronized
    fun deleteLines(count: Int) {
        val bottom = scrollBottom
        val c = count.coerceAtLeast(1).coerceAtMost(bottom - cursorY + 1)
        for (y in cursorY..bottom - c) {
            val recycled = screenLines[y]
            screenLines[y] = screenLines[y + c]
            screenLines[y + c] = recycled
        }
        for (y in (bottom - c + 1)..bottom) {
            screenLines[y].reset(columns)
        }
    }

    @Synchronized
    fun getScrollbackSize(): Int = scrollback.size

    @Synchronized
    fun getTotalLineCount(): Int = scrollback.size + rows

    @Synchronized
    fun getLine(index: Int): TerminalLine? {
        val sbSize = scrollback.size
        return if (index < sbSize) {
            if (index >= 0) scrollback[index] else null
        } else {
            val screenIdx = index - sbSize
            if (screenIdx in 0 until rows) screenLines[screenIdx] else null
        }
    }

    @Synchronized
    fun getLineText(lineIndex: Int): String {
        val line = getLine(lineIndex) ?: return ""
        val sb = StringBuilder()
        val trimmed = line.getTrimmedCells()
        for (cell in trimmed) {
            if (cell.width == 0) continue
            sb.append(cell.char)
            if (cell.surrogate != '\u0000') {
                sb.append(cell.surrogate)
            }
        }
        return sb.toString()
    }

    @Synchronized
    fun getAllText(trimTrailingBlankLines: Boolean = true): String {
        val total = getTotalLineCount()
        val sb = StringBuilder()
        var lastNonEmpty = total - 1
        if (trimTrailingBlankLines) {
            while (lastNonEmpty >= 0) {
                if (getLineText(lastNonEmpty).isNotBlank()) break
                lastNonEmpty--
            }
        }
        val limit = if (trimTrailingBlankLines) (lastNonEmpty + 1).coerceAtLeast(0) else total
        for (i in 0 until limit) {
            sb.append(getLineText(i))
            if (i < limit - 1) {
                val line = getLine(i)
                if (line?.isWrapped != true) {
                    sb.append("\n")
                }
            }
        }
        return sb.toString()
    }

    @Synchronized
    fun getSelectedText(startLine: Int, startCol: Int, endLine: Int, endCol: Int): String {
        var sL = startLine
        var sC = startCol
        var eL = endLine
        var eC = endCol

        if (sL > eL || (sL == eL && sC > eC)) {
            sL = endLine
            sC = endCol
            eL = startLine
            eC = startCol
        }

        val total = getTotalLineCount()
        val clampedStartLine = sL.coerceIn(0, (total - 1).coerceAtLeast(0))
        val clampedEndLine = eL.coerceIn(0, (total - 1).coerceAtLeast(0))
        val sb = StringBuilder()

        for (l in clampedStartLine..clampedEndLine) {
            val line = getLine(l) ?: continue
            val cells = line.cells
            val colStart = if (l == clampedStartLine) sC.coerceIn(0, cells.size - 1) else 0
            val colEnd = if (l == clampedEndLine) eC.coerceIn(0, cells.size - 1) else cells.size - 1

            for (c in colStart..colEnd) {
                if (c in cells.indices) {
                    val cell = cells[c]
                    if (cell.width != 0) {
                        sb.append(if (cell.char == '\u0000') ' ' else cell.char)
                        if (cell.surrogate != '\u0000') {
                            sb.append(cell.surrogate)
                        }
                    }
                }
            }
            if (l < clampedEndLine && !line.isWrapped) {
                sb.append("\n")
            }
        }
        return sb.toString()
    }

    @Synchronized
    fun getAllLines(): List<TerminalLine> {
        val list = ArrayList<TerminalLine>(scrollback.size + rows)
        list.addAll(scrollback.toList())
        for (i in 0 until rows) {
            list.add(screenLines[i].copy())
        }
        return list
    }

    @Synchronized
    fun getWordBounds(lineIndex: Int, colIndex: Int): Pair<Int, Int> {
        val total = getTotalLineCount()
        if (lineIndex !in 0 until total) return Pair(colIndex, colIndex)
        val line = getLine(lineIndex) ?: return Pair(colIndex, colIndex)
        val cells = line.cells
        if (colIndex !in cells.indices) return Pair(0, 0)

        fun isWordChar(c: Char): Boolean {
            return c.isLetterOrDigit() || c == '_' || c == '-' || c == '.' || c == '/' || c == ':' || c == '@'
        }

        val targetChar = cells[colIndex].char
        if (!isWordChar(targetChar)) {
            return Pair(colIndex, colIndex)
        }

        var start = colIndex
        while (start > 0 && isWordChar(cells[start - 1].char)) {
            start--
        }

        var end = colIndex
        while (end < cells.size - 1 && isWordChar(cells[end + 1].char)) {
            end++
        }

        return Pair(start, end)
    }

    /**
     * 无堆分配视口快照拷贝：UI 渲染线程通过复用 destSlots 容器获取线程安全的可见行镜像；
     * 仅当某行 lineId 或 version 发生变化时才原地复制单元格字段，稳态 0 内存分配。
     */
    data class ViewportSnapshotState(
        val rows: MutableList<TerminalLine> = ArrayList(),
        val sourceLineIds: MutableList<Long> = ArrayList(),
        var scrollbackSize: Int = 0,
        var cursorX: Int = 0,
        var cursorY: Int = 0,
        var cursorVisible: Boolean = true,
        var columns: Int = 80,
        var rowCount: Int = 24,
        var activeRowCount: Int = 24,
        var startGlobalIndex: Int = 0
    )

    @Synchronized
    fun snapshotViewport(
        scrollOffset: Int,
        dest: ViewportSnapshotState,
        extraTopRows: Int = 0
    ) {
        val sbSize = scrollback.size
        val clampedOffset = if (isAlternateBufferActive) 0 else scrollOffset.coerceIn(0, sbSize)
        val baseStartIndex = (sbSize - clampedOffset).coerceIn(0, sbSize)
        val actualExtraTop = if (isAlternateBufferActive) 0 else extraTopRows.coerceIn(0, baseStartIndex)
        val startIndex = baseStartIndex - actualExtraTop
        val totalRenderRows = rows + actualExtraTop

        while (dest.rows.size < totalRenderRows) {
            dest.rows.add(TerminalLine.createBlank(columns))
            dest.sourceLineIds.add(-1L)
        }
        while (dest.rows.size > totalRenderRows) {
            dest.rows.removeAt(dest.rows.size - 1)
            dest.sourceLineIds.removeAt(dest.sourceLineIds.size - 1)
        }

        for (i in 0 until totalRenderRows) {
            val globalIdx = startIndex + i
            val srcLine: TerminalLine? = if (isAlternateBufferActive) {
                if (i in 0 until rows) alternateScreenLines[i] else null
            } else if (globalIdx < sbSize) {
                scrollback[globalIdx]
            } else {
                val screenIdx = globalIdx - sbSize
                if (screenIdx in 0 until rows) screenLines[screenIdx] else null
            }
            val slot = dest.rows[i]
            if (srcLine == null) {
                if (dest.sourceLineIds[i] != -1L || slot.cells.size != columns) {
                    slot.reset(columns)
                    dest.sourceLineIds[i] = -1L
                }
            } else {
                val cachedId = dest.sourceLineIds[i]
                if (cachedId != srcLine.lineId || slot.version != srcLine.version || slot.cells.size != srcLine.cells.size) {
                    slot.copyFrom(srcLine)
                    dest.sourceLineIds[i] = srcLine.lineId
                }
            }
        }

        dest.scrollbackSize = if (isAlternateBufferActive) 0 else sbSize
        dest.cursorX = cursorX
        dest.cursorY = cursorY
        dest.cursorVisible = cursorVisible
        dest.columns = columns
        dest.rowCount = rows
        dest.activeRowCount = totalRenderRows
        dest.startGlobalIndex = startIndex
    }

    @Synchronized
    fun getVisibleRows(scrollOffset: Int = 0): List<Array<TerminalCell>> {
        val scrollbackSize = scrollback.size
        val clampedOffset = scrollOffset.coerceIn(0, scrollbackSize)
        val startIndex = (scrollbackSize - clampedOffset).coerceIn(0, scrollbackSize)

        val result = ArrayList<Array<TerminalCell>>(rows)
        for (i in 0 until rows) {
            val globalIdx = startIndex + i
            if (globalIdx < scrollbackSize) {
                result.add(scrollback[globalIdx].copy().cells)
            } else {
                val screenIdx = globalIdx - scrollbackSize
                if (screenIdx in 0 until rows) {
                    result.add(screenLines[screenIdx].copy().cells)
                } else {
                    result.add(Array(columns) { TerminalCell() })
                }
            }
        }
        return result
    }

    @Synchronized
    fun resize(newCols: Int, newRows: Int) {
        if (newCols <= 0 || newRows <= 0) return
        if (newCols == columns && newRows == rows) return
        linePool.clear()

        if (isAlternateBufferActive) {
            val newAlt = Array(newRows) { r ->
                if (r < rows) {
                    val oldCells = alternateScreenLines[r].cells
                    val newCells = Array(newCols) { c -> if (c < columns) oldCells[c].copy() else TerminalCell() }
                    TerminalLine(newCells, alternateScreenLines[r].isWrapped)
                } else {
                    TerminalLine.createBlank(newCols)
                }
            }
            this.columns = newCols
            this.rows = newRows
            this.alternateScreenLines = newAlt
            this.cursorX = cursorX.coerceIn(0, newCols - 1)
            this.cursorY = cursorY.coerceIn(0, newRows - 1)
            resetScrollMargins()
            return
        }

        if (newCols == columns) {
            resizeVerticalPrimary(newRows)
            return
        }

        var lastActiveScreenRow = screenLines.size - 1
        while (lastActiveScreenRow > cursorY && lastActiveScreenRow >= 0) {
            if (screenLines[lastActiveScreenRow].getTrimmedCells().isNotEmpty()) break
            lastActiveScreenRow--
        }
        val activeScreenLines = if (lastActiveScreenRow >= 0) {
            screenLines.take(lastActiveScreenRow + 1)
        } else {
            emptyList()
        }

        val allPhysicalLines = ArrayList<TerminalLine>(scrollback.size + activeScreenLines.size)
        allPhysicalLines.addAll(scrollback.toList())
        allPhysicalLines.addAll(activeScreenLines)

        val logicalLines = ArrayList<List<TerminalCell>>()
        var currentLogical = ArrayList<TerminalCell>()

        for (line in allPhysicalLines) {
            val trimmed = line.getTrimmedCells()
            if (trimmed.isNotEmpty()) {
                currentLogical.addAll(trimmed)
            }
            if (!line.isWrapped) {
                logicalLines.add(currentLogical)
                currentLogical = ArrayList()
            }
        }
        if (currentLogical.isNotEmpty()) {
            logicalLines.add(currentLogical)
        }

        val newPhysicalLines = ArrayList<TerminalLine>()
        for (logLine in logicalLines) {
            if (logLine.isEmpty()) {
                newPhysicalLines.add(TerminalLine.createBlank(newCols))
            } else {
                var offset = 0
                while (offset < logLine.size) {
                    var col = 0
                    val rowCells = Array(newCols) { TerminalCell() }
                    while (col < newCols && offset < logLine.size) {
                        val cell = logLine[offset]
                        if (cell.width == 2) {
                            if (col == newCols - 1) {
                                break
                            }
                            rowCells[col] = cell.copy()
                            col++
                            offset++
                            if (offset < logLine.size && logLine[offset].width == 0) {
                                rowCells[col] = logLine[offset].copy()
                                col++
                                offset++
                            } else {
                                rowCells[col] = TerminalCell(
                                    char = ' ',
                                    fgColor = cell.fgColor,
                                    bgColor = cell.bgColor,
                                    isBold = cell.isBold,
                                    isDim = cell.isDim,
                                    isItalic = cell.isItalic,
                                    isUnderline = cell.isUnderline,
                                    isInverse = cell.isInverse,
                                    isStrikethrough = cell.isStrikethrough,
                                    width = 0
                                )
                                col++
                            }
                        } else if (cell.width == 0) {
                            rowCells[col] = TerminalCell()
                            col++
                            offset++
                        } else {
                            rowCells[col] = cell.copy()
                            col++
                            offset++
                        }
                    }
                    val isWrapped = (offset < logLine.size)
                    newPhysicalLines.add(TerminalLine(rowCells, isWrapped))
                }
            }
        }

        val totalLines = newPhysicalLines.size
        val screenStart = (totalLines - newRows).coerceAtLeast(0)

        scrollback.clear()
        if (screenStart > 0) {
            val scrollbackStart = (screenStart - maxScrollback).coerceAtLeast(0)
            for (idx in scrollbackStart until screenStart) {
                scrollback.add(newPhysicalLines[idx])
            }
        }

        val newScreen = Array(newRows) { i ->
            val idx = screenStart + i
            if (idx < totalLines) {
                newPhysicalLines[idx]
            } else {
                TerminalLine.createBlank(newCols)
            }
        }

        this.columns = newCols
        this.rows = newRows
        this.primaryScreenLines = newScreen
        resetScrollMargins()

        val activeLineIdx = (totalLines - 1).coerceAtLeast(0)
        if (activeLineIdx < totalLines) {
            val activeTrimmed = newPhysicalLines[activeLineIdx].getTrimmedCells()
            this.cursorX = activeTrimmed.size.coerceIn(0, newCols - 1)
            this.cursorY = (totalLines - 1 - screenStart).coerceIn(0, newRows - 1)
        } else {
            this.cursorX = 0
            this.cursorY = 0
        }
    }

    /**
     * O(rows) fast path when only viewport height changes (e.g. IME open/close animation),
     * avoiding full 5,000-line scrollback reflow and allocation on the UI thread.
     */
    private fun resizeVerticalPrimary(newRows: Int) {
        if (newRows < rows) {
            var lastActiveRow = rows - 1
            while (lastActiveRow > cursorY && lastActiveRow >= 0) {
                if (primaryScreenLines[lastActiveRow].getTrimmedCells().isNotEmpty()) break
                lastActiveRow--
            }
            val usedRows = (lastActiveRow + 1).coerceAtLeast(1)
            val pushCount = (usedRows - newRows).coerceIn(0, rows - newRows)

            for (i in 0 until pushCount) {
                val evicted = scrollback.addReturningEvicted(primaryScreenLines[i])
                linePool.recycle(evicted, columns)
            }
            val newScreen = Array(newRows) { i -> primaryScreenLines[pushCount + i] }
            for (i in (pushCount + newRows) until rows) {
                linePool.recycle(primaryScreenLines[i], columns)
            }
            this.rows = newRows
            this.primaryScreenLines = newScreen
            this.cursorY = (cursorY - pushCount).coerceIn(0, newRows - 1)
        } else if (newRows > rows) {
            val extraRows = newRows - rows
            val pullCount = minOf(extraRows, scrollback.size)
            val pulled = arrayOfNulls<TerminalLine>(pullCount)
            for (i in pullCount - 1 downTo 0) {
                pulled[i] = scrollback.popLast()
            }
            val newScreen = Array(newRows) { i ->
                when {
                    i < pullCount -> pulled[i] ?: linePool.obtain(columns)
                    i < pullCount + rows -> primaryScreenLines[i - pullCount]
                    else -> linePool.obtain(columns)
                }
            }
            this.rows = newRows
            this.primaryScreenLines = newScreen
            this.cursorY = (cursorY + pullCount).coerceIn(0, newRows - 1)
        }
        this.cursorX = cursorX.coerceIn(0, columns - 1)
        resetScrollMargins()
    }
}
