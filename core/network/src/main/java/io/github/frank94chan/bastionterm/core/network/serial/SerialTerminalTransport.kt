package io.github.frank94chan.bastionterm.core.network.serial

import io.github.frank94chan.bastionterm.core.model.ConnectionProtocol
import io.github.frank94chan.bastionterm.core.model.Host
import io.github.frank94chan.bastionterm.core.model.SerialConfig
import io.github.frank94chan.bastionterm.core.model.TerminalTransportTelemetry
import io.github.frank94chan.bastionterm.core.network.transport.TerminalTransport
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.ByteArrayOutputStream
import java.util.concurrent.atomic.AtomicBoolean

interface CloseableSerialPort {
    fun write(data: ByteArray)
    fun setDtrRts(dtr: Boolean, rts: Boolean)
    fun close()
}

fun interface SerialPortConnector {
    suspend fun open(
        onBytesReceived: (ByteArray, Int) -> Unit,
        onIoError: (Throwable) -> Unit
    ): CloseableSerialPort
}

/**
 * 纯 JVM 串口终端传输封装（硬件读写通过 `SerialPortConnector` 接口桥接 Android `SerialPortGateway`），
 * 统一处理本地回显 (`localEcho`)、回车换行转换 (`sendCrLf`) 与波特率遥测。
 */
class SerialTerminalTransport(
    host: Host,
    private val config: SerialConfig = host.serialConfig ?: SerialConfig(),
    private val connector: SerialPortConnector
) : TerminalTransport {

    override val protocol: ConnectionProtocol = ConnectionProtocol.SERIAL
    override val supportsSftp: Boolean = false
    override val supportsPortForwarding: Boolean = false

    private val connectedFlag = AtomicBoolean(false)
    override val isConnected: Boolean
        get() = connectedFlag.get()

    private val _telemetryFlow = MutableStateFlow(
        TerminalTransportTelemetry(
            protocol = ConnectionProtocol.SERIAL,
            serialBaudRate = config.baudRate,
            detailText = config.formatSummary()
        )
    )
    override val telemetryFlow: StateFlow<TerminalTransportTelemetry> = _telemetryFlow.asStateFlow()

    @Volatile
    private var activePort: CloseableSerialPort? = null
    @Volatile
    private var localEchoSink: ((ByteArray, Int) -> Unit)? = null
    @Volatile
    private var ioErrorCallback: ((Throwable) -> Unit)? = null

    fun setOnIoError(listener: (Throwable) -> Unit) {
        ioErrorCallback = listener
    }

    override suspend fun connect(
        termType: String,
        columns: Int,
        rows: Int,
        onOutputBytes: (ByteArray, Int) -> Unit,
        onProgress: ((String) -> Unit)?
    ) {
        localEchoSink = onOutputBytes
        onProgress?.invoke("[1/1] 正在打开 USB OTG 串口 (${config.formatSummary()})...")
        val opened = connector.open(
            onBytesReceived = { bytes, len ->
                if (connectedFlag.get() && len > 0) {
                    onOutputBytes(bytes, len)
                }
            },
            onIoError = { err ->
                connectedFlag.set(false)
                ioErrorCallback?.invoke(err)
            }
        )
        activePort = opened
        connectedFlag.set(true)
        onProgress?.invoke("[✔] 串口通道已开启（${config.formatSummary()}，流控 ${config.flowControl.name}）。")
    }

    override fun write(data: ByteArray) {
        val port = activePort ?: return
        if (!connectedFlag.get() || data.isEmpty()) return

        val outbound = transformOutboundBytes(data, sendCrLf = config.sendCrLf)
        runCatching {
            port.write(outbound)
        }.onFailure { err ->
            connectedFlag.set(false)
            ioErrorCallback?.invoke(err)
            return
        }

        if (config.localEcho) {
            localEchoSink?.invoke(outbound, outbound.size)
        }
    }

    override fun resizePty(columns: Int, rows: Int, widthPx: Int, heightPx: Int) {
        // 物理 RS-232/UART 串口不支持远程 PTY 协商
    }

    override fun disconnect() {
        connectedFlag.set(false)
        val toClose = activePort
        activePort = null
        localEchoSink = null
        runCatching { toClose?.close() }
    }

    companion object {
        fun transformOutboundBytes(data: ByteArray, sendCrLf: Boolean): ByteArray {
            if (!sendCrLf) return data
            val out = ByteArrayOutputStream(data.size + 4)
            for (b in data) {
                if (b == '\r'.code.toByte()) {
                    out.write('\r'.code)
                    out.write('\n'.code)
                } else {
                    out.write(b.toInt() and 0xFF)
                }
            }
            return out.toByteArray()
        }
    }
}
