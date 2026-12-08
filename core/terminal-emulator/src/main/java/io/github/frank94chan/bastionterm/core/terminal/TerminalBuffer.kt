package io.github.frank94chan.bastionterm.core.terminal

import java.util.Arrays
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.locks.ReentrantLock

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

/**
 * 扁平原始数组行模型（对标 Termux TerminalRow）：
 * - 内部以 5 组紧凑原始类型数组存储整行单元，消除单个会话 ~60 万个 TerminalCell 堆对象与指针追踪；
 * - reset() / copyFrom() 退化为 Arrays.fill / System.arraycopy 硬件块操作；
 * - 保留兼容的 `cells` 只读属性供测试及非热路径按需构建。
 */
class TerminalLine private constructor(
    columns: Int,
    var isWrapped: Boolean = false,
    val lineId: Long = nextLineId.incrementAndGet(),
    var version: Long = 1L
) {
    constructor(
        cells: Array<TerminalCell>,
        isWrapped: Boolean = false,
        lineId: Long = nextLineId.incrementAndGet(),
        version: Long = 1L
    ) : this(cells.size, isWrapped, lineId, version) {
        for (i in cells.indices) {
            val c = cells[i]
            chars[i] = c.char
            surrogates[i] = c.surrogate
            fgColors[i] = c.fgColor
            bgColors[i] = c.bgColor
            styleBits[i] = packStyleBits(
                width = c.width,
                isBold = c.isBold,
                isDim = c.isDim,
                isItalic = c.isItalic,
                isUnderline = c.isUnderline,
                isInverse = c.isInverse,
                isStrikethrough = c.isStrikethrough
            )
        }
    }

    var columnCount: Int = columns.coerceAtLeast(0)
        private set

    internal var chars: CharArray = CharArray(columnCount).apply { Arrays.fill(this, ' ') }
    internal var surrogates: CharArray = CharArray(columnCount)
    internal var fgColors: IntArray = IntArray(columnCount)
    internal var bgColors: IntArray = IntArray(columnCount)
    internal var styleBits: IntArray = IntArray(columnCount).apply { Arrays.fill(this, DEFAULT_STYLE_BITS) }

    val cells: Array<TerminalCell>
        get() = Array(columnCount) { idx -> toCell(idx) }

    companion object {
        private val nextLineId = AtomicLong(0L)

        const val STYLE_WIDTH_MASK: Int = 0x3
        const val STYLE_BOLD: Int = 1 shl 2
        const val STYLE_DIM: Int = 1 shl 3
        const val STYLE_ITALIC: Int = 1 shl 4
        const val STYLE_UNDERLINE: Int = 1 shl 5
        const val STYLE_INVERSE: Int = 1 shl 6
        const val STYLE_STRIKETHROUGH: Int = 1 shl 7
        const val DEFAULT_STYLE_BITS: Int = 1 // width=1, no SGR flags

        fun packStyleBits(
            width: Int,
            isBold: Boolean,
            isDim: Boolean,
            isItalic: Boolean,
            isUnderline: Boolean,
            isInverse: Boolean,
            isStrikethrough: Boolean
        ): Int {
            var bits = width and STYLE_WIDTH_MASK
            if (isBold) bits = bits or STYLE_BOLD
            if (isDim) bits = bits or STYLE_DIM
            if (isItalic) bits = bits or STYLE_ITALIC
            if (isUnderline) bits = bits or STYLE_UNDERLINE
            if (isInverse) bits = bits or STYLE_INVERSE
            if (isStrikethrough) bits = bits or STYLE_STRIKETHROUGH
            return bits
        }

        fun createBlank(columns: Int): TerminalLine = TerminalLine(columns, false)
    }

    fun getChar(col: Int): Char = chars[col]
    fun getSurrogate(col: Int): Char = surrogates[col]
    fun getFgColor(col: Int): Int = fgColors[col]
    fun getBgColor(col: Int): Int = bgColors[col]
    fun getStyleBits(col: Int): Int = styleBits[col]
    fun getWidth(col: Int): Int = styleBits[col] and STYLE_WIDTH_MASK
    fun isCellBold(col: Int): Boolean = (styleBits[col] and STYLE_BOLD) != 0
    fun isCellDim(col: Int): Boolean = (styleBits[col] and STYLE_DIM) != 0
    fun isCellItalic(col: Int): Boolean = (styleBits[col] and STYLE_ITALIC) != 0
    fun isCellUnderline(col: Int): Boolean = (styleBits[col] and STYLE_UNDERLINE) != 0
    fun isCellInverse(col: Int): Boolean = (styleBits[col] and STYLE_INVERSE) != 0
    fun isCellStrikethrough(col: Int): Boolean = (styleBits[col] and STYLE_STRIKETHROUGH) != 0

    internal fun setCellPacked(
        col: Int,
        char: Char,
        fgColor: Int,
        bgColor: Int,
        packedStyle: Int,
        surrogate: Char = '\u0000'
    ) {
        chars[col] = char
        surrogates[col] = surrogate
        fgColors[col] = fgColor
        bgColors[col] = bgColor
        styleBits[col] = packedStyle
    }

    internal fun resetCell(col: Int) {
        chars[col] = ' '
        surrogates[col] = '\u0000'
        fgColors[col] = TerminalColorEncoding.DEFAULT
        bgColors[col] = TerminalColorEncoding.DEFAULT
        styleBits[col] = DEFAULT_STYLE_BITS
    }

    internal fun resetRange(fromCol: Int, toColExclusive: Int) {
        val start = fromCol.coerceAtLeast(0)
        val end = toColExclusive.coerceAtMost(columnCount)
        if (start >= end) return
        Arrays.fill(chars, start, end, ' ')
        Arrays.fill(surrogates, start, end, '\u0000')
        Arrays.fill(fgColors, start, end, TerminalColorEncoding.DEFAULT)
        Arrays.fill(bgColors, start, end, TerminalColorEncoding.DEFAULT)
        Arrays.fill(styleBits, start, end, DEFAULT_STYLE_BITS)
    }

    internal fun copyCellFrom(destCol: Int, src: TerminalLine, srcCol: Int) {
        chars[destCol] = src.chars[srcCol]
        surrogates[destCol] = src.surrogates[srcCol]
        fgColors[destCol] = src.fgColors[srcCol]
        bgColors[destCol] = src.bgColors[srcCol]
        styleBits[destCol] = src.styleBits[srcCol]
    }

    fun toCell(col: Int): TerminalCell {
        val bits = styleBits[col]
        return TerminalCell(
            char = chars[col],
            fgColor = fgColors[col],
            bgColor = bgColors[col],
            isBold = (bits and STYLE_BOLD) != 0,
            isDim = (bits and STYLE_DIM) != 0,
            isItalic = (bits and STYLE_ITALIC) != 0,
            isUnderline = (bits and STYLE_UNDERLINE) != 0,
            isInverse = (bits and STYLE_INVERSE) != 0,
            isStrikethrough = (bits and STYLE_STRIKETHROUGH) != 0,
            width = bits and STYLE_WIDTH_MASK,
            surrogate = surrogates[col]
        )
    }

    fun markDirty() {
        version++
    }

    fun reset(targetCols: Int) {
        if (columnCount != targetCols) {
            columnCount = targetCols.coerceAtLeast(0)
            chars = CharArray(columnCount).apply { Arrays.fill(this, ' ') }
            surrogates = CharArray(columnCount)
            fgColors = IntArray(columnCount)
            bgColors = IntArray(columnCount)
            styleBits = IntArray(columnCount).apply { Arrays.fill(this, DEFAULT_STYLE_BITS) }
        } else {
            Arrays.fill(chars, ' ')
            Arrays.fill(surrogates, '\u0000')
            Arrays.fill(fgColors, TerminalColorEncoding.DEFAULT)
            Arrays.fill(bgColors, TerminalColorEncoding.DEFAULT)
            Arrays.fill(styleBits, DEFAULT_STYLE_BITS)
        }
        isWrapped = false
        version++
    }

    fun copyFrom(src: TerminalLine) {
        val srcCols = src.columnCount
        if (columnCount != srcCols) {
            columnCount = srcCols
            chars = src.chars.copyOf(srcCols)
            surrogates = src.surrogates.copyOf(srcCols)
            fgColors = src.fgColors.copyOf(srcCols)
            bgColors = src.bgColors.copyOf(srcCols)
            styleBits = src.styleBits.copyOf(srcCols)
        } else {
            System.arraycopy(src.chars, 0, chars, 0, srcCols)
            System.arraycopy(src.surrogates, 0, surrogates, 0, srcCols)
            System.arraycopy(src.fgColors, 0, fgColors, 0, srcCols)
            System.arraycopy(src.bgColors, 0, bgColors, 0, srcCols)
            System.arraycopy(src.styleBits, 0, styleBits, 0, srcCols)
        }
        isWrapped = src.isWrapped
        version = src.version
    }

    fun copy(): TerminalLine = TerminalLine(columnCount, isWrapped, version = version).also {
        it.copyFrom(this)
    }

    fun getTrimmedLength(): Int {
        var lastNonSpace = columnCount - 1
        while (lastNonSpace >= 0) {
            val w = styleBits[lastNonSpace] and STYLE_WIDTH_MASK
            if (w == 2) break
            if (w == 0 && lastNonSpace > 0 && (styleBits[lastNonSpace - 1] and STYLE_WIDTH_MASK) == 2) break
            val c = chars[lastNonSpace]
            if (w == 1 && c != ' ' && c != '\u0000') break
            lastNonSpace--
        }
        return lastNonSpace + 1
    }

    fun getTrimmedCells(): List<TerminalCell> {
        val len = getTrimmedLength()
        if (len <= 0) return emptyList()
        return List(len) { idx -> toCell(idx) }
    }
}

