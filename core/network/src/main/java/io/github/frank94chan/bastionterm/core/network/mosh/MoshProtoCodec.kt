package io.github.frank94chan.bastionterm.core.network.mosh

import java.io.ByteArrayOutputStream
import java.util.zip.Deflater
import java.util.zip.Inflater

data class MoshTransportInstruction(
    val protocolVersion: Int = MoshProtoCodec.PROTOCOL_VERSION,
    val oldNum: Long = 0L,
    val newNum: Long = 0L,
    val ackNum: Long = 0L,
    val throwawayNum: Long = 0L,
    val diff: ByteArray = ByteArray(0),
    val chaff: ByteArray = ByteArray(0)
)

sealed interface MoshUserAction {
    data class Keystroke(val keys: ByteArray) : MoshUserAction
    data class Resize(val width: Int, val height: Int) : MoshUserAction
}

sealed interface MoshHostAction {
    data class HostBytes(val bytes: ByteArray) : MoshHostAction
    data class Resize(val width: Int, val height: Int) : MoshHostAction
    data class EchoAck(val echoAckNum: Long) : MoshHostAction
}

data class MoshFragment(
    val instructionId: Long,
    val fragmentNum: Int,
    val isFinal: Boolean,
    val payload: ByteArray
)

/**
 * 零外部反射/代码生成依赖的 Mosh Protobuf 2 线格式编解码器与分片重组器。
 * 严格遵循 `mobile-shell/mosh` `transportinstruction.proto` / `userinput.proto` / `hostinput.proto` 规范，
 * 并在 zlib 解压阶段设置 2MB 硬上限防御 Zip Bomb 内存耗尽攻击。
 */
object MoshProtoCodec {

    const val PROTOCOL_VERSION = 2
    private const val MAX_DECOMPRESSED_BYTES = 2 * 1024 * 1024
    private const val FRAGMENT_HEADER_BYTES = 10

    fun encodeFragment(fragment: MoshFragment): ByteArray {
        val out = ByteArray(FRAGMENT_HEADER_BYTES + fragment.payload.size)
        MoshOcbCipher.writeLongBE(out, 0, fragment.instructionId)
        val packed = ((if (fragment.isFinal) 0x8000 else 0) or (fragment.fragmentNum and 0x7FFF))
        MoshOcbCipher.writeShortBE(out, 8, packed)
        System.arraycopy(fragment.payload, 0, out, FRAGMENT_HEADER_BYTES, fragment.payload.size)
        return out
    }

    fun decodeFragment(bytes: ByteArray): MoshFragment {
        require(bytes.size >= FRAGMENT_HEADER_BYTES) {
            "Mosh 分片头过短: ${bytes.size}"
        }
        val id = MoshOcbCipher.readLongBE(bytes, 0)
        val packed = MoshOcbCipher.readShortBE(bytes, 8)
        val isFinal = (packed and 0x8000) != 0
        val fragNum = packed and 0x7FFF
        val payload = bytes.copyOfRange(FRAGMENT_HEADER_BYTES, bytes.size)
        return MoshFragment(instructionId = id, fragmentNum = fragNum, isFinal = isFinal, payload = payload)
    }

    fun zlibCompress(input: ByteArray): ByteArray {
        val deflater = Deflater()
        return try {
            deflater.setInput(input)
            deflater.finish()
            val out = ByteArrayOutputStream(input.size.coerceAtLeast(32))
            val buf = ByteArray(1024)
            while (!deflater.finished()) {
                val count = deflater.deflate(buf)
                if (count > 0) out.write(buf, 0, count)
            }
            out.toByteArray()
        } finally {
            deflater.end()
        }
    }

