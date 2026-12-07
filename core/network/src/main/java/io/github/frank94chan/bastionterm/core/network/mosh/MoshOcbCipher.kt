package io.github.frank94chan.bastionterm.core.network.mosh

import org.bouncycastle.crypto.engines.AESEngine
import org.bouncycastle.crypto.modes.OCBBlockCipher
import org.bouncycastle.crypto.params.AEADParameters
import org.bouncycastle.crypto.params.KeyParameter
import java.util.Arrays
import java.util.Base64

enum class MoshDirection(val bit: Long) {
    CLIENT_TO_SERVER(0L),
    SERVER_TO_CLIENT(1L)
}

data class MoshDecodedPacket(
    val direction: MoshDirection,
    val sequence: Long,
    val timestamp16: Int,
    val timestampReply16: Int,
    val fragmentPayload: ByteArray
)

/**
 * 纯 Kotlin Mosh AES-128-OCB3 帧加解密引擎（复用 BouncyCastle OCBBlockCipher）。
 *
 * 报文格式:
 * - `[8B plain header]`: bit 63 = direction (0=c2s, 1=s2c), lower 63 bits = big-endian seq
 * - `[ciphertext + 16B OCB tag]` under Nonce = `0x00000000` || `[8B plain header]`
 *   decrypted plaintext = `[2B timestamp][2B timestamp_reply][fragment bytes]`
 */
class MoshOcbCipher(rawKeyBytes: ByteArray) {

    companion object {
        const val KEY_LENGTH_BYTES = 16
        const val HEADER_LENGTH_BYTES = 8
        const val NONCE_LENGTH_BYTES = 12
        const val TIMESTAMP_HEADER_BYTES = 4
        const val MAC_BITS = 128
        const val MAC_BYTES = MAC_BITS / 8
        const val MIN_PACKET_BYTES = HEADER_LENGTH_BYTES + TIMESTAMP_HEADER_BYTES + MAC_BYTES

        fun decodeBase64Key(base64Key: String): ByteArray {
            val trimmed = base64Key.trim()
            val padded = when (trimmed.length % 4) {
                2 -> "$trimmed=="
                3 -> "$trimmed="
                else -> trimmed
            }
            val decoded = Base64.getDecoder().decode(padded)
            require(decoded.size == KEY_LENGTH_BYTES) {
                "Mosh 密钥长度非法: 期望 $KEY_LENGTH_BYTES 字节，实际 ${decoded.size} 字节"
            }
            return decoded
        }

        fun packDirectionAndSequence(direction: MoshDirection, sequence: Long): Long {
            val maskedSeq = sequence and 0x7FFF_FFFF_FFFF_FFFFL
            return (direction.bit shl 63) or maskedSeq
        }

        fun unpackDirection(uniqueHeader: Long): MoshDirection {
            return if ((uniqueHeader ushr 63) == 1L) {
                MoshDirection.SERVER_TO_CLIENT
            } else {
                MoshDirection.CLIENT_TO_SERVER
            }
        }

        fun unpackSequence(uniqueHeader: Long): Long = uniqueHeader and 0x7FFF_FFFF_FFFF_FFFFL

        fun buildNonce(uniqueHeader: Long): ByteArray {
            val nonce = ByteArray(NONCE_LENGTH_BYTES)
            // 前 4 字节为 0，后 8 字节为大端序 [direction | seq]
            writeLongBE(nonce, 4, uniqueHeader)
            return nonce
        }

        internal fun writeLongBE(dst: ByteArray, offset: Int, value: Long) {
            for (i in 0 until 8) {
                dst[offset + i] = ((value ushr ((7 - i) * 8)) and 0xFF).toByte()
            }
        }

        internal fun readLongBE(src: ByteArray, offset: Int): Long {
            var acc = 0L
            for (i in 0 until 8) {
                acc = (acc shl 8) or (src[offset + i].toLong() and 0xFFL)
            }
            return acc
        }

        internal fun writeShortBE(dst: ByteArray, offset: Int, value: Int) {
            dst[offset] = ((value ushr 8) and 0xFF).toByte()
            dst[offset + 1] = (value and 0xFF).toByte()
        }

        internal fun readShortBE(src: ByteArray, offset: Int): Int {
            return ((src[offset].toInt() and 0xFF) shl 8) or (src[offset + 1].toInt() and 0xFF)
        }

        fun currentTimestamp16(nowMs: Long = System.currentTimeMillis()): Int =
            (nowMs and 0xFFFFL).toInt()

        fun computeTimestampDeltaMs(now16: Int, echoedReply16: Int): Long? {
            if (echoedReply16 == 0xFFFF || echoedReply16 < 0) return null
            val diff = (now16 - echoedReply16) and 0xFFFF
            return diff.toLong().takeIf { it in 0L..60_000L }
        }
    }