/**
 * 带行对象回收池的环形历史行缓冲区：
 * 当覆盖最旧 head 行时直接返还旧行给行池复用，避免高频刷屏产生海量分配。
 * 由外部 [TerminalBuffer] 持锁访问。
 */
class CircularLineBuffer(val capacity: Int) {
    private val buffer: Array<TerminalLine?> = arrayOfNulls(capacity)
    private var head = 0
    var size = 0
        private set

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

    fun add(line: TerminalLine) {
        addReturningEvicted(line)
    }

    operator fun get(index: Int): TerminalLine {
        if (index !in 0 until size) {
            throw IndexOutOfBoundsException("Index $index out of bounds for size $size")
        }
        val realIndex = (head + index) % capacity
        return buffer[realIndex]!!
    }

    fun toList(): List<TerminalLine> {
        val list = ArrayList<TerminalLine>(size)
        for (i in 0 until size) {
            list.add(get(i))
        }
        return list
    }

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
            if (line.columnCount == columns) {
                line.reset(columns)
                return line
            }
        }
        return TerminalLine.createBlank(columns)
    }

    fun recycle(line: TerminalLine?, expectedColumns: Int) {
        if (line != null && line.columnCount == expectedColumns && pool.size < maxPoolSize) {
            pool.addLast(line)
        }
    }

    fun clear() {
        pool.clear()
    }
}