    fun zlibDecompressBounded(input: ByteArray, maxOutputBytes: Int = MAX_DECOMPRESSED_BYTES): ByteArray {
        val inflater = Inflater()
        return try {
            inflater.setInput(input)
            val out = ByteArrayOutputStream()
            val buf = ByteArray(2048)
            var total = 0
            while (!inflater.finished()) {
                val count = inflater.inflate(buf)
                if (count > 0) {
                    total += count
                    if (total > maxOutputBytes) {
                        throw IllegalStateException("Mosh 解压载荷超过安全上限 ($maxOutputBytes 字节)")
                    }
                    out.write(buf, 0, count)
                } else if (inflater.needsInput() || inflater.needsDictionary()) {
                    break
                }
            }
            out.toByteArray()
        } finally {
            inflater.end()
        }
    }

    fun encodeTransportInstruction(inst: MoshTransportInstruction): ByteArray {
        val out = ByteArrayOutputStream(64 + inst.diff.size + inst.chaff.size)
        writeVarintField(out, 1, inst.protocolVersion.toLong())
        writeVarintField(out, 2, inst.oldNum)
        writeVarintField(out, 3, inst.newNum)
        writeVarintField(out, 4, inst.ackNum)
        writeVarintField(out, 5, inst.throwawayNum)
        if (inst.diff.isNotEmpty()) {
            writeBytesField(out, 6, inst.diff)
        }
        if (inst.chaff.isNotEmpty()) {
            writeBytesField(out, 7, inst.chaff)
        }
        return out.toByteArray()
    }

    fun decodeTransportInstruction(bytes: ByteArray): MoshTransportInstruction {
        var protocolVersion = PROTOCOL_VERSION
        var oldNum = 0L
        var newNum = 0L
        var ackNum = 0L
        var throwawayNum = 0L
        var diff = ByteArray(0)
        var chaff = ByteArray(0)

        var pos = 0
        while (pos < bytes.size) {
            val tagPair = readVarint(bytes, pos)
            val tag = tagPair.first
            pos = tagPair.second
            val fieldNum = (tag ushr 3).toInt()
            val wireType = (tag and 0x07).toInt()
            when (wireType) {
                0 -> {
                    val v = readVarint(bytes, pos)
                    pos = v.second
                    when (fieldNum) {
                        1 -> protocolVersion = v.first.toInt()
                        2 -> oldNum = v.first
                        3 -> newNum = v.first
                        4 -> ackNum = v.first
                        5 -> throwawayNum = v.first
                    }
                }
                2 -> {
                    val lenPair = readVarint(bytes, pos)
                    val len = lenPair.first.toInt().coerceAtLeast(0)
                    pos = lenPair.second
                    val end = (pos + len).coerceAtMost(bytes.size)
                    val slice = bytes.copyOfRange(pos, end)
                    pos = end
                    when (fieldNum) {
                        6 -> diff = slice
                        7 -> chaff = slice
                    }
                }
                else -> pos = skipField(bytes, pos, wireType)
            }
        }
        return MoshTransportInstruction(
            protocolVersion = protocolVersion,
            oldNum = oldNum,
            newNum = newNum,
            ackNum = ackNum,
            throwawayNum = throwawayNum,
            diff = diff,
            chaff = chaff
        )
    }

    fun encodeUserMessage(actions: List<MoshUserAction>): ByteArray {
        val out = ByteArrayOutputStream()
        for (action in actions) {
            val instBytes = ByteArrayOutputStream()
            when (action) {
                is MoshUserAction.Keystroke -> {
                    val keyMsg = ByteArrayOutputStream()
                    writeBytesField(keyMsg, 4, action.keys)
                    writeBytesField(instBytes, 2, keyMsg.toByteArray())
                }
                is MoshUserAction.Resize -> {
                    val resizeMsg = ByteArrayOutputStream()
                    writeVarintField(resizeMsg, 5, action.width.toLong())
                    writeVarintField(resizeMsg, 6, action.height.toLong())
                    writeBytesField(instBytes, 3, resizeMsg.toByteArray())
                }
            }
            writeBytesField(out, 1, instBytes.toByteArray())
        }
        return out.toByteArray()
    }

