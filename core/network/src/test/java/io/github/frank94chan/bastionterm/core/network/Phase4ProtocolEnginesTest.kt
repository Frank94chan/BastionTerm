package io.github.frank94chan.bastionterm.core.network

import io.github.frank94chan.bastionterm.core.model.ConnectionProtocol
import io.github.frank94chan.bastionterm.core.model.Host
import io.github.frank94chan.bastionterm.core.model.SerialConfig
import io.github.frank94chan.bastionterm.core.network.local.LocalShellTerminalTransport
import io.github.frank94chan.bastionterm.core.network.mosh.MoshDirection
import io.github.frank94chan.bastionterm.core.network.mosh.MoshFragment
import io.github.frank94chan.bastionterm.core.network.mosh.MoshFragmentReassembler
import io.github.frank94chan.bastionterm.core.network.mosh.MoshHostAction
import io.github.frank94chan.bastionterm.core.network.mosh.MoshOcbCipher
import io.github.frank94chan.bastionterm.core.network.mosh.MoshPredictionEngine
import io.github.frank94chan.bastionterm.core.network.mosh.MoshProtoCodec
import io.github.frank94chan.bastionterm.core.network.mosh.MoshReplayWindow
import io.github.frank94chan.bastionterm.core.network.mosh.MoshTransportInstruction
import io.github.frank94chan.bastionterm.core.network.mosh.MoshUserAction
import io.github.frank94chan.bastionterm.core.network.serial.CloseableSerialPort
import io.github.frank94chan.bastionterm.core.network.serial.SerialTerminalTransport
import io.github.frank94chan.bastionterm.core.network.telnet.TelnetIacFilter
import io.github.frank94chan.bastionterm.core.network.telnet.TelnetTerminalTransport
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.Base64

class Phase4ProtocolEnginesTest {

    @Test
    fun `mosh ocb cipher encrypts decrypts and rejects header or ciphertext tampering`() {
        val rawKey = ByteArray(16) { (it * 13 + 7).toByte() }
        val unpaddedKey = Base64.getEncoder().withoutPadding().encodeToString(rawKey)
        val decodedKey = MoshOcbCipher.decodeBase64Key(unpaddedKey)
        assertArrayEquals(rawKey, decodedKey)

        assertThrows(IllegalArgumentException::class.java) {
            MoshOcbCipher.decodeBase64Key("AAAA")
        }

        val cipher = MoshOcbCipher(decodedKey)
        val payload = "Hello Mosh SSP!".toByteArray(Charsets.UTF_8)
        val packet = cipher.encrypt(
            direction = MoshDirection.CLIENT_TO_SERVER,
            sequence = 42L,
            timestamp16 = 12345,
            timestampReply16 = 0xFFFF,
            fragmentPayload = payload
        )

        val decoded = cipher.decrypt(packet)
        assertEquals(MoshDirection.CLIENT_TO_SERVER, decoded.direction)
        assertEquals(42L, decoded.sequence)
        assertEquals(12345, decoded.timestamp16)
        assertEquals(0xFFFF, decoded.timestampReply16)
        assertArrayEquals(payload, decoded.fragmentPayload)

        // Direction bit 63 tampering changes AEAD nonce -> authentication tag mismatch
        val directionTampered = packet.copyOf()
        directionTampered[0] = (directionTampered[0].toInt() xor 0x80).toByte()
        assertThrows(Exception::class.java) {
            cipher.decrypt(directionTampered)
        }

        // Ciphertext tampering fails AEAD MAC check
        val bodyTampered = packet.copyOf()
        bodyTampered[bodyTampered.lastIndex] = (bodyTampered[bodyTampered.lastIndex].toInt() xor 0x01).toByte()
        assertThrows(Exception::class.java) {
            cipher.decrypt(bodyTampered)
        }

        // Wrap-around 16-bit timestamp RTT math
        assertEquals(16L, MoshOcbCipher.computeTimestampDeltaMs(now16 = 10, echoedReply16 = 65530))
        assertNull(MoshOcbCipher.computeTimestampDeltaMs(now16 = 100, echoedReply16 = 0xFFFF))

        // Key zeroization invalidates future operations
        cipher.clearKey()
        assertThrows(IllegalStateException::class.java) {
            cipher.decrypt(packet)
        }

        // Anti-replay window rejects duplicates, zero/negative, and stale frames (>64 behind)
        val replay = MoshReplayWindow()
        assertFalse(replay.acceptAndMark(0L))
        assertTrue(replay.acceptAndMark(10L))
        assertFalse(replay.acceptAndMark(10L))
        assertTrue(replay.acceptAndMark(9L)) // out-of-order within window
        assertFalse(replay.acceptAndMark(9L)) // duplicate rejected
        assertTrue(replay.acceptAndMark(100L))
        assertFalse(replay.acceptAndMark(36L)) // >= 64 behind (100 - 36 = 64)
        assertTrue(replay.acceptAndMark(37L)) // 63 behind still inside window once
        assertFalse(replay.acceptAndMark(37L))
    }

