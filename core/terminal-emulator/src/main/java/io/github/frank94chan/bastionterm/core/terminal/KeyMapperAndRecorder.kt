package io.github.frank94chan.bastionterm.core.terminal

import java.io.BufferedWriter
import java.io.Writer
import java.util.concurrent.Executors
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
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
 * Asciinema v2 格式终端会话录制器：
 * - 在解析线程仅采样纳秒时间戳并将文本入队，JSON 序列化、BufferedWriter 写入与定期刷盘全部在后台单线程异步执行；
 * - close() 时阻塞等待队列排空并强制 flush/close，确保录制文件完整性。
 */
class AsciinemaRecorder(
    writer: Writer,
    widthCols: Int = 80,
    heightRows: Int = 24,
    title: String = "SSH Session"
) {
    private class RecordEvent(val elapsedSec: Double, val text: String)

    private val bufferedWriter: BufferedWriter = if (writer is BufferedWriter) {
        writer
    } else {
        BufferedWriter(writer, 16_384)
    }
    private val startEpochNano = System.nanoTime()
    private val closed = AtomicBoolean(false)
    private val workerScheduled = AtomicBoolean(false)
    private val eventQueue = LinkedBlockingQueue<RecordEvent>(MAX_QUEUED_EVENTS)
    private val writeExecutor = Executors.newSingleThreadExecutor { r ->
        Thread(r, "asciinema-recorder").apply { isDaemon = true }
    }
    @Volatile
    private var lastFlushNano = System.nanoTime()

    init {
        val header = buildJsonObject {
            put("version", 2)
            put("width", widthCols)
            put("height", heightRows)
            put("timestamp", System.currentTimeMillis() / 1000)
            put("title", title)
        }
        bufferedWriter.write(header.toString() + "\n")
        bufferedWriter.flush()
    }

    fun recordOutput(text: String) {
        if (closed.get() || text.isEmpty()) return
        val elapsedSec = (System.nanoTime() - startEpochNano) / 1_000_000_000.0
        val event = RecordEvent(elapsedSec, text)
        if (!eventQueue.offer(event)) {
            eventQueue.poll()
            eventQueue.offer(event)
        }
        scheduleDrain()
    }

    private fun scheduleDrain() {
        if (closed.get() || writeExecutor.isShutdown) return
        if (workerScheduled.compareAndSet(false, true)) {
            try {
                writeExecutor.execute { drainEventsLoop() }
            } catch (_: Throwable) {
                workerScheduled.set(false)
            }
        }
    }

    private fun drainEventsLoop() {
        try {
            while (true) {
                workerScheduled.set(false)
                drainPendingToWriter()
                val nowNano = System.nanoTime()
                if (nowNano - lastFlushNano >= FLUSH_INTERVAL_NANOS) {
                    bufferedWriter.flush()
                    lastFlushNano = nowNano
                }
                if (eventQueue.isEmpty() || closed.get()) break
                if (!workerScheduled.compareAndSet(false, true)) break
            }
        } catch (_: Throwable) {
        }
    }

    private fun drainPendingToWriter() {
        while (true) {
            val ev = eventQueue.poll() ?: break
            val event = buildJsonArray {
                add(ev.elapsedSec)
                add("o")
                add(ev.text)
            }
            bufferedWriter.write(event.toString())
            bufferedWriter.write('\n'.code)
        }
    }

    fun close() {
        if (!closed.compareAndSet(false, true)) return
        val flushTask = runCatching {
            writeExecutor.submit {
                drainPendingToWriter()
                bufferedWriter.flush()
                bufferedWriter.close()
            }
        }.getOrNull()
        runCatching { flushTask?.get(2, TimeUnit.SECONDS) }
        writeExecutor.shutdown()
    }

    private companion object {
        private const val MAX_QUEUED_EVENTS = 4096
        private const val FLUSH_INTERVAL_NANOS = 500_000_000L
    }
}