    fun encodeHostMessage(actions: List<MoshHostAction>): ByteArray {
        val out = ByteArrayOutputStream()
        for (action in actions) {
            val instBytes = ByteArrayOutputStream()
            when (action) {
                is MoshHostAction.HostBytes -> {
                    val hb = ByteArrayOutputStream()
                    writeBytesField(hb, 4, action.bytes)
                    writeBytesField(instBytes, 2, hb.toByteArray())
                }
                is MoshHostAction.Resize -> {
                    val rm = ByteArrayOutputStream()
                    writeVarintField(rm, 5, action.width.toLong())
                    writeVarintField(rm, 6, action.height.toLong())
                    writeBytesField(instBytes, 3, rm.toByteArray())
                }
                is MoshHostAction.EchoAck -> {
                    val ea = ByteArrayOutputStream()
                    writeVarintField(ea, 8, action.echoAckNum)
                    writeBytesField(instBytes, 7, ea.toByteArray())
                }
            }
            writeBytesField(out, 1, instBytes.toByteArray())
        }
        return out.toByteArray()
    }

    fun decodeHostMessage(bytes: ByteArray): List<MoshHostAction> {
        val results = mutableListOf<MoshHostAction>()
        var pos = 0
        while (pos < bytes.size) {
            val tagPair = readVarint(bytes, pos)
            val tag = tagPair.first
            pos = tagPair.second
            val fieldNum = (tag ushr 3).toInt()
            val wireType = (tag and 0x07).toInt()
            if (fieldNum == 1 && wireType == 2) {
                val lenPair = readVarint(bytes, pos)
                val len = lenPair.first.toInt().coerceAtLeast(0)
                pos = lenPair.second
                val end = (pos + len).coerceAtMost(bytes.size)
                parseHostInstruction(bytes.copyOfRange(pos, end), results)
                pos = end
            } else {
                pos = skipField(bytes, pos, wireType)
            }
        }
        return results
    }

    private fun parseHostInstruction(bytes: ByteArray, out: MutableList<MoshHostAction>) {
        var pos = 0
        while (pos < bytes.size) {
            val tagPair = readVarint(bytes, pos)
            val tag = tagPair.first
            pos = tagPair.second
            val fieldNum = (tag ushr 3).toInt()
            val wireType = (tag and 0x07).toInt()
            if (wireType != 2) {
                pos = skipField(bytes, pos, wireType)
                continue
            }
            val lenPair = readVarint(bytes, pos)
            val len = lenPair.first.toInt().coerceAtLeast(0)
            pos = lenPair.second
            val end = (pos + len).coerceAtMost(bytes.size)
            val slice = bytes.copyOfRange(pos, end)
            pos = end

            when (fieldNum) {
                2 -> extractSingleBytesField(slice, targetField = 4)?.let {
                    out += MoshHostAction.HostBytes(it)
                }
                3 -> {
                    val w = extractVarintField(slice, 5)?.toInt()
                    val h = extractVarintField(slice, 6)?.toInt()
                    if (w != null && h != null) {
                        out += MoshHostAction.Resize(w, h)
                    }
                }
                7 -> extractVarintField(slice, targetField = 8)?.let {
                    out += MoshHostAction.EchoAck(it)
                }
            }
        }
    }

    private fun extractSingleBytesField(bytes: ByteArray, targetField: Int): ByteArray? {
        var pos = 0
        while (pos < bytes.size) {
            val tagPair = readVarint(bytes, pos)
            pos = tagPair.second
            val fieldNum = (tagPair.first ushr 3).toInt()
            val wireType = (tagPair.first and 0x07).toInt()
            if (wireType == 2) {
                val lenPair = readVarint(bytes, pos)
                val len = lenPair.first.toInt().coerceAtLeast(0)
                pos = lenPair.second
                val end = (pos + len).coerceAtMost(bytes.size)
                if (fieldNum == targetField) return bytes.copyOfRange(pos, end)
                pos = end
            } else {
                pos = skipField(bytes, pos, wireType)
            }
        }
        return null
    }

