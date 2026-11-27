package io.github.frank94chan.bastionterm.core.network.mosh

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * 轻量 Mosh 行内回显预测引擎：
 * 当网络延迟高于阈值时记录尚未得到服务端 `EchoAck` 的纯文本输入，
 * 在本地 UI 显示瞬时预测叠加并在收到确认或遇到控制序列时自动消解。
 */
class MoshPredictionEngine(
    private val rttThresholdMs: Long = 60L,
    private val maxPendingChars: Int = 32
) {
    private data class PendingChar(val seqNum: Long, val ch: Char)

    private val lock = Any()
    private val pending = ArrayDeque<PendingChar>()
    private val _predictedText = MutableStateFlow("")
    val predictedText: StateFlow<String> = _predictedText.asStateFlow()

    fun onLocalInput(seqNum: Long, bytes: ByteArray, currentRttMs: Long?, enabled: Boolean) {
        if (!enabled) {
            clear()
            return
        }
        if ((currentRttMs ?: 0L) < rttThresholdMs && pending.isEmpty()) {
            return
        }
        synchronized(lock) {
            for (b in bytes) {
                val c = b.toInt() and 0xFF
                when {
                    c == 0x7F || c == 0x08 -> {
                        if (pending.isNotEmpty()) pending.removeLast() else {
                            pending.clear()
                            break
                        }
                    }
                    c in 0x20..0x7E -> {
                        if (pending.size >= maxPendingChars) pending.removeFirst()
                        pending.addLast(PendingChar(seqNum, c.toChar()))
                    }
                    else -> {
                        // 回车 / Ctrl / ESC 等控制序列出现时立即放弃旧预测，交由远端状态仲裁
                        pending.clear()
                    }
                }
            }
            publishLocked()
        }
    }

    fun onEchoAck(ackSeqNum: Long) {
        synchronized(lock) {
            while (pending.isNotEmpty() && pending.first().seqNum <= ackSeqNum) {
                pending.removeFirst()
            }
            publishLocked()
        }
    }

    fun onServerOutputReceived() {
        synchronized(lock) {
            if (pending.isNotEmpty()) {
                pending.clear()
                publishLocked()
            }
        }
    }

    fun clear() {
        synchronized(lock) {
            if (pending.isNotEmpty()) {
                pending.clear()
                publishLocked()
            }
        }
    }

    private fun publishLocked() {
        _predictedText.value = if (pending.isEmpty()) {
            ""
        } else {
            buildString(pending.size) { pending.forEach { append(it.ch) } }
        }
    }
}