    private val keyBytes: ByteArray = rawKeyBytes.copyOf().also {
        require(it.size == KEY_LENGTH_BYTES) {
            "Mosh AES-128-OCB 需要 16 字节密钥，实际 ${it.size}"
        }
    }

    @Volatile
    private var erased = false

    fun encrypt(
        direction: MoshDirection,
        sequence: Long,
        timestamp16: Int,
        timestampReply16: Int,
        fragmentPayload: ByteArray
    ): ByteArray {
        check(!erased) { "Mosh 会话密钥已物理擦除" }
        val uniqueHeader = packDirectionAndSequence(direction, sequence)
        val nonce = buildNonce(uniqueHeader)
        val plaintext = ByteArray(TIMESTAMP_HEADER_BYTES + fragmentPayload.size)
        writeShortBE(plaintext, 0, timestamp16)
        writeShortBE(plaintext, 2, timestampReply16)
        System.arraycopy(fragmentPayload, 0, plaintext, TIMESTAMP_HEADER_BYTES, fragmentPayload.size)

        val cipher = OCBBlockCipher(AESEngine.newInstance(), AESEngine.newInstance())
        cipher.init(true, AEADParameters(KeyParameter(keyBytes), MAC_BITS, nonce))
        val ciphertext = ByteArray(cipher.getOutputSize(plaintext.size))
        var outLen = cipher.processBytes(plaintext, 0, plaintext.size, ciphertext, 0)
        outLen += cipher.doFinal(ciphertext, outLen)

        val packet = ByteArray(HEADER_LENGTH_BYTES + outLen)
        writeLongBE(packet, 0, uniqueHeader)
        System.arraycopy(ciphertext, 0, packet, HEADER_LENGTH_BYTES, outLen)
        Arrays.fill(plaintext, 0.toByte())
        return packet
    }

    fun decrypt(packet: ByteArray, length: Int = packet.size): MoshDecodedPacket {
        check(!erased) { "Mosh 会话密钥已物理擦除" }
        require(length >= MIN_PACKET_BYTES && length <= packet.size) {
            "Mosh 数据报过短或越界: len=$length"
        }
        val uniqueHeader = readLongBE(packet, 0)
        val nonce = buildNonce(uniqueHeader)
        val cipherLen = length - HEADER_LENGTH_BYTES

        val cipher = OCBBlockCipher(AESEngine.newInstance(), AESEngine.newInstance())
        cipher.init(false, AEADParameters(KeyParameter(keyBytes), MAC_BITS, nonce))
        val plaintext = ByteArray(cipher.getOutputSize(cipherLen))
        var outLen = cipher.processBytes(packet, HEADER_LENGTH_BYTES, cipherLen, plaintext, 0)
        outLen += cipher.doFinal(plaintext, outLen)

        require(outLen >= TIMESTAMP_HEADER_BYTES) { "Mosh 解密明文缺少时间戳头部" }
        val ts = readShortBE(plaintext, 0)
        val tsReply = readShortBE(plaintext, 2)
        val payload = plaintext.copyOfRange(TIMESTAMP_HEADER_BYTES, outLen)
        Arrays.fill(plaintext, 0.toByte())

        return MoshDecodedPacket(
            direction = unpackDirection(uniqueHeader),
            sequence = unpackSequence(uniqueHeader),
            timestamp16 = ts,
            timestampReply16 = tsReply,
            fragmentPayload = payload
        )
    }

    fun clearKey() {
        erased = true
        Arrays.fill(keyBytes, 0.toByte())
    }
}

/**
 * 64-bit 滑动防重放窗口 (RFC 4303 风格)：
 * - 严格拒绝 seq <= 0、重复帧及超出 64 包窗口的过期 UDP 重放报文；
 * - 在窗口内允许正常的弱网 UDP 乱序到达，但每个序列号最多仅接收一次。
 */
class MoshReplayWindow {
    private var maxSeqSeen: Long = 0L
    private var windowBitmap: Long = 0L

    @Synchronized
    fun acceptAndMark(sequence: Long): Boolean {
        if (sequence <= 0L) return false
        if (maxSeqSeen == 0L) {
            maxSeqSeen = sequence
            windowBitmap = 1L
            return true
        }
        if (sequence > maxSeqSeen) {
            val shift = sequence - maxSeqSeen
            windowBitmap = if (shift >= 64L) 0L else (windowBitmap shl shift.toInt())
            windowBitmap = windowBitmap or 1L
            maxSeqSeen = sequence
            return true
        }
        val diff = maxSeqSeen - sequence
        if (diff >= 64L) return false
        val bit = 1L shl diff.toInt()
        if ((windowBitmap and bit) != 0L) {
            return false
        }
        windowBitmap = windowBitmap or bit
        return true
    }

    @Synchronized
    fun reset() {
        maxSeqSeen = 0L
        windowBitmap = 0L
    }
}
