package io.github.frank94chan.bastionterm.core.common

import java.nio.ByteBuffer
import java.nio.CharBuffer
import java.nio.charset.StandardCharsets
import java.util.Arrays

object SecurityUtils {

    /**
     * 将敏感字符数组转换为 UTF-8 字节数组并立即擦除 CharBuffer
     */
    fun charsToUtf8Bytes(chars: CharArray): ByteArray {
        val charBuffer = CharBuffer.wrap(chars)
        val byteBuffer: ByteBuffer = StandardCharsets.UTF_8.encode(charBuffer)
        val bytes = ByteArray(byteBuffer.remaining())
        byteBuffer.get(bytes)
        // 覆盖清理临时 ByteBuffer 内存
        Arrays.fill(byteBuffer.array(), 0.toByte())
        return bytes
    }

    /**
     * 擦除字符数组内容（用 0 覆盖），防止在堆内存长期存留
     */
    fun wipe(chars: CharArray?) {
        if (chars != null) {
            Arrays.fill(chars, '\u0000')
        }
    }

    /**
     * 擦除字节数组内容（用 0 覆盖）
     */
    fun wipe(bytes: ByteArray?) {
        if (bytes != null) {
            Arrays.fill(bytes, 0.toByte())
        }
    }
}