    @Test
    fun `mosh proto codec round trips instructions, fragments, and blocks zip bombs`() {
        val instruction = MoshTransportInstruction(
            protocolVersion = 2,
            oldNum = 10L,
            newNum = 11L,
            ackNum = 9L,
            throwawayNum = 5L,
            diff = byteArrayOf(1, 2, 3, 4),
            chaff = byteArrayOf(9, 8)
        )
        val encodedInst = MoshProtoCodec.encodeTransportInstruction(instruction)
        val decodedInst = MoshProtoCodec.decodeTransportInstruction(encodedInst)
        assertEquals(2, decodedInst.protocolVersion)
        assertEquals(10L, decodedInst.oldNum)
        assertEquals(11L, decodedInst.newNum)
        assertEquals(9L, decodedInst.ackNum)
        assertEquals(5L, decodedInst.throwawayNum)
        assertArrayEquals(instruction.diff, decodedInst.diff)
        assertArrayEquals(instruction.chaff, decodedInst.chaff)

        val hostActions = listOf(
            MoshHostAction.HostBytes("ls -la\r\n".toByteArray()),
            MoshHostAction.Resize(120, 40),
            MoshHostAction.EchoAck(77L)
        )
        val encodedHost = MoshProtoCodec.encodeHostMessage(hostActions)
        val compressedHost = MoshProtoCodec.zlibCompress(encodedHost)
        val decompressedHost = MoshProtoCodec.zlibDecompressBounded(compressedHost)
        val decodedHost = MoshProtoCodec.decodeHostMessage(decompressedHost)
        assertEquals(3, decodedHost.size)
        assertArrayEquals("ls -la\r\n".toByteArray(), (decodedHost[0] as MoshHostAction.HostBytes).bytes)
        assertEquals(MoshHostAction.Resize(120, 40), decodedHost[1])
        assertEquals(MoshHostAction.EchoAck(77L), decodedHost[2])

        val userMsg = MoshProtoCodec.encodeUserMessage(
            listOf(MoshUserAction.Keystroke("a".toByteArray()), MoshUserAction.Resize(80, 24))
        )
        assertTrue(userMsg.isNotEmpty())

        // Zip bomb guard: 8KB compressible zeroes blocked at 2048B ceiling
        val oversized = ByteArray(8192) { 0x41 }
        val compressedBomb = MoshProtoCodec.zlibCompress(oversized)
        assertThrows(IllegalStateException::class.java) {
            MoshProtoCodec.zlibDecompressBounded(compressedBomb, maxOutputBytes = 2048)
        }

        // Out-of-order MTU fragment reassembly
        val reassembler = MoshFragmentReassembler()
        val f1 = MoshProtoCodec.decodeFragment(
            MoshProtoCodec.encodeFragment(MoshFragment(instructionId = 99L, fragmentNum = 1, isFinal = true, payload = "WORLD".toByteArray()))
        )
        val f0 = MoshProtoCodec.decodeFragment(
            MoshProtoCodec.encodeFragment(MoshFragment(instructionId = 99L, fragmentNum = 0, isFinal = false, payload = "HELLO_".toByteArray()))
        )
        assertNull(reassembler.offer(f1))
        val assembled = reassembler.offer(f0)
        assertNotNull(assembled)
        assertEquals("HELLO_WORLD", String(assembled!!))
    }

    @Test
    fun `mosh prediction engine buffers high rtt keystrokes and clears on echo ack or control keys`() {
        val predictor = MoshPredictionEngine(rttThresholdMs = 60L, maxPendingChars = 16)

        // Low RTT (<60ms) skips local prediction
        predictor.onLocalInput(seqNum = 1L, bytes = "ls".toByteArray(), currentRttMs = 20L, enabled = true)
        assertEquals("", predictor.predictedText.value)

        // High RTT (>=60ms) buffers printable echo & supports backspace
        predictor.onLocalInput(seqNum = 2L, bytes = "abc".toByteArray(), currentRttMs = 150L, enabled = true)
        assertEquals("abc", predictor.predictedText.value)

        predictor.onLocalInput(seqNum = 3L, bytes = byteArrayOf(0x7F), currentRttMs = 150L, enabled = true)
        assertEquals("ab", predictor.predictedText.value)

        predictor.onLocalInput(seqNum = 4L, bytes = "z".toByteArray(), currentRttMs = 150L, enabled = true)
        assertEquals("abz", predictor.predictedText.value)

        // Server ack through seq 2 leaves only seq 4 ("z")
        predictor.onEchoAck(2L)
        assertEquals("z", predictor.predictedText.value)

        // Control byte (Enter) resets speculative prediction immediately
        predictor.onLocalInput(seqNum = 5L, bytes = "\r".toByteArray(), currentRttMs = 150L, enabled = true)
        assertEquals("", predictor.predictedText.value)
    }

