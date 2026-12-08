package io.github.frank94chan.bastionterm.core.network.telnet

import io.github.frank94chan.bastionterm.core.model.ConnectionProtocol
import io.github.frank94chan.bastionterm.core.model.Host
import io.github.frank94chan.bastionterm.core.model.TelnetConfig
import io.github.frank94chan.bastionterm.core.model.TerminalTransportTelemetry
import io.github.frank94chan.bastionterm.core.network.transport.TerminalTransport
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.net.InetSocketAddress
import java.net.Socket
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLSocket

/**
 * 纯 Kotlin RFC 854/855/1073/1091 Telnet 传输实现（支持可选 Telnet-over-TLS 与 NAWS 窗口同步）。
 */
class TelnetTerminalTransport(
    private val host: Host,
    private val config: TelnetConfig = host.telnetConfig ?: TelnetConfig()
) : TerminalTransport {

    companion object {
        const val IAC = 255
        const val DONT = 254
        const val DO = 253
        const val WONT = 252
        const val WILL = 251
        const val SB = 250
        const val NOP = 241
        const val SE = 240

        const val OPT_ECHO = 1
        const val OPT_SUPPRESS_GO_AHEAD = 3
        const val OPT_TERMINAL_TYPE = 24
        const val OPT_NAWS = 31

        private const val TTYPE_IS = 0
        private const val TTYPE_SEND = 1
        private const val CONNECT_TIMEOUT_MS = 12_000
    }

    override val protocol: ConnectionProtocol = ConnectionProtocol.TELNET
    override val supportsSftp: Boolean = false
    override val supportsPortForwarding: Boolean = false

    private val connectedFlag = AtomicBoolean(false)
    override val isConnected: Boolean
        get() = connectedFlag.get() && socket?.isClosed == false

    private val _telemetryFlow = MutableStateFlow(
        TerminalTransportTelemetry(
            protocol = ConnectionProtocol.TELNET,
            isCleartext = !config.useTls,
            detailText = when {
                !config.useTls -> "明文传输"
                config.verifyTlsCertificate -> "Telnet over TLS"
                else -> "Telnet over TLS (未校验主机名)"
            }
        )
    )
    override val telemetryFlow: StateFlow<TerminalTransportTelemetry> = _telemetryFlow.asStateFlow()

    @Volatile
    private var socket: Socket? = null
    @Volatile
    private var inputStream: InputStream? = null
    @Volatile
    private var outputStream: OutputStream? = null
    @Volatile
    private var currentTermType: String = "xterm-256color"
    @Volatile
    private var currentCols: Int = 80
    @Volatile
    private var currentRows: Int = 24
    @Volatile
    private var serverAllowsNaws: Boolean = false

    private val writeExecutor = Executors.newSingleThreadExecutor { r ->
        Thread(r, "telnet-writer-${host.hostname}").apply { isDaemon = true }
    }

    override suspend fun connect(
        termType: String,
        columns: Int,
        rows: Int,
        onOutputBytes: (ByteArray, Int) -> Unit,
        onProgress: ((String) -> Unit)?
    ) {
        currentTermType = termType
        currentCols = columns.coerceIn(1, 65535)
        currentRows = rows.coerceIn(1, 65535)
        val effectivePort = if (host.port in 1..65535) host.port else if (config.useTls) 992 else 23

        val startNs = System.nanoTime()
        withContext(Dispatchers.IO) {
            onProgress?.invoke(
                if (config.useTls) {
                    "[1/2] 正在建立 Telnet-over-TLS 安全连接 (${host.hostname}:$effectivePort)..."
                } else {
                    "[1/2] 正在建立明文 Telnet 连接 (${host.hostname}:$effectivePort)..."
                }
            )
            val rawSocket = Socket()
            rawSocket.tcpNoDelay = true
            rawSocket.connect(InetSocketAddress(host.hostname, effectivePort), CONNECT_TIMEOUT_MS)

            val finalSocket: Socket = if (config.useTls) {
                onProgress?.invoke("[2/2] 正在校验 TLS 证书与握手...")
                val factory = SSLContext.getDefault().socketFactory
                val sslSock = factory.createSocket(rawSocket, host.hostname, effectivePort, true) as SSLSocket
                if (config.verifyTlsCertificate) {
                    val params = sslSock.sslParameters
                    params.endpointIdentificationAlgorithm = "HTTPS"
                    sslSock.sslParameters = params
                }
                sslSock.startHandshake()
                sslSock
            } else {
                rawSocket
            }

            socket = finalSocket
            inputStream = finalSocket.getInputStream()
            outputStream = finalSocket.getOutputStream()
            connectedFlag.set(true)
        }

        val initialRtt = ((System.nanoTime() - startNs) / 1_000_000L).coerceAtLeast(1L)
        _telemetryFlow.value = _telemetryFlow.value.copy(rttMs = initialRtt)
        onProgress?.invoke("[✔] Telnet 通道已建立。")
    }

    suspend fun runReadLoop(onOutputBytes: (ByteArray, Int) -> Unit): Boolean = withContext(Dispatchers.IO) {
        val stream = inputStream ?: return@withContext false
        val parser = TelnetIacFilter(
            onNegotiationReply = { reply -> sendRawControl(reply) },
            onNawsEnabled = { enabled ->
                serverAllowsNaws = enabled
                if (enabled) sendNaws(currentCols, currentRows)
            },
            terminalTypeProvider = { currentTermType }
        )
        val buffer = ByteArray(16384)
        var errored = false
        try {
            while (kotlin.coroutines.coroutineContext.isActive && connectedFlag.get()) {
                val read = stream.read(buffer)
                if (read > 0) {
                    val cleanBytes = parser.process(buffer, read)
                    if (cleanBytes.isNotEmpty()) {
                        onOutputBytes(cleanBytes, cleanBytes.size)
                    }
                } else if (read == -1) {
                    break
                }
            }
        } catch (_: Throwable) {
            errored = true
        }
        errored
    }

    override fun write(data: ByteArray) {
        if (!isConnected || writeExecutor.isShutdown) return
        val copy = data.copyOf()
        writeExecutor.execute {
            runCatching {
                // 转义用户输入中的 0xFF 避免误触发 IAC 控制指令
                val escaped = ByteArrayOutputStream(copy.size)
                for (b in copy) {
                    escaped.write(b.toInt() and 0xFF)
                    if ((b.toInt() and 0xFF) == IAC) {
                        escaped.write(IAC)
                    }
                }
                outputStream?.apply {
                    write(escaped.toByteArray())
                    flush()
                }
            }
        }
    }

    override fun resizePty(columns: Int, rows: Int, widthPx: Int, heightPx: Int) {
        currentCols = columns.coerceIn(1, 65535)
        currentRows = rows.coerceIn(1, 65535)
        if (serverAllowsNaws && isConnected) {
            sendNaws(currentCols, currentRows)
        }
    }

    private fun sendNopProbe(): Boolean {
        if (!isConnected) return false
        return runCatching {
            val os = outputStream ?: return@runCatching false
            synchronized(os) {
                os.write(byteArrayOf(IAC.toByte(), NOP.toByte()))
                os.flush()
            }
            true
        }.getOrDefault(false)
    }

    override suspend fun probeRttMs(): Long? = withContext(Dispatchers.IO) {
        if (!isConnected) return@withContext null
        val startNs = System.nanoTime()
        if (!sendNopProbe()) return@withContext null
        val rtt = ((System.nanoTime() - startNs) / 1_000_000L).coerceAtLeast(1L)
        _telemetryFlow.value = _telemetryFlow.value.copy(rttMs = rtt)
        rtt
    }

    override suspend fun sendKeepAlive(): Boolean = withContext(Dispatchers.IO) {
        sendNopProbe()
    }

    private fun sendRawControl(bytes: ByteArray) {
        if (writeExecutor.isShutdown) return
        writeExecutor.execute {
            runCatching {
                outputStream?.apply {
                    write(bytes)
                    flush()
                }
            }
        }
    }

    private fun sendNaws(cols: Int, rows: Int) {
        val frame = ByteArrayOutputStream(9)
        frame.write(IAC)
        frame.write(SB)
        frame.write(OPT_NAWS)
        writeNawsByteEscaped(frame, (cols ushr 8) and 0xFF)
        writeNawsByteEscaped(frame, cols and 0xFF)
        writeNawsByteEscaped(frame, (rows ushr 8) and 0xFF)
        writeNawsByteEscaped(frame, rows and 0xFF)
        frame.write(IAC)
        frame.write(SE)
        sendRawControl(frame.toByteArray())
    }

    private fun writeNawsByteEscaped(out: ByteArrayOutputStream, b: Int) {
        out.write(b)
        if (b == IAC) out.write(IAC)
    }

    override fun disconnect() {
        connectedFlag.set(false)
        runCatching { inputStream?.close() }
        runCatching { outputStream?.close() }
        runCatching { socket?.close() }
        socket = null
        inputStream = null
        outputStream = null
        try {
            writeExecutor.shutdown()
            if (!writeExecutor.awaitTermination(200, TimeUnit.MILLISECONDS)) {
                writeExecutor.shutdownNow()
            }
        } catch (_: Throwable) {
            writeExecutor.shutdownNow()
        }
    }
}

