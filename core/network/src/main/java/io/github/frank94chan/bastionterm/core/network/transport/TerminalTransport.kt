package io.github.frank94chan.bastionterm.core.network.transport

import io.github.frank94chan.bastionterm.core.model.ConnectionProtocol
import io.github.frank94chan.bastionterm.core.model.TerminalTransportTelemetry
import io.github.frank94chan.bastionterm.core.network.forward.PortForwardingController
import io.github.frank94chan.bastionterm.core.network.sftp.SftpClientManager
import io.github.frank94chan.bastionterm.core.network.ssh.SshSession
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import kotlin.coroutines.coroutineContext

/**
 * 统一终端传输层接口，解耦上层会话管理与底层具体协议实现 (SSH2 / MOSH / TELNET / SERIAL / LOCAL_SHELL)。
 */
interface TerminalTransport {
    val protocol: ConnectionProtocol
    val isConnected: Boolean
    val supportsSftp: Boolean
    val supportsPortForwarding: Boolean
    val telemetryFlow: StateFlow<TerminalTransportTelemetry>

    suspend fun connect(
        termType: String = "xterm-256color",
        columns: Int = 80,
        rows: Int = 24,
        onOutputBytes: (ByteArray, Int) -> Unit,
        onProgress: ((String) -> Unit)? = null
    )

    fun write(data: ByteArray)
    fun write(command: String) = write(command.toByteArray(Charsets.UTF_8))
    fun resizePty(columns: Int, rows: Int, widthPx: Int = 0, heightPx: Int = 0)
    suspend fun probeRttMs(): Long? = null
    suspend fun sendKeepAlive(): Boolean = true
    fun sendAntiIdle(data: ByteArray): Boolean = false
    fun lastOutboundActivityElapsedMs(): Long = 0L
    fun onNetworkChanged() {}
    fun disconnect()
}

/**
 * 基于 mwiede/jsch 的 SSH2 传输适配实现
 */
class SshTerminalTransport(
    val sshSession: SshSession
) : TerminalTransport {

    override val protocol: ConnectionProtocol = ConnectionProtocol.SSH2
    override val supportsSftp: Boolean = true
    override val supportsPortForwarding: Boolean = true

    override val isConnected: Boolean
        get() = sshSession.isConnected

    private val _telemetryFlow = MutableStateFlow(
        TerminalTransportTelemetry(
            protocol = ConnectionProtocol.SSH2,
            isCleartext = false
        )
    )
    override val telemetryFlow: StateFlow<TerminalTransportTelemetry> = _telemetryFlow.asStateFlow()

    fun getOrCreatePortForwardingController(): PortForwardingController? =
        sshSession.getOrCreatePortForwardingController()

    fun createSftpClientManager(): SftpClientManager? =
        sshSession.createSftpClientManager()

    override suspend fun connect(
        termType: String,
        columns: Int,
        rows: Int,
        onOutputBytes: (ByteArray, Int) -> Unit,
        onProgress: ((String) -> Unit)?
    ) {
        val connectStartNs = System.nanoTime()
        withContext(Dispatchers.IO) {
            sshSession.connect(
                termType = termType,
                columns = columns,
                rows = rows,
                openShell = true,
                onProgress = onProgress
            )
        }
        val initialLatencyMs = ((System.nanoTime() - connectStartNs) / 1_000_000L).coerceAtLeast(1L)
        _telemetryFlow.value = TerminalTransportTelemetry(
            protocol = ConnectionProtocol.SSH2,
            rttMs = initialLatencyMs,
            detailText = if (sshSession.host.legacyAlgorithmsEnabled) "兼容模式" else "现代套件"
        )
    }

    suspend fun runReadLoop(onOutputBytes: (ByteArray, Int) -> Unit): Boolean = withContext(Dispatchers.IO) {
        val buffer = ByteArray(16384)
        val stream = sshSession.inputStream
        var streamErrored = false
        try {
            while (coroutineContext.isActive && stream != null && sshSession.isConnected) {
                val read = stream.read(buffer)
                if (read > 0) {
                    onOutputBytes(buffer, read)
                } else if (read == -1) {
                    break
                }
            }
        } catch (_: Exception) {
            streamErrored = true
        }
        streamErrored
    }

    override fun write(data: ByteArray) = sshSession.write(data)

    override fun resizePty(columns: Int, rows: Int, widthPx: Int, heightPx: Int) =
        sshSession.resizePty(columns, rows, widthPx, heightPx)

    override suspend fun probeRttMs(): Long? = withContext(Dispatchers.IO) {
        if (!sshSession.isConnected) return@withContext null
        val startNs = System.nanoTime()
        val ok = sshSession.sendKeepAliveProbe(includeJumpHops = false)
        val jumpOk = sshSession.jumpHostSession?.sendKeepAliveProbe(includeJumpHops = true) ?: true
        if (!ok || !jumpOk) return@withContext null
        val rtt = ((System.nanoTime() - startNs) / 1_000_000L).coerceAtLeast(1L)
        _telemetryFlow.value = _telemetryFlow.value.copy(rttMs = rtt)
        rtt
    }

    override suspend fun sendKeepAlive(): Boolean = withContext(Dispatchers.IO) {
        sshSession.sendKeepAliveProbe(includeJumpHops = true)
    }

    override fun sendAntiIdle(data: ByteArray): Boolean = sshSession.writeAntiIdle(data)

    override fun lastOutboundActivityElapsedMs(): Long = sshSession.lastOutboundActivityElapsedMs()

    fun lastExitStatus(): Int = sshSession.channelShell?.exitStatus ?: -1

    override fun disconnect() = sshSession.disconnect()
}