    @Test
    fun `telnet iac filter handles WILL ECHO, DO NAWS, SB TTYPE and escaped IAC IAC`() {
        val replies = mutableListOf<ByteArray>()
        var nawsEnabled = false
        val filter = TelnetIacFilter(
            onNegotiationReply = { replies += it },
            onNawsEnabled = { nawsEnabled = it },
            terminalTypeProvider = { "xterm-256color" }
        )

        val stream = byteArrayOf(
            // IAC WILL ECHO
            TelnetTerminalTransport.IAC.toByte(), TelnetTerminalTransport.WILL.toByte(), TelnetTerminalTransport.OPT_ECHO.toByte(),
            // IAC DO NAWS
            TelnetTerminalTransport.IAC.toByte(), TelnetTerminalTransport.DO.toByte(), TelnetTerminalTransport.OPT_NAWS.toByte(),
            // IAC SB TTYPE SEND IAC SE
            TelnetTerminalTransport.IAC.toByte(), TelnetTerminalTransport.SB.toByte(), TelnetTerminalTransport.OPT_TERMINAL_TYPE.toByte(), 1,
            TelnetTerminalTransport.IAC.toByte(), TelnetTerminalTransport.SE.toByte(),
            // Plain text + escaped 0xFF 0xFF
            'O'.code.toByte(), 'K'.code.toByte(),
            TelnetTerminalTransport.IAC.toByte(), TelnetTerminalTransport.IAC.toByte()
        )

        val cleanOut = filter.process(stream)
        assertArrayEquals(byteArrayOf('O'.code.toByte(), 'K'.code.toByte(), 0xFF.toByte()), cleanOut)
        assertTrue(nawsEnabled)
        assertEquals(3, replies.size)

        // Reply 1: IAC DO ECHO
        assertArrayEquals(
            byteArrayOf(TelnetTerminalTransport.IAC.toByte(), TelnetTerminalTransport.DO.toByte(), TelnetTerminalTransport.OPT_ECHO.toByte()),
            replies[0]
        )
        // Reply 2: IAC WILL NAWS
        assertArrayEquals(
            byteArrayOf(TelnetTerminalTransport.IAC.toByte(), TelnetTerminalTransport.WILL.toByte(), TelnetTerminalTransport.OPT_NAWS.toByte()),
            replies[1]
        )
        // Reply 3: IAC SB TTYPE IS xterm-256color IAC SE
        val ttypeReply = replies[2]
        assertTrue(String(ttypeReply, Charsets.US_ASCII).contains("xterm-256color"))
    }

    @Test
    fun `serial transport handles crlf translation and local echo via gateway`() = runTest {
        assertArrayEquals(
            "at\r\n".toByteArray(),
            SerialTerminalTransport.transformOutboundBytes("at\r".toByteArray(), sendCrLf = true)
        )
        assertArrayEquals(
            "at\r".toByteArray(),
            SerialTerminalTransport.transformOutboundBytes("at\r".toByteArray(), sendCrLf = false)
        )

        val sentToWire = mutableListOf<ByteArray>()
        val renderedToUi = mutableListOf<String>()
        var closed = false

        val host = Host(
            id = "h-ser",
            label = "Switch Console",
            hostname = "",
            port = 0,
            protocol = ConnectionProtocol.SERIAL,
            serialConfig = SerialConfig(baudRate = 115200, localEcho = true, sendCrLf = true)
        )
        val transport = SerialTerminalTransport(host = host) { _, _ ->
            object : CloseableSerialPort {
                override fun write(data: ByteArray) { sentToWire += data }
                override fun setDtrRts(dtr: Boolean, rts: Boolean) {}
                override fun close() { closed = true }
            }
        }

        assertFalse(transport.supportsSftp)
        assertFalse(transport.supportsPortForwarding)

        transport.connect("xterm-256color", 80, 24, onOutputBytes = { bytes, len ->
            renderedToUi += String(bytes, 0, len)
        })
        assertTrue(transport.isConnected)
        assertEquals(115200, transport.telemetryFlow.value.serialBaudRate)

        transport.write("ver\r")
        assertEquals(1, sentToWire.size)
        assertEquals("ver\r\n", String(sentToWire.first()))
        assertEquals(listOf("ver\r\n"), renderedToUi)

        transport.disconnect()
        assertTrue(closed)
        assertFalse(transport.isConnected)
    }

    @Test
    fun `local shell transport exposes sandbox metadata and cleans up cleanly`() = runTest {
        val local = LocalShellTerminalTransport(shellPath = "/nonexistent/bastionterm_shell_missing")
        assertEquals(ConnectionProtocol.LOCAL_SHELL, local.protocol)
        assertFalse(local.supportsSftp)
        assertFalse(local.supportsPortForwarding)
        assertFalse(local.isConnected)

        if (File("/bin/sh").canExecute()) {
            val sh = LocalShellTerminalTransport(shellPath = "/bin/sh")
            val output = StringBuilder()
            sh.connect("xterm-256color", 80, 24, onOutputBytes = { _, _ -> })
            assertTrue(sh.isConnected)
            sh.disconnect()
            assertFalse(sh.isConnected)
        } else {
            // On hosts without POSIX /bin/sh (e.g. Windows), invalid path raises an IOException on connect
            var threw = false
            try {
                local.connect("xterm-256color", 80, 24, onOutputBytes = { _, _ -> })
            } catch (_: Throwable) {
                threw = true
            }
            assertTrue(threw)
        }
    }
}