    private fun extractVarintField(bytes: ByteArray, targetField: Int): Long? {
        var pos = 0
        while (pos < bytes.size) {
            val tagPair = readVarint(bytes, pos)
            pos = tagPair.second
            val fieldNum = (tagPair.first ushr 3).toInt()
            val wireType = (tagPair.first and 0x07).toInt()
            if (wireType == 0) {
                val v = readVarint(bytes, pos)
                pos = v.second
                if (fieldNum == targetField) return v.first
            } else {
                pos = skipField(bytes, pos, wireType)
            }
        }
        return null
    }

    private fun writeVarintField(out: ByteArrayOutputStream, fieldNum: Int, value: Long) {
        writeRawVarint(out, ((fieldNum shl 3) or 0).toLong())
        writeRawVarint(out, value)
    }

    private fun writeBytesField(out: ByteArrayOutputStream, fieldNum: Int, data: ByteArray) {
        writeRawVarint(out, ((fieldNum shl 3) or 2).toLong())
        writeRawVarint(out, data.size.toLong())
        out.write(data)
    }

    private fun writeRawVarint(out: ByteArrayOutputStream, v: Long) {
        var value = v
        while (true) {
            if ((value and 0x7FL.inv()) == 0L) {
                out.write(value.toInt())
                return
            } else {
                out.write(((value.toInt() and 0x7F) or 0x80))
                value = value ushr 7
            }
        }
    }

    private fun readVarint(src: ByteArray, start: Int): Pair<Long, Int> {
        var shift = 0
        var result = 0L
        var pos = start
        while (pos < src.size && shift < 64) {
            val b = src[pos++].toInt() and 0xFF
            result = result or ((b and 0x7F).toLong() shl shift)
            if ((b and 0x80) == 0) return result to pos
            shift += 7
        }
        throw IllegalArgumentException("Protobuf varint 格式损坏或截断")
    }

    private fun skipField(src: ByteArray, start: Int, wireType: Int): Int {
        return when (wireType) {
            0 -> readVarint(src, start).second
            1 -> (start + 8).coerceAtMost(src.size)
            2 -> {
                val lenPair = readVarint(src, start)
                (lenPair.second + lenPair.first.toInt().coerceAtLeast(0)).coerceAtMost(src.size)
            }
            5 -> (start + 4).coerceAtMost(src.size)
            else -> src.size
        }
    }
}

/**
 * Mosh UDP MTU 分片重组缓存器（按 instructionId 合并多片并校验完整性）。
 */
class MoshFragmentReassembler(
    private val maxInFlightInstructions: Int = 32
) {
    private data class Bucket(
        val fragments: MutableMap<Int, ByteArray> = mutableMapOf(),
        var finalCount: Int? = null
    )

    private val buckets = object : LinkedHashMap<Long, Bucket>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Long, Bucket>?): Boolean =
            size > maxInFlightInstructions
    }

    fun offer(fragment: MoshFragment): ByteArray? {
        if (fragment.fragmentNum == 0 && fragment.isFinal) {
            buckets.remove(fragment.instructionId)
            return fragment.payload
        }
        val bucket = buckets.getOrPut(fragment.instructionId) { Bucket() }
        bucket.fragments[fragment.fragmentNum] = fragment.payload
        if (fragment.isFinal) {
            bucket.finalCount = fragment.fragmentNum + 1
        }
        val expected = bucket.finalCount ?: return null
        if (bucket.fragments.size < expected) return null
        val out = ByteArrayOutputStream()
        for (i in 0 until expected) {
            val part = bucket.fragments[i] ?: return null
            out.write(part)
        }
        buckets.remove(fragment.instructionId)
        return out.toByteArray()
    }
}
