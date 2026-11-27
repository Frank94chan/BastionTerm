package io.github.frank94chan.bastionterm.core.terminal

import java.io.OutputStream
import java.io.Writer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

object KeyMapper {
    const val KEY_ESC = "\u001B"
    const val KEY_TAB = "\t"
    const val KEY_ENTER = "\r"
    const val KEY_BACKSPACE = "\u007F"
    
    const val KEY_UP = "\u001B[A"
    const val KEY_DOWN = "\u001B[B"
    const val KEY_RIGHT = "\u001B[C"
    const val KEY_LEFT = "\u001B[D"
    
    const val KEY_HOME = "\u001B[H"
    const val KEY_END = "\u001B[F"
    const val KEY_PAGE_UP = "\u001B[5~"
    const val KEY_PAGE_DOWN = "\u001B[6~"
    
    const val KEY_F1 = "\u001BOP"
    const val KEY_F2 = "\u001BOQ"
    const val KEY_F3 = "\u001BOR"
    const val KEY_F4 = "\u001BOS"
    const val KEY_F5 = "\u001B[15~"
    const val KEY_F6 = "\u001B[17~"
    const val KEY_F7 = "\u001B[18~"
    const val KEY_F8 = "\u001B[19~"
    const val KEY_F9 = "\u001B[20~"
    const val KEY_F10 = "\u001B[21~"
    const val KEY_F11 = "\u001B[23~"
    const val KEY_F12 = "\u001B[24~"

    /**
     * 将 Ctrl + char 映射为控制字节（如 Ctrl+C -> \x03）
     */
    fun ctrl(c: Char): String {
        val uppercase = c.uppercaseChar()
        if (uppercase in '@'..'_') {
            val controlCode = (uppercase.code - '@'.code).toChar()
            return controlCode.toString()
        }
        return c.toString()
    }

    /**
     * 将 Alt + key 映射为 ESC + key
     */
    fun alt(key: String): String {
        return "$KEY_ESC$key"
    }
}

/**
 * Asciinema v2 格式终端会话录制器
 */
class AsciinemaRecorder(
    private val writer: Writer,
    widthCols: Int = 80,
    heightRows: Int = 24,
    title: String = "SSH Session"
) {
    private val startEpochNano = System.nanoTime()
    private var isClosed = false

    init {
        val header = buildJsonObject {
            put("version", 2)
            put("width", widthCols)
            put("height", heightRows)
            put("timestamp", System.currentTimeMillis() / 1000)
            put("title", title)
        }
        writer.write(header.toString() + "\n")
        writer.flush()
    }

    @Synchronized
    fun recordOutput(text: String) {
        if (isClosed || text.isEmpty()) return
        val elapsedSec = (System.nanoTime() - startEpochNano) / 1_000_000_000.0
        val event = buildJsonArray {
            add(elapsedSec)
            add("o")
            add(text)
        }
        writer.write(event.toString() + "\n")
        writer.flush()
    }

    @Synchronized
    fun close() {
        if (!isClosed) {
            isClosed = true
            writer.flush()
            writer.close()
        }
    }
}