/**
 * 高性能字符网格缓冲区：
 * - 紧凑原始数组行存储 + 真行池化复用 + Arrays.fill / System.arraycopy 块级拷贝；
 * - ReentrantLock 可感知队列等待者（hasQueuedLockWaiters），支持 IO 分片让锁保证 UI VSync 帧快照零饥饿；
 * - 行级 version 版本号追踪，供 Canvas 正则高亮缓存精准命中；
 * - 支持 DECCKM (?1h/l)、DECTCEM (?25h/l)、Bracketed Paste (?2004h/l)、DECSTBM 与全/副屏隔离。
 */
class TerminalBuffer(
    var columns: Int = 80,
    var rows: Int = 24,
    val maxScrollback: Int = 5000
) {
    private val lock = ReentrantLock()
    private val scrollback = CircularLineBuffer(maxScrollback)
    private val linePool = TerminalLinePool(maxPoolSize = 512)
    private var totalScrollbackEvictions = 0L

    private var primaryScreenLines = Array(rows) { TerminalLine.createBlank(columns) }
    private var alternateScreenLines = Array(rows) { TerminalLine.createBlank(columns) }
    @Volatile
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

    inline fun <T> withBufferLock(block: () -> T): T {
        val l = bufferLock()
        l.lock()
        try {
            return block()
        } finally {
            l.unlock()
        }
    }

    @PublishedApi
    internal fun bufferLock(): ReentrantLock = lock

    fun hasQueuedLockWaiters(): Boolean = lock.hasQueuedThreads()

    private fun packCurrentStyle(width: Int): Int = TerminalLine.packStyleBits(
        width = width,
        isBold = isBold,
        isDim = isDim,
        isItalic = isItalic,
        isUnderline = isUnderline,
        isInverse = isInverse,
        isStrikethrough = isStrikethrough
    )

    fun setAlternateBuffer(enabled: Boolean) = withBufferLock {
        if (isAlternateBufferActive == enabled) return@withBufferLock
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

    fun setScrollMargins(top: Int, bottom: Int) = withBufferLock {
        val t = (top - 1).coerceIn(0, rows - 1)
        val b = (bottom - 1).coerceIn(t, rows - 1)
        scrollTop = t
        scrollBottom = b
        cursorX = 0
        cursorY = 0
    }

    fun resetScrollMargins() = withBufferLock {
        scrollTop = 0
        scrollBottom = rows - 1
    }

    /**
     * 连续可打印 ASCII 字符批写入快路径（跳过逐字 Unicode 查表、逐字锁重入与逐字 dirty 递增）。
     * 调用方需位于单线程解析路径或已持有 [withBufferLock]。
     */
    internal fun writeAsciiSpanLocked(text: String, start: Int, end: Int) {
        if (start >= end) return
        val packedStyle = packCurrentStyle(width = 1)
        val fg = currentFgColor
        val bg = currentBgColor
        var pos = start
        while (pos < end) {
            if (cursorX >= columns) {
                if (cursorY < rows) {
                    val cur = screenLines[cursorY]
                    cur.isWrapped = true
                    cur.markDirty()
                }
                lineFeed()
            }
            if (cursorY >= rows || cursorX >= columns) {
                break
            }
            val line = screenLines[cursorY]
            val available = columns - cursorX
            val chunkLen = minOf(available, end - pos)
            val startCol = cursorX
            val endCol = startCol + chunkLen

            if (line.getWidth(startCol) == 0 && startCol > 0) {
                line.resetCell(startCol - 1)
            }
            val lastWrittenCol = endCol - 1
            if (line.getWidth(lastWrittenCol) == 2 && lastWrittenCol + 1 < columns) {
                line.resetCell(lastWrittenCol + 1)
            }

            val lineChars = line.chars
            val lineSurr = line.surrogates
            val lineFg = line.fgColors
            val lineBg = line.bgColors
            val lineStyles = line.styleBits
            var col = startCol
            var srcIdx = pos
            while (col < endCol) {
                lineChars[col] = text[srcIdx++]
                lineSurr[col] = '\u0000'
                lineFg[col] = fg
                lineBg[col] = bg
                lineStyles[col] = packedStyle
                col++
            }
            line.markDirty()
            cursorX = endCol
            pos += chunkLen
        }
    }

    fun writeCodePoint(codePoint: Int, highSurrogate: Char? = null, lowSurrogate: Char? = null) = withBufferLock {
        writeCodePointLocked(codePoint, highSurrogate, lowSurrogate)
    }

    internal fun writeCodePointLocked(codePoint: Int, highSurrogate: Char? = null, lowSurrogate: Char? = null) {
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
                            if (cursorY < rows && cursorX > 0 && screenLines[cursorY].getWidth(cursorX) == 0) {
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
                    if (line.getWidth(cursorX) == 0 && cursorX > 0) {
                        line.resetCell(cursorX - 1)
                    }
                    if (line.getWidth(cursorX) == 2 && cursorX + 1 < columns) {
                        line.resetCell(cursorX + 1)
                    }
                    val ch = highSurrogate ?: codePoint.toChar()
                    line.setCellPacked(
                        col = cursorX,
                        char = ch,
                        fgColor = currentFgColor,
                        bgColor = currentBgColor,
                        packedStyle = packCurrentStyle(width = 1),
                        surrogate = lowSurrogate ?: '\u0000'
                    )
                    line.markDirty()
                    cursorX++
                }
            }
            2 -> {
                if (cursorX >= columns - 1) {
                    if (cursorX == columns - 1 && cursorY < rows) {
                        screenLines[cursorY].resetCell(cursorX)
                    }
                    if (cursorY < rows) {
                        screenLines[cursorY].isWrapped = true
                        screenLines[cursorY].markDirty()
                    }
                    lineFeed()
                }
                if (cursorY < rows && cursorX < columns - 1) {
                    val line = screenLines[cursorY]
                    if (line.getWidth(cursorX) == 0 && cursorX > 0) {
                        line.resetCell(cursorX - 1)
                    }
                    if (line.getWidth(cursorX) == 2 && cursorX + 1 < columns) {
                        line.resetCell(cursorX + 1)
                    }
                    val ch = highSurrogate ?: codePoint.toChar()
                    val surr = lowSurrogate ?: '\u0000'

                    line.setCellPacked(
                        col = cursorX,
                        char = ch,
                        fgColor = currentFgColor,
                        bgColor = currentBgColor,
                        packedStyle = packCurrentStyle(width = 2),
                        surrogate = surr
                    )
                    line.setCellPacked(
                        col = cursorX + 1,
                        char = ' ',
                        fgColor = currentFgColor,
                        bgColor = currentBgColor,
                        packedStyle = packCurrentStyle(width = 0),
                        surrogate = '\u0000'
                    )
                    line.markDirty()
                    cursorX += 2
                }
            }
        }
    }

    fun writeChar(c: Char) = withBufferLock {
        writeCodePointLocked(c.code)
    }

    internal fun lineFeed() {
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
                if (evicted != null) {
                    totalScrollbackEvictions++
                }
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

    fun reverseIndex() = withBufferLock {
        if (cursorY == scrollTop) {
            scrollDownRegion()
        } else if (cursorY > 0) {
            cursorY--
        }
    }

    fun scrollUp(lines: Int) = withBufferLock {
        val c = lines.coerceIn(1, rows)
        repeat(c) { scrollUpRegion() }
    }

    fun scrollDown(lines: Int) = withBufferLock {
        val c = lines.coerceIn(1, rows)
        repeat(c) { scrollDownRegion() }
    }

    fun clearScreen() = withBufferLock {
        for (i in 0 until rows) {
            screenLines[i].reset(columns)
        }
        cursorX = 0
        cursorY = 0
    }

    fun saveCursor() = withBufferLock {
        if (isAlternateBufferActive) {
            altSavedCursorX = cursorX
            altSavedCursorY = cursorY
        } else {
            savedCursorX = cursorX
            savedCursorY = cursorY
        }
    }

    fun restoreCursor() = withBufferLock {
        if (isAlternateBufferActive) {
            cursorX = altSavedCursorX.coerceIn(0, columns - 1)
            cursorY = altSavedCursorY.coerceIn(0, rows - 1)
        } else {
            cursorX = savedCursorX.coerceIn(0, columns - 1)
            cursorY = savedCursorY.coerceIn(0, rows - 1)
        }
    }

    fun setCursor(x: Int, y: Int) = withBufferLock {
        cursorX = x.coerceIn(0, columns - 1)
        cursorY = y.coerceIn(0, rows - 1)
    }

    fun eraseInDisplay(mode: Int) = withBufferLock {
        when (mode) {
            0 -> {
                eraseInLineLocked(0)
                for (y in (cursorY + 1) until rows) {
                    screenLines[y].reset(columns)
                }
            }
            1 -> {
                for (y in 0 until cursorY) {
                    screenLines[y].reset(columns)
                }
                eraseInLineLocked(1)
            }
            2, 3 -> {
                for (i in 0 until rows) {
                    screenLines[i].reset(columns)
                }
                cursorX = 0
                cursorY = 0
            }
        }
    }

    fun eraseInLine(mode: Int) = withBufferLock {
        eraseInLineLocked(mode)
    }

    private fun eraseInLineLocked(mode: Int) {
        if (cursorY < 0 || cursorY >= rows) return
        val line = screenLines[cursorY]
        when (mode) {
            0 -> line.resetRange(cursorX, columns)
            1 -> line.resetRange(0, (cursorX + 1).coerceAtMost(columns))
            2 -> line.resetRange(0, columns)
        }
        line.markDirty()
    }

    fun deleteCharacters(count: Int) = withBufferLock {
        if (cursorY < 0 || cursorY >= rows || cursorX >= columns) return@withBufferLock
        val line = screenLines[cursorY]
        val c = count.coerceAtLeast(1)
        val remaining = (columns - cursorX - c).coerceAtLeast(0)
        if (remaining > 0) {
            System.arraycopy(line.chars, cursorX + c, line.chars, cursorX, remaining)
            System.arraycopy(line.surrogates, cursorX + c, line.surrogates, cursorX, remaining)
            System.arraycopy(line.fgColors, cursorX + c, line.fgColors, cursorX, remaining)
            System.arraycopy(line.bgColors, cursorX + c, line.bgColors, cursorX, remaining)
            System.arraycopy(line.styleBits, cursorX + c, line.styleBits, cursorX, remaining)
        }
        line.resetRange(cursorX + remaining, columns)
        line.markDirty()
    }

    fun eraseCharacters(count: Int) = withBufferLock {
        if (cursorY < 0 || cursorY >= rows) return@withBufferLock
        val line = screenLines[cursorY]
        val end = (cursorX + count).coerceAtMost(columns)
        line.resetRange(cursorX, end)
        line.markDirty()
    }

    fun insertBlankCharacters(count: Int) = withBufferLock {
        if (cursorY < 0 || cursorY >= rows || cursorX >= columns) return@withBufferLock
        val line = screenLines[cursorY]
        val c = count.coerceAtLeast(1)
        val moveLen = (columns - cursorX - c).coerceAtLeast(0)
        if (moveLen > 0) {
            System.arraycopy(line.chars, cursorX, line.chars, cursorX + c, moveLen)
            System.arraycopy(line.surrogates, cursorX, line.surrogates, cursorX + c, moveLen)
            System.arraycopy(line.fgColors, cursorX, line.fgColors, cursorX + c, moveLen)
            System.arraycopy(line.bgColors, cursorX, line.bgColors, cursorX + c, moveLen)
            System.arraycopy(line.styleBits, cursorX, line.styleBits, cursorX + c, moveLen)
        }
        line.resetRange(cursorX, (cursorX + c).coerceAtMost(columns))
        line.markDirty()
    }

    fun insertLines(count: Int) = withBufferLock {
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

    fun deleteLines(count: Int) = withBufferLock {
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

    fun getScrollbackSize(): Int = withBufferLock { scrollback.size }

    fun getTotalLineCount(): Int = withBufferLock { scrollback.size + rows }

    fun getLine(index: Int): TerminalLine? = withBufferLock {
        getLineLocked(index)
    }

    private fun getLineLocked(index: Int): TerminalLine? {
        val sbSize = scrollback.size
        return if (index < sbSize) {
            if (index >= 0) scrollback[index] else null
        } else {
            val screenIdx = index - sbSize
            if (screenIdx in 0 until rows) screenLines[screenIdx] else null
        }
    }

    fun getLineText(lineIndex: Int): String = withBufferLock {
        getLineTextLocked(lineIndex)
    }

    private fun getLineTextLocked(lineIndex: Int): String {
        val line = getLineLocked(lineIndex) ?: return ""
        val trimmedLen = line.getTrimmedLength()
        if (trimmedLen <= 0) return ""
        val sb = StringBuilder(trimmedLen)
        val chars = line.chars
        val surr = line.surrogates
        for (col in 0 until trimmedLen) {
            if (line.getWidth(col) == 0) continue
            sb.append(chars[col])
            val s = surr[col]
            if (s != '\u0000') {
                sb.append(s)
            }
        }
        return sb.toString()
    }

    fun getAllText(trimTrailingBlankLines: Boolean = true): String {
        val logicalLines = getLogicalLinesSnapshot(trimTrailingBlankLines)
        return logicalLines.joinToString("\n")
    }

    /**
     * 仅提取末尾至多 [maxLines] 条逻辑行文本，供容灾快照恢复使用，
     * 避免在 20,000 行缓冲区上全量拼接后再取尾部造成的锁阻塞与 GC 尖刺。
     */
    fun getTailText(maxLines: Int = 80, trimTrailingBlankLines: Boolean = true): String = withBufferLock {
        if (maxLines <= 0) return@withBufferLock ""
        val total = scrollback.size + rows
        if (total <= 0) return@withBufferLock ""

        var lastNonEmpty = total - 1
        if (trimTrailingBlankLines) {
            while (lastNonEmpty >= 0) {
                val line = getLineLocked(lastNonEmpty)
                if (line != null && line.getTrimmedLength() > 0 && getLineTextLocked(lastNonEmpty).isNotBlank()) {
                    break
                }
                lastNonEmpty--
            }
        }
        if (lastNonEmpty < 0) return@withBufferLock ""

        val collectedLogical = ArrayList<String>(minOf(maxLines, lastNonEmpty + 1))
        var idx = lastNonEmpty
        val segmentBuf = StringBuilder(columns)
        while (idx >= 0 && collectedLogical.size < maxLines) {
            // 追溯当前逻辑行的起始物理行（向前回溯连续 isWrapped == true 的行）
            var startIdx = idx
            while (startIdx > 0 && getLineLocked(startIdx - 1)?.isWrapped == true) {
                startIdx--
            }
            segmentBuf.setLength(0)
            for (p in startIdx..idx) {
                val line = getLineLocked(p)
                val trimmedLen = line?.getTrimmedLength() ?: 0
                if (line != null && trimmedLen > 0) {
                    val chars = line.chars
                    val surr = line.surrogates
                    for (col in 0 until trimmedLen) {
                        if (line.getWidth(col) == 0) continue
                        segmentBuf.append(chars[col])
                        val s = surr[col]
                        if (s != '\u0000') {
                            segmentBuf.append(s)
                        }
                    }
                }
            }
            collectedLogical.add(segmentBuf.toString())
            idx = startIdx - 1
        }
        collectedLogical.reverse()
        collectedLogical.joinToString("\n")
    }

    /**
     * 分片让锁抽取逻辑换行行列表（将 isWrapped=true 的物理折行拼接为同一逻辑行）：
     * - 通过 [totalScrollbackEvictions] 绝对行坐标跨让锁断点对齐；
     * - 遇到 UI/IO 等待者时按片让锁，避免 20,000 行全量加载或导出时饿死渲染帧。
     */
    fun getLogicalLinesSnapshot(trimTrailingBlankLines: Boolean = true): List<String> {
        val result = ArrayList<String>()
        val currentLogical = StringBuilder(columns)
        var nextAbsIndex = -1L
        var lastLineWasWrapped = false
        var lastTotal = 0

        while (true) {
            var shouldContinue = false
            lock.lock()
            try {
                val baseAbs = totalScrollbackEvictions
                val total = scrollback.size + rows
                lastTotal = total
                if (nextAbsIndex < 0L) {
                    nextAbsIndex = baseAbs
                }
                val startIdx = (nextAbsIndex - baseAbs).coerceAtLeast(0L).toInt()
                if (startIdx >= total) {
                    if (currentLogical.isNotEmpty() || (lastLineWasWrapped && total > 0)) {
                        result.add(currentLogical.toString())
                        currentLogical.setLength(0)
                    }
                    break
                }

                var i = startIdx
                var processedInChunk = 0
                while (i < total) {
                    val line = getLineLocked(i)
                    val trimmedLen = line?.getTrimmedLength() ?: 0
                    if (line != null && trimmedLen > 0) {
                        val chars = line.chars
                        val surr = line.surrogates
                        for (col in 0 until trimmedLen) {
                            if (line.getWidth(col) == 0) continue
                            currentLogical.append(chars[col])
                            val s = surr[col]
                            if (s != '\u0000') {
                                currentLogical.append(s)
                            }
                        }
                    }
                    lastLineWasWrapped = line?.isWrapped == true
                    if (!lastLineWasWrapped || i == total - 1) {
                        result.add(currentLogical.toString())
                        currentLogical.setLength(0)
                        lastLineWasWrapped = false
                    }
                    i++
                    processedInChunk++
                    if (i < total && processedInChunk >= READ_CHUNK_YIELD_LINES && lock.hasQueuedThreads()) {
                        nextAbsIndex = baseAbs + i
                        shouldContinue = true
                        break
                    }
                }
                if (!shouldContinue) {
                    break
                }
            } finally {
                lock.unlock()
            }
            Thread.yield()
        }

        if (trimTrailingBlankLines && result.isNotEmpty() && lastTotal >= 0) {
            while (result.isNotEmpty() && result.last().isBlank()) {
                result.removeAt(result.lastIndex)
            }
        }
        return result
    }

    fun getSelectedText(startLine: Int, startCol: Int, endLine: Int, endCol: Int): String = withBufferLock {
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

        val total = scrollback.size + rows
        val clampedStartLine = sL.coerceIn(0, (total - 1).coerceAtLeast(0))
        val clampedEndLine = eL.coerceIn(0, (total - 1).coerceAtLeast(0))
        val sb = StringBuilder()

        for (l in clampedStartLine..clampedEndLine) {
            val line = getLineLocked(l) ?: continue
            val cols = line.columnCount
            if (cols <= 0) continue
            val colStart = if (l == clampedStartLine) sC.coerceIn(0, cols - 1) else 0
            val colEnd = if (l == clampedEndLine) eC.coerceIn(0, cols - 1) else cols - 1

            for (c in colStart..colEnd) {
                if (line.getWidth(c) != 0) {
                    val ch = line.chars[c]
                    sb.append(if (ch == '\u0000') ' ' else ch)
                    val s = line.surrogates[c]
                    if (s != '\u0000') {
                        sb.append(s)
                    }
                }
            }
            if (l < clampedEndLine && !line.isWrapped) {
                sb.append("\n")
            }
        }
        sb.toString()
    }

    data class SearchLineSnapshot(
        val lineIndex: Int,
        val text: String,
        val colMap: IntArray,
        val colEndMap: IntArray,
        val charCount: Int,
        val cols: Int
    )

    /**
     * 轻量级分片让锁终端搜索文本抽取：仅读取有内容行，且遇到 UI/IO 等待者时按片释放写锁，
     * 避免对最多 20,000 行全量扫描期间长期阻塞渲染与接收线程。
     */
    fun snapshotNonBlankSearchLines(): List<SearchLineSnapshot> {
        val results = ArrayList<SearchLineSnapshot>()
        val sb = StringBuilder(columns)
        var nextAbsIndex = -1L

        while (true) {
            var shouldContinue = false
            lock.lock()
            try {
                val baseAbs = totalScrollbackEvictions
                val sbSize = scrollback.size
                val total = sbSize + rows
                if (nextAbsIndex < 0L) {
                    nextAbsIndex = baseAbs
                }
                var lineIdx = (nextAbsIndex - baseAbs).coerceAtLeast(0L).toInt()
                var processedInChunk = 0
                while (lineIdx < total) {
                    val line = if (lineIdx < sbSize) {
                        scrollback[lineIdx]
                    } else {
                        screenLines[lineIdx - sbSize]
                    }
                    val cols = line.columnCount
                    if (cols > 0 && line.getTrimmedLength() > 0) {
                        sb.setLength(0)
                        val colMap = IntArray(cols)
                        val colEndMap = IntArray(cols)
                        var charCount = 0
                        val lineChars = line.chars
                        val lineStyles = line.styleBits
                        for (col in 0 until cols) {
                            val width = lineStyles[col] and TerminalLine.STYLE_WIDTH_MASK
                            if (width != 0) {
                                colMap[charCount] = col
                                colEndMap[charCount] = (col + (if (width == 2) 2 else 1)).coerceAtMost(cols)
                                charCount++
                                val c = lineChars[col]
                                sb.append(if (c == '\u0000') ' ' else c)
                            }
                        }
                        val text = sb.toString()
                        if (text.isNotBlank()) {
                            results.add(
                                SearchLineSnapshot(
                                    lineIndex = lineIdx,
                                    text = text,
                                    colMap = colMap,
                                    colEndMap = colEndMap,
                                    charCount = charCount,
                                    cols = cols
                                )
                            )
                        }
                    }
                    lineIdx++
                    processedInChunk++
                    if (lineIdx < total && processedInChunk >= READ_CHUNK_YIELD_LINES && lock.hasQueuedThreads()) {
                        nextAbsIndex = baseAbs + lineIdx
                        shouldContinue = true
                        break
                    }
                }
                if (!shouldContinue) {
                    break
                }
            } finally {
                lock.unlock()
            }
            Thread.yield()
        }
        return results
    }

    fun getAllLines(): List<TerminalLine> = withBufferLock {
        val list = ArrayList<TerminalLine>(scrollback.size + rows)
        list.addAll(scrollback.toList())
        for (i in 0 until rows) {
            list.add(screenLines[i].copy())
        }
        list
    }

    fun getWordBounds(lineIndex: Int, colIndex: Int): Pair<Int, Int> = withBufferLock {
        val total = scrollback.size + rows
        if (lineIndex !in 0 until total) return@withBufferLock Pair(colIndex, colIndex)
        val line = getLineLocked(lineIndex) ?: return@withBufferLock Pair(colIndex, colIndex)
        val cols = line.columnCount
        if (colIndex !in 0 until cols) return@withBufferLock Pair(0, 0)

        fun isWordChar(c: Char): Boolean {
            return c.isLetterOrDigit() || c == '_' || c == '-' || c == '.' || c == '/' || c == ':' || c == '@'
        }

        val chars = line.chars
        if (!isWordChar(chars[colIndex])) {
            return@withBufferLock Pair(colIndex, colIndex)
        }

        var start = colIndex
        while (start > 0 && isWordChar(chars[start - 1])) {
            start--
        }

        var end = colIndex
        while (end < cols - 1 && isWordChar(chars[end + 1])) {
            end++
        }

        Pair(start, end)
    }

    /**
     * 无堆分配视口快照拷贝：UI 渲染线程通过复用 destSlots 容器获取线程安全的可见行镜像；
     * 仅当某行 lineId 或 version 发生变化时才通过 System.arraycopy 原地同步原始数组，稳态 0 堆对象分配。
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

    fun snapshotViewport(
        scrollOffset: Int,
        dest: ViewportSnapshotState,
        extraTopRows: Int = 0,
        waitLockTimeoutMs: Long = -1L
    ): Boolean {
        val acquired = if (waitLockTimeoutMs < 0L) {
            lock.lock()
            true
        } else {
            try {
                lock.tryLock(waitLockTimeoutMs, TimeUnit.MILLISECONDS)
            } catch (_: InterruptedException) {
                Thread.currentThread().interrupt()
                false
            }
        }
        if (!acquired) return false
        try {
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
                    if (dest.sourceLineIds[i] != -1L || slot.columnCount != columns) {
                        slot.reset(columns)
                        dest.sourceLineIds[i] = -1L
                    }
                } else {
                    val cachedId = dest.sourceLineIds[i]
                    if (cachedId != srcLine.lineId || slot.version != srcLine.version || slot.columnCount != srcLine.columnCount) {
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
            return true
        } finally {
            lock.unlock()
        }
    }

    fun getVisibleRows(scrollOffset: Int = 0): List<Array<TerminalCell>> = withBufferLock {
        val scrollbackSize = scrollback.size
        val clampedOffset = scrollOffset.coerceIn(0, scrollbackSize)
        val startIndex = (scrollbackSize - clampedOffset).coerceIn(0, scrollbackSize)

        val result = ArrayList<Array<TerminalCell>>(rows)
        for (i in 0 until rows) {
            val globalIdx = startIndex + i
            if (globalIdx < scrollbackSize) {
                result.add(scrollback[globalIdx].cells)
            } else {
                val screenIdx = globalIdx - scrollbackSize
                if (screenIdx in 0 until rows) {
                    result.add(screenLines[screenIdx].cells)
                } else {
                    result.add(Array(columns) { TerminalCell() })
                }
            }
        }
        result
    }

    fun resize(newCols: Int, newRows: Int) = withBufferLock {
        if (newCols <= 0 || newRows <= 0) return@withBufferLock
        if (newCols == columns && newRows == rows) return@withBufferLock
        linePool.clear()

        if (isAlternateBufferActive) {
            val newAlt = Array(newRows) { r ->
                if (r < rows) {
                    val oldLine = alternateScreenLines[r]
                    val newLine = TerminalLine.createBlank(newCols).apply { isWrapped = oldLine.isWrapped }
                    val copyCols = minOf(columns, newCols)
                    for (c in 0 until copyCols) {
                        newLine.copyCellFrom(c, oldLine, c)
                    }
                    newLine
                } else {
                    TerminalLine.createBlank(newCols)
                }
            }
            this.columns = newCols
            this.rows = newRows
            this.alternateScreenLines = newAlt
            this.cursorX = cursorX.coerceIn(0, newCols - 1)
            this.cursorY = cursorY.coerceIn(0, newRows - 1)
            scrollTop = 0
            scrollBottom = rows - 1
            return@withBufferLock
        }

        if (newCols == columns) {
            resizeVerticalPrimary(newRows)
            return@withBufferLock
        }

        var lastActiveScreenRow = screenLines.size - 1
        while (lastActiveScreenRow > cursorY && lastActiveScreenRow >= 0) {
            if (screenLines[lastActiveScreenRow].getTrimmedLength() > 0) break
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

        data class LogicalSpan(val line: TerminalLine, val length: Int)
        val logicalLines = ArrayList<List<LogicalSpan>>()
        var currentLogical = ArrayList<LogicalSpan>()

        for (line in allPhysicalLines) {
            val trimmedLen = line.getTrimmedLength()
            if (trimmedLen > 0) {
                currentLogical.add(LogicalSpan(line, trimmedLen))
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
        for (logSpans in logicalLines) {
            val totalCells = logSpans.sumOf { it.length }
            if (totalCells == 0) {
                newPhysicalLines.add(TerminalLine.createBlank(newCols))
                continue
            }

            var spanIdx = 0
            var cellOffset = 0
            var destLine = TerminalLine.createBlank(newCols)
            var col = 0

            while (spanIdx < logSpans.size) {
                val span = logSpans[spanIdx]
                if (cellOffset >= span.length) {
                    spanIdx++
                    cellOffset = 0
                    continue
                }
                val srcLine = span.line
                val w = srcLine.getWidth(cellOffset)
                if (w == 2) {
                    if (col >= newCols - 1 && col > 0) {
                        destLine.isWrapped = true
                        newPhysicalLines.add(destLine)
                        destLine = TerminalLine.createBlank(newCols)
                        col = 0
                    }
                    if (newCols == 1) {
                        destLine.resetCell(col)
                        col++
                        cellOffset++
                        if (cellOffset < span.length && srcLine.getWidth(cellOffset) == 0) {
                            cellOffset++
                        }
                    } else {
                        destLine.copyCellFrom(col, srcLine, cellOffset)
                        col++
                        cellOffset++
                        if (cellOffset < span.length && srcLine.getWidth(cellOffset) == 0) {
                            destLine.copyCellFrom(col, srcLine, cellOffset)
                            cellOffset++
                        } else {
                            val trailStyle = (srcLine.getStyleBits(cellOffset - 1) and TerminalLine.STYLE_WIDTH_MASK.inv())
                            destLine.setCellPacked(
                                col = col,
                                char = ' ',
                                fgColor = srcLine.getFgColor(cellOffset - 1),
                                bgColor = srcLine.getBgColor(cellOffset - 1),
                                packedStyle = trailStyle,
                                surrogate = '\u0000'
                            )
                        }
                        col++
                    }
                } else if (w == 0) {
                    destLine.resetCell(col)
                    col++
                    cellOffset++
                } else {
                    destLine.copyCellFrom(col, srcLine, cellOffset)
                    col++
                    cellOffset++
                }

                if (col >= newCols) {
                    val hasMore = (cellOffset < span.length) || (spanIdx + 1 < logSpans.size)
                    destLine.isWrapped = hasMore
                    newPhysicalLines.add(destLine)
                    if (hasMore) {
                        destLine = TerminalLine.createBlank(newCols)
                        col = 0
                    } else {
                        col = -1
                        break
                    }
                }
            }
            if (col in 0 until newCols) {
                destLine.isWrapped = false
                newPhysicalLines.add(destLine)
            }
        }

        val totalLines = newPhysicalLines.size
        val screenStart = (totalLines - newRows).coerceAtLeast(0)

        scrollback.clear()
        totalScrollbackEvictions = 0L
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
        scrollTop = 0
        scrollBottom = rows - 1

        val activeLineIdx = (totalLines - 1).coerceAtLeast(0)
        if (activeLineIdx < totalLines) {
            val activeLen = newPhysicalLines[activeLineIdx].getTrimmedLength()
            this.cursorX = activeLen.coerceIn(0, newCols - 1)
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
                if (primaryScreenLines[lastActiveRow].getTrimmedLength() > 0) break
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
        scrollTop = 0
        scrollBottom = rows - 1
    }

    private companion object {
        private const val READ_CHUNK_YIELD_LINES = 512
    }
}