/**
 * 纯状态机形式的 Telnet IAC 过滤器（抽离以便在 JVM 单测中独立校验字节流协商准确性）。
 */
internal class TelnetIacFilter(
    private val onNegotiationReply: (ByteArray) -> Unit,
    private val onNawsEnabled: (Boolean) -> Unit,
    private val terminalTypeProvider: () -> String = { "xterm-256color" }
) {
    private enum class State {
        DATA,
        IAC_CMD,
        IAC_WILL,
        IAC_WONT,
        IAC_DO,
        IAC_DONT,
        SB_DATA,
        SB_IAC
    }

    private var state = State.DATA
    private val subBuffer = ByteArrayOutputStream()

    fun process(input: ByteArray, length: Int = input.size): ByteArray {
        val out = ByteArrayOutputStream(length)
        for (i in 0 until length) {
            val b = input[i].toInt() and 0xFF
            when (state) {
                State.DATA -> {
                    if (b == TelnetTerminalTransport.IAC) {
                        state = State.IAC_CMD
                    } else {
                        out.write(b)
                    }
                }
                State.IAC_CMD -> {
                    when (b) {
                        TelnetTerminalTransport.IAC -> {
                            out.write(TelnetTerminalTransport.IAC)
                            state = State.DATA
                        }
                        TelnetTerminalTransport.WILL -> state = State.IAC_WILL
                        TelnetTerminalTransport.WONT -> state = State.IAC_WONT
                        TelnetTerminalTransport.DO -> state = State.IAC_DO
                        TelnetTerminalTransport.DONT -> state = State.IAC_DONT
                        TelnetTerminalTransport.SB -> {
                            subBuffer.reset()
                            state = State.SB_DATA
                        }
                        else -> state = State.DATA
                    }
                }
                State.IAC_WILL -> {
                    handleWill(b)
                    state = State.DATA
                }
                State.IAC_WONT -> state = State.DATA
                State.IAC_DO -> {
                    handleDo(b)
                    state = State.DATA
                }
                State.IAC_DONT -> {
                    if (b == TelnetTerminalTransport.OPT_NAWS) {
                        onNawsEnabled(false)
                    }
                    state = State.DATA
                }
                State.SB_DATA -> {
                    if (b == TelnetTerminalTransport.IAC) {
                        state = State.SB_IAC
                    } else if (subBuffer.size() < 512) {
                        subBuffer.write(b)
                    }
                }
                State.SB_IAC -> {
                    if (b == TelnetTerminalTransport.SE) {
                        handleSubnegotiation(subBuffer.toByteArray())
                        subBuffer.reset()
                        state = State.DATA
                    } else if (b == TelnetTerminalTransport.IAC) {
                        subBuffer.write(b)
                        state = State.SB_DATA
                    } else {
                        subBuffer.reset()
                        state = State.DATA
                    }
                }
            }
        }
        return out.toByteArray()
    }

    private fun handleWill(option: Int) {
        val ack = when (option) {
            TelnetTerminalTransport.OPT_ECHO,
            TelnetTerminalTransport.OPT_SUPPRESS_GO_AHEAD -> TelnetTerminalTransport.DO
            else -> TelnetTerminalTransport.DONT
        }
        onNegotiationReply(
            byteArrayOf(TelnetTerminalTransport.IAC.toByte(), ack.toByte(), option.toByte())
        )
    }

    private fun handleDo(option: Int) {
        when (option) {
            TelnetTerminalTransport.OPT_TERMINAL_TYPE,
            TelnetTerminalTransport.OPT_SUPPRESS_GO_AHEAD -> {
                onNegotiationReply(
                    byteArrayOf(
                        TelnetTerminalTransport.IAC.toByte(),
                        TelnetTerminalTransport.WILL.toByte(),
                        option.toByte()
                    )
                )
            }
            TelnetTerminalTransport.OPT_NAWS -> {
                onNegotiationReply(
                    byteArrayOf(
                        TelnetTerminalTransport.IAC.toByte(),
                        TelnetTerminalTransport.WILL.toByte(),
                        option.toByte()
                    )
                )
                onNawsEnabled(true)
            }
            else -> {
                onNegotiationReply(
                    byteArrayOf(
                        TelnetTerminalTransport.IAC.toByte(),
                        TelnetTerminalTransport.WONT.toByte(),
                        option.toByte()
                    )
                )
            }
        }
    }

    private fun handleSubnegotiation(sbData: ByteArray) {
        if (sbData.size >= 2 &&
            (sbData[0].toInt() and 0xFF) == TelnetTerminalTransport.OPT_TERMINAL_TYPE &&
            (sbData[1].toInt() and 0xFF) == 1
        ) {
            val termBytes = terminalTypeProvider().toByteArray(Charsets.US_ASCII)
            val reply = ByteArrayOutputStream(6 + termBytes.size)
            reply.write(TelnetTerminalTransport.IAC)
            reply.write(TelnetTerminalTransport.SB)
            reply.write(TelnetTerminalTransport.OPT_TERMINAL_TYPE)
            reply.write(0) // IS
            reply.write(termBytes)
            reply.write(TelnetTerminalTransport.IAC)
            reply.write(TelnetTerminalTransport.SE)
            onNegotiationReply(reply.toByteArray())
        }
    }
}
